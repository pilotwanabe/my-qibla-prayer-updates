package com.example.myqiblaprayer

import android.app.Application
import com.example.myqiblaprayer.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MyQiblaApplication : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        WidgetUpdater.ensurePeriodicWork(this)
        scope.launch {
            runCatching { WidgetUpdater.refresh(this@MyQiblaApplication) }
        }
    }
}
