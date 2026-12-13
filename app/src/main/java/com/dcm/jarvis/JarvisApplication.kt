package com.dcm.jarvis

import android.app.Application
import com.dcm.jarvis.core.AppContainer
import com.dcm.jarvis.system.service.JarvisNotifications

class JarvisApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.engine.start()
        JarvisNotifications.ensureChannel(this)
    }
}
