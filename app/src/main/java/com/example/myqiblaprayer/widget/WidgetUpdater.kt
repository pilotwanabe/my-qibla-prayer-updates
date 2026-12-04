package com.example.myqiblaprayer.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Build
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.myqiblaprayer.azan.AzanScheduler
import com.example.myqiblaprayer.wear.WatchSyncManager
import com.example.myqiblaprayer.data.LocationDataSource
import com.example.myqiblaprayer.data.PrayerRepository
import com.example.myqiblaprayer.domain.Geo
import com.example.myqiblaprayer.domain.PrayerSchedule
import com.google.android.gms.location.LocationResult
import com.example.myqiblaprayer.domain.WidgetModel
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

internal object WidgetGlanceState {
    val stampKey = longPreferencesKey("widget_state_stamp")
    val themeKey = stringPreferencesKey("widget_theme")
    val modelKey = stringPreferencesKey("widget_model")
    private val gson = Gson()

    fun encode(model: WidgetModel): String = gson.toJson(model)

    fun decode(json: String?): WidgetModel? {
        if (json.isNullOrBlank()) return null
        return runCatching { gson.fromJson(json, WidgetModel::class.java) }.getOrNull()
    }
}

object WidgetUpdater {
    fun ensurePeriodicWork(context: Context) {
        val request = PeriodicWorkRequestBuilder<PrayerWidgetWorker>(15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build(),
            )
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
        ensureTravelWatch(context)
    }

    fun ensureTravelWatch(context: Context) {
        val app = context.applicationContext
        val locations = LocationDataSource(app)
        val pending = travelPendingIntent(app)
        if (!locations.hasBackgroundLocation()) {
            locations.removeTravelUpdates(pending)
            return
        }
        locations.requestTravelUpdates(pending)
    }

    fun enqueueTravelCheck(context: Context, location: Location?) {
        val data = Data.Builder()
        if (location != null) {
            data.putBoolean(KEY_HAS_FIX, true)
            data.putDouble(KEY_LAT, location.latitude)
            data.putDouble(KEY_LON, location.longitude)
            data.putDouble(KEY_ALT, if (location.hasAltitude()) location.altitude else 0.0)
            data.putLong(KEY_TIME, location.time)
        }
        val request = OneTimeWorkRequestBuilder<PrayerWidgetWorker>()
            .setInputData(data.build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            TRAVEL_WORK,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    suspend fun refresh(context: Context, observed: Location? = null) {
        withContext(Dispatchers.IO) {
            runCatching { updateIfTravelled(context, observed) }
            PrayerRepository(context).refreshMonthIfNeeded()
            sync(context)
        }
    }

    suspend fun updateFromCache(context: Context) {
        sync(context)
    }

    suspend fun sync(context: Context, themeName: String? = null) {
        withContext(Dispatchers.IO) {
            val repository = PrayerRepository(context)
            val theme = themeName ?: repository.readTheme().name
            val model = PrayerWidget.loadModel(context)
            val widget = PrayerWidget()
            val stamp = System.currentTimeMillis()
            val payload = WidgetGlanceState.encode(model)
            GlanceAppWidgetManager(context).getGlanceIds(PrayerWidget::class.java).forEach { glanceId ->
                updateAppWidgetState(context, glanceId) { prefs ->
                    prefs[WidgetGlanceState.stampKey] = stamp
                    prefs[WidgetGlanceState.themeKey] = theme
                    prefs[WidgetGlanceState.modelKey] = payload
                }
            }
            widget.updateAll(context)
            scheduleNext(context)
            runCatching { WatchSyncManager.publish(context) }
        }
    }

    private suspend fun updateIfTravelled(context: Context, observed: Location?) {
        val locations = LocationDataSource(context)
        if (!locations.hasBackgroundLocation()) return
        val location = observed ?: locations.latestForTravel() ?: return
        val repository = PrayerRepository(context)
        val state = repository.readState()
        val latitude = state.latitude
        val longitude = state.longitude
        if (latitude != null && longitude != null) {
            val moved = Geo.distanceKm(latitude, longitude, location.latitude, location.longitude)
            if (moved < Geo.TRAVEL_DISTANCE_KM) return
        }
        val place = locations.reverseGeocode(location.latitude, location.longitude)
        repository.refresh(locations.toFix(location, place), force = true)
    }

    private fun travelPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, TravelLocationReceiver::class.java).apply {
            action = TravelLocationReceiver.ACTION
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, TRAVEL_REQUEST, intent, flags)
    }

    private suspend fun scheduleNext(context: Context) {
        val state = PrayerRepository(context).readState()
        val zone = PrayerSchedule.zoneOf(
            state.timezone.ifBlank { state.months.firstOrNull()?.timezone.orEmpty() },
        )
        val months = state.months.filter { it.methodId == state.methodId }
        val trigger = PrayerSchedule.nextWidgetAlarmMillis(months, ZonedDateTime.now(zone))
        if (trigger != null) AlarmScheduler.schedule(context, trigger)
        runCatching { AzanScheduler.scheduleNext(context) }
    }

    private const val UNIQUE_WORK = "prayer_widget_refresh"
    private const val TRAVEL_WORK = "prayer_travel_check"
    private const val TRAVEL_REQUEST = 77

    internal const val KEY_HAS_FIX = "travel_has_fix"
    internal const val KEY_LAT = "travel_lat"
    internal const val KEY_LON = "travel_lon"
    internal const val KEY_ALT = "travel_alt"
    internal const val KEY_TIME = "travel_time"
}

object AlarmScheduler {
    private const val REQUEST_CODE = 42

    fun schedule(context: Context, triggerAtMillis: Long) {
        if (triggerAtMillis <= System.currentTimeMillis()) return
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context)
        try {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        }
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = PrayerAlarmReceiver.ACTION
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

class PrayerWidgetWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val observed = if (inputData.getBoolean(WidgetUpdater.KEY_HAS_FIX, false)) {
                Location("travel").apply {
                    latitude = inputData.getDouble(WidgetUpdater.KEY_LAT, 0.0)
                    longitude = inputData.getDouble(WidgetUpdater.KEY_LON, 0.0)
                    altitude = inputData.getDouble(WidgetUpdater.KEY_ALT, 0.0)
                    time = inputData.getLong(WidgetUpdater.KEY_TIME, System.currentTimeMillis())
                }
            } else {
                null
            }
            WidgetUpdater.refresh(applicationContext, observed)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

class TravelLocationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val result = intent?.let { LocationResult.extractResult(it) } ?: return
        val location = result.lastLocation ?: return
        WidgetUpdater.enqueueTravelCheck(context, location)
    }

    companion object {
        const val ACTION = "com.example.myqiblaprayer.TRAVEL_LOCATION"
    }
}

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                WidgetUpdater.refresh(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION = "com.example.myqiblaprayer.PRAYER_BOUNDARY"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                WidgetUpdater.ensurePeriodicWork(context)
                WidgetUpdater.refresh(context)
            } finally {
                pending.finish()
            }
        }
    }
}
