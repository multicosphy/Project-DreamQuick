package com.dreamquick.feature.home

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
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `load exposes recent entry`() = runTest {
        val expected = DreamEntrySummary(
            id = "dream-1",
            recordedAt = 1_700_000_000_000L,
            durationMs = 42_000L,
            sourceType = DreamSourceType.MANUAL,
            title = "昨晚那条梦",
        )
        val viewModel = HomeViewModel(
            dreamRepository = FakeDreamRepository(
                recentEntries = listOf(expected),
            ),
        )

        viewModel.load()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(expected, viewModel.uiState.value.recentEntry)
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
    private val recentEntries: List<DreamEntrySummary> = emptyList(),
) : DreamRepository {
    override suspend fun saveRecordedDream(
        entry: DreamEntry,
        audioAsset: DreamAudioAsset,
    ) = Unit

    override suspend fun getById(id: String): DreamEntry? = null

    override suspend fun getRecent(limit: Int): List<DreamEntrySummary> = recentEntries.take(limit)

    override suspend fun deleteDream(dreamEntryId: String) = Unit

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
