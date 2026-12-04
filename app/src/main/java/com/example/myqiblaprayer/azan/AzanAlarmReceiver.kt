package com.example.myqiblaprayer.azan

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.myqiblaprayer.data.PrayerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AzanAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION) return
        val prayer = intent.getStringExtra(AzanScheduler.EXTRA_PRAYER).orEmpty()
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (prayer.isNotBlank() && PrayerRepository(context).azanEnabled()) {
                    AzanService.start(context, prayer)
                }
                AzanScheduler.scheduleNext(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION = "com.example.myqiblaprayer.AZAN"
    }
}
