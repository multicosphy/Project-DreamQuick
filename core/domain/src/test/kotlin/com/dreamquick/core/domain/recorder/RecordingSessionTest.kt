package com.dreamquick.core.domain.recorder

import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.usecase.GetPendingRecordingsUseCase
import com.dreamquick.core.domain.usecase.RetryPendingRecordingUseCase
import com.dreamquick.core.domain.usecase.StartRecordingUseCase
import com.dreamquick.core.domain.usecase.StopRecordingUseCase
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.audio.PendingRecordingRecovery
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class RecordingSessionTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun interruptedRecordingCanBeRetainedWithoutBlockingNextRecordingOrCreatingADream() = runTest {
        val f = fixture()
        f.store.save(PendingRecordingRecovery(
            "interrupted", 1L, 1L, com.dreamquick.core.model.dream.DreamSourceType.MANUAL,
            DreamAudioAsset("audio", "interrupted", f.recorder.file.absolutePath, "m4a", 0L, 0L, 1L),
            finalized = false,
        ))
        f.session.refreshPendingRecordings()
        assertFalse(f.session.state.value.pendingRecoveryCanSave)
        assertTrue(f.session.state.value.canStart)
        f.store.failArchive = true
        f.session.retainInterruptedRecording()
        assertTrue(f.session.state.value.canStart)
        assertNotNull(f.session.state.value.errorMessage)
        assertEquals("interrupted", f.session.state.value.pendingRecoveryId)
        assertTrue(f.recorder.file.exists())
        assertEquals(1, f.store.items.size)
        f.store.failArchive = false
        f.session.refreshPendingRecordings()
        f.session.retainInterruptedRecording()
        f.session.retainInterruptedRecording()
        assertTrue(f.session.state.value.canStart)
        assertTrue(f.recorder.file.exists())
        assertTrue(f.repository.entries.isEmpty())
        assertEquals(0, f.session.state.value.saveCompletedEventId)
    }

    @Test fun cancellationDuringIndexFailureStillPublishesPendingRecovery() = runTest {
        val f = fixture()
        f.session.refreshPendingRecordings()
        val id = f.session.requestStart()!!
        f.session.start(id)
        f.store.failWrites = true
        lateinit var saving: kotlinx.coroutines.Job
        f.store.onSave = { saving.cancel() }
        saving = launch { f.session.stopAndSave(id) }
        saving.join()
        assertTrue(f.recorder.file.exists())
        assertNotNull(f.session.state.value.pendingRecoveryId)
        assertTrue(f.session.state.value.canStart)
        assertEquals(0, f.recorder.cancelCount)
    }

    @Test fun completionIndexWriteFailureDoesNotBlockNewTakesOrStopAudioTwice() = runTest {
        val f = fixture()
        f.session.refreshPendingRecordings()
        f.session.start(f.session.requestStart()!!)
        f.store.failWrites = true
        f.session.stopAndSave(f.session.state.value.sessionId)
        val id = f.session.state.value.pendingRecoveryId
        assertNotNull(id)
        assertTrue(f.recorder.file.exists())
        assertTrue(f.repository.entries.isEmpty())
        assertTrue(f.session.state.value.canStart)
        val recreated = f.newSession()
        recreated.refreshPendingRecordings()
        recreated.retryPendingRecording()
        assertEquals(id, recreated.state.value.pendingRecoveryId)
        assertTrue(recreated.state.value.canStart)
        assertTrue(f.repository.entries.isEmpty())
        assertTrue(recreated.state.value.errorMessage!!.contains("完成信息未写入"))
        f.store.failWrites = false
        recreated.retryPendingRecording()
        assertEquals(1, f.recorder.stopCount)
        assertEquals(setOf(id), f.repository.entries.keys)
        assertTrue(f.store.items.isEmpty())
        assertEquals(id, recreated.state.value.savedDreamEntryId)
    }

    @Test fun remainingRecoveryReadFailureOrCancellationKeepsNewRecordingBlocked() = runTest {
        for (cancelRead in listOf(false, true)) {
            val f = fixture()
            for (id in listOf("a", "b")) {
                f.store.save(PendingRecordingRecovery(
                    id, 1L, 1L, com.dreamquick.core.model.dream.DreamSourceType.MANUAL,
                    DreamAudioAsset("audio-$id", id, f.recorder.file.absolutePath, "m4a", 1L, 1L, 1L),
                ))
            }
            f.session.refreshPendingRecordings()
            f.store.failReads = !cancelRead
            f.store.cancelReads = cancelRead
            runCatching { f.session.retryPendingRecording() }
            f.session.consumeSavedEvent(f.session.state.value.saveCompletedEventId)
            assertEquals(1, f.store.items.size)
            assertFalse(f.session.state.value.recoveryChecked)
            assertNull(f.session.requestStart())
            f.store.failReads = false
            f.store.cancelReads = false
            f.session.refreshPendingRecordings()
            assertTrue(f.session.state.value.recoveryChecked)
            assertNotNull(f.session.state.value.pendingRecoveryId)
            assertNotNull(f.session.requestStart())
        }
    }

    @Test fun recreatedProcessUsesANewMonotonicSessionToken() = runTest {
        val f = fixture()
        f.session.refreshPendingRecordings()
        val oldId = f.session.requestStart()!!
        f.clock += 10L
        val recreated = f.newSession()
        recreated.refreshPendingRecordings()
        assertNotEquals(oldId, recreated.requestStart())
    }

    @Test fun newSaveKeepsEarlierPendingRecordAndNextTakeInvalidatesOldFeedback() = runTest {
        val f = fixture()
        val older = PendingRecordingRecovery(
            "older", 1L, 1L, com.dreamquick.core.model.dream.DreamSourceType.MANUAL,
            DreamAudioAsset("older-audio", "older", temp.newFile().absolutePath, "m4a", 100L, 12L, 1L),
        )
        f.store.save(older)
        f.session.refreshPendingRecordings()
        val first = f.session.requestStart()!!
        f.session.start(first)
        f.session.stopAndSave(first)
        val saved = f.session.state.value
        assertEquals("older", saved.pendingRecoveryId)
        assertEquals(1, saved.pendingRecoveryCount)
        assertEquals("dream-1", saved.savedDreamEntryId)
        assertTrue(saved.saveCompletedEventId > 0)
        assertNotNull(f.session.requestStart())
        assertFalse(f.session.consumeSavedEvent(saved.saveCompletedEventId))
        assertNull(f.session.state.value.savedDreamEntryId)
        assertEquals(older, f.store.get("older"))
    }

    @Test fun duplicateCommandsSaveExactlyOnceAndEventIsConsumedOnce() = runTest {
        val f = fixture()
        f.session.refreshPendingRecordings()
        val id = f.session.requestStart()!!
        assertNull(f.session.requestStart())
        f.session.start(id)
        f.session.start(id)
        f.repository.saveGate = CompletableDeferred()
        val saving = launch { f.session.stopAndSave(id) }
        runCurrent()
        f.session.stopAndSave(id)
        f.session.discard(id)
        assertEquals(RecordingPhase.SAVING, f.session.state.value.phase)
        f.repository.saveGate!!.complete(Unit)
        saving.join()
        assertEquals(1, f.recorder.startCount)
        assertEquals(1, f.recorder.stopCount)
        assertEquals(0, f.recorder.cancelCount)
        assertEquals(1, f.repository.entries.size)
        val event = f.session.state.value.saveCompletedEventId
        assertTrue(f.session.consumeSavedEvent(event))
        assertFalse(f.session.consumeSavedEvent(event))
    }

    @Test fun meterIsOnlyPolledWhileTheForegroundServiceIsRecording() = runTest {
        val fixture = fixture()
        val session = fixture.session
        session.refreshPendingRecordings()
        assertNull(session.readPeakAmplitude())
        val id = session.requestStart()!!
        assertNull(session.readPeakAmplitude())
        session.start(id)
        assertEquals(951, session.readPeakAmplitude())
        session.stopAndSave(id)
        assertNull(session.readPeakAmplitude())
        assertEquals(1, fixture.recorder.meterReads)
    }

    @Test fun serviceStartRejectionAndRecorderFailureAllowRetry() = runTest {
        val f = fixture()
        f.session.refreshPendingRecordings()
        val id = f.session.requestStart()!!
        f.session.rejectStart(id, "permission denied")
        assertTrue(f.session.state.value.canStart)
        assertEquals(0, f.recorder.startCount)
        f.recorder.failStart = true
        f.session.start(f.session.requestStart()!!)
        assertTrue(f.session.state.value.canStart)
        assertNotNull(f.session.state.value.errorMessage)
    }

    @Test fun clearingObserversAndRefreshingDoesNotStopRecording() = runTest {
        val f = fixture()
        f.session.refreshPendingRecordings()
        f.session.start(f.session.requestStart()!!)
        f.clock = 5_000L
        f.session.refreshPendingRecordings()
        assertEquals(RecordingPhase.RECORDING, f.session.state.value.phase)
        assertEquals(4_000L, f.session.elapsedDurationMs())
        assertEquals(0, f.recorder.cancelCount)
    }

    @Test fun savingFailureRetainsAudioAndCanRecoverAfterSessionRecreation() = runTest {
        val f = fixture()
        f.session.refreshPendingRecordings()
        f.session.start(f.session.requestStart()!!)
        f.repository.failSaves = true
        f.session.stopAndSave(f.session.state.value.sessionId)
        assertTrue(f.recorder.file.exists())
        assertNotNull(f.session.state.value.pendingRecoveryId)
        assertTrue(f.session.state.value.canStart)
        val recreated = f.newSession()
        recreated.refreshPendingRecordings()
        assertEquals(f.session.state.value.pendingRecoveryId, recreated.state.value.pendingRecoveryId)
        f.repository.failSaves = false
        recreated.retryPendingRecording()
        assertEquals(1, f.repository.entries.size)
        assertTrue(f.store.items.isEmpty())
        assertNotNull(recreated.state.value.savedDreamEntryId)
    }

    @Test fun cancellingSaveRetainsRecoveryWithoutDiscardingCompletedAudio() = runTest {
        val f = fixture()
        f.session.refreshPendingRecordings()
        val id = f.session.requestStart()!!
        f.session.start(id)
        f.repository.saveGate = CompletableDeferred()
        val saving = launch { f.session.stopAndSave(id) }
        runCurrent()
        saving.cancelAndJoin()
        f.session.serviceDestroyed(id)
        assertEquals(0, f.recorder.cancelCount)
        assertTrue(f.recorder.file.exists())
        assertEquals(1, f.store.items.size)
        assertNotNull(f.session.state.value.pendingRecoveryId)
        assertEquals(RecordingPhase.IDLE, f.session.state.value.phase)
    }

    @Test fun discardAndServiceDestructionReleaseActiveRecorderOnce() = runTest {
        val f = fixture()
        f.session.refreshPendingRecordings()
        val id = f.session.requestStart()!!
        f.session.start(id)
        f.session.discard(id)
        f.session.serviceDestroyed(id)
        assertEquals(1, f.recorder.cancelCount)
        assertEquals(0, f.recorder.stopCount)
        assertTrue(f.repository.entries.isEmpty())
        val next = f.session.requestStart()!!
        f.session.start(next)
        f.session.serviceDestroyed(next)
        f.session.serviceDestroyed(next)
        assertEquals(1, f.recorder.cancelCount)
        assertEquals(1, f.recorder.interruptCount)
        assertTrue(f.recorder.file.exists())
        assertFalse(f.session.state.value.recoveryChecked)
        assertNotNull(f.session.state.value.errorMessage)
    }

    @Test fun staleStopDiscardAndDestroyCannotAffectNextSession() = runTest {
        val f = fixture()
        f.session.refreshPendingRecordings()
        val first = f.session.requestStart()!!
        f.session.start(first)
        f.session.stopAndSave(first)
        f.session.consumeSavedEvent(f.session.state.value.saveCompletedEventId)
        val second = f.session.requestStart()!!
        f.session.start(second)
        f.session.stopAndSave(first)
        f.session.discard(first)
        f.session.serviceDestroyed(first)
        assertEquals(second, f.session.state.value.sessionId)
        assertEquals(RecordingPhase.RECORDING, f.session.state.value.phase)
        assertEquals(1, f.recorder.stopCount)
        assertEquals(0, f.recorder.cancelCount)
    }

    @Test fun recoveryReadFailureBlocksStartUntilExplicitRetrySucceeds() = runTest {
        val f = fixture()
        f.store.failReads = true
        f.session.refreshPendingRecordings()
        assertFalse(f.session.state.value.recoveryChecked)
        assertNull(f.session.requestStart())
        f.store.failReads = false
        f.session.refreshPendingRecordings()
        assertNotNull(f.session.requestStart())
    }

    private fun TestScope.fixture(): SessionFixture = SessionFixture(
        recorder = SessionRecorder(temp.newFile()), dispatcher = StandardTestDispatcher(testScheduler),
    )
}

