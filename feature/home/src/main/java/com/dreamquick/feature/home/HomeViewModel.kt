package com.dreamquick.feature.home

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

data class HomeUiState(
    val isLoading: Boolean = true,
    val recentEntry: DreamEntrySummary? = null,
    val errorMessage: String? = null,
)

class HomeViewModel(
    private val dreamRepository: DreamRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                dreamRepository.getRecent(limit = 1).firstOrNull()
            }.onSuccess { recentEntry ->
                _uiState.value = HomeUiState(
                    isLoading = false,
                    recentEntry = recentEntry,
                )
            }.onFailure { throwable ->
                _uiState.value = HomeUiState(
                    isLoading = false,
                    errorMessage = throwable.message ?: "首页加载失败，请稍后重试。",
                )
            }
        }
    }

    companion object {
        fun factory(
            dreamRepository: DreamRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HomeViewModel(dreamRepository = dreamRepository) as T
            }
        }
    }
}
