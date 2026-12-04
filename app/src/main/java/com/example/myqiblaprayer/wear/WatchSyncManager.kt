package com.example.myqiblaprayer.wear

import android.content.Context
import com.example.myqiblaprayer.data.PrayerRepository
import com.example.myqiblaprayer.data.cache.DaySchedule
import com.example.myqiblaprayer.data.cache.ScheduleSnapshot
import com.example.myqiblaprayer.domain.ClockTimes
import com.example.myqiblaprayer.domain.PrayerSchedule
import com.example.myqiblaprayer.domain.PrayerSlot
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Pushes today's prayer schedule to the watch through the Wearable Data Layer.
 * Keys must stay identical to the watch decoder in MyQiblaWatch.
 */
object WatchSyncManager {
    const val PATH = "/prayer_schedule"
    const val REQUEST_PATH = "/request_prayer_sync"

    const val KEY_AUTHORITY = "authorityLabel"
    const val KEY_DATE = "dateKey"
    const val KEY_UPDATED = "updatedAt"
    const val KEY_NAMES = "prayerNames"
    const val KEY_TIMES = "prayerTimes"
    const val KEY_EPOCHS = "prayerEpochs"
    const val KEY_TOMORROW_TIME = "tomorrowSubuhTime"
    const val KEY_TOMORROW_EPOCH = "tomorrowSubuhEpoch"

    suspend fun publish(context: Context) {
        val app = context.applicationContext
        val state = PrayerRepository(app).readState()
        val payload = payloadOf(state) ?: return
        val request = PutDataMapRequest.create(PATH).apply {
            dataMap.putString(KEY_AUTHORITY, payload.authority)
            dataMap.putString(KEY_DATE, payload.dateKey)
            dataMap.putLong(KEY_UPDATED, System.currentTimeMillis())
            dataMap.putStringArray(KEY_NAMES, payload.names)
            dataMap.putStringArray(KEY_TIMES, payload.times)
            dataMap.putLongArray(KEY_EPOCHS, payload.epochs)
            dataMap.putString(KEY_TOMORROW_TIME, payload.tomorrowTime)
            dataMap.putLong(KEY_TOMORROW_EPOCH, payload.tomorrowEpoch)
        }.asPutDataRequest().setUrgent()
        Wearable.getDataClient(app).putDataItem(request).await()
    }

    private fun payloadOf(state: ScheduleSnapshot): Payload? {
        val zone = PrayerSchedule.zoneOf(
            state.timezone.ifBlank { state.months.firstOrNull()?.timezone.orEmpty() },
        )
        val today = LocalDate.now(zone)
        val months = state.months.filter { it.methodId == state.methodId }
        val day = PrayerSchedule.findDay(months, today) ?: return null
        val rows = PrayerSlot.entries.map { slot -> entry(day, slot, zone) ?: return null }
        val tomorrow = PrayerSchedule.findDay(months, today.plusDays(1))
        val tomorrowFajr = tomorrow?.let { entry(it, PrayerSlot.FAJR, zone) }
        return Payload(
            authority = authorityLabel(state),
            dateKey = today.toString(),
            names = rows.map { it.name }.toTypedArray(),
            times = rows.map { it.time }.toTypedArray(),
            epochs = rows.map { it.epoch }.toLongArray(),
            tomorrowTime = tomorrowFajr?.time.orEmpty(),
            tomorrowEpoch = tomorrowFajr?.epoch ?: 0L,
        )
    }

    private fun entry(day: DaySchedule, slot: PrayerSlot, zone: ZoneId): PrayerWire? {
        val raw = day.timeFor(slot)
        if (raw.isBlank()) return null
        val time = runCatching { ClockTimes.parse(raw) }.getOrNull() ?: return null
        val date = runCatching { LocalDate.parse(day.date) }.getOrNull() ?: return null
        val moment = ZonedDateTime.of(date, time, zone)
        val label = "%02d:%02d".format(Locale.US, moment.hour, moment.minute)
        return PrayerWire(slot.title, label, moment.toInstant().toEpochMilli())
    }

    private fun authorityLabel(state: ScheduleSnapshot): String {
        val short = state.authorityLabel.substringBefore(" (").trim().ifBlank { state.authorityLabel.trim() }
        val place = state.countryCode.trim().uppercase(Locale.US).ifBlank { state.city.trim() }
        return when {
            place.isNotEmpty() && short.isNotEmpty() -> "$place • $short"
            short.isNotEmpty() -> short
            place.isNotEmpty() -> place
            else -> "Prayer times"
        }
    }

    private data class PrayerWire(val name: String, val time: String, val epoch: Long)

    private data class Payload(
        val authority: String,
        val dateKey: String,
        val names: Array<String>,
        val times: Array<String>,
        val epochs: LongArray,
        val tomorrowTime: String,
        val tomorrowEpoch: Long,
    )
}
