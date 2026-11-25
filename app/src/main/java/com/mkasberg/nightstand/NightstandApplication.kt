package com.mkasberg.nightstand

import android.app.Application

class NightstandApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
        container.start()
    }
}
