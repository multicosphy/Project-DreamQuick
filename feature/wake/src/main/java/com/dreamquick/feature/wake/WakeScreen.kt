package com.dreamquick.feature.wake

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dreamquick.core.model.settings.WakeScheduleMode
import com.dreamquick.core.ui.component.AppScaffold
import com.dreamquick.core.ui.component.tr

@Composable
fun WakeScreen(viewModel: WakeViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsState()
    var saveAfterPermission by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (saveAfterPermission) {
            saveAfterPermission = false
            if (granted) viewModel.save() else viewModel.onNotificationPermissionDenied()
        }
    }
    val settingsError = tr("请在手机设置中手动开启权限。", "Open your phone settings to grant permission.")
    val openSettings: (Intent) -> Unit = { intent ->
        try {
            context.startActivity(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(context, settingsError, Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(context, settingsError, Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(Unit) { viewModel.load() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshCapability()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    AppScaffold(title = tr("晨间提醒", "Morning reminder"), onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (state.isLoading) {
                CircularProgressIndicator()
            } else if (!state.hasLoadedSettings) {
                Text(tr("没能读取提醒设置。原来的提醒没有改动。", "Couldn’t read your settings. Your existing reminders haven’t changed."))
                Button(onClick = viewModel::load) { Text(tr("再试一次", "Try again")) }
            } else {
                SwitchLine(
                    title = tr("提醒我记梦", "Remind me to journal"),
                    detail = tr("只发一条通知。点按录音后，麦克风才会开启。", "Just a notification. The microphone stays off until you tap Record."),
                    checked = state.enabled, change = viewModel::updateEnabled,
                )
                if (state.enabled) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val fixed = state.scheduleMode == WakeScheduleMode.APP_TIME
                        ModeLine(tr("每天固定时间", "Same time each day"), fixed) {
                            viewModel.updateScheduleMode(WakeScheduleMode.APP_TIME)
                        }
                        if (fixed) {
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                val timeStyle = MaterialTheme.typography.headlineMedium.copy(textAlign = TextAlign.Center)
                                val keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)
                                OutlinedTextField(
                                    value = state.hourInput, onValueChange = viewModel::updateHour,
                                    modifier = Modifier.weight(1f), singleLine = true,
                                    label = { Text(tr("小时", "Hour")) }, textStyle = timeStyle,
                                    keyboardOptions = keyboard, isError = (state.hourInput.toIntOrNull() ?: -1) !in 0..23,
                                )
                                Text(":", style = timeStyle)
                                OutlinedTextField(
                                    value = state.minuteInput, onValueChange = viewModel::updateMinute,
                                    modifier = Modifier.weight(1f), singleLine = true,
                                    label = { Text(tr("分钟", "Minute")) }, textStyle = timeStyle,
                                    keyboardOptions = keyboard, isError = (state.minuteInput.toIntOrNull() ?: -1) !in 0..59,
                                )
                            }
                        }
                        ModeLine(tr("跟随手机下一次闹钟", "With my next alarm"), !fixed) {
                            viewModel.updateScheduleMode(WakeScheduleMode.NEXT_SYSTEM_ALARM)
                        }
                        if (!fixed) {
                            Hint(tr("改过闹钟后，请再打开一次应用来更新提醒。", "After changing your alarm, reopen the app to refresh the reminder."))
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SwitchLine(
                        title = tr("点通知回到录音页", "Open the recorder"),
                        detail = tr("打开后可以说，也可以写。", "Tap the reminder, then choose to speak or write."),
                        checked = state.openRecordOnWake, change = viewModel::updateOpenRecordOnWake,
                    )
                    val notificationsOff = !context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
                    if (state.requiresExactAlarmPermission || notificationsOff || state.issue == WakeIssue.SCHEDULE) {
                        state.scheduleCapabilityMessage?.takeIf { state.requiresExactAlarmPermission || notificationsOff }
                            ?.let { Hint(it) }
                        if (state.requiresExactAlarmPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            TextButton(onClick = {
                                openSettings(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                            }) { Text(tr("允许精确闹钟", "Allow exact alarms")) }
                        }
                        if (notificationsOff || (state.issue == WakeIssue.SCHEDULE && !state.requiresExactAlarmPermission)) {
                            TextButton(onClick = {
                                openSettings(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                            }) { Text(tr("打开通知设置", "Notification settings")) }
                        }
                    }
                }
                Button(
                    enabled = !state.isSaving && !saveAfterPermission,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    onClick = {
                        if (state.enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            saveAfterPermission = true
                            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.save()
                        }
                    },
                ) {
                    Text(if (state.isSaving) tr("保存中…", "Saving…") else tr("保存", "Save"))
                }
                val issue = state.issue
                if (issue != null) {
                    Text(
                        when (issue) {
                            WakeIssue.INVALID_TIME -> tr("时间格式不对，请按 24 小时制填写。", "Enter a valid 24-hour time.")
                            WakeIssue.NOTIFICATIONS -> tr("还没有通知权限。允许通知后再保存。", "Allow notifications before saving.")
                            WakeIssue.PERMISSION_CHECK -> tr("暂时无法检查提醒权限。", "Couldn’t check reminder permissions.")
                            WakeIssue.SCHEDULE -> state.scheduleMessage?.takeUnless { it == issue.defaultMessage }
                                ?: tr("没能安排提醒，请重新保存。", "Couldn’t schedule the reminder. Try saving again.")
                            WakeIssue.READ -> tr("请重新读取设置后再保存。", "Reload settings before saving.")
                            WakeIssue.SAVE -> tr("没能保存提醒，请重试。", "Couldn’t save your reminder. Try again.")
                        },
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (state.saveStatus != null) {
                    val result = if (state.saveStatus == WakeSaveStatus.EDITED_DURING_SAVE) {
                        tr("还有修改未保存。", "You have unsaved changes.")
                    } else {
                        state.scheduleMessage ?: tr("已保存", "Saved")
                    }
                    Text(result, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SwitchLine(title: String, detail: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = change),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Hint(detail)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ModeLine(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected, onClick = onClick, role = Role.RadioButton),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(title, style = MaterialTheme.typography.bodyLarge)
    }
}
