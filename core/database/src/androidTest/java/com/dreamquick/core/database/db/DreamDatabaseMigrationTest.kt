package com.dreamquick.core.database.db

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DreamDatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        DreamDatabase::class.java,
    )

    @Test
    fun migrate6To7_preservesDreamTitleTranscriptAndDefaultsAudioState() {
        helper.createDatabase(TEST_DB, 6).apply {
            execSQL(
                """
                INSERT INTO dream_entry (
                    id, created_at, recorded_at, updated_at, source_type,
                    title_final, title_ai, summary_final, summary_ai,
                    review_status, ai_result_version, confirmed_tags_json,
                    processing_status, transcript_version, deleted_at
                ) VALUES (
                    'dream-1', 1, 2, 3, 'MANUAL',
                    '保留标题', 'AI标题', NULL, NULL,
                    'UNREVIEWED', 0, '[]', 'COMPLETED', 1, NULL
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO dream_audio_asset (
                    id, dream_entry_id, local_uri, file_format,
                    duration_ms, file_size_bytes, created_at
                ) VALUES ('asset-1', 'dream-1', '/tmp/dream.wav', 'wav', 1000, 10, 4)
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO dream_transcript (
                    id, dream_entry_id, version, transcript_text,
                    transcript_text_normalized, transcript_text_edited,
                    language_code, engine_type, engine_name, confidence_avg,
                    status, error_code, created_at
                ) VALUES (
                    'transcript-1', 'dream-1', 1, '原始文本',
                    '标准文本', '人工文本', 'zh-CN', 'LOCAL', 'test', NULL,
                    'SUCCESS', NULL, 5
                )
                """.trimIndent(),
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB,
            7,
            true,
            DreamDatabaseMigrations.MIGRATION_6_7,
        )

        migrated.query(
            "SELECT title_final FROM dream_entry WHERE id = 'dream-1'",
        ).use { cursor ->
            check(cursor.moveToFirst())
            assertEquals("保留标题", cursor.getString(0))
        }
        migrated.query(
            """
            SELECT transcript_text, transcript_text_normalized, transcript_text_edited
            FROM dream_transcript WHERE dream_entry_id = 'dream-1'
            """.trimIndent(),
        ).use { cursor ->
            check(cursor.moveToFirst())
            assertEquals("原始文本", cursor.getString(0))
            assertEquals("标准文本", cursor.getString(1))
            assertEquals("人工文本", cursor.getString(2))
        }
        migrated.query(
            "SELECT source_audio_state FROM dream_audio_asset WHERE dream_entry_id = 'dream-1'",
        ).use { cursor ->
            check(cursor.moveToFirst())
            assertEquals("Available", cursor.getString(0))
        }
        migrated.close()
    }

    @Test
    fun migrate7To8_addsNullableTranscriptSourceColumns() {
        helper.createDatabase(TEST_DB_7, 7).apply {
            execSQL(
                """
                INSERT INTO dream_entry (
                    id, created_at, recorded_at, updated_at, source_type,
                    title_final, title_ai, summary_final, summary_ai,
                    review_status, ai_result_version, confirmed_tags_json,
                    processing_status, transcript_version, deleted_at
                ) VALUES (
                    'dream-1', 1, 2, 3, 'MANUAL',
                    NULL, NULL, NULL, NULL,
                    'UNREVIEWED', 0, '[]', 'COMPLETED', 0, NULL
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO dream_ai_result (
                    id, dream_entry_id, version, title_candidate, summary_candidate,
                    emotion_candidates_json, character_candidates_json,
                    scene_candidates_json, motif_candidates_json,
                    model_type, model_name, status, error_code, created_at
                ) VALUES (
                    'ai-1', 'dream-1', 1, '标题', '摘要',
                    '[]', '[]', '[]', '[]',
                    'rule', 'test', 'PARTIAL', NULL, 10
                )
                """.trimIndent(),
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB_7,
            8,
            true,
            DreamDatabaseMigrations.MIGRATION_7_8,
        )

        migrated.query(
            "SELECT title_candidate, source_transcript_version, source_transcript_hash " +
                "FROM dream_ai_result WHERE id = 'ai-1'",
        ).use { cursor ->
            check(cursor.moveToFirst())
            assertEquals("标题", cursor.getString(0))
            check(cursor.isNull(1))
            check(cursor.isNull(2))
        }
        migrated.close()
    }

    @Test
    fun migrate8To9_addsReflectionJsonWithoutChangingExistingResults() {
        helper.createDatabase(TEST_DB_8, 8).apply {
            execSQL(
                """
                INSERT INTO dream_entry (
                    id, created_at, recorded_at, updated_at, source_type,
                    title_final, title_ai, summary_final, summary_ai,
                    review_status, ai_result_version, confirmed_tags_json,
                    processing_status, transcript_version, deleted_at
                ) VALUES (
                    'dream-2', 1, 2, 3, 'MANUAL',
                    NULL, NULL, NULL, NULL,
                    'UNREVIEWED', 0, '[]', 'COMPLETED', 0, NULL
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO dream_ai_result (
                    id, dream_entry_id, version, title_candidate, summary_candidate,
                    emotion_candidates_json, character_candidates_json,
                    scene_candidates_json, motif_candidates_json,
                    model_type, model_name, status, error_code, created_at,
                    source_transcript_version, source_transcript_hash
                ) VALUES (
                    'ai-2', 'dream-2', 1, '标题', '摘要',
                    '[]', '[]', '[]', '[]',
                    'rule', 'test', 'PARTIAL', NULL, 10, 1, 'hash'
                )
                """.trimIndent(),
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB_8,
            9,
            true,
            DreamDatabaseMigrations.MIGRATION_8_9,
        )

        migrated.query(
            "SELECT source_transcript_version, source_transcript_hash, reflection_json " +
                "FROM dream_ai_result WHERE id = 'ai-2'",
        ).use { cursor ->
            check(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
            assertEquals("hash", cursor.getString(1))
            assertEquals("{}", cursor.getString(2))
        }
        migrated.close()
    }

    @Test
    fun migrate9To10_keepsLastHumanEditAfterRerecognitionAndIndexesOnlyTagNames() {
        helper.createDatabase(TEST_DB_9, 9).apply {
            execSQL(
                """
                INSERT INTO dream_entry (
                    id, created_at, recorded_at, updated_at, source_type, review_status,
                    ai_result_version, confirmed_tags_json, processing_status, transcript_version
                ) VALUES ('entry', 1, 2, 3, 'MANUAL', 'CONFIRMED', 0,
                    '[{"value":"车站","type":"scene","confirmed":true},{"value":"Rain","type":"motif","confirmed":true}]',
                    'COMPLETED', 2)
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO dream_transcript (
                    id, dream_entry_id, version, transcript_text, transcript_text_normalized,
                    transcript_text_edited, language_code, engine_type, engine_name, status, created_at
                ) VALUES
                    ('first', 'entry', 1, 'raw', 'processed', '最后一次校对', 'zh-CN', 'local', 'test', 'SUCCESS', 4),
                    ('next', 'entry', 2, 'second', 'new', NULL, 'zh-CN', 'local', 'test', 'SUCCESS', 5)
                """.trimIndent(),
            )
            execSQL(
                """INSERT INTO dream_entry (id, created_at, recorded_at, updated_at, source_type, review_status,
                    ai_result_version, confirmed_tags_json, processing_status, transcript_version)
                    VALUES ('damaged', 1, 2, 3, 'MANUAL', 'CONFIRMED', 0, '[{}]', 'COMPLETED', 0)""",
            )
            close()
        }
        helper.runMigrationsAndValidate(TEST_DB_9, 10, true, DreamDatabaseMigrations.MIGRATION_9_10).use { db ->
            db.query("SELECT confirmed_tags_json, confirmed_tag_names FROM dream_entry WHERE id = 'damaged'").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals("[{}]", cursor.getString(0))
                assertEquals("", cursor.getString(1))
            }
            db.query("SELECT user_body, confirmed_tag_names, is_text_only FROM dream_entry WHERE id = 'entry'").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals("最后一次校对", cursor.getString(0))
                assertEquals("车站\nRain", cursor.getString(1))
                assertEquals(0, cursor.getInt(2))
            }
            db.query("SELECT count(*) FROM dream_transcript").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals(2, cursor.getInt(0))
            }
        }
    }

    @Test
    fun migrate6To10_runsTheCompleteCurrentChainAndPreservesCoreRecordData() {
        helper.createDatabase(TEST_DB_CHAIN, 6).apply {
            execSQL(
                """
                INSERT INTO dream_entry (
                    id, created_at, recorded_at, updated_at, source_type,
                    title_final, title_ai, summary_final, summary_ai,
                    review_status, ai_result_version, confirmed_tags_json,
                    processing_status, transcript_version, deleted_at
                ) VALUES (
                    'dream-chain', 1, 2, 3, 'MANUAL',
                    '链路标题', 'AI标题', NULL, NULL,
                    'UNREVIEWED', 0, '[]', 'COMPLETED', 2, NULL
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO dream_audio_asset (
                    id, dream_entry_id, local_uri, file_format,
                    duration_ms, file_size_bytes, created_at
                ) VALUES ('asset-chain', 'dream-chain', '/tmp/dream.m4a', 'm4a', 1200, 20, 4)
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO dream_transcript (
                    id, dream_entry_id, version, transcript_text,
                    transcript_text_normalized, transcript_text_edited,
                    language_code, engine_type, engine_name, confidence_avg,
                    status, error_code, created_at
                ) VALUES (
                    'transcript-chain', 'dream-chain', 2, '原始链路文本',
                    '整理链路文本', '编辑链路文本', 'zh-CN', 'LOCAL', 'test', NULL,
                    'SUCCESS', NULL, 5
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO dream_ai_result (
                    id, dream_entry_id, version, title_candidate, summary_candidate,
                    emotion_candidates_json, character_candidates_json,
                    scene_candidates_json, motif_candidates_json,
                    model_type, model_name, status, error_code, created_at
                ) VALUES (
                    'ai-chain', 'dream-chain', 1, '链路标题候选', '链路摘要',
                    '[]', '[]', '[]', '[]',
                    'rule', 'test', 'PARTIAL', NULL, 6
                )
                """.trimIndent(),
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB_CHAIN,
            10,
            true,
            DreamDatabaseMigrations.MIGRATION_6_7,
            DreamDatabaseMigrations.MIGRATION_7_8,
            DreamDatabaseMigrations.MIGRATION_8_9,
            DreamDatabaseMigrations.MIGRATION_9_10,
        )

        migrated.query(
            """
            SELECT title_final, title_ai, transcript_version, user_body, is_text_only
            FROM dream_entry WHERE id = 'dream-chain'
            """.trimIndent(),
        ).use { cursor ->
            check(cursor.moveToFirst())
            assertEquals("链路标题", cursor.getString(0))
            assertEquals("AI标题", cursor.getString(1))
            assertEquals(2, cursor.getInt(2))
            assertEquals("编辑链路文本", cursor.getString(3))
            assertEquals(0, cursor.getInt(4))
        }
        migrated.query(
            """
            SELECT transcript_text, transcript_text_normalized, transcript_text_edited
            FROM dream_transcript WHERE dream_entry_id = 'dream-chain'
            """.trimIndent(),
        ).use { cursor ->
            check(cursor.moveToFirst())
            assertEquals("原始链路文本", cursor.getString(0))
            assertEquals("整理链路文本", cursor.getString(1))
            assertEquals("编辑链路文本", cursor.getString(2))
        }
        migrated.query(
            """
            SELECT source_audio_state
            FROM dream_audio_asset WHERE dream_entry_id = 'dream-chain'
            """.trimIndent(),
        ).use { cursor ->
            check(cursor.moveToFirst())
            assertEquals("Available", cursor.getString(0))
        }
        migrated.query(
            """
            SELECT source_transcript_version, source_transcript_hash, reflection_json
            FROM dream_ai_result WHERE dream_entry_id = 'dream-chain'
            """.trimIndent(),
        ).use { cursor ->
            check(cursor.moveToFirst())
            check(cursor.isNull(0))
            check(cursor.isNull(1))
            assertEquals("{}", cursor.getString(2))
        }
        migrated.close()
    }

    private companion object {
        const val TEST_DB = "dream-database-migration-test"
        const val TEST_DB_7 = "dream-database-migration-test-7-8"
        const val TEST_DB_8 = "dream-database-migration-test-8-9"
        const val TEST_DB_9 = "dream-database-migration-test-9-10"
        const val TEST_DB_CHAIN = "dream-database-migration-test-6-10"
    }
}
