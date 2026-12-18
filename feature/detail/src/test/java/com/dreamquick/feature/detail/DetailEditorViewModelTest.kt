package com.dreamquick.feature.detail

import androidx.lifecycle.ViewModelStore
import com.dreamquick.core.domain.playback.AudioPlaybackController
import com.dreamquick.core.domain.repository.*
import com.dreamquick.core.domain.transcript.BackgroundTranscription
import com.dreamquick.core.domain.usecase.*
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.audio.*
import com.dreamquick.core.model.dream.*
import com.dreamquick.core.model.playback.PlaybackState
import com.dreamquick.core.model.playback.PlaybackStatus
import com.dreamquick.core.model.processing.*
import com.dreamquick.core.model.transcript.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailEditorViewModelTest {
    private val store = ViewModelStore()
    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun tearDown() { store.clear(); Dispatchers.resetMain() }

    private fun vm(f: DetailFixture) = f.viewModel().also { store.put("detail", it) }

    @Test fun readingDoesNotPrepareAudioOrAutoTranscribeAndKeepsDraft() = runTest {
        val f = DetailFixture()
        val model = vm(f)
        model.load(); model.load(); runCurrent()
        assertEquals(0, f.starts)
        assertEquals(0, f.preparations)
        model.beginEdit()
        val writer = requireNotNull(model.uiState.value.editor)
        writer.update(title = "my draft")
        model.load(); advanceUntilIdle()
        assertEquals("my draft", writer.state.value.title)
        assertEquals("my draft", f.drafts["dream"]?.title)
    }

    @Test fun returningFromReviewRefreshesConfirmedTitleWithoutAutoTranscribing() = runTest {
        val f = DetailFixture().apply { transcript = text() }
        val model = vm(f)
        model.load(); runCurrent()
        f.entry = f.entry.copy(titleFinal = "reviewed title")
        model.load(); runCurrent()
        assertEquals("reviewed title", model.uiState.value.dreamEntry?.titleFinal)
        assertEquals(0, f.starts)
    }

    @Test fun existingJobOrTranscriptPreventsAutomaticRetry() = runTest {
        val f = DetailFixture().apply { jobs.value = newJob().copy(status = ProcessingJobStatus.FAILED) }
        vm(f).load(); runCurrent()
        assertEquals(0, f.starts)
        f.jobs.value = null
        f.transcript = f.text().copy(transcriptTextEdited = "edited")
        val model = vm(f)
        model.load(); runCurrent()
        assertEquals("edited", model.uiState.value.savedBody)
        assertEquals(0, f.starts)
    }

    @Test fun unavailableAudioDisablesTranscriptionAndPlayback() = runTest {
        for (state in listOf(SourceAudioState.DeletedByUser, SourceAudioState.MissingUnexpectedly)) {
            val f = DetailFixture().apply { source = state }
            val model = vm(f)
            model.load(); runCurrent(); model.transcribe(); model.togglePlayback(); runCurrent()
            assertEquals(0, f.starts)
            assertEquals(0, f.preparations)
            assertFalse(model.uiState.value.canTranscribe)
            assertFalse(model.uiState.value.audioAvailable)
        }
    }

    @Test fun longAudioStillPlaysButCannotEnterTheSamePermanentRetryLoop() = runTest {
        val f = DetailFixture().apply {
            jobs.value = newJob().copy(status = ProcessingJobStatus.FAILED, errorCode = "AUDIO_DURATION_LIMIT_EXCEEDED")
        }
        val model = vm(f)
        model.load(); runCurrent()
        model.transcribe(); model.togglePlayback(); runCurrent()
        assertEquals(0, f.starts)
        assertTrue(model.uiState.value.exceedsLimit)
        assertEquals(PlaybackState.PLAYING, model.uiState.value.playback.playbackState)
    }

    @Test fun cancellationWaitsForCleanupAndOnlyThenAllowsRetry() = runTest {
        val cleanup = CompletableDeferred<Unit>()
        val f = DetailFixture().apply { cancellation = cleanup }
        val model = vm(f)
        model.load(); runCurrent()
        model.transcribe(); runCurrent()
        model.cancelTranscription(); runCurrent()
        model.transcribe(); runCurrent()
        assertTrue(model.uiState.value.processing)
        assertTrue(model.uiState.value.cancelling)
        assertFalse(model.uiState.value.canDeleteSourceAudio)
        assertEquals(1, f.starts)
        cleanup.complete(Unit); runCurrent()
        assertFalse(model.uiState.value.processing)
        assertEquals("CANCELED", f.jobs.value?.errorCode)
        assertNull(f.transcript)
        model.transcribe(); model.transcribe(); runCurrent()
        assertEquals(2, f.starts)
    }

    @Test fun startFailureIsNotErasedAndManualRetryWorks() = runTest {
        val f = DetailFixture().apply { failStart = true }
        val model = vm(f)
        model.load(); runCurrent()
        model.transcribe(); runCurrent()
        assertEquals(DetailIssue.QUEUE, model.uiState.value.issue)
        assertFalse(model.uiState.value.requesting)
        f.failStart = false
        model.transcribe(); runCurrent()
        assertTrue(model.uiState.value.processing)
        assertNull(model.uiState.value.issue)
    }

    @Test fun failedInitialLoadCanRetryWithoutCrashing() = runTest {
        val f = DetailFixture().apply { failRead = true }
        val model = vm(f)
        model.load(); runCurrent()
        assertTrue(model.uiState.value.loadFailed)
        assertFalse(model.uiState.value.isLoading)
        f.failRead = false
        model.load(); runCurrent()
        assertFalse(model.uiState.value.loadFailed)
        assertEquals(0, f.starts)
    }

    @Test fun backgroundCompletionRefreshesReadPageAndKeepsUserChanges() = runTest {
        val f = DetailFixture().apply { jobs.value = newJob() }
        val model = vm(f)
        model.load(); runCurrent()
        f.transcript = f.text()
        f.jobs.value = f.newJob().copy(status = ProcessingJobStatus.SUCCESS)
        runCurrent()
        assertEquals("normalized", model.uiState.value.savedBody)
        model.beginEdit()
        val editor = requireNotNull(model.uiState.value.editor)
        editor.update(title = "Night", body = "confirmed")
        f.editWrite = CompletableDeferred()
        editor.save()
        editor.update(body = "must not race save")
        assertTrue(editor.state.value.busy)
        f.editWrite?.complete(Unit)
        runCurrent()
        model.finishEdit(); runCurrent()
        assertNull(model.uiState.value.editor)
        assertEquals("confirmed", model.uiState.value.savedBody)
        assertEquals("Night", f.entry.titleFinal)
        assertEquals("raw", f.transcript?.transcriptText)
        assertEquals("normalized", f.transcript?.transcriptTextNormalized)
        f.transcript = f.text().copy(transcriptTextNormalized = "changed")
        model.load(); runCurrent()
        assertEquals("confirmed", model.uiState.value.savedBody)
    }

    @Test fun completionDuringEditCannotOverwriteAHandwrittenBody() = runTest {
        val f = DetailFixture().apply { jobs.value = newJob() }
        val model = vm(f)
        model.load(); runCurrent()
        model.beginEdit()
        val writer = requireNotNull(model.uiState.value.editor)
        writer.update(body = "a quiet platform")
        f.transcript = f.text()
        f.jobs.value = f.newJob().copy(status = ProcessingJobStatus.SUCCESS)
        runCurrent()
        assertEquals("a quiet platform", writer.state.value.body)
        writer.save(); runCurrent()
        model.finishEdit(); runCurrent()
        assertEquals("a quiet platform", model.uiState.value.savedBody)
        assertEquals("raw", model.uiState.value.latestTranscript?.transcriptText)
    }

    @Test fun newTextCannotRevealOrOverwriteAnUnrelatedPrivateDraft() = runTest {
        val f = DetailFixture()
        f.saveDraft(JournalDraft(null, "private", "old body", "old"))
        val screen = WriteViewModel(f, null).also { store.put("write", it) }
        runCurrent()
        val editor = requireNotNull(screen.editor.value)
        assertEquals("", editor.state.value.body)
        editor.update(body = "a different dream")
        advanceUntilIdle()
        assertEquals(2, f.drafts.size)
        editor.save(); editor.save(); advanceUntilIdle()
        assertEquals(1, f.creations)
        assertEquals("a different dream", f.entry.userBody)
        assertEquals("old body", f.drafts.getValue("old").body)
        assertEquals(1, f.drafts.size)
        val restored = WriteViewModel(f, "old").also { store.put("restore", it) }
        runCurrent()
        assertEquals("old body", restored.editor.value?.state?.value?.body)
    }

    @Test fun titleOnlyDraftDoesNotHideLateTranscript() = runTest {
        val f = DetailFixture().apply { transcript = text() }
        f.saveDraft(JournalDraft("dream", "title", ""))
        val model = vm(f)
        model.load(); runCurrent()
        model.beginEdit()
        val editor = requireNotNull(model.uiState.value.editor)
        assertEquals("normalized", editor.state.value.body)
        editor.save(); runCurrent()
        assertEquals("title", f.entry.titleFinal)
        assertNull(f.entry.userBody)
        assertTrue(f.drafts.isEmpty())
    }

    @Test fun missingPrivateDraftCannotFallBackToAnUnrelatedSession() = runTest {
        val f = DetailFixture()
        f.saveDraft(JournalDraft(null, "private", "other", "other"))
        val screen = WriteViewModel(f, "missing").also { store.put("write", it) }
        runCurrent()
        assertTrue(screen.failed.value)
        assertNull(screen.editor.value)
        assertEquals("other", f.drafts.getValue("other").body)
    }

    @Test fun plainTextCanBeReviewedAndEditedWithoutARecording() = runTest {
        val f = DetailFixture().apply { entry = entry.copy(userBody = "paper", isTextOnly = true) }
        val model = vm(f)
        model.load(); runCurrent()
        assertTrue(model.uiState.value.canOpenReview)
        assertFalse(model.uiState.value.canTranscribe)
        assertFalse(model.uiState.value.canDeleteSourceAudio)
        model.beginEdit()
        val writer = requireNotNull(model.uiState.value.editor)
        writer.update(title = "letter")
        writer.save(); runCurrent()
        assertEquals("paper", f.entry.userBody)
        assertEquals("letter", f.entry.titleFinal)
        assertEquals(0, f.preparations)
    }

    @Test fun blankOrFailedSaveStaysOpenAndCanBeRetried() = runTest {
        val f = DetailFixture().apply { failSave = true }
        val editor = JournalEditor(f, this)
        editor.update(title = "Title", body = " \n ")
        editor.save(); runCurrent()
        assertFalse(editor.state.value.canSave)
        editor.update(body = "one\ntwo")
        editor.save(); runCurrent()
        assertFalse(editor.state.value.finished)
        assertEquals(EditIssue.SAVE, editor.state.value.issue)
        assertEquals("one\ntwo", editor.state.value.body)
        assertEquals("one\ntwo", f.drafts.values.single().body)
        f.failSave = false
        editor.save(); runCurrent()
        assertEquals(1, f.creations)
    }

    @Test fun flushAndCommitCannotResurrectDraft() = runTest {
        val f = DetailFixture().apply { draftWrite = CompletableDeferred() }
        val editor = JournalEditor(f, this)
        editor.update(body = "station")
        editor.flush(); runCurrent()
        editor.save(); runCurrent()
        assertEquals(0, f.creations)
        f.draftWrite?.complete(Unit); advanceUntilIdle()
        assertEquals(1, f.creations)
        assertTrue(f.drafts.isEmpty())
    }

    @Test fun exitingStopsPrivatePlaybackAndDeletionKeepsText() = runTest {
        val f = DetailFixture().apply { entry = entry.copy(userBody = "handwritten") }
        val model = vm(f)
        model.load(); runCurrent()
        model.togglePlayback(); runCurrent()
        assertEquals(PlaybackState.PLAYING, model.uiState.value.playback.playbackState)
        model.stopListening()
        assertEquals(PlaybackState.IDLE, model.uiState.value.playback.playbackState)
        assertEquals(1, f.releases)
        model.deleteSourceAudio(); runCurrent()
        assertFalse(model.uiState.value.audioAvailable)
        assertEquals("handwritten", model.uiState.value.savedBody)
    }
}

