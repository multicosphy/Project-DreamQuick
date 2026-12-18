package com.dreamquick.core.database.repository

import androidx.room.withTransaction
import com.dreamquick.core.database.db.DreamDatabase
import com.dreamquick.core.database.entity.JournalFeedbackEntity
import com.dreamquick.core.database.entity.JournalVectorEntity
import com.dreamquick.core.domain.repository.RelationRepository
import com.dreamquick.core.model.dream.JournalDocument
import com.dreamquick.core.model.dream.JournalFeedback
import com.dreamquick.core.model.dream.JournalVector

class RoomRelationRepository(private val database: DreamDatabase) : RelationRepository {
    private val journal = database.journalDao()

    override suspend fun documents(): List<JournalDocument> = journal.documents().filter { it.body.isNotBlank() }

    override suspend fun vectors(model: String): List<JournalVector> = journal.vectors(model).map {
        JournalVector(it.dreamEntryId, it.fingerprint, it.start, it.end, it.bytes)
    }

    override suspend fun replaceVectors(id: String, model: String, values: List<JournalVector>) {
        require(model.isNotBlank())
        val rows = values.map { vector ->
            require(vector.id == id && vector.start >= 0 && vector.end > vector.start)
            require(vector.fingerprint.isNotBlank() && vector.fingerprint == values.first().fingerprint)
            require(vector.bytes.isNotEmpty())
            JournalVectorEntity(id, model, vector.fingerprint, vector.start, vector.end, vector.bytes)
        }
        database.withTransaction {
            // The user may have removed the dream while the model was computing.
            if (database.dreamEntryDao().getById(id) == null) return@withTransaction
            journal.deleteVectors(id)
            if (rows.isNotEmpty()) journal.insertVectors(rows)
        }
    }

    override suspend fun clearVectors() = journal.clearVectors()

    override suspend fun feedback(): List<JournalFeedback> = journal.feedback().map {
        JournalFeedback(it.leftId, it.rightId, it.decision)
    }

    override suspend fun setFeedback(leftId: String, rightId: String, decision: String?) {
        require(leftId != rightId)
        require(decision == null || decision == "link" || decision == "hide")
        val left = minOf(leftId, rightId)
        val right = maxOf(leftId, rightId)
        if (decision == null) {
            journal.deleteFeedback(left, right)
        } else {
            journal.setFeedback(JournalFeedbackEntity(left, right, decision))
        }
    }
}
