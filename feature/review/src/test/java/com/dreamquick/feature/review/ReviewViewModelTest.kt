package com.dreamquick.feature.review

import com.dreamquick.core.common.dream.transcriptSourceFingerprint
import com.dreamquick.core.domain.ai.AiPostProcessor
import com.dreamquick.core.domain.repository.AiCandidateWorkflowRepository
import com.dreamquick.core.domain.repository.AiResultRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.domain.usecase.ConfirmReviewUseCase
import com.dreamquick.core.domain.usecase.GenerateAiCandidatesUseCase
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.ai.AiCandidateTitle
import com.dreamquick.core.model.ai.AiResultData
import com.dreamquick.core.model.ai.AiResultStatus
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.DreamSourceType
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import com.dreamquick.core.model.transcript.TranscriptData
import com.dreamquick.core.model.transcript.TranscriptStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `pure text supports notes and tags without invoking transcription or rule candidates`() = runTest {
        val repository = TestJournal()
        val vm = repository.viewModel()
        vm.load()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.canSuggest)
        assertEquals("海边", vm.uiState.value.body)
        vm.updateSummary("记得浪声")
        vm.toggleCandidate("scene", "海岸", true)
        vm.toggleCandidate("scene", " 海岸 ", true)
        vm.load() // re-enter composition before saving
        assertTrue(vm.uiState.value.dirty)
        vm.savePartial()
        advanceUntilIdle()
        assertEquals(ReviewStatus.PARTIAL, repository.entry.reviewStatus)
        assertEquals("记得浪声", repository.entry.summaryFinal)
        assertEquals("海岸", repository.entry.confirmedTags.single().value)
        vm.confirmReview()
        vm.confirmReview()
        advanceUntilIdle()
        assertEquals(2, repository.saveCount)
        assertEquals(ReviewStatus.CONFIRMED, repository.entry.reviewStatus)
        assertFalse(vm.uiState.value.dirty)
    }

    @Test
    fun `failed saves keep notes and previously confirmed tags until retry`() = runTest {
        val repository = TestJournal()
        val previous = AiCandidateTag("Anne", "character", 0f, null, null, confirmed = true)
        repository.entry = repository.entry.copy(confirmedTags = listOf(previous))
        val vm = repository.viewModel()
        vm.load()
        advanceUntilIdle()
        repository.failWrite = true
        vm.updateTitle("A second shore")
        vm.updateSummary("The pier was missing.")
        vm.confirmReview()
        advanceUntilIdle()
        assertEquals(ReviewError.SAVE, vm.uiState.value.error)
        assertTrue(vm.uiState.value.dirty)
        assertEquals("A second shore", vm.uiState.value.editableTitle)
        assertEquals("The pier was missing.", vm.uiState.value.editableSummary)
        repository.failWrite = false
        vm.confirmReview()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.saved)
        assertEquals(previous, repository.entry.confirmedTags.single())
    }

    @Test
    fun `a later title change cannot be silently overwritten`() = runTest {
        val repository = TestJournal()
        val vm = repository.viewModel()
        vm.load()
        advanceUntilIdle()
        vm.updateTitle("first")
        repository.entry = repository.entry.copy(titleFinal = "later")
        vm.confirmReview()
        advanceUntilIdle()
        assertEquals(ReviewError.CHANGED, vm.uiState.value.error)
        assertEquals("first", vm.uiState.value.editableTitle)
        assertEquals("later", repository.entry.titleFinal)
        assertEquals(0, repository.saveCount)
    }

    @Test
    fun `only current rule suggestions are offered and neither title nor tags are automatically accepted`() {
        val entry = TestJournal().entry.copy(userBody = null, isTextOnly = false)
        val transcript = TranscriptData(
            "t", entry.id, 1, "一个车站", "一个车站。", null, "zh", "local", "local",
            null, TranscriptStatus.SUCCESS, null, 30L,
        )
        val rule = AiResultData(
            "r", entry.id, 1, AiCandidateTitle("一个车站", null, "rule"), null,
            emptyList(), emptyList(), listOf(AiCandidateTag("车站", "scene", 0f, null, null, confirmed = true)),
            emptyList(), "rule", "local", AiResultStatus.PARTIAL, null, 40L,
            sourceTranscriptVersion = 1,
            sourceTranscriptHash = transcriptSourceFingerprint(transcript),
        )
        val state = initialReviewState(entry, transcript, rule)
        assertEquals("", state.editableTitle)
        assertEquals("车站", state.sceneCandidates.single().value)
        assertTrue(state.confirmedTags().isEmpty())
        assertFalse(state.dirty)
        assertNull(initialReviewState(entry, transcript, rule.copy(modelType = "stub")).latestAiResult)
        assertNull(initialReviewState(entry, transcript.copy(version = 2), rule).latestAiResult)
        assertNull(initialReviewState(entry.copy(userBody = "我改过正文"), transcript, rule).latestAiResult)
        assertFalse(initialReviewState(entry.copy(reviewStatus = ReviewStatus.CONFIRMED), transcript).canSuggest)
    }
}