private class DetailFixture : DreamRepository, AudioRepository, TranscriptRepository,
    ProcessingJobRepository, BackgroundTranscription {
    var entry = DreamEntry("dream", 1, 1, 1, DreamSourceType.MANUAL, null, null, null, null,
        ReviewStatus.UNREVIEWED, 0, emptyList(), ProcessingStatus.PENDING, 0, null)
    var transcript: TranscriptData? = null
    val jobs = MutableStateFlow<ProcessingJobData?>(null)
    val drafts = mutableMapOf<String, JournalDraft>()
    var source = SourceAudioState.Available
    var starts = 0
    var preparations = 0
    var releases = 0
    var creations = 0
    var failRead = false
    var failStart = false
    var failSave = false
    var cancellation: CompletableDeferred<Unit>? = null
    var draftWrite: CompletableDeferred<Unit>? = null
    var editWrite: CompletableDeferred<Unit>? = null

    fun text() = TranscriptData("text", "dream", 1, "raw", "normalized", null, "zh-CN", "local", "fake", null, TranscriptStatus.SUCCESS, null, 1)
    fun newJob() = ProcessingJobData("job", "dream", ProcessingJobType.TRANSCRIBE, ProcessingJobStatus.RUNNING, 1, null, null, 1, 1, null)

    fun viewModel(): DetailEditorViewModel {
        val playback = object : AudioPlaybackController {
            private val status = MutableStateFlow(PlaybackStatus())
            override suspend fun prepare(uri: String) { preparations++ }
            override suspend fun play() { status.value = PlaybackStatus(PlaybackState.PLAYING, 1000L) }
            override suspend fun pause() { status.value = PlaybackStatus(PlaybackState.PAUSED, 1000L) }
            override suspend fun seekTo(positionMs: Long) = Unit
            override suspend fun stop() = Unit
            override fun release() { releases++ }
            override fun currentPosition() = 0L
            override fun duration() = 0L
            override fun stateFlow() = status
        }
        return DetailEditorViewModel("dream", GetDreamDetailStateUseCase(this, this, this, this), playback,
            PlayAudioUseCase(playback), PauseAudioUseCase(playback), DeleteSourceAudioUseCase(this), this, this)
    }

    override fun observe(dreamEntryId: String) = jobs
    override suspend fun submit(dreamEntryId: String) {
        check(!failStart)
        starts++
        jobs.value = newJob()
    }
    override suspend fun cancel(dreamEntryId: String) {
        cancellation?.await()
        jobs.value = newJob().copy(status = ProcessingJobStatus.CANCELED, errorCode = "CANCELED")
    }
    override suspend fun loadDraft(dreamEntryId: String?, draftId: String) = drafts[draftId]
    override suspend fun saveDraft(draft: JournalDraft) {
        draftWrite?.await()
        drafts[draft.draftId] = draft
    }
    override suspend fun deleteDraft(dreamEntryId: String?, draftId: String) { drafts.remove(draftId) }
    override suspend fun createTextDream(title: String?, body: String, draftId: String): String {
        check(!failSave)
        creations++
        entry = entry.copy(titleFinal = title, userBody = body, isTextOnly = true)
        drafts.remove(draftId)
        return entry.id
    }
    override suspend fun saveJournalEdits(dreamEntryId: String, title: String?, body: String?) {
        editWrite?.await()
        entry = entry.copy(titleFinal = title, userBody = body ?: entry.userBody)
        drafts.remove(dreamEntryId)
    }
    override suspend fun getById(id: String): DreamEntry { check(!failRead); return entry }
    override suspend fun getMainAudio(dreamEntryId: String) =
        if (entry.isTextOnly) null else DreamAudioAsset("audio", dreamEntryId, "file:///audio.m4a", "m4a", 1000, 100, 1)
    override suspend fun refreshSourceAudioState(dreamEntryId: String) = source
    override suspend fun verifyAudioExists(dreamEntryId: String) = source == SourceAudioState.Available
    override suspend fun getLatest(dreamEntryId: String) = transcript
    override suspend fun getLatestJob(dreamEntryId: String, jobType: ProcessingJobType) = jobs.value
    override suspend fun updateEditedText(transcriptId: String, editedText: String?) = unused()
    override suspend fun updateTitleFinal(dreamEntryId: String, titleFinal: String?) = unused()
    override suspend fun saveRecordedDream(entry: DreamEntry, audioAsset: DreamAudioAsset) = unused()
    override suspend fun getRecent(limit: Int): List<DreamEntrySummary> = unused()
    override suspend fun deleteDream(dreamEntryId: String) = unused()
    override suspend fun updateProcessingState(dreamEntryId: String, processingStatus: ProcessingStatus) = unused()
    override suspend fun setTranscriptVersion(dreamEntryId: String, version: Int) = unused()
    override suspend fun updateAiSnapshot(dreamEntryId: String, titleAi: String?, summaryAi: String?, aiResultVersion: Int) = unused()
    override suspend fun updateFinalReview(dreamEntryId: String, titleFinal: String?, summaryFinal: String?, confirmedTags: List<AiCandidateTag>, reviewStatus: ReviewStatus) = unused()
    override suspend fun updateReviewStatus(dreamEntryId: String, reviewStatus: ReviewStatus) = unused()
    override suspend fun saveMainAudio(asset: DreamAudioAsset) = unused()
    override suspend fun deleteSourceAudio(dreamEntryId: String): SourceAudioState {
        source = SourceAudioState.DeletedByUser
        return source
    }
    override suspend fun saveTranscript(dreamEntryId: String, transcriptData: TranscriptData) = unused()
    override suspend fun getVersion(dreamEntryId: String, version: Int): TranscriptData? = unused()
    override suspend fun listVersions(dreamEntryId: String): List<TranscriptData> = unused()
    override suspend fun getNextVersion(dreamEntryId: String): Int = unused()
    override suspend fun enqueue(dreamEntryId: String, jobType: ProcessingJobType): ProcessingJobData = unused()
    override suspend fun markRunning(jobId: String) = unused()
    override suspend fun markSuccess(jobId: String) = unused()
    override suspend fun markFailed(jobId: String, errorCode: String?, errorMessage: String?) = unused()
    override suspend fun listPendingJobs(jobType: ProcessingJobType): List<ProcessingJobData> = unused()
}

private fun unused(): Nothing = error("Unexpected test call")
