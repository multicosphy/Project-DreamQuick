package com.dreamquick.app

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableIntStateOf
import com.dreamquick.app.navigation.AppNavHost
import com.dreamquick.app.wake.AndroidWakeScheduler
import com.dreamquick.core.ui.theme.DreamTheme

class MainActivity : AppCompatActivity() {
    private val wakeRecordRequest = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleWakeIntent(intent)
        setContent {
            DreamTheme {
                AppNavHost(wakeRecordRequest = wakeRecordRequest.intValue)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWakeIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        (application as DreamQuickApp).rescheduleSavedWake()
    }

    private fun handleWakeIntent(intent: Intent?) {
        if (intent?.action != AndroidWakeScheduler.ACTION_WAKE_TO_RECORD) return
        val shouldOpenRecord = intent.getBooleanExtra(
            AndroidWakeScheduler.EXTRA_OPEN_RECORD_ON_WAKE,
            true,
        )
        if (shouldOpenRecord) {
            wakeRecordRequest.intValue += 1
        }
    }
}
