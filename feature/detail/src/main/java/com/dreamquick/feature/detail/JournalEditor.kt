package com.dreamquick.feature.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.model.dream.JournalDraft
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class EditIssue { DRAFT, SAVE, DISCARD }

internal data class EditorState(
    val title: String,
    val body: String,
    val originalTitle: String,
    val originalBody: String,
    val newEntry: Boolean,
    val draftSaved: Boolean,
    val busy: Boolean = false,
    val issue: EditIssue? = null,
    val finished: Boolean = false,
) {
    val changed get() = title.trim() != originalTitle.trim() || body.trim() != originalBody.trim()
    val canSave get() = !busy && !finished && changed &&
        (body.isNotBlank() || (!newEntry && originalBody.isBlank()))
}

/**
 * A new, unlocked writing session never opens another session's draft. Only the
 * private journal can supply a draft ID. The same writer is used for edits.
 */
internal class JournalEditor(
    private val repository: DreamRepository,
    private val scope: CoroutineScope,
    private val entryId: String? = null,
    originalTitle: String = "",
    originalBody: String = "",
    restored: JournalDraft? = null,
) {
    private val draftId = restored?.draftId ?: entryId ?: UUID.randomUUID().toString()
    private val mutable = MutableStateFlow(
        EditorState(
            restored?.title ?: originalTitle,
            // A draft that only named a recording before ASR completed should
            // still show the transcript when the writer returns later.
            restored?.body?.takeUnless { it.isBlank() && originalBody.isNotBlank() } ?: originalBody,
            originalTitle,
            originalBody,
            newEntry = entryId == null,
            draftSaved = restored != null,
        ),
    )
    val state = mutable.asStateFlow()

    private val writes = Mutex()
    private var pending: Job? = null
    private var hasPersisted = restored != null

    fun update(title: String = state.value.title, body: String = state.value.body) {
        val current = state.value
        if (current.busy || current.finished || (title == current.title && body == current.body)) return
        mutable.value = current.copy(title = title, body = body, draftSaved = false, issue = null)
        pending?.cancel()
        pending = scope.launch {
            delay(320)
            persistDraft()
        }
    }

    // Flush before navigation/privacy locking can clear the page. Never copy
    // private text into a navigation argument or the system's saved instance state.
    fun flush() {
        pending?.cancel()
        if (state.value.busy || state.value.finished || state.value.draftSaved) return
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            withContext(NonCancellable) { persistDraft() }
        }
    }

    private suspend fun persistDraft() {
        writes.withLock {
            val snapshot = state.value
            if (snapshot.busy || snapshot.finished || snapshot.draftSaved) return
            try {
                writeDraft(snapshot)
                mutable.compareAndSet(
                    snapshot,
                    snapshot.copy(draftSaved = snapshot.changed, issue = snapshot.issue?.takeUnless { it == EditIssue.DRAFT }),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutable.compareAndSet(snapshot, snapshot.copy(issue = EditIssue.DRAFT))
            }
        }
    }

    private suspend fun writeDraft(snapshot: EditorState) {
        if (snapshot.changed) {
            // Room may commit just before coroutine cancellation is signalled.
            // Retain the cleanup obligation even when the callback never returns.
            hasPersisted = true
            repository.saveDraft(JournalDraft(entryId, snapshot.title, snapshot.body, draftId))
        } else if (hasPersisted) {
            repository.deleteDraft(entryId, draftId)
            hasPersisted = false
        }
    }

    fun keep() = finish(EditIssue.DRAFT) { writeDraft(it) }

    fun discard() = finish(EditIssue.DISCARD) {
        repository.deleteDraft(entryId, draftId)
    }

    fun save() {
        if (!state.value.canSave) return
        finish(EditIssue.SAVE) { snapshot ->
            val title = snapshot.title.trim().ifEmpty { null }
            if (entryId == null) {
                repository.createTextDream(title, snapshot.body.trim(), draftId)
            } else {
                val body = snapshot.body.trim().takeUnless { it == snapshot.originalBody.trim() }
                repository.saveJournalEdits(entryId, title, body)
            }
        }
    }

    // The repository clears just this draft in the commit transaction. An
    // autosave that started earlier must never recreate it after commit.
    private fun finish(issue: EditIssue, action: suspend (EditorState) -> Unit) {
        val snapshot = state.value
        if (snapshot.busy || snapshot.finished) return
        mutable.value = snapshot.copy(busy = true, issue = null)
        pending?.cancel()
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                withContext(NonCancellable) { writes.withLock { action(snapshot) } }
                mutable.update { it.copy(busy = false, finished = true) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutable.update { it.copy(busy = false, issue = issue) }
                if (issue == EditIssue.SAVE && !snapshot.draftSaved) {
                    // A quick tap can outrun the debounce. Preserve the pending text
                    // even if the final transaction fails and the app later closes.
                    persistDraft()
                }
            }
        }
    }
}

internal class WriteViewModel(
    private val repository: DreamRepository,
    private val draftId: String?,
) : ViewModel() {
    private val mutable = MutableStateFlow<JournalEditor?>(null)
    val editor = mutable.asStateFlow()
    private val failure = MutableStateFlow(false)
    val failed = failure.asStateFlow()

    init { open() }

    fun open() {
        failure.value = false
        viewModelScope.launch {
            try {
                val restored = draftId?.let { requireNotNull(repository.loadDraft(null, it)) }
                mutable.value = JournalEditor(repository, viewModelScope, restored = restored)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failure.value = true
            }
        }
    }
}
