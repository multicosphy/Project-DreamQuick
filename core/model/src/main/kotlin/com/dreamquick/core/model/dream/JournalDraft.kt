package com.dreamquick.core.model.dream

/** A new entry has no parent. Give each new writing session a separate draft ID. */
data class JournalDraft(
    val dreamEntryId: String?,
    val title: String,
    val body: String,
    val draftId: String = dreamEntryId ?: "new",
)
