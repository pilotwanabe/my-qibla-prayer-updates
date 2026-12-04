package com.example.myqiblaprayer.data

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.example.myqiblaprayer.data.cache.GeoFix
import com.example.myqiblaprayer.data.cache.MonthSchedule
import com.example.myqiblaprayer.data.cache.ScheduleSnapshot
import com.example.myqiblaprayer.data.remote.AlAdhanApi
import com.example.myqiblaprayer.data.remote.MuisTimetable
import com.example.myqiblaprayer.data.remote.toMonthSchedule
import com.example.myqiblaprayer.domain.AuthorityResolver
import com.example.myqiblaprayer.domain.CalculationMethod
import com.example.myqiblaprayer.domain.Geo
import com.example.myqiblaprayer.domain.PrayerSchedule
import com.example.myqiblaprayer.ui.theme.AppThemePalette
import com.example.myqiblaprayer.wear.WatchSyncManager
import com.example.myqiblaprayer.widget.WidgetUpdater
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

class PrayerRepository(context: Context) {
    private val appContext = context.applicationContext
    private val dataStore = dataStore(appContext)
    private val api by lazy { AlAdhanApi.create() }
    private val muis by lazy { MuisTimetable.create() }
    private val gson = Gson()
    private val mutex = Mutex()
    private val monthListType = object : TypeToken<List<MonthSchedule>>() {}.type

    suspend fun readState(): ScheduleSnapshot = dataStore.data.first().toSnapshot()

    suspend fun azanEnabled(): Boolean = dataStore.data.first()[Keys.AZAN] == true

    suspend fun setAzanEnabled(enabled: Boolean) {
        mutex.withLock {
            dataStore.edit { prefs -> prefs[Keys.AZAN] = enabled }
        }
    }

    suspend fun readTheme(): AppThemePalette =
        AppThemePalette.fromStored(dataStore.data.first()[Keys.THEME])

    suspend fun setTheme(palette: AppThemePalette) {
        mutex.withLock {
            dataStore.edit { prefs -> prefs[Keys.THEME] = palette.name }
        }
    }

    suspend fun setMethodOverride(methodId: Int) {
        mutex.withLock {
            val current = readState()
            val authority = authorityFor(current, methodId)
            dataStore.edit { prefs ->
                prefs[Keys.OVERRIDE] = methodId
                prefs[Keys.METHOD] = authority.method.id
                prefs[Keys.AUTHORITY] = authority.label
            }
        }
    }