private class SessionFixture(val recorder: SessionRecorder, val dispatcher: kotlinx.coroutines.CoroutineDispatcher) {
    val repository = SessionRepository()
    val store = SessionRecoveryStore()
    var clock = 1_000L
    val session = newSession()
    fun newSession() = RecordingSession(
        StartRecordingUseCase(recorder),
        StopRecordingUseCase(repository, recorder, store, dispatcher),
        RetryPendingRecordingUseCase(repository, store, dispatcher),
        GetPendingRecordingsUseCase(store, dispatcher),
        elapsedRealtime = { clock },
    )
}

private class SessionRecorder(val file: File) : AudioRecorder {
    var startCount = 0
    var stopCount = 0
    var cancelCount = 0
    var interruptCount = 0
    var meterReads = 0
    var failStart = false
    private var active = false
    override suspend fun readPeakAmplitude(): Int {
        check(active)
        meterReads++
        return 951
    }
    override suspend fun start(): Long {
        startCount++
        check(!failStart) { "microphone unavailable" }
        check(!active)
        active = true
        file.writeText("audio")
        return 1L
    }
    override suspend fun stop(): DreamAudioAsset {
        val dreamEntryId = "dream-$startCount"
        check(active)
        active = false
        stopCount++
        return DreamAudioAsset("audio-$dreamEntryId", dreamEntryId, file.absolutePath, "m4a", 1000L, file.length(), 1L)
    }
    override fun cancel() {
        if (!active) return
        active = false
        cancelCount++
        file.delete()
    }
    override fun interrupt() {
        if (!active) return
        active = false
        interruptCount++
    }
}

