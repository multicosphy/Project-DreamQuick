package com.dreamquick.app.wake

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.dreamquick.app.DreamQuickApp
import com.dreamquick.app.MainActivity
import com.dreamquick.core.domain.recorder.RecordingPhase
import com.dreamquick.core.domain.recorder.RecordingSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class RecordingForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var session: RecordingSession
    private lateinit var notifications: NotificationManager
    private var foregroundStarted = false
    private var ownedSessionId = -1L

    override fun onCreate() {
        super.onCreate()
        session = (application as DreamQuickApp).container.recordingSession
        notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, wakeCopy("录音", "Recording"), NotificationManager.IMPORTANCE_LOW),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getLongExtra(EXTRA_SESSION_ID, -1L) ?: -1L
        val action = intent?.action
        if (action == ACTION_START) {
            if (!session.isStartPending(id)) {
                renderState()
                return START_NOT_STICKY
            }
            ownedSessionId = id
            try {
                // Android must enter the microphone foreground state before recorder.start().
                startForeground(NOTIFICATION_ID, buildNotification())
                foregroundStarted = true
            } catch (_: Exception) {
                session.rejectStart(id, wakeCopy("请允许使用麦克风，再试一次。", "Allow microphone access and try again."))
                stopSelf()
                return START_NOT_STICKY
            }
        }
        serviceScope.launch {
            try {
                when (action) {
                    ACTION_START -> session.start(id)
                    ACTION_STOP -> session.stopAndSave(id)
                    ACTION_DISCARD -> session.discard(id)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                session.reportCommandFailure(wakeCopy("请再点一次停止并保存。", "Tap Stop and save again."))
            } finally {
                renderState()
            }
        }
        renderState()
        return START_NOT_STICKY
    }

    private fun renderState() {
        if (!session.state.value.hasRecordingWork) {
            if (foregroundStarted) stopForeground(STOP_FOREGROUND_REMOVE)
            foregroundStarted = false
            stopSelf()
        } else if (foregroundStarted) {
            notifications.notify(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun buildNotification(): Notification {
        val state = session.state.value
        val open = Intent(this, MainActivity::class.java).apply {
            action = AndroidWakeScheduler.ACTION_WAKE_TO_RECORD
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(
                when (state.phase) {
                    RecordingPhase.RECORDING -> wakeCopy("正在录音", "Recording")
                    RecordingPhase.SAVING -> wakeCopy("正在保存录音", "Saving recording")
                    else -> wakeCopy("正在准备录音", "Getting ready to record")
                },
            )
            .setContentText(wakeCopy("点此返回录音页", "Tap to return to the recorder"))
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(PendingIntent.getActivity(this, 2004, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
        if (state.phase == RecordingPhase.RECORDING) {
            val stop = Intent(this, RecordingForegroundService::class.java)
                .setAction(ACTION_STOP)
                .setData(android.net.Uri.parse("dreamquick://recording/${state.sessionId}"))
                .putExtra(EXTRA_SESSION_ID, state.sessionId)
            builder.addAction(Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_media_pause),
                wakeCopy("停止并保存", "Stop and save"),
                PendingIntent.getService(this, 2005, stop, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            ).build())
        }
        return builder.build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        session.serviceDestroyed(ownedSessionId)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.dreamquick.app.record.START"
        const val ACTION_STOP = "com.dreamquick.app.record.STOP"
        const val ACTION_DISCARD = "com.dreamquick.app.record.DISCARD"
        const val EXTRA_SESSION_ID = "recordingSessionId"
        private const val CHANNEL_ID = "dream_recording"
        private const val NOTIFICATION_ID = 2004
    }
}
