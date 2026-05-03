package com.dreamquick.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dreamquick.core.common.lexicon.LexiconTextNormalizer
import com.dreamquick.core.domain.repository.LexiconRepository
import com.dreamquick.core.model.lexicon.LexiconCategory
import com.dreamquick.core.model.lexicon.UserLexiconItem
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LexiconEditorState(
    val id: String? = null,
    val createdAt: Long? = null,
    val phraseInput: String = "",
    val aliasesInput: String = "",
    val category: LexiconCategory = LexiconCategory.CUSTOM,
    val enabled: Boolean = true,
    val isEditMode: Boolean = false,
    val aliasAutoFill: Boolean = true,
    val errorMessage: String? = null,
    val aliasHintMessage: String? = null,
)

data class LexiconUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val query: String = "",
    val items: List<UserLexiconItem> = emptyList(),
    val errorMessage: String? = null,
    val pendingDeleteItem: UserLexiconItem? = null,
    val editorState: LexiconEditorState? = null,
)

class LexiconViewModel(
    private val lexiconRepository: LexiconRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(LexiconUiState())
    val uiState: StateFlow<LexiconUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    fun load() {
        loadItems(_uiState.value.query)
    }

    fun updateQuery(value: String) {
        _uiState.update { it.copy(query = value, errorMessage = null) }
        loadItems(value)
    }

    fun openCreateEditor() {
        _uiState.update {
            it.copy(
                editorState = LexiconEditorState(
                    aliasHintMessage = buildAliasHint("", ""),
                ),
                errorMessage = null,
            )
        }
    }

    fun openEditEditor(item: UserLexiconItem) {
        val aliasesInput = item.aliases.joinToString(separator = "\n")
        _uiState.update {
            it.copy(
                editorState = LexiconEditorState(
                    id = item.id,
                    createdAt = item.createdAt,
                    phraseInput = item.phrase,
                    aliasesInput = aliasesInput,
                    category = item.category,
                    enabled = item.enabled,
                    isEditMode = true,
                    aliasAutoFill = false,
                    aliasHintMessage = buildAliasHint(item.phrase, aliasesInput),
                ),
                errorMessage = null,
            )
        }
    }

    fun dismissEditor() {
        _uiState.update { it.copy(editorState = null) }
    }

    fun updatePhraseInput(value: String) {
        val editorState = _uiState.value.editorState ?: return
        val aliasesInput = if (editorState.aliasAutoFill) value else editorState.aliasesInput
        _uiState.update {
            it.copy(
                editorState = editorState.copy(
                    phraseInput = value,
                    aliasesInput = aliasesInput,
                    errorMessage = null,
                    aliasHintMessage = buildAliasHint(value, aliasesInput),
                ),
            )
        }
    }

    fun updateAliasesInput(value: String) {
        val editorState = _uiState.value.editorState ?: return
        _uiState.update {
            it.copy(
                editorState = editorState.copy(
                    aliasesInput = value,
                    aliasAutoFill = false,
                    errorMessage = null,
                    aliasHintMessage = buildAliasHint(editorState.phraseInput, value),
                ),
            )
        }
    }

    fun updateCategory(category: LexiconCategory) {
        val editorState = _uiState.value.editorState ?: return
        _uiState.update {
            it.copy(editorState = editorState.copy(category = category))
        }
    }

    fun updateEnabled(enabled: Boolean) {
        val editorState = _uiState.value.editorState ?: return
        _uiState.update {
            it.copy(editorState = editorState.copy(enabled = enabled))
        }
    }

    fun saveEditor() {
        val editorState = _uiState.value.editorState ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val now = System.currentTimeMillis()
            val rawAliases = editorState.aliasesInput.lineSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toList()
                .ifEmpty {
                    editorState.phraseInput.takeIf { it.isNotBlank() }?.let(::listOf).orEmpty()
                }
            val item = UserLexiconItem(
                id = editorState.id ?: UUID.randomUUID().toString(),
                phrase = editorState.phraseInput,
                aliases = rawAliases,
                category = editorState.category,
                enabled = editorState.enabled,
                createdAt = editorState.createdAt ?: now,
                updatedAt = now,
            )

            runCatching {
                if (editorState.isEditMode) {
                    lexiconRepository.update(item)
                } else {
                    lexiconRepository.add(item)
                }
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        editorState = null,
                    )
                }
                loadItems(_uiState.value.query)
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        editorState = editorState.copy(
                            errorMessage = throwable.message ?: "保存词条失败，请稍后重试。",
                        ),
                    )
                }
            }
        }
    }

    fun requestDelete(item: UserLexiconItem) {
        _uiState.update { it.copy(pendingDeleteItem = item, errorMessage = null) }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(pendingDeleteItem = null) }
    }

    fun confirmDelete() {
        val item = _uiState.value.pendingDeleteItem ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    pendingDeleteItem = null,
                    errorMessage = null,
                )
            }
            runCatching {
                lexiconRepository.delete(item.id)
            }.onSuccess {
                _uiState.update { it.copy(isSaving = false) }
                loadItems(_uiState.value.query)
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = throwable.message ?: "删除词条失败，请稍后重试。",
                    )
                }
            }
        }
    }

    fun toggleEnabled(
        item: UserLexiconItem,
        enabled: Boolean,
    ) {
        viewModelScope.launch {
            runCatching {
                lexiconRepository.update(
                    item.copy(
                        enabled = enabled,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
            }.onSuccess {
                loadItems(_uiState.value.query)
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        errorMessage = throwable.message ?: "更新词条状态失败，请稍后重试。",
                    )
                }
            }
        }
    }

    private fun loadItems(query: String) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            runCatching {
                if (query.isBlank()) {
                    lexiconRepository.listAll()
                } else {
                    lexiconRepository.search(query)
                }
            }.onSuccess { items ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        items = items,
                    )
                }
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = throwable.message ?: "加载词表失败，请稍后重试。",
                    )
                }
            }
        }
    }

    private fun buildAliasHint(
        phraseInput: String,
        aliasesInput: String,
    ): String {
        if (phraseInput.isBlank()) {
            return "请先填写标准词，再补常见错词或口语变体。"
        }
        val rawAliases = aliasesInput.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toList()
            .ifEmpty { listOf(phraseInput) }
        val validAliases = LexiconTextNormalizer.prepareAliasesForStorage(
            phrase = phraseInput,
            aliases = rawAliases,
        )
        return if (validAliases.isEmpty()) {
            "当前没有有效 alias，保存后不会参与纠错。建议填写常见错词或口语变体。"
        } else {
            "一行一个 alias，当前有 ${validAliases.size} 个有效项会参与纠错。"
        }
    }

    companion object {
        fun factory(
            lexiconRepository: LexiconRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LexiconViewModel(
                    lexiconRepository = lexiconRepository,
                ) as T
            }
        }
    }
}
