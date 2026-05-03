package com.dreamquick.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.dreamquick.app.navigation.AppNavHost
import com.dreamquick.core.ui.theme.DreamTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DreamTheme {
                AppNavHost()
            }
        }
    }
}