private class TestJournal : DreamRepository {
    var entry = DreamEntry(
        "dream", 1L, 1L, 1L, DreamSourceType.MANUAL, null, null, null, null,
        ReviewStatus.UNREVIEWED, 0, emptyList(), ProcessingStatus.COMPLETED, 0, null,
        userBody = "海边", isTextOnly = true,
    )
    var saveCount = 0
    var failWrite = false

    override suspend fun getById(id: String): DreamEntry = entry
    override suspend fun updateFinalReview(
        dreamEntryId: String,
        titleFinal: String?,
        summaryFinal: String?,
        confirmedTags: List<AiCandidateTag>,
        reviewStatus: ReviewStatus,
    ) {
        check(!failWrite)
        saveCount++
        entry = entry.copy(
            titleFinal = titleFinal, summaryFinal = summaryFinal,
            confirmedTags = confirmedTags, reviewStatus = reviewStatus,
        )
    }

    override suspend fun saveRecordedDream(entry: DreamEntry, audioAsset: DreamAudioAsset): Nothing = error("unexpected")
    override suspend fun getRecent(limit: Int): List<DreamEntrySummary> = error("unexpected")
    override suspend fun deleteDream(dreamEntryId: String): Nothing = error("unexpected")
    override suspend fun updateTitleFinal(dreamEntryId: String, titleFinal: String?): Nothing = error("unexpected")
    override suspend fun updateProcessingState(dreamEntryId: String, processingStatus: ProcessingStatus): Nothing = error("unexpected")
    override suspend fun setTranscriptVersion(dreamEntryId: String, version: Int): Nothing = error("unexpected")
    override suspend fun updateAiSnapshot(
        dreamEntryId: String, titleAi: String?, summaryAi: String?, aiResultVersion: Int,
    ): Nothing = error("unexpected")
    override suspend fun updateReviewStatus(dreamEntryId: String, reviewStatus: ReviewStatus): Nothing = error("unexpected")

    fun viewModel(): ReviewViewModel {
        val transcripts = object : TranscriptRepository {
            override suspend fun getLatest(dreamEntryId: String): Nothing = error("unexpected transcript read")
            override suspend fun saveTranscript(dreamEntryId: String, transcriptData: TranscriptData): Nothing = error("unexpected")
            override suspend fun updateEditedText(transcriptId: String, editedText: String?): Nothing = error("unexpected")
            override suspend fun getVersion(dreamEntryId: String, version: Int): Nothing = error("unexpected")
            override suspend fun listVersions(dreamEntryId: String): Nothing = error("unexpected")
            override suspend fun getNextVersion(dreamEntryId: String): Nothing = error("unexpected")
        }
        val results = object : AiResultRepository, AiCandidateWorkflowRepository, AiPostProcessor {
            override suspend fun getLatest(dreamEntryId: String): Nothing = error("unexpected rule read")
            override suspend fun saveAiResult(dreamEntryId: String, aiResultData: AiResultData): Nothing = error("unexpected")
            override suspend fun saveAiResultAndUpdateDream(dreamEntryId: String, aiResultData: AiResultData): Nothing =
                error("unexpected")
            override suspend fun getVersion(dreamEntryId: String, version: Int): Nothing = error("unexpected")
            override suspend fun listVersions(dreamEntryId: String): Nothing = error("unexpected")
            override suspend fun getNextVersion(dreamEntryId: String): Nothing = error("unexpected")
            override suspend fun saveCandidatesAndMarkUnreviewed(aiResultData: AiResultData): Nothing = error("unexpected")
            override suspend fun process(transcriptData: TranscriptData): Nothing = error("unexpected")
        }
        return ReviewViewModel(
            entry.id, this, transcripts, results,
            GenerateAiCandidatesUseCase(transcripts, results, this, results),
            ConfirmReviewUseCase(this, transcripts, results),
        )
    }
}
