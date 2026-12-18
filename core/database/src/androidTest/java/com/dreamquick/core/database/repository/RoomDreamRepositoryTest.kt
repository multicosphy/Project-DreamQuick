package com.dreamquick.core.database.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dreamquick.core.database.db.DreamDatabase
import com.dreamquick.core.database.entity.DreamAudioAssetEntity
import com.dreamquick.core.database.entity.DreamEntryEntity
import com.dreamquick.core.model.audio.SourceAudioState
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomDreamRepositoryTest {
    @Test
    fun deleteDream_rollsBackAudioStateWhenFileDeletionFails() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val blockedDirectory = File(
            context.cacheDir,
            "dream-delete-blocked-${UUID.randomUUID()}",
        ).apply {
            mkdirs()
            File(this, "keep.txt").writeText("keep")
        }

        try {
            database.dreamEntryDao().insert(
                DreamEntryEntity(
                    id = "dream-1",
                    createdAt = 1L,
                    recordedAt = 2L,
                    updatedAt = 3L,
                    sourceType = "MANUAL",
                    titleFinal = "保留标题",
                    titleAi = null,
                    summaryFinal = null,
                    summaryAi = null,
                    reviewStatus = "UNREVIEWED",
                    aiResultVersion = 0,
                    confirmedTagsJson = "[]",
                    processingStatus = "COMPLETED",
                    transcriptVersion = 1,
                    deletedAt = null,
                ),
            )
            database.dreamAudioAssetDao().insert(
                DreamAudioAssetEntity(
                    id = "asset-1",
                    dreamEntryId = "dream-1",
                    localUri = blockedDirectory.absolutePath,
                    fileFormat = "m4a",
                    durationMs = 1_000L,
                    fileSizeBytes = 10L,
                    createdAt = 4L,
                    sourceAudioState = SourceAudioState.Available.name,
                ),
            )

            val repository = RoomDreamRepository(
                database = database,
                dreamEntryDao = database.dreamEntryDao(),
                dreamAudioAssetDao = database.dreamAudioAssetDao(),
            )
            val failure = runCatching { repository.deleteDream("dream-1") }.exceptionOrNull()

            assertNotNull(failure)
            assertEquals(
                SourceAudioState.Available.name,
                database.dreamAudioAssetDao().getMainAudio("dream-1")?.sourceAudioState,
            )
            assertNotNull(database.dreamEntryDao().getById("dream-1"))
            assertTrue(blockedDirectory.exists())
        } finally {
            database.close()
            blockedDirectory.deleteRecursively()
        }
    }
}
