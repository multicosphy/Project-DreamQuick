package com.dreamquick.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.model.dream.DreamEntrySummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryUiState(
    val items: List<DreamEntrySummary> = emptyList(),
    val isLoading: Boolean = true,
    val isEmpty: Boolean = false,
    val deletingItemId: String? = null,
    val pendingDeleteItem: DreamEntrySummary? = null,
    val errorMessage: String? = null,
)

class HistoryViewModel(
    private val dreamRepository: DreamRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                dreamRepository.getRecent(limit = 20)
            }.onSuccess { items ->
                _uiState.value = HistoryUiState(
                    items = items,
                    isLoading = false,
                    isEmpty = items.isEmpty(),
                )
            }.onFailure { throwable ->
                _uiState.value = HistoryUiState(
                    isLoading = false,
                    errorMessage = throwable.message ?: "历史加载失败，请稍后重试。",
                )
            }
        }
    }

    fun requestDelete(item: DreamEntrySummary) {
        _uiState.update {
            it.copy(
                pendingDeleteItem = item,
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
                val items = dreamRepository.getRecent(limit = 20)
                _uiState.value = HistoryUiState(
                    items = items,
                    isLoading = false,
                    isEmpty = items.isEmpty(),
                )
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

    companion object {
        fun factory(
            dreamRepository: DreamRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HistoryViewModel(dreamRepository = dreamRepository) as T
            }
        }
    }
}
