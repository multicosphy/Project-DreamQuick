package com.dreamquick.app

import android.app.Application
import android.app.AlarmManager
import android.content.IntentFilter
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.work.Configuration
import com.dreamquick.app.di.AppContainer
import com.dreamquick.app.wake.WakeAlarmReceiver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DreamQuickApp : Application(), Configuration.Provider {
    // Keep the delivery library's WorkManager jobs away from our recording queue's ID 2006.
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setJobSchedulerJobIdRange(10000, 19999).build()

    private val wakeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        if (container.models.enginesIncluded) container.transcriptionQueue.start()
        // This system broadcast is delivered only to dynamically registered receivers.
        ContextCompat.registerReceiver(
            this, WakeAlarmReceiver(), IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    fun rescheduleSavedWake() {
        wakeScope.launch {
            try {
                container.wakeReminders.reconcile()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                Log.e("DreamQuickApp", "Failed to reconcile saved wake reminder.", exception)
            }
        }
    }
}
