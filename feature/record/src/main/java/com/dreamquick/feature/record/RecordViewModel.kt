package com.dreamquick.feature.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dreamquick.core.domain.usecase.StartRecordingUseCase
import com.dreamquick.core.domain.usecase.StopRecordingUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RecordUiState(
    val isRecording: Boolean = false,
    val currentRecordedAt: Long? = null,
    val elapsedDurationMs: Long = 0L,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val permissionMessage: String? = null,
    val saveFeedbackMessage: String? = null,
    val saveCompletedEventId: Int = 0,
)

class RecordViewModel(
    private val startRecordingUseCase: StartRecordingUseCase,
    private val stopRecordingUseCase: StopRecordingUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(RecordUiState())
    val uiState: StateFlow<RecordUiState> = _uiState.asStateFlow()
    private var timerJob: Job? = null

    fun startRecording() {
        if (_uiState.value.isRecording || _uiState.value.isBusy) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    errorMessage = null,
                    permissionMessage = null,
                    saveFeedbackMessage = null,
                )
            }
            runCatching {
                startRecordingUseCase()
            }.onSuccess { recordedAt ->
                startTimer(recordedAt)
                _uiState.update {
                    it.copy(
                        isRecording = true,
                        currentRecordedAt = recordedAt,
                        elapsedDurationMs = 0L,
                        isBusy = false,
                    )
                }
            }.onFailure { throwable ->
                stopTimer()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = throwable.message ?: "开始录音失败",
                    )
                }
            }
        }
    }

    fun stopRecording() {
        val recordedAt = _uiState.value.currentRecordedAt ?: return
        if (_uiState.value.isBusy) return

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                stopRecordingUseCase(recordedAt = recordedAt)
            }.onSuccess {
                stopTimer()
                _uiState.update {
                    it.copy(
                        isRecording = false,
                        currentRecordedAt = null,
                        elapsedDurationMs = 0L,
                        isBusy = false,
                        saveFeedbackMessage = "已保存，正在返回历史记录。",
                        saveCompletedEventId = it.saveCompletedEventId + 1,
                    )
                }
            }.onFailure { throwable ->
                stopTimer()
                _uiState.value = RecordUiState(
                    errorMessage = throwable.message ?: "停止录音失败",
                )
            }
        }
    }

    fun onRecordPermissionDenied() {
        _uiState.update {
            it.copy(permissionMessage = "需要麦克风权限才能录音。")
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null, permissionMessage = null) }
    }

    override fun onCleared() {
        stopTimer()
        super.onCleared()
    }

    private fun startTimer(recordedAt: Long) {
        stopTimer()
        timerJob = viewModelScope.launch {
            while (true) {
                _uiState.update {
                    it.copy(
                        elapsedDurationMs = (System.currentTimeMillis() - recordedAt).coerceAtLeast(0L),
                    )
                }
                delay(1_000L)
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    companion object {
        fun factory(
            startRecordingUseCase: StartRecordingUseCase,
            stopRecordingUseCase: StopRecordingUseCase,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return RecordViewModel(
                    startRecordingUseCase = startRecordingUseCase,
                    stopRecordingUseCase = stopRecordingUseCase,
                ) as T
            }
        }
    }
}
