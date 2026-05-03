package com.dreamquick.app

import android.app.Application
import com.dreamquick.app.di.AppContainer

class DreamQuickApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
