package com.example.myqiblaprayer.azan

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.myqiblaprayer.data.PrayerRepository
import com.example.myqiblaprayer.domain.PrayerSchedule
import java.time.ZonedDateTime

object AzanScheduler {
    const val EXTRA_PRAYER = "prayer_name"

    private const val REQUEST_CODE = 77

    suspend fun scheduleNext(context: Context) {
        val app = context.applicationContext
        val repository = PrayerRepository(app)
        if (!repository.azanEnabled()) {
            cancel(app)
            return
        }
        val state = repository.readState()
        val zone = PrayerSchedule.zoneOf(
            state.timezone.ifBlank { state.months.firstOrNull()?.timezone.orEmpty() },
        )
        val months = state.months.filter { it.methodId == state.methodId }
        val next = PrayerSchedule.nextMoment(months, ZonedDateTime.now(zone), obligatoryOnly = true)
        if (next == null) {
            cancel(app)
            return
        }
        val triggerAt = next.dateTime.toInstant().toEpochMilli()
        if (triggerAt <= System.currentTimeMillis()) return
        val alarmManager = app.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(app, next.slot.title)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        try {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    fun cancel(context: Context) {
        val app = context.applicationContext
        val alarmManager = app.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(pendingIntent(app, prayerName = ""))
    }

    private fun pendingIntent(context: Context, prayerName: String): PendingIntent {
        val intent = Intent(context, AzanAlarmReceiver::class.java).apply {
            action = AzanAlarmReceiver.ACTION
            putExtra(EXTRA_PRAYER, prayerName)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
