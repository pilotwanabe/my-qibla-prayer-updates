package com.example.myqiblaprayer.data.cache

import com.example.myqiblaprayer.domain.Geo
import com.example.myqiblaprayer.domain.PrayerSlot

data class GeoFix(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double,
    val city: String,
    val countryCode: String,
    val countryName: String,
)

data class DaySchedule(
    val date: String = "",
    val gregorian: String = "",
    val hijri: String = "",
    val fajr: String = "",
    val sunrise: String = "",
    val dhuhr: String = "",
    val asr: String = "",
    val maghrib: String = "",
    val isha: String = "",
) {
    fun timeFor(slot: PrayerSlot): String = when (slot) {
        PrayerSlot.FAJR -> fajr
        PrayerSlot.SUNRISE -> sunrise
        PrayerSlot.DHUHR -> dhuhr
        PrayerSlot.ASR -> asr
        PrayerSlot.MAGHRIB -> maghrib
        PrayerSlot.ISHA -> isha
    }
}

data class MonthSchedule(
    val year: Int = 0,
    val month: Int = 0,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val methodId: Int = 0,
    val timezone: String = "",
    val days: List<DaySchedule> = emptyList(),
) {
    fun matches(year: Int, month: Int, latitude: Double, longitude: Double, methodId: Int): Boolean {
        if (this.year != year || this.month != month || this.methodId != methodId) return false
        return Geo.distanceKm(this.latitude, this.longitude, latitude, longitude) <= LOCATION_RADIUS_KM
    }

    companion object {
        const val LOCATION_RADIUS_KM = 10.0
    }
}

data class ScheduleSnapshot(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitudeMeters: Double = 0.0,
    val city: String = "",
    val countryCode: String = "",
    val countryName: String = "",
    val overrideMethodId: Int = -1,
    val methodId: Int = 3,
    val authorityLabel: String = "",
    val timezone: String = "",
    val months: List<MonthSchedule> = emptyList(),
    val offline: Boolean = false,
    val stale: Boolean = false,
)
