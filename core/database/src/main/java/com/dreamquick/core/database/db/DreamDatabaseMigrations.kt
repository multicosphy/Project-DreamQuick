package com.dreamquick.core.database.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
}
