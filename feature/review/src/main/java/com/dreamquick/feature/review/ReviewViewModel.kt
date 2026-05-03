package com.dreamquick.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dreamquick.core.domain.repository.AiResultRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.domain.usecase.ConfirmReviewUseCase
import com.dreamquick.core.domain.usecase.GenerateAiCandidatesUseCase
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.ai.AiResultData
import com.dreamquick.core.model.ai.AiResultStatus
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.ReviewStatus
import com.dreamquick.core.model.transcript.TranscriptData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReviewUiState(
    val isLoading: Boolean = true,
    val dreamEntry: DreamEntry? = null,
    val latestTranscript: TranscriptData? = null,
    val latestAiResult: AiResultData? = null,
    val generationStatusLabel: String = "尚未生成候选",
    val editableTitle: String = "",
    val editableSummary: String = "",
    val emotionCandidates: List<AiCandidateTag> = emptyList(),
    val characterCandidates: List<AiCandidateTag> = emptyList(),
    val sceneCandidates: List<AiCandidateTag> = emptyList(),
    val isGenerating: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

class ReviewViewModel(
    private val dreamEntryId: String?,
    private val dreamRepository: DreamRepository,
    private val transcriptRepository: TranscriptRepository,
    private val aiResultRepository: AiResultRepository,
    private val generateAiCandidatesUseCase: GenerateAiCandidatesUseCase,
    private val confirmReviewUseCase: ConfirmReviewUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    fun load() {
        val targetId = dreamEntryId
        if (targetId.isNullOrBlank()) {
            _uiState.value = ReviewUiState(
                isLoading = false,
                generationStatusLabel = "请选择一条梦记录进入 review",
            )
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val dreamEntry = dreamRepository.getById(targetId)
            val latestTranscript = transcriptRepository.getLatest(targetId)
            val latestAiResult = aiResultRepository.getLatest(targetId)
            _uiState.value = ReviewUiState(
                isLoading = false,
                dreamEntry = dreamEntry,
                latestTranscript = latestTranscript,
                latestAiResult = latestAiResult,
                generationStatusLabel = buildGenerationStatusLabel(latestTranscript, latestAiResult),
                editableTitle = dreamEntry?.titleFinal ?: latestAiResult?.titleCandidate?.value.orEmpty(),
                editableSummary = dreamEntry?.summaryFinal ?: latestAiResult?.summaryCandidate?.value.orEmpty(),
                emotionCandidates = mergeConfirmedTags(
                    candidates = latestAiResult?.emotionCandidates.orEmpty(),
                    confirmedTags = dreamEntry?.confirmedTags.orEmpty(),
                    targetType = "emotion",
                ),
                characterCandidates = mergeConfirmedTags(
                    candidates = latestAiResult?.characterCandidates.orEmpty(),
                    confirmedTags = dreamEntry?.confirmedTags.orEmpty(),
                    targetType = "character",
                ),
                sceneCandidates = mergeConfirmedTags(
                    candidates = latestAiResult?.sceneCandidates.orEmpty(),
                    confirmedTags = dreamEntry?.confirmedTags.orEmpty(),
                    targetType = "scene",
                ),
            )
        }
    }

    fun generateCandidates() {
        val targetId = dreamEntryId ?: return
        if (_uiState.value.isGenerating) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGenerating = true,
                    errorMessage = null,
                    generationStatusLabel = "候选生成中",
                )
            }
            runCatching {
                generateAiCandidatesUseCase(targetId)
            }.onSuccess {
                load()
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        errorMessage = throwable.message ?: "候选生成失败",
                        generationStatusLabel = "候选生成失败，可重试",
                    )
                }
            }
        }
    }

    fun updateTitle(value: String) {
        _uiState.update { it.copy(editableTitle = value) }
    }

    fun updateSummary(value: String) {
        _uiState.update { it.copy(editableSummary = value) }
    }

    fun toggleCandidate(type: String, value: String, confirmed: Boolean) {
        _uiState.update { state ->
            when (type) {
                "emotion" -> state.copy(emotionCandidates = state.emotionCandidates.toggleByValue(value, confirmed))
                "character" -> state.copy(characterCandidates = state.characterCandidates.toggleByValue(value, confirmed))
                "scene" -> state.copy(sceneCandidates = state.sceneCandidates.toggleByValue(value, confirmed))
                else -> state
            }
        }
    }

    fun savePartial() {
        saveReview(ReviewStatus.PARTIAL)
    }

    fun confirmReview() {
        saveReview(ReviewStatus.CONFIRMED)
    }

    private fun saveReview(reviewStatus: ReviewStatus) {
        val targetId = dreamEntryId ?: return
        if (_uiState.value.isSaving) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            runCatching {
                confirmReviewUseCase(
                    dreamEntryId = targetId,
                    finalTitle = _uiState.value.editableTitle.ifBlank { null },
                    finalSummary = _uiState.value.editableSummary.ifBlank { null },
                    confirmedTags = _uiState.value.confirmedTags(),
                    reviewStatus = reviewStatus,
                )
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = throwable.message ?: "保存确认结果失败",
                    )
                }
            }
            load()
        }
    }

    private fun ReviewUiState.confirmedTags(): List<AiCandidateTag> {
        return (emotionCandidates + characterCandidates + sceneCandidates).filter { it.confirmed }
    }

    private fun buildGenerationStatusLabel(
        latestTranscript: TranscriptData?,
        latestAiResult: AiResultData?,
    ): String {
        if (latestTranscript == null) return "缺少 transcript，无法生成候选"
        if (latestAiResult == null) return "尚未生成候选"
        return when (latestAiResult.status) {
            AiResultStatus.SUCCESS -> "候选生成成功"
            AiResultStatus.PARTIAL -> "候选生成成功"
            AiResultStatus.FAILED -> "候选生成失败，可重试"
        }
    }

    private fun mergeConfirmedTags(
        candidates: List<AiCandidateTag>,
        confirmedTags: List<AiCandidateTag>,
        targetType: String,
    ): List<AiCandidateTag> {
        val confirmedValues = confirmedTags.filter { it.type == targetType }.map { it.value }.toSet()
        return candidates.map { candidate ->
            candidate.copy(confirmed = candidate.value in confirmedValues || candidate.confirmed)
        }
    }

    private fun List<AiCandidateTag>.toggleByValue(value: String, confirmed: Boolean): List<AiCandidateTag> {
        return map { candidate ->
            if (candidate.value == value) {
                candidate.copy(confirmed = confirmed)
            } else {
                candidate
            }
        }
    }

    companion object {
        fun factory(
            dreamEntryId: String?,
            dreamRepository: DreamRepository,
            transcriptRepository: TranscriptRepository,
            aiResultRepository: AiResultRepository,
            generateAiCandidatesUseCase: GenerateAiCandidatesUseCase,
            confirmReviewUseCase: ConfirmReviewUseCase,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ReviewViewModel(
                    dreamEntryId = dreamEntryId,
                    dreamRepository = dreamRepository,
                    transcriptRepository = transcriptRepository,
                    aiResultRepository = aiResultRepository,
                    generateAiCandidatesUseCase = generateAiCandidatesUseCase,
                    confirmReviewUseCase = confirmReviewUseCase,
                ) as T
            }
        }
    }
}