    suspend fun refresh(fix: GeoFix, force: Boolean): ScheduleSnapshot = mutex.withLock {
        val previous = readState()
        val revision = dataStore.data.first()[Keys.REVISION] ?: 0
        val movedKm = if (previous.latitude != null && previous.longitude != null) {
            Geo.distanceKm(previous.latitude, previous.longitude, fix.latitude, fix.longitude)
        } else {
            null
        }
        val movedFar = movedKm != null && movedKm > FAR_MOVE_KM
        val travelled = movedKm != null && movedKm >= Geo.TRAVEL_DISTANCE_KM
        val crossedAuthority = travelled && fix.countryCode.isBlank() && authorityWouldChange(previous, fix)
        val countryCode = when {
            fix.countryCode.isNotBlank() -> fix.countryCode
            movedFar || crossedAuthority -> ""
            else -> previous.countryCode
        }
        val countryName = when {
            fix.countryCode.isNotBlank() -> fix.countryName.ifBlank {
                if (fix.countryCode.equals(previous.countryCode, ignoreCase = true)) previous.countryName else ""
            }
            countryCode.isNotBlank() && countryCode.equals(previous.countryCode, ignoreCase = true) -> previous.countryName
            else -> ""
        }
        val authority = AuthorityResolver.resolve(
            countryCode = countryCode,
            countryName = countryName,
            latitude = fix.latitude,
            longitude = fix.longitude,
            overrideMethodId = previous.overrideMethodId,
        )
        val zone = PrayerSchedule.zoneOf(previous.timezone.ifBlank { previous.months.firstOrNull()?.timezone.orEmpty() })
        val today = LocalDate.now(zone)
        val staleSingapore = revision < CACHE_REVISION && previous.months.any { isSingaporeMuisCache(it) }
        val refreshingSingapore = staleSingapore && isSingapore(fix) && authority.method == CalculationMethod.MUIS
        var months = if (refreshingSingapore) {
            previous.months.filterNot { isSingaporeMuisCache(it) }
        } else {
            previous.months
        }
        var offline = false
        var officialCurrent = false
        val haveCurrent = !force && months.any {
            it.matches(today.year, today.monthValue, fix.latitude, fix.longitude, authority.method.id) &&
                it.days.any { day -> day.date == today.toString() }
        }
        if (!haveCurrent) {
            try {
                val fetched = fetchMonth(today.year, today.monthValue, fix, authority.method)
                months = upsert(months, fetched.schedule)
                officialCurrent = fetched.officialMuis
            } catch (_: Exception) {
                offline = true
            }
        } else if (isSingapore(fix) && authority.method == CalculationMethod.MUIS) {
            officialCurrent = true
        }
        if (!offline) {
            val hintedZone = months.firstOrNull { month ->
                month.methodId == authority.method.id && month.days.any { day -> day.date == today.toString() }
            }?.timezone ?: months.firstOrNull()?.timezone ?: previous.timezone
            val todayThere = LocalDate.now(PrayerSchedule.zoneOf(hintedZone))
            val nextMonth = PrayerSchedule.followingMonth(todayThere)
            if (nextMonth != null) {
                val already = !force && months.any {
                    it.matches(
                        nextMonth.year,
                        nextMonth.monthValue,
                        fix.latitude,
                        fix.longitude,
                        authority.method.id,
                    )
                }
                if (!already) {
                    try {
                        val fetched = fetchMonth(nextMonth.year, nextMonth.monthValue, fix, authority.method)
                        val keepFallback = fetched.officialMuis || !isSingapore(fix) || authority.method != CalculationMethod.MUIS
                        if (keepFallback) months = upsert(months, fetched.schedule)
                    } catch (_: Exception) {
                        // The following month is a convenience cache for the 7-day schedule.
                    }
                }
            }
        }
        if (refreshingSingapore && !officialCurrent) {
            val coversFetchedToday = months.any {
                it.methodId == authority.method.id && it.days.any { day -> day.date == today.toString() }
            }
            if (!coversFetchedToday) months = previous.months
        }
        val sameMethod = months.filter { it.methodId == authority.method.id }
        months = if (!offline) {
            prune(sameMethod.ifEmpty { months }, today)
        } else if (sameMethod.isNotEmpty()) {
            sameMethod
        } else {
            months
        }
        val timezone = months.firstOrNull { it.days.any { day -> day.date == today.toString() } }?.timezone
            ?: months.firstOrNull()?.timezone
            ?: previous.timezone
        val resolvedZone = PrayerSchedule.zoneOf(timezone)
        val resolvedToday = LocalDate.now(resolvedZone)
        val coversToday = months.any {
            it.methodId == authority.method.id && it.days.any { day -> day.date == resolvedToday.toString() }
        }
        val near = months.any {
            it.matches(resolvedToday.year, resolvedToday.monthValue, fix.latitude, fix.longitude, authority.method.id)
        }
        val city = when {
            fix.city.isNotBlank() -> fix.city
            countryCode.isBlank() && travelled -> ""
            !movedFar && previous.city.isNotBlank() -> previous.city
            else -> ""
        }
        val snapshot = ScheduleSnapshot(
            latitude = fix.latitude,
            longitude = fix.longitude,
            altitudeMeters = fix.altitudeMeters,
            city = city,
            countryCode = countryCode,
            countryName = countryName,
            overrideMethodId = previous.overrideMethodId,
            methodId = authority.method.id,
            authorityLabel = authority.label,
            timezone = timezone,
            months = months,
            offline = offline,
            stale = offline || !coversToday || !near,
        )
        val usingFallback = !offline &&
            isSingapore(fix) &&
            authority.method == CalculationMethod.MUIS &&
            !officialCurrent
        val writeRevision = if ((staleSingapore && !(refreshingSingapore && officialCurrent)) || usingFallback) {
            revision
        } else {
            CACHE_REVISION
        }
        write(snapshot, writeRevision)
        snapshot
    }

