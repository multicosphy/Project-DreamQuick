package com.dreamquick.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.usecase.UpdateDreamTitleUseCase
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.JournalDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class JournalError { READ, MORE, RENAME, DELETE, DRAFTS }

data class HistoryEditorUiState(
    val items: List<DreamEntrySummary> = emptyList(),
    val drafts: List<JournalDraft> = emptyList(),
    val query: String = "",
    val byMeaning: Boolean = false,
    val isLoading: Boolean = true,
    val hasMore: Boolean = false,
    val deletingItemId: String? = null,
    val pendingDeleteItem: DreamEntrySummary? = null,
    val editingItemId: String? = null,
    val editingTitle: String = "",
    val savingTitleItemId: String? = null,
    val error: JournalError? = null,
) {
    val isEmpty get() = !isLoading && items.isEmpty() && drafts.isEmpty() && error == null
    val writing get() = deletingItemId != null || savingTitleItemId != null
}

class HistoryEditorViewModel(
    private val dreamRepository: DreamRepository,
    private val updateDreamTitleUseCase: UpdateDreamTitleUseCase = UpdateDreamTitleUseCase(dreamRepository),
) : ViewModel() {
    private val _uiState = MutableStateFlow(HistoryEditorUiState())
    val uiState: StateFlow<HistoryEditorUiState> = _uiState.asStateFlow()
    private var fetch: Job? = null

    fun load() {
        val state = uiState.value
        if (state.writing || state.editingItemId != null || state.pendingDeleteItem != null) return
        read()
    }

    fun search(value: String) {
        val state = uiState.value
        if (state.writing || value == state.query) return
        _uiState.value = HistoryEditorUiState(query = value, byMeaning = state.byMeaning && value.isNotBlank())
        read(debounce = value.isNotBlank())
    }

    fun searchByMeaning(enabled: Boolean) {
        val state = uiState.value
        if (state.writing || state.query.isBlank() || enabled == state.byMeaning) return
        _uiState.value = HistoryEditorUiState(query = state.query, byMeaning = enabled)
        read()
    }

    fun loadMore() {
        val state = uiState.value
        if (!state.hasMore || state.isLoading || state.writing || state.byMeaning) return
        read(append = true)
    }

    private fun read(append: Boolean = false, debounce: Boolean = false) {
        fetch?.cancel()
        val state = uiState.value
        if (state.byMeaning) {
            _uiState.update { it.copy(isLoading = false) }
            return
        }
        val query = state.query.trim()
        val offset = if (append) state.items.size else 0
        // Keep the expanded window on return from a detail page or after a rename.
        val limit = if (append) PAGE_SIZE else maxOf(PAGE_SIZE, state.items.size)
        _uiState.update { it.copy(isLoading = true, error = state.error?.takeIf { append && it == JournalError.DRAFTS }) }
        fetch = viewModelScope.launch {
            if (debounce) delay(220L)
            val page = try {
                dreamRepository.searchJournal(query, limit + 1, offset)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                ensureActive()
                _uiState.update {
                    it.copy(isLoading = false, error = if (append) JournalError.MORE else JournalError.READ)
                }
                return@launch
            }
            ensureActive()
            val entries = if (append) {
                (state.items + page.take(limit)).distinctBy { it.id }
            } else {
                page.take(limit)
            }
            var draftFailure = append && state.error == JournalError.DRAFTS
            val drafts = if (append || query.isNotEmpty()) state.drafts else try {
                dreamRepository.listNewDrafts()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                draftFailure = true
                state.drafts
            }
            ensureActive()
            _uiState.update {
                it.copy(
                    items = entries,
                    drafts = drafts,
                    hasMore = page.size > limit,
                    isLoading = false,
                    error = if (draftFailure) JournalError.DRAFTS else null,
                )
            }
        }
    }

    fun startTitleEdit(item: DreamEntrySummary) {
        if (uiState.value.writing) return
        _uiState.update { it.copy(editingItemId = item.id, editingTitle = item.title.orEmpty(), error = null) }
    }

    fun updateEditingTitle(value: String) {
        if (!uiState.value.writing) _uiState.update { it.copy(editingTitle = value) }
    }

    fun cancelTitleEdit() {
        if (!uiState.value.writing) {
            _uiState.update { it.copy(editingItemId = null, editingTitle = "", error = null) }
        }
    }

    fun saveTitleEdit() {
        val state = uiState.value
        val id = state.editingItemId ?: return
        if (state.writing) return
        fetch?.cancel()
        _uiState.value = state.copy(savingTitleItemId = id, error = null, isLoading = false)
        viewModelScope.launch {
            try {
                updateDreamTitleUseCase(id, state.editingTitle)
                _uiState.update {
                    it.copy(
                        savingTitleItemId = null,
                        editingItemId = null,
                        editingTitle = "",
                        items = it.items.map { row ->
                            if (row.id == id) row.copy(title = state.editingTitle.trim().ifBlank { null }) else row
                        },
                    )
                }
                read()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update { it.copy(savingTitleItemId = null, error = JournalError.RENAME) }
            }
        }
    }

    fun requestDelete(item: DreamEntrySummary) {
        if (!uiState.value.writing) _uiState.update { it.copy(pendingDeleteItem = item, error = null) }
    }

    fun dismissDeleteDialog() {
        if (!uiState.value.writing) _uiState.update { it.copy(pendingDeleteItem = null, error = null) }
    }

    fun confirmDelete() {
        val state = uiState.value
        val item = state.pendingDeleteItem ?: return
        if (state.writing) return
        fetch?.cancel()
        _uiState.value = state.copy(deletingItemId = item.id, error = null, isLoading = false)
        viewModelScope.launch {
            try {
                dreamRepository.deleteDream(item.id)
                _uiState.update {
                    it.copy(
                        deletingItemId = null,
                        pendingDeleteItem = null,
                        items = it.items.filterNot { row -> row.id == item.id },
                    )
                }
                read()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update { it.copy(deletingItemId = null, error = JournalError.DELETE) }
            }
        }
    }

    companion object {
        private const val PAGE_SIZE = 30

        fun factory(
            dreamRepository: DreamRepository,
            updateDreamTitleUseCase: UpdateDreamTitleUseCase = UpdateDreamTitleUseCase(dreamRepository),
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HistoryEditorViewModel(dreamRepository, updateDreamTitleUseCase) as T
            }
        }
    }
}
