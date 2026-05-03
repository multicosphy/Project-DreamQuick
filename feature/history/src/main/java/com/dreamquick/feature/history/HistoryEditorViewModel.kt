package com.dreamquick.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.usecase.UpdateDreamTitleUseCase
import com.dreamquick.core.model.dream.DreamEntrySummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryEditorUiState(
    val items: List<DreamEntrySummary> = emptyList(),
    val isLoading: Boolean = true,
    val isEmpty: Boolean = false,
    val deletingItemId: String? = null,
    val pendingDeleteItem: DreamEntrySummary? = null,
    val editingItemId: String? = null,
    val editingTitle: String = "",
    val savingTitleItemId: String? = null,
    val errorMessage: String? = null,
)

class HistoryEditorViewModel(
    private val dreamRepository: DreamRepository,
    private val updateDreamTitleUseCase: UpdateDreamTitleUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HistoryEditorUiState())
    val uiState: StateFlow<HistoryEditorUiState> = _uiState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            reloadHistory(isLoading = true)
        }
    }

    fun startTitleEdit(item: DreamEntrySummary) {
        _uiState.update {
            it.copy(
                editingItemId = item.id,
                editingTitle = item.title.orEmpty(),
                errorMessage = null,
            )
        }
    }

    fun updateEditingTitle(value: String) {
        _uiState.update { it.copy(editingTitle = value) }
    }

    fun cancelTitleEdit() {
        _uiState.update {
            it.copy(
                editingItemId = null,
                editingTitle = "",
                savingTitleItemId = null,
            )
        }
    }

    fun saveTitleEdit() {
        val currentState = _uiState.value
        val editingItemId = currentState.editingItemId ?: return
        if (currentState.savingTitleItemId != null) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    savingTitleItemId = editingItemId,
                    errorMessage = null,
                )
            }
            runCatching {
                updateDreamTitleUseCase(
                    dreamEntryId = editingItemId,
                    title = currentState.editingTitle,
                )
            }.onSuccess {
                reloadHistory()
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        savingTitleItemId = null,
                        errorMessage = throwable.message ?: "标题保存失败，请稍后重试。",
                    )
                }
            }
        }
    }

    fun requestDelete(item: DreamEntrySummary) {
        _uiState.update {
            it.copy(
                pendingDeleteItem = item,
                editingItemId = null,
                editingTitle = "",
                errorMessage = null,
            )
        }
    }

    fun dismissDeleteDialog() {
        _uiState.update {
            it.copy(pendingDeleteItem = null)
        }
    }

    fun confirmDelete() {
        val targetItem = _uiState.value.pendingDeleteItem ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    deletingItemId = targetItem.id,
                    pendingDeleteItem = null,
                    errorMessage = null,
                )
            }
            runCatching {
                dreamRepository.deleteDream(targetItem.id)
            }.onSuccess {
                reloadHistory()
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        deletingItemId = null,
                        errorMessage = throwable.message ?: "删除失败，请稍后重试。",
                    )
                }
            }
        }
    }

    private suspend fun reloadHistory(isLoading: Boolean = false) {
        _uiState.update { it.copy(isLoading = isLoading, errorMessage = null) }
        runCatching {
            dreamRepository.getRecent(limit = 20)
        }.onSuccess { items ->
            _uiState.value = HistoryEditorUiState(
                items = items,
                isLoading = false,
                isEmpty = items.isEmpty(),
            )
        }.onFailure { throwable ->
            _uiState.value = HistoryEditorUiState(
                isLoading = false,
                errorMessage = throwable.message ?: "历史加载失败，请稍后重试。",
            )
        }
    }

    companion object {
        fun factory(
            dreamRepository: DreamRepository,
            updateDreamTitleUseCase: UpdateDreamTitleUseCase,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HistoryEditorViewModel(
                    dreamRepository = dreamRepository,
                    updateDreamTitleUseCase = updateDreamTitleUseCase,
                ) as T
            }
        }
    }
}
