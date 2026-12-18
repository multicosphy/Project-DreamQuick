package com.dreamquick.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dreamquick.core.common.lexicon.LexiconTextNormalizer
import com.dreamquick.core.domain.repository.LexiconRepository
import com.dreamquick.core.model.lexicon.LexiconCategory
import com.dreamquick.core.model.lexicon.UserLexiconItem
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LexiconIssue { LOAD, SAVE, CONFLICT, DELETE, UPDATE }

data class LexiconEditorState(
    val id: String? = null,
    val createdAt: Long? = null,
    val phraseInput: String = "",
    val aliasesInput: String = "",
    val category: LexiconCategory = LexiconCategory.CUSTOM,
    val enabled: Boolean = true,
    val issue: LexiconIssue? = null,
) {
    val aliases: List<String>
        get() = LexiconTextNormalizer.prepareAliasesForStorage(phraseInput, aliasesInput.lines())
}

data class LexiconUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val query: String = "",
    val items: List<UserLexiconItem> = emptyList(),
    val issue: LexiconIssue? = null,
    val pendingDeleteItem: UserLexiconItem? = null,
    val editorState: LexiconEditorState? = null,
)

class LexiconViewModel(private val lexiconRepository: LexiconRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(LexiconUiState())
    val uiState: StateFlow<LexiconUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null

    fun load() {
        loadJob?.cancel()
        val query = _uiState.value.query
        _uiState.update { it.copy(isLoading = true, issue = null) }
        loadJob = viewModelScope.launch {
            try {
                val items = if (query.isBlank()) lexiconRepository.listAll() else lexiconRepository.search(query)
                _uiState.update { it.copy(isLoading = false, items = items) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false, items = emptyList(), issue = LexiconIssue.LOAD) }
            }
        }
    }

    fun updateQuery(value: String) {
        _uiState.update { it.copy(query = value) }
        load()
    }

    fun openEditor(item: UserLexiconItem? = null) {
        if (_uiState.value.isSaving) return
        val editor = if (item == null) LexiconEditorState() else LexiconEditorState(
            id = item.id,
            createdAt = item.createdAt,
            phraseInput = item.phrase,
            aliasesInput = item.aliases.joinToString("\n"),
            category = item.category,
            enabled = item.enabled,
        )
        _uiState.update { it.copy(editorState = editor, issue = null) }
    }

    fun edit(value: LexiconEditorState?) {
        if (!_uiState.value.isSaving) _uiState.update { it.copy(editorState = value?.copy(issue = null)) }
    }

    fun saveEditor() {
        val draft = _uiState.value.editorState ?: return
        if (draft.phraseInput.isBlank()) return
        val now = System.currentTimeMillis()
        val item = UserLexiconItem(
            id = draft.id ?: UUID.randomUUID().toString(),
            phrase = draft.phraseInput,
            aliases = draft.aliases,
            category = draft.category,
            enabled = draft.enabled,
            createdAt = draft.createdAt ?: now,
            updatedAt = now,
        )
        mutate(LexiconIssue.SAVE) {
            if (draft.id == null) lexiconRepository.add(item) else lexiconRepository.update(item)
        }
    }

    fun requestDelete(item: UserLexiconItem?) {
        if (!_uiState.value.isSaving) _uiState.update { it.copy(pendingDeleteItem = item, issue = null) }
    }

    fun confirmDelete() {
        val item = _uiState.value.pendingDeleteItem ?: return
        mutate(LexiconIssue.DELETE) { lexiconRepository.delete(item.id) }
    }

    fun toggleEnabled(item: UserLexiconItem, enabled: Boolean) {
        mutate(LexiconIssue.UPDATE) {
            lexiconRepository.update(item.copy(enabled = enabled, updatedAt = System.currentTimeMillis()))
        }
    }

    private fun mutate(issue: LexiconIssue, operation: suspend () -> Unit) {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, issue = null) }
        viewModelScope.launch {
            try {
                operation()
                _uiState.update { it.copy(isSaving = false, editorState = null, pendingDeleteItem = null) }
                load()
            } catch (cancelled: CancellationException) {
                _uiState.update { it.copy(isSaving = false) }
                throw cancelled
            } catch (failure: Exception) {
                _uiState.update { state ->
                    val error = if (issue == LexiconIssue.SAVE && failure.message.orEmpty().contains("重复")) {
                        LexiconIssue.CONFLICT
                    } else issue
                    state.copy(
                        isSaving = false,
                        pendingDeleteItem = null,
                        issue = error.takeIf { state.editorState == null },
                        editorState = state.editorState?.copy(issue = error),
                    )
                }
            }
        }
    }

    companion object {
        fun factory(lexiconRepository: LexiconRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = LexiconViewModel(lexiconRepository) as T
            }
    }
}
