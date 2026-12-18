package com.dreamquick.core.database.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.dreamquick.core.database.mapper.searchableTagNames
import com.dreamquick.core.database.mapper.toAiCandidateTags

object DreamDatabaseMigrations {
    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `user_lexicon_item` (
                    `id` TEXT NOT NULL,
                    `phrase` TEXT NOT NULL,
                    `normalized_phrase` TEXT NOT NULL,
                    `aliases_text` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `enabled` INTEGER NOT NULL,
                    `weight` REAL NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_user_lexicon_item_normalized_phrase`
                ON `user_lexicon_item` (`normalized_phrase`)
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_user_lexicon_item_enabled`
                ON `user_lexicon_item` (`enabled`)
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_user_lexicon_item_updated_at`
                ON `user_lexicon_item` (`updated_at`)
                """.trimIndent(),
            )
        }
    }

    val MIGRATION_5_6: Migration = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                ALTER TABLE `dream_transcript`
                ADD COLUMN `transcript_text_edited` TEXT
                """.trimIndent(),
            )
        }
    }

    val MIGRATION_6_7: Migration = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                ALTER TABLE `dream_audio_asset`
                ADD COLUMN `source_audio_state` TEXT NOT NULL DEFAULT 'Available'
                """.trimIndent(),
            )
        }
    }

    val MIGRATION_7_8: Migration = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                ALTER TABLE `dream_ai_result`
                ADD COLUMN `source_transcript_version` INTEGER
                """.trimIndent(),
            )
            db.execSQL(
                """
                ALTER TABLE `dream_ai_result`
                ADD COLUMN `source_transcript_hash` TEXT
                """.trimIndent(),
            )
        }
    }

    val MIGRATION_8_9: Migration = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                ALTER TABLE `dream_ai_result`
                ADD COLUMN `reflection_json` TEXT NOT NULL DEFAULT '{}'
                """.trimIndent(),
            )
        }
    }

    val MIGRATION_9_10: Migration = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE dream_entry ADD COLUMN user_body TEXT")
            db.execSQL("ALTER TABLE dream_entry ADD COLUMN is_text_only INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE dream_entry ADD COLUMN confirmed_tag_names TEXT NOT NULL DEFAULT ''")
            db.execSQL(
                "CREATE INDEX index_dream_entry_deleted_at_recorded_at_id " +
                    "ON dream_entry(deleted_at, recorded_at, id)",
            )
            // Carry the most recent human revision across later recognition attempts.
            // All versioned machine text and old edits remain untouched.
            db.execSQL(
                """
                UPDATE dream_entry SET user_body = (
                    SELECT t.transcript_text_edited FROM dream_transcript AS t
                    WHERE t.dream_entry_id = dream_entry.id
                        AND length(trim(t.transcript_text_edited)) > 0
                    ORDER BY t.version DESC LIMIT 1
                )
                """.trimIndent(),
            )
            // Older Android SQLite builds do not necessarily expose json_each().
            val names = db.query(
                "SELECT id, confirmed_tags_json FROM dream_entry WHERE confirmed_tags_json NOT IN ('', '[]')",
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        // An unreadable legacy tag list must not roll back the whole journal.
                        // Preserve its original JSON and leave the derived search field empty.
                        try {
                            val tags = cursor.getString(1).toAiCandidateTags()
                            add(cursor.getString(0) to tags.searchableTagNames())
                        } catch (_: org.json.JSONException) {
                            android.util.Log.w("JournalUpgrade", "A legacy tag list could not be indexed")
                        }
                    }
                }
            }
            for ((id, value) in names) {
                db.execSQL("UPDATE dream_entry SET confirmed_tag_names = ? WHERE id = ?", arrayOf(value, id))
            }
            db.execSQL(
                """
                CREATE TABLE journal_draft (
                    draft_key TEXT NOT NULL PRIMARY KEY,
                    dream_entry_id TEXT,
                    title TEXT NOT NULL,
                    body TEXT NOT NULL,
                    updated_at INTEGER NOT NULL,
                    FOREIGN KEY(dream_entry_id) REFERENCES dream_entry(id) ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE UNIQUE INDEX index_journal_draft_dream_entry_id ON journal_draft(dream_entry_id)",
            )
            db.execSQL(
                """
                CREATE TABLE journal_vector (
                    dream_entry_id TEXT NOT NULL,
                    model TEXT NOT NULL,
                    fingerprint TEXT NOT NULL,
                    start_offset INTEGER NOT NULL,
                    end_offset INTEGER NOT NULL,
                    bytes BLOB NOT NULL,
                    PRIMARY KEY(dream_entry_id, start_offset, end_offset),
                    FOREIGN KEY(dream_entry_id) REFERENCES dream_entry(id) ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE journal_feedback (
                    left_id TEXT NOT NULL,
                    right_id TEXT NOT NULL,
                    decision TEXT NOT NULL,
                    PRIMARY KEY(left_id, right_id),
                    FOREIGN KEY(left_id) REFERENCES dream_entry(id) ON DELETE CASCADE,
                    FOREIGN KEY(right_id) REFERENCES dream_entry(id) ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX index_journal_feedback_right_id ON journal_feedback(right_id)")
        }
    }
}
