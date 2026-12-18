package com.dreamquick.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dreamquick.core.common.dream.isAiResultCurrent
import com.dreamquick.core.common.dream.resolvePreferredTranscriptText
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ReviewError { READ, SUGGESTIONS, SAVE, CHANGED }

internal val journalTagTypes = listOf("emotion", "character", "scene", "motif")

data class ReviewUiState(
    val isLoading: Boolean = true,
    val dreamEntry: DreamEntry? = null,
    val latestTranscript: TranscriptData? = null,
    val latestAiResult: AiResultData? = null,
    val editableTitle: String = "",
    val editableSummary: String = "",
    val emotionCandidates: List<AiCandidateTag> = emptyList(),
    val characterCandidates: List<AiCandidateTag> = emptyList(),
    val sceneCandidates: List<AiCandidateTag> = emptyList(),
    val motifCandidates: List<AiCandidateTag> = emptyList(),
    val isGenerating: Boolean = false,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val error: ReviewError? = null,
) {
    val editable get() = dreamEntry != null && !isLoading && !isGenerating && !isSaving
    val body: String get() = dreamEntry?.userBody ?: latestTranscript?.let {
        resolvePreferredTranscriptText(it.transcriptTextEdited, it.transcriptTextNormalized, it.transcriptText)
    }.orEmpty()

    // The legacy generator consumes only transcripts and resets review status. Never run it
    // on a user-authored text, or downgrade an already reviewed dream to get suggestions.
    val canSuggest: Boolean get() = editable && dreamEntry != null && dreamEntry.reviewStatus == ReviewStatus.UNREVIEWED &&
        !dreamEntry.isTextOnly && dreamEntry.userBody == null && latestTranscript != null && body.isNotBlank()

    fun tags(type: String): List<AiCandidateTag> = when (type) {
        "emotion" -> emotionCandidates
        "character" -> characterCandidates
        "scene" -> sceneCandidates
        "motif" -> motifCandidates
        else -> emptyList()
    }

    fun confirmedTags(): List<AiCandidateTag> {
        val known = journalTagTypes.flatMap(::tags).filter { it.confirmed }
        val other = dreamEntry?.confirmedTags.orEmpty().filterNot { it.type in journalTagTypes }
        return known + other
    }

    val dirty: Boolean get() = dreamEntry != null && (
        editableTitle != dreamEntry.titleFinal.orEmpty() ||
            editableSummary != dreamEntry.summaryFinal.orEmpty() ||
            confirmedTags().toSet() != dreamEntry.confirmedTags.toSet()
        )
}

private fun ReviewUiState.withSuggestions(result: AiResultData?): ReviewUiState {
    val transcript = latestTranscript ?: return this
    if (!canSuggest || result == null || result.modelType != "rule" ||
        result.status == AiResultStatus.FAILED || !isAiResultCurrent(result, transcript)
    ) return this
    // Never replace an in-progress edit or silently select a suggestion.
    fun merged(type: String, offered: List<AiCandidateTag>) =
        (tags(type) + offered.filter { it.type == type }.map { it.copy(confirmed = false) }).distinctBy { it.value }
    return copy(
        latestAiResult = result,
        emotionCandidates = merged("emotion", result.emotionCandidates),
        characterCandidates = merged("character", result.characterCandidates),
        sceneCandidates = merged("scene", result.sceneCandidates),
        motifCandidates = merged("motif", result.motifCandidates),
    )
}

