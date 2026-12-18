package com.dreamquick.core.model.dream

data class JournalDocument(
    val id: String,
    val title: String?,
    val body: String,
    val recordedAt: Long,
)

/** Offsets address the preferred body at the supplied fingerprint. */
data class JournalVector(
    val id: String,
    val fingerprint: String,
    val start: Int,
    val end: Int,
    val bytes: ByteArray,
)

data class JournalFeedback(
    val leftId: String,
    val rightId: String,
    val decision: String,
)
