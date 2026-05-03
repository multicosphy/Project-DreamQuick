package com.dreamquick.core.database.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.dreamquick.core.database.dao.AiResultDao
import com.dreamquick.core.database.dao.DreamAudioAssetDao
import com.dreamquick.core.database.dao.DreamEntryDao
import com.dreamquick.core.database.dao.DreamTranscriptDao
import com.dreamquick.core.database.dao.ProcessingJobDao
import com.dreamquick.core.database.dao.UserLexiconItemDao
import com.dreamquick.core.database.entity.DreamAiResultEntity
import com.dreamquick.core.database.entity.DreamAudioAssetEntity
import com.dreamquick.core.database.entity.DreamEntryEntity
import com.dreamquick.core.database.entity.DreamTranscriptEntity
import com.dreamquick.core.database.entity.ProcessingJobEntity
import com.dreamquick.core.database.entity.UserLexiconItemEntity

@Database(
    entities = [
        DreamEntryEntity::class,
        DreamAudioAssetEntity::class,
        DreamTranscriptEntity::class,
        ProcessingJobEntity::class,
        DreamAiResultEntity::class,
        UserLexiconItemEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class DreamDatabase : RoomDatabase() {
    abstract fun dreamEntryDao(): DreamEntryDao

    abstract fun dreamAudioAssetDao(): DreamAudioAssetDao

    abstract fun dreamTranscriptDao(): DreamTranscriptDao

    abstract fun processingJobDao(): ProcessingJobDao

    abstract fun aiResultDao(): AiResultDao

    abstract fun userLexiconItemDao(): UserLexiconItemDao
}