internal fun initialReviewState(
    entry: DreamEntry,
    transcript: TranscriptData?,
    suggestions: AiResultData? = null,
): ReviewUiState {
    fun existing(type: String) = entry.confirmedTags.filter { it.type == type }
    return ReviewUiState(
        isLoading = false,
        dreamEntry = entry,
        latestTranscript = transcript,
        editableTitle = entry.titleFinal.orEmpty(),
        editableSummary = entry.summaryFinal.orEmpty(),
        emotionCandidates = existing("emotion"),
        characterCandidates = existing("character"),
        sceneCandidates = existing("scene"),
        motifCandidates = existing("motif"),
    ).withSuggestions(suggestions)
}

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
    private var loading = false

    fun load() {
        if (loading || uiState.value.dreamEntry != null) return
        loading = true
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val id = requireNotNull(dreamEntryId)
                val entry = checkNotNull(dreamRepository.getById(id))
                val transcript = if (entry.isTextOnly || entry.userBody != null) null else transcriptRepository.getLatest(id)
                val initial = initialReviewState(entry, transcript)
                _uiState.value = if (initial.canSuggest) {
                    try {
                        initial.withSuggestions(aiResultRepository.getLatest(id))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        initial.copy(error = ReviewError.SUGGESTIONS)
                    }
                } else initial
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false, error = ReviewError.READ) }
            } finally {
                loading = false
            }
        }
    }

    fun generateCandidates() {
        val current = uiState.value
        val id = dreamEntryId ?: return
        if (!current.canSuggest || current.latestAiResult != null) return
        _uiState.value = current.copy(isGenerating = true, error = null)
        viewModelScope.launch {
            try {
                generateAiCandidatesUseCase(id)
                val result = current.withSuggestions(aiResultRepository.getLatest(id))
                _uiState.value = if (result.latestAiResult != null) result else current.copy(error = ReviewError.SUGGESTIONS)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.value = current.copy(error = ReviewError.SUGGESTIONS)
            }
        }
    }

    private fun edit(change: (ReviewUiState) -> ReviewUiState) {
        _uiState.update { state -> if (state.editable) change(state).copy(saved = false, error = null) else state }
    }

    fun updateTitle(value: String) = edit { it.copy(editableTitle = value) }
    fun updateSummary(value: String) = edit { it.copy(editableSummary = value) }

    fun toggleCandidate(type: String, value: String, confirmed: Boolean) {
        edit { it.withCandidateToggled(type, value, confirmed) }
    }

    fun savePartial() = saveReview(ReviewStatus.PARTIAL)
    fun confirmReview() = saveReview(ReviewStatus.CONFIRMED)

    private fun saveReview(reviewStatus: ReviewStatus) {
        val current = uiState.value
        val original = current.dreamEntry ?: return
        if (!current.editable) return
        _uiState.value = current.copy(isSaving = true, saved = false, error = null)
        viewModelScope.launch {
            try {
                val latest = dreamRepository.getById(original.id)
                if (latest == null || latest.titleFinal != original.titleFinal ||
                    latest.summaryFinal != original.summaryFinal || latest.confirmedTags != original.confirmedTags ||
                    latest.userBody != original.userBody
                ) {
                    _uiState.value = current.copy(error = ReviewError.CHANGED)
                    return@launch
                }
                val title = current.editableTitle.trim().ifBlank { null }
                val summary = current.editableSummary.trim().ifBlank { null }
                val tags = current.confirmedTags()
                val suggestion = current.latestAiResult
                val usesSuggestion = suggestion != null && (
                    tags.any { it.referenceId != null && it !in original.confirmedTags } ||
                        title != null && title == suggestion.titleCandidate?.value ||
                        summary != null && summary == suggestion.summaryCandidate?.value
                    )
                if (usesSuggestion) {
                    // Stale or replaced references cannot silently become the user's choices.
                    if (aiResultRepository.getLatest(original.id)?.id != suggestion?.id) {
                        _uiState.value = current.copy(error = ReviewError.CHANGED)
                        return@launch
                    }
                    confirmReviewUseCase(original.id, title, summary, tags, reviewStatus)
                } else {
                    dreamRepository.updateFinalReview(original.id, title, summary, tags, reviewStatus)
                }
                val updated = latest.copy(
                    titleFinal = title,
                    summaryFinal = summary,
                    confirmedTags = tags,
                    reviewStatus = reviewStatus,
                )
                _uiState.value = initialReviewState(updated, current.latestTranscript).copy(saved = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.value = current.copy(saved = false, error = ReviewError.SAVE)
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
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ReviewViewModel(
                    dreamEntryId,
                    dreamRepository,
                    transcriptRepository,
                    aiResultRepository,
                    generateAiCandidatesUseCase,
                    confirmReviewUseCase,
                ) as T
            }
        }
    }
}

internal fun ReviewUiState.withCandidateToggled(
    type: String,
    value: String,
    confirmed: Boolean,
): ReviewUiState {
    val text = value.trim()
    if (text.isEmpty()) return this
    val existing = tags(type)
    val values = if (confirmed && existing.none { it.value == text }) {
        existing + AiCandidateTag(
            value = text, type = type, confidence = 0f, confirmed = true,
            sourceSpanStart = null, sourceSpanEnd = null,
        )
    } else {
        existing.map { if (it.value == text) it.copy(confirmed = confirmed) else it }
    }
    return when (type) {
        "emotion" -> copy(emotionCandidates = values)
        "character" -> copy(characterCandidates = values)
        "scene" -> copy(sceneCandidates = values)
        "motif" -> copy(motifCandidates = values)
        else -> this
    }
}
