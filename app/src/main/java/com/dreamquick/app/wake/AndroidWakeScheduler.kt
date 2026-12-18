package com.dreamquick.app.wake

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.dreamquick.app.wake.WakeAlarmReceiver.Companion.ACTION_WAKE_ALARM
import com.dreamquick.core.domain.wake.WakeScheduleCapability
import com.dreamquick.core.domain.wake.WakeScheduleResult
import com.dreamquick.core.domain.wake.WakeScheduler
import com.dreamquick.core.domain.wake.nextWakeTrigger
import com.dreamquick.core.model.settings.WakeAlarmSettings
import com.dreamquick.core.model.settings.WakeScheduleMode
import java.time.ZoneId

internal fun Context.wakeCopy(zh: String, en: String): String =
    if (ContextCompat.getContextForLanguage(this).resources.configuration.locales[0].language == "zh") zh else en

class AndroidWakeScheduler(
    private val context: Context,
) : WakeScheduler {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    override fun getCapability(): WakeScheduleCapability {
        val canScheduleExactAlarms = canScheduleExactAlarms()
        return WakeScheduleCapability(
            canScheduleExactAlarms = canScheduleExactAlarms,
            requiresUserPermission = !canScheduleExactAlarms,
            message = if (!notificationsAvailable()) {
                context.wakeCopy("请在手机设置中允许晨间提醒通知。", "Allow morning notifications in your phone settings.")
            } else if (canScheduleExactAlarms) {
                context.wakeCopy("提醒权限已开启。", "Reminders are allowed.")
            } else {
                context.wakeCopy("请先允许在指定时间发送提醒。", "Allow exact alarms for reminders at the selected time.")
            },
        )
    }

    override fun scheduleNext(settings: WakeAlarmSettings): WakeScheduleResult {
        if (!settings.enabled) {
            return cancel()
        }
        if (!canScheduleExactAlarms()) {
            cancel()
            return WakeScheduleResult(
                scheduled = false,
                message = context.wakeCopy("时间已保存。开启精确闹钟权限后才能提醒。", "Saved. Allow exact alarms to receive reminders."),
            )
        }
        if (!notificationsAvailable()) {
            cancel()
            return WakeScheduleResult(false, context.wakeCopy("设置已保存。手机通知已关闭，暂时无法提醒。", "Saved. Notifications are off, so no reminder is scheduled."))
        }

        val triggerAtMillis = nextWakeTrigger(
            settings, System.currentTimeMillis(), ZoneId.systemDefault(), alarmManager.nextAlarmClock?.triggerTime,
        ) ?: run {
            // A removed system alarm must not leave the previous app alarm armed.
            alarmManager.cancel(createPendingIntent(null))
            return WakeScheduleResult(
                scheduled = false,
                message = context.wakeCopy("手机里还没有下一次闹钟。设好闹钟后再来看看。", "No upcoming alarm. Set one on your phone, then come back."),
            )
        }
        try {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, triggerAtMillis, createPendingIntent(settings, triggerAtMillis),
            )
        } catch (_: SecurityException) {
            cancel()
            return WakeScheduleResult(false, context.wakeCopy("请重新允许精确闹钟，再保存一次。", "Allow exact alarms, then save again."))
        }
        return WakeScheduleResult(
            scheduled = true,
            message = if (settings.scheduleMode == WakeScheduleMode.APP_TIME) {
                context.wakeCopy("每天都会在这个时间提醒你。", "You’ll get a reminder at this time each day.")
            } else {
                context.wakeCopy("下次手机闹钟响时会提醒你。", "Reminder set for your next phone alarm.")
            },
        )
    }

    override fun cancel(): WakeScheduleResult {
        alarmManager.cancel(createPendingIntent(null))
        return WakeScheduleResult(
            scheduled = false,
            message = context.wakeCopy("晨间提醒已关闭。", "Morning reminders are off."),
        )
    }

    private fun canScheduleExactAlarms(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
    }

    private fun createPendingIntent(settings: WakeAlarmSettings?, triggerAt: Long = 0L): PendingIntent {
        val intent = Intent(context, WakeAlarmReceiver::class.java).apply {
            action = ACTION_WAKE_ALARM
            putExtra(EXTRA_OPEN_RECORD_ON_WAKE, settings?.openRecordOnWake ?: true)
            putExtra(EXTRA_SETTINGS_VERSION, settings?.updatedAt ?: 0L)
            putExtra(EXTRA_TRIGGER_AT, triggerAt)
            putExtra(EXTRA_HOUR, settings?.hour ?: 7)
            putExtra(EXTRA_MINUTE, settings?.minute ?: 0)
            putExtra(EXTRA_SCHEDULE_MODE, settings?.scheduleMode?.name ?: WakeScheduleMode.APP_TIME.name)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_WAKE_TO_RECORD,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun notificationsAvailable(): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(WakeAlarmReceiver.CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    companion object {
        const val EXTRA_SETTINGS_VERSION = "wakeSettingsVersion"
        const val EXTRA_TRIGGER_AT = "wakeTriggerAt"
        const val ACTION_WAKE_TO_RECORD = "com.dreamquick.app.action.WAKE_TO_RECORD"
        const val EXTRA_HOUR = "wakeHour"
        const val EXTRA_MINUTE = "wakeMinute"
        const val EXTRA_SCHEDULE_MODE = "wakeScheduleMode"
        const val EXTRA_OPEN_RECORD_ON_WAKE = "openRecordOnWake"
        private const val REQUEST_CODE_WAKE_TO_RECORD = 2001
    }
}
