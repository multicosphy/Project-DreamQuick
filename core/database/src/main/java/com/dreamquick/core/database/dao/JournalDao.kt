package com.dreamquick.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.dreamquick.core.database.dao.projection.DreamEntrySummaryProjection
import com.dreamquick.core.database.entity.JournalDraftEntity
import com.dreamquick.core.database.entity.JournalFeedbackEntity
import com.dreamquick.core.database.entity.JournalVectorEntity
import com.dreamquick.core.model.dream.JournalDocument

// One definition of a readable body for journal previews, keyword matches and semantic offsets.
// Never search drafts, unaccepted candidate text, or earlier transcript versions.
private const val JOURNAL = """
    SELECT e.id, e.recorded_at, e.title_final, e.source_type, e.is_text_only, e.confirmed_tag_names,
        CASE
            WHEN length(trim(e.user_body)) > 0 THEN e.user_body
            WHEN length(trim(t.transcript_text_edited)) > 0 THEN t.transcript_text_edited
            WHEN length(trim(t.transcript_text_normalized)) > 0 THEN t.transcript_text_normalized
            ELSE coalesce(t.transcript_text, '')
        END AS body
    FROM dream_entry AS e
    LEFT JOIN dream_transcript AS t ON t.dream_entry_id = e.id AND t.version = (
        SELECT max(version) FROM dream_transcript WHERE dream_entry_id = e.id
    )
    WHERE e.deleted_at IS NULL
"""

@Dao
interface JournalDao {
    // instr() also handles Chinese substrings and literal '%' or '_' in search phrases.
    @Query(
        """
        SELECT j.id AS id, j.recorded_at AS recordedAt, j.title_final AS title,
            j.source_type AS sourceType, j.is_text_only AS isTextOnly,
            CASE WHEN :query = '' THEN substr(j.body, 1, 160)
                ELSE substr(j.body, max(1, instr(lower(j.body), lower(:query)) - 14), 160)
            END AS bodyPreview,
            coalesce(a.duration_ms, 0) AS durationMs,
            coalesce(a.source_audio_state, 'MissingUnexpectedly') AS sourceAudioState
        FROM ($JOURNAL) AS j
        LEFT JOIN dream_audio_asset AS a ON a.dream_entry_id = j.id
        WHERE :query = ''
            OR instr(lower(j.title_final), lower(:query)) > 0
            OR instr(lower(j.body), lower(:query)) > 0
            OR instr(lower(j.confirmed_tag_names), lower(:query)) > 0
        ORDER BY j.recorded_at DESC, j.id DESC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun search(query: String, limit: Int, offset: Int): List<DreamEntrySummaryProjection>

    @Query(
        """
        SELECT id, title_final AS title, body, recorded_at AS recordedAt
        FROM ($JOURNAL)
        WHERE length(trim(body)) > 0
        ORDER BY recorded_at DESC, id DESC
        """,
    )
    suspend fun documents(): List<JournalDocument>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDraft(draft: JournalDraftEntity)

    @Query("SELECT * FROM journal_draft WHERE draft_key = :key")
    suspend fun loadDraft(key: String): JournalDraftEntity?

    @Query("SELECT * FROM journal_draft WHERE dream_entry_id IS NULL ORDER BY updated_at DESC, draft_key DESC")
    suspend fun listNewDrafts(): List<JournalDraftEntity>

    @Query("DELETE FROM journal_draft WHERE draft_key = :key")
    suspend fun deleteDraft(key: String)

    @Query(
        """
        UPDATE journal_draft SET title = :title
        WHERE dream_entry_id = :id AND title = :oldTitle
        """,
    )
    suspend fun renameDraft(id: String, oldTitle: String, title: String)

    @Query("SELECT * FROM journal_vector WHERE model = :model ORDER BY dream_entry_id, start_offset")
    suspend fun vectors(model: String): List<JournalVectorEntity>

    @Insert
    suspend fun insertVectors(vectors: List<JournalVectorEntity>)

    @Query("DELETE FROM journal_vector WHERE dream_entry_id = :id")
    suspend fun deleteVectors(id: String)

    @Query("DELETE FROM journal_vector")
    suspend fun clearVectors()

    @Query("SELECT * FROM journal_feedback ORDER BY left_id, right_id")
    suspend fun feedback(): List<JournalFeedbackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setFeedback(feedback: JournalFeedbackEntity)

    @Query("DELETE FROM journal_feedback WHERE left_id = :left AND right_id = :right")
    suspend fun deleteFeedback(left: String, right: String)
}
