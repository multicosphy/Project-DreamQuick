package com.dreamquick.feature.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dreamquick.core.common.dream.resolvePreferredTranscriptText
import com.dreamquick.core.domain.playback.AudioPlaybackController
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.transcript.BackgroundTranscription
import com.dreamquick.core.domain.usecase.DeleteSourceAudioUseCase
import com.dreamquick.core.domain.usecase.GetDreamDetailStateUseCase
import com.dreamquick.core.domain.usecase.PauseAudioUseCase
import com.dreamquick.core.domain.usecase.PlayAudioUseCase
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.audio.SourceAudioState
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.JournalDraft
import com.dreamquick.core.model.playback.PlaybackState
import com.dreamquick.core.model.playback.PlaybackStatus
import com.dreamquick.core.model.processing.ProcessingJobData
import com.dreamquick.core.model.processing.ProcessingJobStatus
import com.dreamquick.core.model.transcript.TranscriptData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal enum class DetailIssue { DELETE, QUEUE, OBSERVE, PLAYBACK }

internal data class DetailEditorUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val dreamEntry: DreamEntry? = null,
    val savedBody: String = "",
    val draft: JournalDraft? = null,
    val editor: JournalEditor? = null,
    val mainAudioAsset: DreamAudioAsset? = null,
    val sourceAudioState: SourceAudioState? = null,
    val deletionIncomplete: Boolean = false,
    val isDeleting: Boolean = false,
    val playback: PlaybackStatus = PlaybackStatus(),
    val latestTranscript: TranscriptData? = null,
    val latestJob: ProcessingJobData? = null,
    val requesting: Boolean = false,
    val cancelling: Boolean = false,
    val issue: DetailIssue? = null,
) {
    val audioAvailable get() = mainAudioAsset != null && sourceAudioState == SourceAudioState.Available
    val processing get() = latestJob?.status == ProcessingJobStatus.QUEUED ||
        latestJob?.status == ProcessingJobStatus.RUNNING
    val canEdit get() = !isLoading && dreamEntry != null && !isDeleting && editor == null
    val exceedsLimit get() = latestJob?.errorCode == "AudioTooLong" ||
        latestJob?.errorCode == "AUDIO_DURATION_LIMIT_EXCEEDED"
    val canTranscribe get() = canEdit && audioAvailable && !processing && !requesting && !cancelling &&
        draft == null && !exceedsLimit
    val canDeleteSourceAudio get() = canEdit && !processing && !requesting && !cancelling &&
        (audioAvailable || deletionIncomplete)
    val canOpenReview get() = canEdit && !processing && !requesting && savedBody.isNotBlank() && draft == null
}

