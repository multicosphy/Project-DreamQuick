package com.dreamquick.feature.record

import android.Manifest
import android.animation.ValueAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.dreamquick.core.ui.component.tr
import kotlinx.coroutines.delay

@Composable
fun RecordScreen(
    viewModel: RecordViewModel,
    onWrite: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    protectRecovery: (() -> Unit) -> Unit,
    unlocked: () -> Boolean,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val owner = LocalLifecycleOwner.current
    var discard by remember { mutableStateOf(false) }
    var recovery by remember { mutableStateOf(false) }
    var feedbackId by remember { mutableIntStateOf(0) }
    var level by remember { mutableFloatStateOf(0f) }
    val canViewRecovery = unlocked()

    LaunchedEffect(canViewRecovery) {
        if (!canViewRecovery) recovery = false
    }

    BackHandler(enabled = state.isRecording || state.isBusy) {
        if (state.isRecording) discard = true
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startRecording() else viewModel.onRecordPermissionDenied()
    }

    // Only explicit taps request the microphone, including after opening a reminder.
    val primaryAction: () -> Unit = {
        when {
            state.isRecording -> viewModel.stopRecording()
            state.canStart -> {
                feedbackId = 0
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    viewModel.startRecording()
                } else {
                    permission.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    LaunchedEffect(owner, state.isRecording) {
        level = 0f
        if (state.isRecording) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                if (ValueAnimator.areAnimatorsEnabled()) {
                    while (true) {
                        level = viewModel.readLevel()
                        delay(85)
                    }
                }
            }
        } else {
            discard = false
        }
    }
    LaunchedEffect(state.saveCompletedEventId) {
        val id = state.saveCompletedEventId
        if (id > 0 && viewModel.consumeSavedEvent(id) != null) {
            feedbackId = id
            if (view.hasWindowFocus()) {
                view.performHapticFeedback(
                    if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM
                    else HapticFeedbackConstants.VIRTUAL_KEY,
                )
            }
        }
    }
    LaunchedEffect(feedbackId) {
        if (feedbackId != 0) {
            delay(2400)
            feedbackId = 0
        }
    }

    CaptureSurface(
        state = state,
        level = level,
        saved = feedbackId > 0,
        onPrimary = primaryAction,
        onWrite = onWrite,
        onOpenHistory = onOpenHistory,
        onOpenSettings = onOpenSettings,
        onDiscard = { discard = true },
        onRecovery = { protectRecovery { recovery = true } },
        onAppSettings = {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
            } else {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        },
    )

    if (discard && state.isRecording) {
        AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text(tr("放弃这段录音？", "Discard this recording?")) },
            text = { Text(tr("放弃后，这段声音会被删除。", "This will delete the audio you just recorded.")) },
            confirmButton = {
                TextButton(onClick = {
                    discard = false
                    viewModel.cancelAndDiscardRecording {}
                }) { Text(tr("放弃录音", "Discard")) }
            },
            dismissButton = {
                TextButton(onClick = { discard = false }) { Text(tr("继续录音", "Keep recording")) }
            },
        )
    }

    if (canViewRecovery && recovery && !state.isRecording) {
        val recoverable = state.pendingRecoveryId != null && state.pendingRecoveryCanSave
        val interrupted = state.pendingRecoveryId != null && !state.pendingRecoveryCanSave
        AlertDialog(
            onDismissRequest = { recovery = false },
            title = { Text(tr("上次的录音", "Previous recordings")) },
            text = {
                Text(
                    when {
                        recoverable -> tr(
                            "还有 ${state.pendingRecoveryCount} 段录音待处理。现在保存最近的一段？",
                            "${state.pendingRecoveryCount} pending. Save the most recent recording?",
                        )
                        interrupted -> tr(
                            "这段录音可能不完整。可以重新检查，也可以跳过并保留现有文件。",
                            "The audio may be incomplete. Check again or set it aside without deleting the file.",
                        )
                        state.unreadableRecoveryCount > 0 -> tr(
                            "有 ${state.unreadableRecoveryCount} 段录音的恢复信息无法读取。原文件已保留，你仍然可以录新梦。",
                            "We couldn't read ${state.unreadableRecoveryCount} recovery files. They're still on your phone. You can keep recording.",
                        )
                        else -> tr("暂时无法检查以前的录音。", "Couldn't check previous recordings.")
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    recovery = false
                    if (unlocked()) {
                        if (recoverable) viewModel.retryPendingRecording() else viewModel.refreshPendingRecordings()
                    }
                }) { Text(if (recoverable) tr("恢复并保存", "Recover and save") else tr("再检查一次", "Check again")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    recovery = false
                    if (interrupted && unlocked()) viewModel.retainInterruptedRecording()
                }) { Text(if (interrupted) tr("跳过并保留", "Set aside") else tr("稍后", "Later")) }
            },
        )
    }
}
