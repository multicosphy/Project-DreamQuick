package com.dreamquick.feature.history

import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.usecase.UpdateDreamTitleUseCase
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.DreamSourceType
import com.dreamquick.core.model.dream.JournalDraft
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryEditorViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `inline title edit saves through repository and delete refreshes list`() = runTest {
        val repository = EditorDreamRepository()
        val viewModel = HistoryEditorViewModel(
            dreamRepository = repository,
            updateDreamTitleUseCase = UpdateDreamTitleUseCase(repository),
        )

        viewModel.load()
        advanceUntilIdle()
        val item = viewModel.uiState.value.items.single()

        viewModel.startTitleEdit(item)
        viewModel.updateEditingTitle("醒来后的标题")
        viewModel.saveTitleEdit()
        advanceUntilIdle()

        assertEquals("醒来后的标题", repository.titleFinal)
        assertNull(viewModel.uiState.value.editingItemId)

        viewModel.requestDelete(viewModel.uiState.value.items.single())
        viewModel.confirmDelete()
        advanceUntilIdle()

        assertEquals(listOf("dream-1"), repository.deletedIds)
        assertEquals(true, viewModel.uiState.value.isEmpty)
    }

    @Test
    fun `pages beyond the first hundred and keeps the open window after an edit`() = runTest {
        val repository = EditorDreamRepository().apply { fill(105) }
        val vm = HistoryEditorViewModel(repository)
        vm.load()
        advanceUntilIdle()
        repeat(3) {
            assertTrue(vm.uiState.value.hasMore)
            vm.loadMore()
            vm.loadMore()
            advanceUntilIdle()
        }
        assertEquals((1..105).map { "dream-" + it }, vm.uiState.value.items.map { it.id })
        assertFalse(vm.uiState.value.hasMore)
        vm.startTitleEdit(vm.uiState.value.items.last())
        vm.updateEditingTitle("Station")
        vm.saveTitleEdit()
        vm.saveTitleEdit()
        advanceUntilIdle()
        assertEquals("Station", vm.uiState.value.items.last().title)
        assertEquals(1, repository.renameCalls)
    }

    @Test
    fun `switching searches cancels obsolete requests and never exposes drafts in search`() = runTest {
        val repository = EditorDreamRepository().apply {
            fill(80)
            drafts = listOf(JournalDraft(null, "草稿", "船", "id"))
        }
        val vm = HistoryEditorViewModel(repository)
        vm.load()
        advanceUntilIdle()
        assertEquals("id", vm.uiState.value.drafts.single().draftId)
        vm.search("before")
        runCurrent()
        vm.search("  车站  ")
        advanceUntilIdle()
        assertEquals(listOf("", "车站"), repository.queries)
        assertTrue(vm.uiState.value.drafts.isEmpty())
        assertEquals("dream-2", vm.uiState.value.items.first().id)
        vm.searchByMeaning(true)
        vm.search("railway")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.byMeaning)
        assertTrue(vm.uiState.value.items.isEmpty())
        assertEquals(2, repository.queries.size)
        vm.searchByMeaning(false)
        advanceUntilIdle()
        assertEquals("dream-1", vm.uiState.value.items.first().id)
        vm.search("")
        advanceUntilIdle()
        assertFalse(vm.uiState.value.byMeaning)
        assertEquals(1, vm.uiState.value.drafts.size)
    }

    @Test
    fun `a draft read failure leaves saved entries and later pages available`() = runTest {
        val repository = EditorDreamRepository().apply {
            fill(40)
            failDrafts = true
        }
        val vm = HistoryEditorViewModel(repository)
        vm.load()
        advanceUntilIdle()
        assertEquals(JournalError.DRAFTS, vm.uiState.value.error)
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(40, vm.uiState.value.items.size)
        assertEquals(JournalError.DRAFTS, vm.uiState.value.error)
        repository.failDrafts = false
        vm.load()
        advanceUntilIdle()
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun `write failures preserve the dialog target and typed title for retry`() = runTest {
        val repository = EditorDreamRepository()
        val vm = HistoryEditorViewModel(repository)
        vm.load()
        advanceUntilIdle()
        val row = vm.uiState.value.items.single()
        repository.failWrite = true
        vm.startTitleEdit(row)
        vm.updateEditingTitle("留下我")
        vm.saveTitleEdit()
        advanceUntilIdle()
        assertEquals(JournalError.RENAME, vm.uiState.value.error)
        assertEquals("留下我", vm.uiState.value.editingTitle)
        assertFalse(vm.uiState.value.writing)
        vm.cancelTitleEdit()
        vm.requestDelete(row)
        vm.confirmDelete()
        advanceUntilIdle()
        assertEquals(row, vm.uiState.value.pendingDeleteItem)
        assertEquals(JournalError.DELETE, vm.uiState.value.error)
        repository.failWrite = false
        vm.confirmDelete()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isEmpty)
    }
}

private class EditorDreamRepository : DreamRepository {
    private var entries = mutableListOf(
        DreamEntrySummary(
            id = "dream-1",
            recordedAt = 1_700_000_000_000L,
            durationMs = 5_000L,
            sourceType = DreamSourceType.MANUAL,
            title = "旧标题",
        ),
    )
    var titleFinal: String? = null
    var failWrite = false
    var failDrafts = false
    var renameCalls = 0
    var drafts = emptyList<JournalDraft>()
    val queries = mutableListOf<String>()
    fun fill(count: Int) {
        val sample = entries.first()
        entries = (1..count).map {
            sample.copy(
                id = "dream-" + it,
                title = null,
                isTextOnly = true,
                bodyPreview = if (it % 2 == 0) "车站" else "railway",
            )
        }.toMutableList()
    }
    val deletedIds = mutableListOf<String>()

    override suspend fun saveRecordedDream(entry: DreamEntry, audioAsset: DreamAudioAsset) = Unit
    override suspend fun getById(id: String): DreamEntry? = null
    override suspend fun getRecent(limit: Int): List<DreamEntrySummary> = entries.take(limit)
    override suspend fun listNewDrafts(): List<JournalDraft> {
        check(!failDrafts)
        return drafts
    }
    override suspend fun searchJournal(query: String, limit: Int, offset: Int): List<DreamEntrySummary> {
        queries += query
        return entries.filter { it.bodyPreview.contains(query) }.drop(offset).take(limit)
    }
    override suspend fun deleteDream(dreamEntryId: String) {
        check(!failWrite)
        deletedIds += dreamEntryId
        entries.removeAll { it.id == dreamEntryId }
    }
    override suspend fun updateTitleFinal(dreamEntryId: String, titleFinal: String?) {
        check(!failWrite)
        renameCalls++
        this.titleFinal = titleFinal
        entries = entries.map { it.copy(title = titleFinal) }.toMutableList()
    }
    override suspend fun updateProcessingState(dreamEntryId: String, processingStatus: ProcessingStatus) = Unit
    override suspend fun setTranscriptVersion(dreamEntryId: String, version: Int) = Unit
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
    override suspend fun updateReviewStatus(dreamEntryId: String, reviewStatus: ReviewStatus) = Unit
}