    suspend fun refreshMonthIfNeeded() {
        val state = readState()
        val latitude = state.latitude ?: return
        val longitude = state.longitude ?: return
        val zone = PrayerSchedule.zoneOf(
            state.timezone.ifBlank { state.months.firstOrNull()?.timezone.orEmpty() },
        )
        val today = LocalDate.now(zone)
        val fresh = state.months.any {
            it.matches(today.year, today.monthValue, latitude, longitude, state.methodId) &&
                it.days.any { day -> day.date == today.toString() }
        }
        val next = PrayerSchedule.followingMonth(today)
        val haveNext = next == null || state.months.any {
            it.matches(next.year, next.monthValue, latitude, longitude, state.methodId)
        }
        val revision = dataStore.data.first()[Keys.REVISION] ?: 0
        val needsOfficialMuis = revision < CACHE_REVISION && state.months.any { isSingaporeMuisCache(it) }
        if (fresh && haveNext && !needsOfficialMuis) return
        refresh(
            fix = GeoFix(
                latitude = latitude,
                longitude = longitude,
                altitudeMeters = state.altitudeMeters,
                city = state.city,
                countryCode = state.countryCode,
                countryName = state.countryName,
            ),
            force = !fresh,
        )
    }

    private suspend fun fetchMonth(
        year: Int,
        month: Int,
        fix: GeoFix,
        method: CalculationMethod,
    ): MonthFetch = withContext(Dispatchers.IO) {
        val singaporeMuis = method == CalculationMethod.MUIS && isSingapore(fix)
        if (singaporeMuis) {
            try {
                return@withContext MonthFetch(
                    schedule = muis.fetchMonth(year, month, fix.latitude, fix.longitude),
                    officialMuis = true,
                )
            } catch (error: Exception) {
                Log.w(TAG, "Official MUIS timetable failed for $year-$month", error)
                val response = api.monthCalendar(
                    year = year,
                    month = month,
                    latitude = fix.latitude,
                    longitude = fix.longitude,
                    method = method.id,
                    school = method.school,
                    tune = MuisTimetable.ALADHAN_TUNE,
                )
                return@withContext MonthFetch(
                    schedule = response.toMonthSchedule(year, month, fix.latitude, fix.longitude, method),
                    officialMuis = false,
                )
            }
        }
        val response = api.monthCalendar(
            year = year,
            month = month,
            latitude = fix.latitude,
            longitude = fix.longitude,
            method = method.id,
            school = method.school,
        )
        MonthFetch(
            schedule = response.toMonthSchedule(year, month, fix.latitude, fix.longitude, method),
            officialMuis = false,
        )
    }

    private fun isSingapore(fix: GeoFix): Boolean {
        if (fix.countryCode.equals("SG", ignoreCase = true)) return true
        return fix.countryCode.isBlank() &&
            fix.latitude in 1.15..1.48 &&
            fix.longitude in 103.6..104.1
    }

    private fun authorityFor(state: ScheduleSnapshot, overrideMethodId: Int) =
        AuthorityResolver.resolve(
            countryCode = state.countryCode,
            countryName = state.countryName,
            latitude = state.latitude ?: 0.0,
            longitude = state.longitude ?: 0.0,
            overrideMethodId = overrideMethodId,
        )

    private suspend fun write(snapshot: ScheduleSnapshot, revision: Int = CACHE_REVISION) {
        dataStore.edit { prefs ->
            snapshot.latitude?.let { prefs[Keys.LATITUDE] = it }
            snapshot.longitude?.let { prefs[Keys.LONGITUDE] = it }
            prefs[Keys.ALTITUDE] = snapshot.altitudeMeters
            prefs[Keys.CITY] = snapshot.city
            prefs[Keys.COUNTRY_CODE] = snapshot.countryCode
            prefs[Keys.COUNTRY_NAME] = snapshot.countryName
            prefs[Keys.OVERRIDE] = snapshot.overrideMethodId
            prefs[Keys.METHOD] = snapshot.methodId
            prefs[Keys.AUTHORITY] = snapshot.authorityLabel
            prefs[Keys.TIMEZONE] = snapshot.timezone
            prefs[Keys.MONTHS] = gson.toJson(snapshot.months)
            prefs[Keys.REVISION] = revision
        }
        runCatching { WidgetUpdater.sync(appContext) }
        runCatching { WatchSyncManager.publish(appContext) }
    }