internal class DetailEditorViewModel(
    private val dreamEntryId: String,
    private val getDreamDetailStateUseCase: GetDreamDetailStateUseCase,
    private val audioPlaybackController: AudioPlaybackController,
    private val playAudioUseCase: PlayAudioUseCase,
    private val pauseAudioUseCase: PauseAudioUseCase,
    private val deleteSourceAudioUseCase: DeleteSourceAudioUseCase,
    private val dreamRepository: DreamRepository,
    private val transcriptionQueue: BackgroundTranscription,
) : ViewModel() {
    private val mutable = MutableStateFlow(DetailEditorUiState())
    val uiState = mutable.asStateFlow()
    private val reads = Mutex()
    private var observer: Job? = null
    private var jobRevision = 0L
    private var ownedPlayback = false
    private var audioRequest: Job? = null

    init {
        viewModelScope.launch {
            audioPlaybackController.stateFlow().collect { status ->
                if (ownedPlayback) mutable.update { it.copy(playback = status) }
            }
        }
    }

    fun load() {
        if (uiState.value.editor != null) return
        viewModelScope.launch {
            read()
            if (uiState.value.dreamEntry?.isTextOnly == false && observer?.isActive != true) {
                observer = launch {
                    transcriptionQueue.observe(dreamEntryId)
                        .distinctUntilChanged()
                        .catch { error ->
                            if (error is CancellationException) throw error
                            mutable.update { it.copy(issue = DetailIssue.OBSERVE) }
                        }
                        .collect { job ->
                            jobRevision++
                            val previous = uiState.value.latestJob
                            mutable.update { it.copy(latestJob = job) }
                            if (job?.status == ProcessingJobStatus.SUCCESS && job != previous &&
                                uiState.value.editor == null) read()
                        }
                }
            }
        }
    }

    // Reading never prepares the microphone, player or recognition model.
    private suspend fun read() = reads.withLock {
        if (uiState.value.editor != null) return@withLock
        mutable.update { it.copy(isLoading = it.dreamEntry == null, loadFailed = false, issue = null) }
        try {
            val revision = jobRevision
            val detail = getDreamDetailStateUseCase(dreamEntryId)
            val draft = detail.dreamEntry?.let { dreamRepository.loadDraft(it.id) }
            val body = detail.dreamEntry?.userBody ?: detail.readingCopy ?: detail.latestTranscript?.let {
                resolvePreferredTranscriptText(it.transcriptTextEdited, it.transcriptTextNormalized, it.transcriptText)
            }.orEmpty()
            mutable.update {
                if (it.editor != null) it else it.copy(
                    isLoading = false,
                    dreamEntry = detail.dreamEntry,
                    draft = draft,
                    savedBody = body,
                    mainAudioAsset = detail.mainAudioAsset,
                    sourceAudioState = detail.sourceAudioState,
                    deletionIncomplete = detail.audioDeletionError != null,
                    latestTranscript = detail.latestTranscript,
                    latestJob = if (revision == jobRevision) detail.latestProcessingJob else it.latestJob,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutable.update { it.copy(isLoading = false, loadFailed = true) }
        }
    }

    fun beginEdit() {
        val current = uiState.value
        val dream = current.dreamEntry ?: return
        if (!current.canEdit) return
        stopListening()
        mutable.update {
            it.copy(
                editor = JournalEditor(
                    dreamRepository, viewModelScope, dream.id,
                    dream.titleFinal.orEmpty(), current.savedBody, current.draft,
                ),
                issue = null,
            )
        }
    }

    fun finishEdit() {
        if (uiState.value.editor?.state?.value?.finished != true) return
        mutable.update { it.copy(editor = null, isLoading = true) }
        load()
    }

    fun transcribe() {
        if (!uiState.value.canTranscribe) return
        requestTranscription(cancel = false)
    }

    fun cancelTranscription() {
        val current = uiState.value
        if (!current.processing || current.cancelling || current.requesting) return
        requestTranscription(cancel = true)
    }

    private fun requestTranscription(cancel: Boolean) {
        mutable.update { it.copy(requesting = !cancel, cancelling = cancel, issue = null) }
        viewModelScope.launch {
            try {
                if (cancel) transcriptionQueue.cancel(dreamEntryId) else transcriptionQueue.submit(dreamEntryId)
                read()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutable.update { it.copy(issue = DetailIssue.QUEUE) }
            } finally {
                mutable.update { it.copy(requesting = false, cancelling = false) }
            }
        }
    }

    fun deleteSourceAudio() {
        if (!uiState.value.canDeleteSourceAudio) return
        stopListening()
        mutable.update { it.copy(isDeleting = true, issue = null) }
        viewModelScope.launch {
            try {
                deleteSourceAudioUseCase(dreamEntryId)
                read()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutable.update { it.copy(issue = DetailIssue.DELETE) }
            } finally {
                mutable.update { it.copy(isDeleting = false) }
            }
        }
    }

    fun togglePlayback() {
        val current = uiState.value
        val asset = current.mainAudioAsset ?: return
        if (!current.audioAvailable || current.isDeleting || audioRequest?.isActive == true) return
        mutable.update { it.copy(issue = null) }
        ownedPlayback = true
        audioRequest = viewModelScope.launch {
            try {
                if (current.playback.playbackState == PlaybackState.PLAYING) {
                    pauseAudioUseCase()
                } else {
                    audioPlaybackController.prepare(asset.localUri)
                    currentCoroutineContext().ensureActive()
                    check(audioPlaybackController.stateFlow().value.playbackState != PlaybackState.ERROR)
                    playAudioUseCase()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutable.update { it.copy(issue = DetailIssue.PLAYBACK) }
            }
        }
    }

    fun seekTo(positionMs: Long) {
        if (!ownedPlayback || audioRequest?.isActive == true) return
        viewModelScope.launch {
            try {
                audioPlaybackController.seekTo(positionMs.coerceIn(0L, uiState.value.playback.durationMs))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutable.update { it.copy(issue = DetailIssue.PLAYBACK) }
            }
        }
    }

    fun stopListening() {
        if (!ownedPlayback) return
        ownedPlayback = false
        audioRequest?.cancel()
        audioPlaybackController.release()
        mutable.update { it.copy(playback = PlaybackStatus()) }
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }
}
