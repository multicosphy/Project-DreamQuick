package com.dreamquick.feature.history

import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.DreamSourceType
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `confirmDelete removes item and refreshes list`() = runTest {
        val repo = FakeDreamRepository(
            initialEntries = mutableListOf(
                DreamEntrySummary(
                    id = "dream-1",
                    recordedAt = 1_700_000_000_000L,
                    durationMs = 20_000L,
                    sourceType = DreamSourceType.MANUAL,
                    title = "第一条",
                ),
                DreamEntrySummary(
                    id = "dream-2",
                    recordedAt = 1_700_000_100_000L,
                    durationMs = 30_000L,
                    sourceType = DreamSourceType.MANUAL,
                    title = "第二条",
                ),
            ),
        )
        val viewModel = HistoryViewModel(repo)

        viewModel.load()
        advanceUntilIdle()
        viewModel.requestDelete(viewModel.uiState.value.items.first())
        viewModel.confirmDelete()
        advanceUntilIdle()

        assertEquals(listOf("dream-1"), repo.deletedIds)
        assertEquals(1, viewModel.uiState.value.items.size)
        assertEquals("dream-2", viewModel.uiState.value.items.single().id)
        assertTrue(viewModel.uiState.value.pendingDeleteItem == null)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule : TestWatcher() {
    private val dispatcher = StandardTestDispatcher()

    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

private class FakeDreamRepository(
    initialEntries: MutableList<DreamEntrySummary>,
) : DreamRepository {
    private val entries = initialEntries
    val deletedIds = mutableListOf<String>()

    override suspend fun saveRecordedDream(
        entry: DreamEntry,
        audioAsset: DreamAudioAsset,
    ) = Unit

    override suspend fun getById(id: String): DreamEntry? = null

    override suspend fun getRecent(limit: Int): List<DreamEntrySummary> = entries.take(limit)

    override suspend fun deleteDream(dreamEntryId: String) {
        deletedIds += dreamEntryId
        entries.removeAll { it.id == dreamEntryId }
    }

    override suspend fun updateTitleFinal(
        dreamEntryId: String,
        titleFinal: String?,
    ) = Unit

    override suspend fun updateProcessingState(
        dreamEntryId: String,
        processingStatus: ProcessingStatus,
    ) = Unit

    override suspend fun setTranscriptVersion(
        dreamEntryId: String,
        version: Int,
    ) = Unit

    override suspend fun updateAiSnapshot(
        dreamEntryId: String,
        titleAi: String?,
        summaryAi: String?,
        aiResultVersion: Int,
    ) = Unit

    override suspend fun updateFinalReview(
        dreamEntryId: String,
        titleFinal: String?,
        summaryFinal: String?,
        confirmedTags: List<AiCandidateTag>,
        reviewStatus: ReviewStatus,
    ) = Unit

    override suspend fun updateReviewStatus(
        dreamEntryId: String,
        reviewStatus: ReviewStatus,
    ) = Unit
}