    private fun isSingaporeMuisCache(month: MonthSchedule): Boolean {
        if (month.methodId != CalculationMethod.MUIS.id) return false
        if (month.timezone.equals("Asia/Singapore", ignoreCase = true)) return true
        return isSingapore(
            GeoFix(
                latitude = month.latitude,
                longitude = month.longitude,
                altitudeMeters = 0.0,
                city = "",
                countryCode = "",
                countryName = "",
            ),
        )
    }

    private fun authorityWouldChange(previous: ScheduleSnapshot, fix: GeoFix): Boolean {
        val latitude = previous.latitude ?: return false
        val longitude = previous.longitude ?: return false
        val before = AuthorityResolver.resolve(
            countryCode = previous.countryCode,
            countryName = previous.countryName,
            latitude = latitude,
            longitude = longitude,
            overrideMethodId = previous.overrideMethodId,
        )
        val after = AuthorityResolver.resolve(
            countryCode = "",
            countryName = "",
            latitude = fix.latitude,
            longitude = fix.longitude,
            overrideMethodId = previous.overrideMethodId,
        )
        return before.method != after.method
    }

    private fun Preferences.toSnapshot(): ScheduleSnapshot {
        val months: List<MonthSchedule> = try {
            val json = this[Keys.MONTHS]
            if (json.isNullOrBlank()) {
                emptyList()
            } else {
                gson.fromJson(json, monthListType)
            }
        } catch (_: Exception) {
            emptyList()
        }
        return ScheduleSnapshot(
            latitude = this[Keys.LATITUDE],
            longitude = this[Keys.LONGITUDE],
            altitudeMeters = this[Keys.ALTITUDE] ?: 0.0,
            city = this[Keys.CITY].orEmpty(),
            countryCode = this[Keys.COUNTRY_CODE].orEmpty(),
            countryName = this[Keys.COUNTRY_NAME].orEmpty(),
            overrideMethodId = this[Keys.OVERRIDE] ?: CalculationMethod.AUTOMATIC,
            methodId = this[Keys.METHOD] ?: CalculationMethod.MWL.id,
            authorityLabel = this[Keys.AUTHORITY].orEmpty(),
            timezone = this[Keys.TIMEZONE].orEmpty(),
            months = months,
        )
    }

    private fun upsert(existing: List<MonthSchedule>, fresh: MonthSchedule): List<MonthSchedule> {
        return existing.filterNot { it.year == fresh.year && it.month == fresh.month && it.methodId == fresh.methodId } + fresh
    }

    private fun prune(months: List<MonthSchedule>, today: LocalDate): List<MonthSchedule> {
        val start = YearMonth.from(today).minusMonths(1)
        val end = YearMonth.from(today).plusMonths(1)
        val startIndex = start.year * 12 + start.monthValue
        val endIndex = end.year * 12 + end.monthValue
        return months.filter { month ->
            val index = month.year * 12 + month.month
            index in startIndex..endIndex
        }
    }

    private object Keys {
        val LATITUDE = doublePreferencesKey("lat")
        val LONGITUDE = doublePreferencesKey("lon")
        val ALTITUDE = doublePreferencesKey("altitude")
        val CITY = stringPreferencesKey("city")
        val COUNTRY_CODE = stringPreferencesKey("country_code")
        val COUNTRY_NAME = stringPreferencesKey("country_name")
        val OVERRIDE = intPreferencesKey("method_override")
        val METHOD = intPreferencesKey("method_id")
        val AUTHORITY = stringPreferencesKey("authority_label")
        val TIMEZONE = stringPreferencesKey("timezone")
        val MONTHS = stringPreferencesKey("months_json")
        val REVISION = intPreferencesKey("cache_revision")
        val AZAN = booleanPreferencesKey("azan_enabled")
        val THEME = stringPreferencesKey("app_theme")
    }

    companion object {
        private const val CACHE_REVISION = 3
        private const val TAG = "PrayerRepository"
        private const val FAR_MOVE_KM = 50.0

        @Volatile
        private var store: androidx.datastore.core.DataStore<Preferences>? = null

        private fun dataStore(context: Context): androidx.datastore.core.DataStore<Preferences> {
            return store ?: synchronized(this) {
                store ?: PreferenceDataStoreFactory.create(
                    produceFile = { context.preferencesDataStoreFile("prayer_schedule") },
                ).also { store = it }
            }
        }
    }
}

private data class MonthFetch(
    val schedule: MonthSchedule,
    val officialMuis: Boolean,
)
