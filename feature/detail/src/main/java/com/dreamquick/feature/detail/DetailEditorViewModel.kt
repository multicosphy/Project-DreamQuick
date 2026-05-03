package com.dreamquick.feature.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dreamquick.core.common.dream.resolvePreferredTranscriptText
import com.dreamquick.core.domain.playback.AudioPlaybackController
import com.dreamquick.core.domain.repository.AudioRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.ProcessingJobRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.domain.usecase.GetAsrAvailabilityUseCase
import com.dreamquick.core.domain.usecase.PauseAudioUseCase
import com.dreamquick.core.domain.usecase.PlayAudioUseCase
import com.dreamquick.core.domain.usecase.TranscribeDreamUseCase
import com.dreamquick.core.domain.usecase.UpdateDreamTitleUseCase
import com.dreamquick.core.domain.usecase.UpdateTranscriptUseCase
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.asr.AsrAvailabilityStatus
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.playback.PlaybackState
import com.dreamquick.core.model.playback.PlaybackStatus
import com.dreamquick.core.model.processing.ProcessingJobData
import com.dreamquick.core.model.processing.ProcessingJobStatus
import com.dreamquick.core.model.processing.ProcessingJobType
import com.dreamquick.core.model.transcript.TranscriptData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailEditorPlaybackUiState(
    val audioExists: Boolean = false,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val playbackState: PlaybackState = PlaybackState.IDLE,
    val isLoadingAudio: Boolean = false,
    val canPlay: Boolean = false,
    val errorMessage: String? = null,
)

data class DetailEditorUiState(
    val isLoading: Boolean = true,
    val dreamEntry: DreamEntry? = null,
    val mainAudioAsset: DreamAudioAsset? = null,
    val audioFileExists: Boolean = false,
    val audioFileMessage: String? = null,
    val playback: DetailEditorPlaybackUiState = DetailEditorPlaybackUiState(),
    val asrAvailabilityStatus: AsrAvailabilityStatus = AsrAvailabilityStatus.Unknown,
    val asrAvailabilityMessage: String = "正在检查本地转写引擎状态。",
    val latestTranscript: TranscriptData? = null,
    val latestProcessingJob: ProcessingJobData? = null,
    val statusLabel: String = "尚未转写",
    val canTranscribe: Boolean = false,
    val isSubmitting: Boolean = false,
    val editableTitle: String = "",
    val savedTitle: String = "",
    val editableTranscript: String = "",
    val savedTranscript: String = "",
    val isSavingEdits: Boolean = false,
    val saveMessage: String? = null,
    val errorMessage: String? = null,
) {
    val hasUnsavedChanges: Boolean
        get() = normalizeTitleInput(editableTitle) != normalizeTitleInput(savedTitle) ||
            (latestTranscript != null &&
                normalizeTranscriptInput(editableTranscript) != normalizeTranscriptInput(savedTranscript))

    val canSaveEdits: Boolean
        get() = !isLoading &&
            !isSavingEdits &&
            !isSubmitting &&
            dreamEntry != null &&
            hasUnsavedChanges

    val canOpenReview: Boolean
        get() = latestTranscript != null &&
            !hasUnsavedChanges &&
            !isSavingEdits &&
            !isSubmitting
}

