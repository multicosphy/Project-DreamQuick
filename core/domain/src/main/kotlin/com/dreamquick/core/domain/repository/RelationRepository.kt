package com.dreamquick.core.domain.repository

import com.dreamquick.core.model.dream.JournalDocument
import com.dreamquick.core.model.dream.JournalFeedback
import com.dreamquick.core.model.dream.JournalVector

interface RelationRepository {
    suspend fun documents(): List<JournalDocument>
    suspend fun vectors(model: String): List<JournalVector>
    suspend fun replaceVectors(id: String, model: String, values: List<JournalVector>)
    suspend fun clearVectors()
    suspend fun feedback(): List<JournalFeedback>

    /** The pair is unordered. Decisions are "link", "hide", or null to forget the decision. */
    suspend fun setFeedback(leftId: String, rightId: String, decision: String?)
}
