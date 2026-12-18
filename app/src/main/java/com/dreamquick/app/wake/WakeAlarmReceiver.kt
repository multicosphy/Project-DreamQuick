package com.dreamquick.app.wake

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.dreamquick.app.DreamQuickApp
import com.dreamquick.app.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

class WakeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            ACTION_WAKE_ALARM -> handleWakeAlarm(context, intent)

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            ACTION_EXACT_ALARM_PERMISSION_CHANGED,
            AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED,
            -> rescheduleFromPreferences(context)
        }
    }

    private fun handleWakeAlarm(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as DreamQuickApp
                app.container.wakeReminders.onAlarm(
                    intent.getLongExtra(AndroidWakeScheduler.EXTRA_SETTINGS_VERSION, -1L),
                    intent.getLongExtra(AndroidWakeScheduler.EXTRA_TRIGGER_AT, 0L),
                    System.currentTimeMillis(),
                ) { settings ->
                    postWakeNotification(context, settings.openRecordOnWake)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Exception) {
                Log.e(TAG, "Failed to handle wake alarm.", throwable)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun rescheduleFromPreferences(context: Context) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as DreamQuickApp
                app.container.wakeReminders.reconcile()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                Log.e(TAG, "Failed to reschedule wake reminder.", exception)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postWakeNotification(context: Context, openRecordOnWake: Boolean) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.wakeCopy("晨间提醒", "Morning reminder"),
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        val activityIntent = Intent(context, MainActivity::class.java).apply {
            action = AndroidWakeScheduler.ACTION_WAKE_TO_RECORD
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AndroidWakeScheduler.EXTRA_OPEN_RECORD_ON_WAKE, openRecordOnWake)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_NOTIFICATION,
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(context.wakeCopy("还记得刚才的梦吗？", "Remember your dream?"))
            .setContentText(
                if (openRecordOnWake) context.wakeCopy("轻点打开，想起多少就记多少。", "Tap to capture what you remember.")
                else context.wakeCopy("打开梦境速记", "Open DreamQuick"),
            )
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val ACTION_WAKE_ALARM = "com.dreamquick.app.action.WAKE_ALARM"
        const val ACTION_EXACT_ALARM_PERMISSION_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        internal const val CHANNEL_ID = "dream_wake"
        private const val NOTIFICATION_ID = 2002
        private const val REQUEST_CODE_NOTIFICATION = 2003
        private const val TAG = "WakeAlarmReceiver"
    }
}
