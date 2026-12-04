package com.example.myqiblaprayer.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.location.Location
import android.net.Uri
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.myqiblaprayer.azan.AzanScheduler
import com.example.myqiblaprayer.azan.AzanService
import com.example.myqiblaprayer.data.LocationDataSource
import com.example.myqiblaprayer.data.PrayerRepository
import com.example.myqiblaprayer.data.cache.GeoFix
import com.example.myqiblaprayer.data.cache.ScheduleSnapshot
import com.example.myqiblaprayer.data.update.AppUpdater
import com.example.myqiblaprayer.data.update.InstallResult
import com.example.myqiblaprayer.data.update.UpdateCheckResult
import com.example.myqiblaprayer.domain.CalculationMethod
import com.example.myqiblaprayer.domain.Geo
import com.example.myqiblaprayer.domain.PrayerRowModel
import com.example.myqiblaprayer.domain.PrayerSchedule
import com.example.myqiblaprayer.domain.WeekDay
import com.example.myqiblaprayer.ui.theme.AppThemePalette
import com.example.myqiblaprayer.wear.WatchSyncManager
import com.example.myqiblaprayer.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZonedDateTime

data class PrayerUiState(
    val permissionGranted: Boolean = false,
    val loading: Boolean = true,
    val city: String = "",
    val authorityLabel: String = "",
    val methodId: Int = CalculationMethod.MWL.id,
    val overrideMethodId: Int = CalculationMethod.AUTOMATIC,
    val gregorian: String = "",
    val hijri: String = "",
    val rows: List<PrayerRowModel> = emptyList(),
    val nextTitle: String = "",
    val nextSubtitle: String = "",
    val nextTimeLabel: String = "",
    val countdownLabel: String = "",
    val nextIsTomorrow: Boolean = false,
    val banner: String? = null,
    val error: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitude: Double = 0.0,
    val azanEnabled: Boolean = false,
    val theme: AppThemePalette = AppThemePalette.EMERALD_GOLD,
    val week: List<WeekDay> = emptyList(),
)

sealed interface AppUpdateUi {
    data object Idle : AppUpdateUi
    data object Checking : AppUpdateUi
    data object UpToDate : AppUpdateUi
    data class Available(
        val version: String,
        val notes: String,
        val downloadUrl: String,
    ) : AppUpdateUi

    data class Downloading(val progress: Float) : AppUpdateUi
    data object AwaitingPermission : AppUpdateUi
    data class Failed(val message: String) : AppUpdateUi
}

class PrayerViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = PrayerRepository(app)
    private val locations = LocationDataSource(app)
    private val updater = AppUpdater()
    private val gate = Mutex()

    private val ui = MutableStateFlow(PrayerUiState())
    val uiState = ui

    private val updates = MutableStateFlow<AppUpdateUi>(AppUpdateUi.Idle)
    val updateState: StateFlow<AppUpdateUi> = updates

    private var snapshot = ScheduleSnapshot()
    private var banner: String? = null
    private var error: String? = null
    private var loading = true
    private var trackedDate: LocalDate? = null
    private var lastSuccessElapsed = 0L
    private var locationJob: Job? = null
    private var updateJob: Job? = null
    private var azanEnabled = false
    private var theme = AppThemePalette.EMERALD_GOLD

    init {
        viewModelScope.launch {
            theme = runCatching { repository.readTheme() }.getOrDefault(AppThemePalette.EMERALD_GOLD)
            azanEnabled = runCatching { repository.azanEnabled() }.getOrDefault(false)
            publish()
            while (isActive) {
                delay(1_000)
                if (snapshot.months.isEmpty() && snapshot.latitude == null) continue
                publish()
                val today = LocalDate.now(zoneNow().zone)
                val previous = trackedDate
                trackedDate = today
                if (previous != null && previous != today) {
                    launch { refreshFromDevice(force = true) }
                }
            }
        }
    }

    fun hasLocationPermission(): Boolean = locations.hasPermission()

    fun onResume() {
        watchLocation()
        continuePendingInstall()
        viewModelScope.launch {
            if (repository.azanEnabled()) AzanScheduler.scheduleNext(getApplication())
            refreshFromDevice(force = false)
        }
    }

    fun onPause() {
        locationJob?.cancel()
        locationJob = null
    }

    fun refresh() {
        watchLocation()
        viewModelScope.launch { refreshFromDevice(force = true) }
    }

    fun setMethodOverride(methodId: Int) {
        viewModelScope.launch {
            repository.setMethodOverride(methodId)
            refreshFromDevice(force = true)
        }
    }

    fun setTheme(palette: AppThemePalette) {
        if (theme == palette) return
        theme = palette
        publish()
        viewModelScope.launch {
            repository.setTheme(palette)
            WidgetUpdater.sync(getApplication(), palette.name)
        }
    }

    fun setAzanEnabled(enabled: Boolean) {
        azanEnabled = enabled
        publish()
        viewModelScope.launch {
            repository.setAzanEnabled(enabled)
            if (enabled) AzanScheduler.scheduleNext(getApplication()) else AzanScheduler.cancel(getApplication())
        }
    }

    fun testAzan() {
        val name = ui.value.nextTitle.ifBlank { "Zohor" }
        AzanService.start(getApplication(), name)
    }

    fun checkForUpdates() {
        if (updateJob?.isActive == true) return
        updateJob = viewModelScope.launch {
            updates.value = AppUpdateUi.Checking
            try {
                updates.value = when (val result = updater.checkForUpdate()) {
                    is UpdateCheckResult.UpdateAvailable -> AppUpdateUi.Available(
                        version = result.version,
                        notes = result.notes,
                        downloadUrl = result.downloadUrl,
                    )
                    UpdateCheckResult.UpToDate -> AppUpdateUi.UpToDate
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(UPDATE_TAG, "Update check failed", error)
                updates.value = AppUpdateUi.Failed("Couldn't check for updates. Try again.")
            }
        }
    }

    fun confirmUpdate() {
        val offer = updates.value as? AppUpdateUi.Available ?: return
        if (updateJob?.isActive == true) return
        updateJob = viewModelScope.launch {
            try {
                updates.value = AppUpdateUi.Downloading(0f)
                val result = updater.downloadAndInstallApk(
                    context = getApplication(),
                    downloadUrl = offer.downloadUrl,
                    onProgress = { progress ->
                        if (updates.value is AppUpdateUi.Downloading) {
                            updates.value = AppUpdateUi.Downloading(progress)
                        }
                    },
                )
                updates.value = when (result) {
                    InstallResult.OpenedInstaller -> AppUpdateUi.Idle
                    InstallResult.NeedsPermission -> AppUpdateUi.AwaitingPermission
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(UPDATE_TAG, "Update install failed", error)
                updates.value = AppUpdateUi.Failed("Couldn't finish the update. Try again.")
            }
        }
    }

    fun dismissUpdate() {
        if (updates.value is AppUpdateUi.Available) {
            updates.value = AppUpdateUi.Idle
        }
    }

    fun allowInstalls() {
        runCatching { updater.openInstallPermissionSettings(getApplication()) }
            .onFailure { error ->
                Log.e(UPDATE_TAG, "Install settings failed", error)
                updates.value = AppUpdateUi.Failed("Couldn't open install settings. Try again.")
            }
    }

    private fun continuePendingInstall() {
        if (updates.value !is AppUpdateUi.AwaitingPermission) return
        val app = getApplication<Application>()
        if (!app.packageManager.canRequestPackageInstalls()) return
        updates.value = AppUpdateUi.Idle
        try {
            updater.launchInstaller(app)
        } catch (error: Exception) {
            Log.e(UPDATE_TAG, "Pending install failed", error)
            updates.value = AppUpdateUi.Failed("Couldn't finish the update. Try again.")
        }
    }

    private fun watchLocation() {
        if (locationJob?.isActive == true || !locations.hasPermission()) return
        locationJob = viewModelScope.launch {
            locations.locationUpdates().collectLatest { location ->
                if (!locationMoved(location)) return@collectLatest
                refreshFromDevice(force = true, observed = location)
            }
        }
    }

    private fun locationMoved(location: Location): Boolean {
        val latitude = snapshot.latitude ?: return true
        val longitude = snapshot.longitude ?: return true
        return Geo.distanceKm(latitude, longitude, location.latitude, location.longitude) >= LOCATION_CHANGE_KM
    }

    private suspend fun refreshFromDevice(force: Boolean, observed: Location? = null) {
        gate.withLock {
            val granted = locations.hasPermission()
            snapshot = repository.readState()
            val cachedBoard = boardOf(snapshot) != null
            val freshEnough = !force &&
                granted &&
                lastSuccessElapsed != 0L &&
                SystemClock.elapsedRealtime() - lastSuccessElapsed < FRESH_WINDOW_MS &&
                cachedBoard &&
                !snapshot.stale &&
                weekIsCached(snapshot)
            if (freshEnough) {
                val peeked = observed ?: locations.lastKnownLocation()
                if (peeked == null || !locationMoved(peeked)) {
                    loading = false
                    publish(permissionGranted = true)
                    pushWatch()
                    return@withLock
                }
            }
            if (!granted) {
                loading = false
                banner = if (cachedBoard) {
                    "Location permission is off. Showing the saved schedule."
                } else {
                    null
                }
                error = null
                publish(permissionGranted = false)
                pushWatch()
                return@withLock
            }

            loading = !cachedBoard
            error = null
            publish(permissionGranted = true)

            val location = observed ?: locations.currentLocation()
            val fix = when {
                location != null -> {
                    val place = locations.reverseGeocode(location.latitude, location.longitude)
                    locations.toFix(location, place)
                }
                snapshot.latitude != null && snapshot.longitude != null -> GeoFix(
                    latitude = snapshot.latitude!!,
                    longitude = snapshot.longitude!!,
                    altitudeMeters = snapshot.altitudeMeters,
                    city = snapshot.city,
                    countryCode = snapshot.countryCode,
                    countryName = snapshot.countryName,
                )
                else -> null
            }
            if (fix == null) {
                loading = false
                banner = if (cachedBoard) "Couldn't read a new location. Showing the saved schedule." else null
                error = if (cachedBoard) {
                    null
                } else {
                    "Turn on location services so prayer times can be calculated for where you are."
                }
                publish(permissionGranted = true)
                pushWatch()
                return@withLock
            }

            if (location == null && !force && cachedBoard) {
                loading = false
                banner = "Couldn't read a new location. Showing the saved schedule."
                error = null
                publish(permissionGranted = true)
                pushWatch()
                return@withLock
            }

            val result = repository.refresh(fix, force = force || !cachedBoard)
            snapshot = result
            lastSuccessElapsed = SystemClock.elapsedRealtime()
            val hasBoard = boardOf(result) != null
            loading = false
            banner = when {
                result.offline && hasBoard -> "You're offline. Showing the saved schedule."
                result.stale && hasBoard -> "Showing the saved schedule. Refresh to update this area."
                else -> null
            }
            error = when {
                hasBoard -> null
                result.offline -> "Connect to the internet once to download this month's prayer times."
                else -> "Prayer times couldn't be loaded. Try again."
            }
            publish(permissionGranted = true)
            WidgetUpdater.updateFromCache(getApplication())
            pushWatch()
        }
    }

    private suspend fun pushWatch() {
        if (snapshot.months.isEmpty()) return
        runCatching { WatchSyncManager.publish(getApplication()) }
    }

    private fun publish(permissionGranted: Boolean = ui.value.permissionGranted) {
        val zone = zoneNow()
        val months = snapshot.months.filter { it.methodId == snapshot.methodId }
        val board = PrayerSchedule.board(months, zone)
        trackedDate = zone.toLocalDate()
        ui.value = PrayerUiState(
            permissionGranted = permissionGranted,
            loading = loading && board == null,
            city = snapshot.city,
            authorityLabel = snapshot.authorityLabel,
            methodId = snapshot.methodId,
            overrideMethodId = snapshot.overrideMethodId,
            gregorian = board?.gregorian.orEmpty(),
            hijri = board?.hijri.orEmpty(),
            rows = board?.rows.orEmpty(),
            nextTitle = board?.next?.slot?.title.orEmpty(),
            nextSubtitle = board?.next?.slot?.subtitle.orEmpty(),
            nextTimeLabel = board?.next?.timeLabel.orEmpty(),
            countdownLabel = board?.let { PrayerSchedule.formatCountdown(it.countdown, withSeconds = true) }.orEmpty(),
            nextIsTomorrow = board?.nextIsTomorrow == true,
            banner = banner,
            error = error,
            latitude = snapshot.latitude,
            longitude = snapshot.longitude,
            altitude = snapshot.altitudeMeters,
            azanEnabled = azanEnabled,
            theme = theme,
            week = PrayerSchedule.week(months, zone),
        )
    }

    private fun weekIsCached(state: ScheduleSnapshot): Boolean {
        val zone = ZonedDateTime.now(
            PrayerSchedule.zoneOf(state.timezone.ifBlank { state.months.firstOrNull()?.timezone.orEmpty() }),
        )
        val months = state.months.filter { it.methodId == state.methodId }
        val today = zone.toLocalDate()
        return (0L..6L).all { offset ->
            PrayerSchedule.findDay(months, today.plusDays(offset)) != null
        }
    }

    private fun boardOf(state: ScheduleSnapshot) = PrayerSchedule.board(
        state.months.filter { it.methodId == state.methodId },
        ZonedDateTime.now(
            PrayerSchedule.zoneOf(state.timezone.ifBlank { state.months.firstOrNull()?.timezone.orEmpty() }),
        ),
    )

    private fun zoneNow(): ZonedDateTime {
        val zone = PrayerSchedule.zoneOf(
            snapshot.timezone.ifBlank { snapshot.months.firstOrNull()?.timezone.orEmpty() },
        )
        return ZonedDateTime.now(zone)
    }

    private companion object {
        const val FRESH_WINDOW_MS = 10 * 60 * 1000L
        const val LOCATION_CHANGE_KM = 1.0
        const val UPDATE_TAG = "AppUpdater"
    }
}

fun isBatteryOptimizationIgnored(context: Context): Boolean {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}

fun requestIgnoreBatteryOptimizations(context: Context) {
    val packageUri = Uri.parse("package:${context.packageName}")
    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri).forLaunch(context)
    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri).forLaunch(context)
    try {
        context.startActivity(direct)
    } catch (_: Exception) {
        runCatching { context.startActivity(fallback) }
    }
}

private fun Intent.forLaunch(context: Context): Intent {
    if (context !is Activity) {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return this
}
