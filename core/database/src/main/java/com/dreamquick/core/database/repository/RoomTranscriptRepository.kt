package com.dreamquick.core.database.repository

import com.dreamquick.core.database.dao.DreamTranscriptDao
import com.dreamquick.core.database.mapper.toEntity
import com.dreamquick.core.database.mapper.toModel
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.model.transcript.TranscriptData

class RoomTranscriptRepository(
    private val dreamTranscriptDao: DreamTranscriptDao,
) : TranscriptRepository {
    override suspend fun saveTranscript(
        dreamEntryId: String,
        transcriptData: TranscriptData,
    ) {
        check(transcriptData.dreamEntryId == dreamEntryId) {
            "Transcript dreamEntryId does not match save target."
        }
        dreamTranscriptDao.insert(transcriptData.toEntity())
    }

    override suspend fun updateEditedText(
        transcriptId: String,
        editedText: String?,
    ) {
        dreamTranscriptDao.updateEditedText(
            transcriptId = transcriptId,
            editedText = editedText,
        )
    }

    override suspend fun getLatest(dreamEntryId: String): TranscriptData? {
        return dreamTranscriptDao.getLatest(dreamEntryId)?.toModel()
    }

    override suspend fun getVersion(
        dreamEntryId: String,
        version: Int,
    ): TranscriptData? {
        return dreamTranscriptDao.getVersion(dreamEntryId, version)?.toModel()
    }

    override suspend fun listVersions(dreamEntryId: String): List<TranscriptData> {
        return dreamTranscriptDao.listVersions(dreamEntryId).map { it.toModel() }
    }

    override suspend fun getNextVersion(dreamEntryId: String): Int {
        return dreamTranscriptDao.getMaxVersion(dreamEntryId) + 1
    }
}
