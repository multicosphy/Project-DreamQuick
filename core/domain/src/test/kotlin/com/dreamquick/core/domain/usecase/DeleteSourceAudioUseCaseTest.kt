package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.repository.AudioRepository
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.audio.SourceAudioState
import kotlin.test.Test
import kotlin.test.assertEquals

class DeleteSourceAudioUseCaseTest {
    @Test
    fun `returns the persisted user deletion state`() = kotlinx.coroutines.test.runTest {
        val repository = FakeAudioRepository(SourceAudioState.DeletedByUser)

        val result = DeleteSourceAudioUseCase(repository)("dream-1")

        assertEquals(SourceAudioState.DeletedByUser, result)
        assertEquals("dream-1", repository.deletedDreamEntryId)
    }

    @Test
    fun `preserves unexpected missing state`() = kotlinx.coroutines.test.runTest {
        val repository = FakeAudioRepository(SourceAudioState.MissingUnexpectedly)

        val result = DeleteSourceAudioUseCase(repository)("dream-2")

        assertEquals(SourceAudioState.MissingUnexpectedly, result)
    }

    @Test
    fun `returns available state when repository reports no deletion`() = kotlinx.coroutines.test.runTest {
        val repository = FakeAudioRepository(SourceAudioState.Available)

        val result = DeleteSourceAudioUseCase(repository)("dream-3")

        assertEquals(SourceAudioState.Available, result)
        assertEquals("dream-3", repository.deletedDreamEntryId)
    }
}

private class FakeAudioRepository(
    private val deleteResult: SourceAudioState,
) : AudioRepository {
    var deletedDreamEntryId: String? = null

    override suspend fun saveMainAudio(asset: DreamAudioAsset) = Unit

    override suspend fun getMainAudio(dreamEntryId: String): DreamAudioAsset? = null

    override suspend fun refreshSourceAudioState(dreamEntryId: String): SourceAudioState? = null

    override suspend fun deleteSourceAudio(dreamEntryId: String): SourceAudioState {
        deletedDreamEntryId = dreamEntryId
        return deleteResult
    }

    override suspend fun verifyAudioExists(dreamEntryId: String): Boolean = false
}