class DetailEditorViewModel(
    private val dreamEntryId: String?,
    private val dreamRepository: DreamRepository,
    private val audioRepository: AudioRepository,
    private val transcriptRepository: TranscriptRepository,
    private val processingJobRepository: ProcessingJobRepository,
    private val audioPlaybackController: AudioPlaybackController,
    private val playAudioUseCase: PlayAudioUseCase,
    private val pauseAudioUseCase: PauseAudioUseCase,
    private val getAsrAvailabilityUseCase: GetAsrAvailabilityUseCase,
    private val transcribeDreamUseCase: TranscribeDreamUseCase,
    private val updateTranscriptUseCase: UpdateTranscriptUseCase,
    private val updateDreamTitleUseCase: UpdateDreamTitleUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(DetailEditorUiState())
    val uiState: StateFlow<DetailEditorUiState> = _uiState.asStateFlow()

    private var preparedAudioUri: String? = null

    init {
        viewModelScope.launch {
            audioPlaybackController.stateFlow().collect { status ->
                _uiState.update { state ->
                    state.copy(playback = state.playback.fromStatus(status))
                }
            }
        }
    }

    fun load() {
        viewModelScope.launch { loadData() }
    }

    fun updateTitleInput(value: String) {
        _uiState.update {
            it.copy(editableTitle = value, saveMessage = null, errorMessage = null)
        }
    }

    fun updateTranscriptInput(value: String) {
        _uiState.update {
            it.copy(editableTranscript = value, saveMessage = null, errorMessage = null)
        }
    }

    fun saveEdits() {
        val currentState = _uiState.value
        val currentDreamEntry = currentState.dreamEntry ?: return
        if (!currentState.canSaveEdits) return

        val titleChanged = normalizeTitleInput(currentState.editableTitle) !=
            normalizeTitleInput(currentState.savedTitle)
        val transcriptChanged = currentState.latestTranscript != null &&
            normalizeTranscriptInput(currentState.editableTranscript) !=
            normalizeTranscriptInput(currentState.savedTranscript)

        if (transcriptChanged && normalizeTranscriptInput(currentState.editableTranscript).isBlank()) {
            _uiState.update { it.copy(errorMessage = "Transcript 不能为空。") }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(isSavingEdits = true, saveMessage = null, errorMessage = null)
            }
            runCatching {
                if (titleChanged) {
                    updateDreamTitleUseCase(
                        dreamEntryId = currentDreamEntry.id,
                        title = currentState.editableTitle,
                    )
                }
                if (transcriptChanged) {
                    updateTranscriptUseCase(
                        dreamEntryId = currentDreamEntry.id,
                        editedTranscript = currentState.editableTranscript,
                    )
                }
            }.onSuccess {
                loadData(saveMessage = "修改已保存。")
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isSavingEdits = false,
                        errorMessage = throwable.message ?: "保存失败，请稍后重试。",
                    )
                }
            }
        }
    }

    fun playAudio() {
        if (!_uiState.value.playback.canPlay) return
        viewModelScope.launch {
            runCatching { playAudioUseCase() }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            playback = it.playback.copy(
                                playbackState = PlaybackState.ERROR,
                                errorMessage = throwable.message ?: "音频播放失败。",
                            ),
                        )
                    }
                }
        }
    }

    fun pauseAudio() {
        viewModelScope.launch {
            runCatching { pauseAudioUseCase() }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            playback = it.playback.copy(
                                playbackState = PlaybackState.ERROR,
                                errorMessage = throwable.message ?: "音频暂停失败。",
                            ),
                        )
                    }
                }
        }
    }

    fun transcribe() {
        val targetId = dreamEntryId ?: return
        val currentState = _uiState.value
        if (currentState.isSubmitting) return

        if (currentState.hasUnsavedChanges) {
            _uiState.update { it.copy(errorMessage = "请先保存当前修改，再重新转写。") }
            return
        }

        if (currentState.asrAvailabilityStatus != AsrAvailabilityStatus.Ready) {
            _uiState.update {
                it.copy(
                    errorMessage = buildAvailabilityMessage(it.asrAvailabilityStatus),
                    statusLabel = "转写引擎不可用",
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSubmitting = true,
                    saveMessage = null,
                    errorMessage = null,
                    statusLabel = "转写中",
                    canTranscribe = false,
                )
            }
            runCatching { transcribeDreamUseCase(targetId) }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            errorMessage = throwable.message ?: "转写失败，请稍后重试。",
                        )
                    }
                }
            loadData()
        }
    }

    private suspend fun loadData(saveMessage: String? = null) {
        val targetId = dreamEntryId
        if (targetId.isNullOrBlank()) {
            _uiState.value = DetailEditorUiState(
                isLoading = false,
                statusLabel = "请选择一条梦记录进入详情。",
                asrAvailabilityMessage = "当前没有可检查的梦记录。",
            )
            return
        }

        _uiState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                saveMessage = saveMessage,
                audioFileMessage = null,
                asrAvailabilityMessage = "正在检查本地转写引擎状态。",
            )
        }

        val dreamEntry = dreamRepository.getById(targetId)
        val audioAsset = audioRepository.getMainAudio(targetId)
        val audioFileExists = audioAsset != null && audioRepository.verifyAudioExists(targetId)
        prepareAudioIfNeeded(audioAsset, audioFileExists)
        val availabilityStatus = getAsrAvailabilityUseCase()
        val latestTranscript = transcriptRepository.getLatest(targetId)
        val latestJob = processingJobRepository.getLatestJob(
            dreamEntryId = targetId,
            jobType = ProcessingJobType.TRANSCRIBE,
        )

        val editableTitle = dreamEntry?.titleFinal?.takeIf { it.isNotBlank() }
            ?: dreamEntry?.titleAi.orEmpty()
        val editableTranscript = latestTranscript?.let {
            resolvePreferredTranscriptText(
                editedText = it.transcriptTextEdited,
                normalizedText = it.transcriptTextNormalized,
                rawText = it.transcriptText,
            )
        }.orEmpty()

        _uiState.value = DetailEditorUiState(
            isLoading = false,
            dreamEntry = dreamEntry,
            mainAudioAsset = audioAsset,
            audioFileExists = audioFileExists,
            audioFileMessage = buildAudioFileMessage(audioAsset, audioFileExists),
            playback = buildInitialPlaybackUiState(audioAsset, audioFileExists),
            asrAvailabilityStatus = availabilityStatus,
            asrAvailabilityMessage = buildAvailabilityMessage(availabilityStatus),
            latestTranscript = latestTranscript,
            latestProcessingJob = latestJob,
            statusLabel = buildStatusLabel(
                dreamEntry = dreamEntry,
                audioAsset = audioAsset,
                audioFileExists = audioFileExists,
                latestTranscript = latestTranscript,
                latestJob = latestJob,
                availabilityStatus = availabilityStatus,
            ),
            canTranscribe = canTranscribe(
                dreamEntry = dreamEntry,
                audioAsset = audioAsset,
                audioFileExists = audioFileExists,
                availabilityStatus = availabilityStatus,
                isSubmitting = false,
            ),
            editableTitle = editableTitle,
            savedTitle = editableTitle,
            editableTranscript = editableTranscript,
            savedTranscript = editableTranscript,
            saveMessage = saveMessage,
        )
    }

    private fun buildStatusLabel(
        dreamEntry: DreamEntry?,
        audioAsset: DreamAudioAsset?,
        audioFileExists: Boolean,
        latestTranscript: TranscriptData?,
        latestJob: ProcessingJobData?,
        availabilityStatus: AsrAvailabilityStatus,
    ): String {
        if (dreamEntry == null) return "梦记录不存在"
        if (latestTranscript != null) return "转写已完成"
        if (audioAsset != null && !audioFileExists) return "音频文件缺失"
        if (availabilityStatus != AsrAvailabilityStatus.Ready) return "转写引擎不可用"

        return when {
            latestJob?.status == ProcessingJobStatus.RUNNING -> "转写中"
            latestJob?.status == ProcessingJobStatus.QUEUED -> "转写排队中"
            latestJob?.status == ProcessingJobStatus.FAILED -> "转写失败，可重试"
            dreamEntry.processingStatus == ProcessingStatus.TRANSCRIBING -> "转写中"
            dreamEntry.processingStatus == ProcessingStatus.FAILED -> "转写失败，可重试"
            else -> "尚未转写"
        }
    }

    private suspend fun prepareAudioIfNeeded(
        audioAsset: DreamAudioAsset?,
        audioFileExists: Boolean,
    ) {
        val targetUri = audioAsset?.localUri
        if (targetUri.isNullOrBlank() || !audioFileExists) {
            preparedAudioUri = null
            audioPlaybackController.stop()
            return
        }
        if (preparedAudioUri == targetUri) return

        _uiState.update {
            it.copy(
                playback = it.playback.copy(
                    audioExists = true,
                    isLoadingAudio = true,
                    canPlay = false,
                    errorMessage = null,
                ),
            )
        }
        preparedAudioUri = targetUri
        audioPlaybackController.prepare(targetUri)
    }

    private fun buildInitialPlaybackUiState(
        audioAsset: DreamAudioAsset?,
        audioFileExists: Boolean,
    ): DetailEditorPlaybackUiState {
        val status = audioPlaybackController.stateFlow().value
        return DetailEditorPlaybackUiState(
            audioExists = audioAsset != null && audioFileExists,
            durationMs = status.durationMs,
            positionMs = status.positionMs,
            playbackState = status.playbackState,
            isLoadingAudio = status.playbackState == PlaybackState.PREPARING,
            canPlay = audioAsset != null && audioFileExists && status.playbackState != PlaybackState.ERROR,
            errorMessage = if (audioAsset != null && !audioFileExists) {
                "音频文件不存在或不可访问。"
            } else {
                status.errorMessage
            },
        )
    }

    private fun buildAudioFileMessage(
        audioAsset: DreamAudioAsset?,
        audioFileExists: Boolean,
    ): String? {
        return if (audioAsset != null && !audioFileExists) {
            "主音频文件不存在或不可访问，当前无法播放和转写。"
        } else {
            null
        }
    }

    private fun buildAvailabilityMessage(status: AsrAvailabilityStatus): String {
        return when (status) {
            AsrAvailabilityStatus.Ready -> "Sherpa 模型已就绪，可以开始本地转写。"
            AsrAvailabilityStatus.ModelMissing -> "Sherpa 模型未就绪，当前无法开始本地转写。"
            AsrAvailabilityStatus.ModelCorrupted -> "Sherpa 模型文件不完整，请重新安装模型资源。"
            AsrAvailabilityStatus.EngineInitFailed -> "Sherpa 引擎初始化失败，当前设备暂时无法转写。"
            AsrAvailabilityStatus.UnsupportedAbi -> "当前设备 ABI 不受 Sherpa 模型支持。"
            AsrAvailabilityStatus.InsufficientStorage -> "设备存储空间不足，无法完成模型安装。"
            AsrAvailabilityStatus.Unknown -> "暂时无法确认本地转写引擎状态。"
        }
    }

    private fun canTranscribe(
        dreamEntry: DreamEntry?,
        audioAsset: DreamAudioAsset?,
        audioFileExists: Boolean,
        availabilityStatus: AsrAvailabilityStatus,
        isSubmitting: Boolean,
    ): Boolean {
        return !isSubmitting &&
            dreamEntry != null &&
            audioAsset != null &&
            audioFileExists &&
            availabilityStatus == AsrAvailabilityStatus.Ready
    }

    override fun onCleared() {
        audioPlaybackController.release()
        super.onCleared()
    }

    private fun DetailEditorPlaybackUiState.fromStatus(status: PlaybackStatus): DetailEditorPlaybackUiState {
        return copy(
            durationMs = status.durationMs,
            positionMs = status.positionMs,
            playbackState = status.playbackState,
            isLoadingAudio = status.playbackState == PlaybackState.PREPARING,
            canPlay = audioExists && status.playbackState != PlaybackState.ERROR,
            errorMessage = status.errorMessage,
        )
    }

    companion object {
        fun factory(
            dreamEntryId: String?,
            dreamRepository: DreamRepository,
            audioRepository: AudioRepository,
            transcriptRepository: TranscriptRepository,
            processingJobRepository: ProcessingJobRepository,
            audioPlaybackController: AudioPlaybackController,
            playAudioUseCase: PlayAudioUseCase,
            pauseAudioUseCase: PauseAudioUseCase,
            getAsrAvailabilityUseCase: GetAsrAvailabilityUseCase,
            transcribeDreamUseCase: TranscribeDreamUseCase,
            updateTranscriptUseCase: UpdateTranscriptUseCase,
            updateDreamTitleUseCase: UpdateDreamTitleUseCase,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DetailEditorViewModel(
                    dreamEntryId = dreamEntryId,
                    dreamRepository = dreamRepository,
                    audioRepository = audioRepository,
                    transcriptRepository = transcriptRepository,
                    processingJobRepository = processingJobRepository,
                    audioPlaybackController = audioPlaybackController,
                    playAudioUseCase = playAudioUseCase,
                    pauseAudioUseCase = pauseAudioUseCase,
                    getAsrAvailabilityUseCase = getAsrAvailabilityUseCase,
                    transcribeDreamUseCase = transcribeDreamUseCase,
                    updateTranscriptUseCase = updateTranscriptUseCase,
                    updateDreamTitleUseCase = updateDreamTitleUseCase,
                ) as T
            }
        }
    }
}

private fun normalizeTitleInput(value: String): String = value.trim()

private fun normalizeTranscriptInput(value: String): String = value.trim()
