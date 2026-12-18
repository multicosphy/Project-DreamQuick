package com.dreamquick.feature.record

import androidx.lifecycle.ViewModelStore
import com.dreamquick.core.domain.recorder.RecordingController
import com.dreamquick.core.domain.recorder.RecordingPhase
import com.dreamquick.core.domain.recorder.RecordingSessionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class RecordViewModelTest {
    @get:Rule val mainDispatcherRule = RecordMainDispatcherRule()

    @Test fun silentOrMissingMeterNeverProducesAFakePulse() {
        assertEquals(0f, normalizedPeak(null), 0f)
        assertEquals(0f, normalizedPeak(-1), 0f)
        assertEquals(0f, normalizedPeak(0), 0f)
        assertTrue(normalizedPeak(20) in 0.01f..0.1f)
        assertEquals(1f, normalizedPeak(32767), 0f)
        assertEquals(1f, normalizedPeak(Int.MAX_VALUE), 0f)
    }

    @Test fun enteringPageNeverStartsMicAndOldRecoveryDoesNotBlockATap() = runTest {
        val controller = TestRecordingController().apply {
            state.value = state.value.copy(
                pendingRecoveryId = "older", pendingRecoveryCount = 1, unreadableRecoveryCount = 2,
            )
        }
        val vm = RecordViewModel(controller)
        val store = ViewModelStore().apply { put("record", vm) }
        runCurrent()
        assertEquals(0, controller.starts)
        assertEquals(2, vm.uiState.value.unreadableRecoveryCount)
        vm.startRecording()
        assertEquals(1, controller.starts)
        controller.state.value = controller.state.value.copy(phase = RecordingPhase.STARTING)
        vm.startRecording()
        assertEquals(1, controller.starts)
        store.clear()
    }

    @Test fun interruptedRecoveryExposesRetainActionWithoutReportingSaved() = runTest {
        val controller = TestRecordingController().apply {
            state.value = state.value.copy(pendingRecoveryId = "interrupted", pendingRecoveryCanSave = false)
        }
        val vm = RecordViewModel(controller)
        val store = ViewModelStore().apply { put("record", vm) }
        runCurrent()
        assertFalse(vm.uiState.value.pendingRecoveryCanSave)
        assertNull(vm.uiState.value.saveFeedbackMessage)
        vm.retainInterruptedRecording()
        runCurrent()
        assertEquals(1, controller.retains)
        assertEquals(0, controller.retries)
        store.clear()
    }

    @Test fun duplicateDiscardOnlyLeavesOnce() = runTest {
        val controller = TestRecordingController().apply {
            state.value = state.value.copy(phase = RecordingPhase.RECORDING)
        }
        val vm = RecordViewModel(controller)
        val store = ViewModelStore().apply { put("record", vm) }
        runCurrent()
        var leaves = 0
        vm.cancelAndDiscardRecording { leaves++ }
        vm.cancelAndDiscardRecording { leaves++ }
        runCurrent()
        controller.state.value = controller.state.value.copy(phase = RecordingPhase.IDLE)
        runCurrent()
        assertEquals(1, leaves)
        assertEquals(1, controller.discards)
        store.clear()
    }

    @Test fun saveWinningAgainstDiscardDoesNotAlsoNavigateBack() = runTest {
        val controller = TestRecordingController().apply {
            state.value = state.value.copy(phase = RecordingPhase.RECORDING)
        }
        val vm = RecordViewModel(controller)
        val store = ViewModelStore().apply { put("record", vm) }
        runCurrent()
        var leaves = 0
        vm.cancelAndDiscardRecording { leaves++ }
        runCurrent()
        controller.state.value = controller.state.value.copy(
            phase = RecordingPhase.IDLE, savedDreamEntryId = "saved", saveCompletedEventId = 1,
        )
        runCurrent()
        assertEquals(0, leaves)
        store.clear()
    }

    @Test fun recreatingPageObservesSameRecordingWithoutStoppingIt() = runTest {
        val controller = TestRecordingController().apply {
            state.value = state.value.copy(phase = RecordingPhase.RECORDING, sessionId = 4L)
        }
        val first = RecordViewModel(controller)
        val firstStore = ViewModelStore().apply { put("record", first) }
        runCurrent()
        firstStore.clear()
        val second = RecordViewModel(controller)
        val secondStore = ViewModelStore().apply { put("record", second) }
        runCurrent()
        assertTrue(second.uiState.value.isRecording)
        assertEquals(2_000L, second.uiState.value.elapsedDurationMs)
        assertEquals(0, controller.stops)
        assertEquals(0, controller.discards)
        secondStore.clear()
    }

    @Test fun saveFeedbackSurvivesPageRecreationButCanOnlyBeConsumedOnce() = runTest {
        val controller = TestRecordingController().apply {
            state.value = state.value.copy(savedDreamEntryId = "dream-1", saveCompletedEventId = 1)
        }
        val first = RecordViewModel(controller)
        val store = ViewModelStore().apply { put("record", first) }
        runCurrent()
        store.clear()
        val second = RecordViewModel(controller)
        store.put("record", second)
        runCurrent()
        assertEquals(1, second.uiState.value.saveCompletedEventId)
        assertNull(second.consumeSavedEvent(2))
        assertEquals("dream-1", second.consumeSavedEvent(1))
        assertNull(first.consumeSavedEvent(1))
        store.clear()
    }

    @Test fun discardWaitsForServiceConfirmationBeforeLeaving() = runTest {
        val controller = TestRecordingController().apply {
            state.value = state.value.copy(phase = RecordingPhase.RECORDING)
        }
        val vm = RecordViewModel(controller)
        val store = ViewModelStore().apply { put("record", vm) }
        runCurrent()
        var left = false
        vm.cancelAndDiscardRecording { left = true }
        runCurrent()
        assertFalse(left)
        controller.state.value = controller.state.value.copy(phase = RecordingPhase.IDLE)
        runCurrent()
        assertTrue(left)
        store.clear()
    }

    @Test fun pendingRecoveryAndPermissionErrorsRemainVisible() = runTest {
        val controller = TestRecordingController().apply {
            state.value = state.value.copy(pendingRecoveryId = "pending", pendingRecoveryCount = 1)
        }
        val vm = RecordViewModel(controller)
        val store = ViewModelStore().apply { put("record", vm) }
        runCurrent()
        vm.onRecordPermissionDenied()
        assertEquals("pending", vm.uiState.value.pendingRecoveryId)
        assertTrue(vm.uiState.value.canStart)
        assertNotNull(vm.uiState.value.permissionMessage)
        assertEquals(0, controller.starts)
        vm.retryPendingRecording()
        runCurrent()
        assertEquals(1, controller.retries)
        store.clear()
    }
}

private class TestRecordingController : RecordingController {
    override suspend fun retainInterruptedRecording() { retains++ }
    override val state = MutableStateFlow(RecordingSessionState(checkingRecovery = false, recoveryChecked = true))
    var starts = 0
    var stops = 0
    var discards = 0
    var retries = 0
    var retains = 0
    override fun start() { starts++ }
    override fun stop() { stops++ }
    override fun discard(): Boolean { discards++; return true }
    override suspend fun refreshPendingRecordings() = Unit
    override suspend fun retryPendingRecording() { retries++ }
    override fun elapsedDurationMs() = 2_000L
    override fun consumeSavedEvent(eventId: Int): Boolean {
        if (eventId == 0 || state.value.saveCompletedEventId != eventId) return false
        state.value = state.value.copy(saveCompletedEventId = 0)
        return true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class RecordMainDispatcherRule : TestWatcher() {
    private val dispatcher = StandardTestDispatcher()
    override fun starting(description: Description) { Dispatchers.setMain(dispatcher) }
    override fun finished(description: Description) { Dispatchers.resetMain() }
}