private class SessionRecoveryStore : RecordingRecoveryStore {
    val items = linkedMapOf<String, PendingRecordingRecovery>()
    var failReads = false
    var cancelReads = false
    var failWrites = false
    var failArchive = false
    var onSave: (() -> Unit)? = null
    override fun save(recovery: PendingRecordingRecovery) {
        items[recovery.dreamEntryId] = recovery
        onSave?.invoke()
        if (failWrites) throw RecordingRecoveryIndexWriteException(java.io.IOException("index full"))
    }
    override fun get(dreamEntryId: String) = items[dreamEntryId]
    override fun getAll(): List<PendingRecordingRecovery> {
        if (cancelReads) throw kotlinx.coroutines.CancellationException("read cancelled")
        check(!failReads)
        return items.values.toList()
    }
    override fun remove(dreamEntryId: String) { items.remove(dreamEntryId) }
    override fun archive(dreamEntryId: String) { check(!failArchive); remove(dreamEntryId) }
}

private class SessionRepository : DreamRepository {
    val entries = linkedMapOf<String, DreamEntry>()
    var failSaves = false
    var saveGate: CompletableDeferred<Unit>? = null
    override suspend fun saveRecordedDream(entry: DreamEntry, audioAsset: DreamAudioAsset) {
        saveGate?.await()
        check(!failSaves) { "database unavailable" }
        entries[entry.id] = entry
    }
    override suspend fun getById(id: String) = entries[id]
    override suspend fun getRecent(limit: Int): List<DreamEntrySummary> = emptyList()
    override suspend fun deleteDream(dreamEntryId: String) = Unit
    override suspend fun updateTitleFinal(dreamEntryId: String, titleFinal: String?) = Unit
    override suspend fun updateProcessingState(dreamEntryId: String, processingStatus: ProcessingStatus) = Unit
    override suspend fun setTranscriptVersion(dreamEntryId: String, version: Int) = Unit
    override suspend fun updateAiSnapshot(dreamEntryId: String, titleAi: String?, summaryAi: String?, aiResultVersion: Int) = Unit
    override suspend fun updateFinalReview(dreamEntryId: String, titleFinal: String?, summaryFinal: String?, confirmedTags: List<AiCandidateTag>, reviewStatus: ReviewStatus) = Unit
    override suspend fun updateReviewStatus(dreamEntryId: String, reviewStatus: ReviewStatus) = Unit
}
