package com.example.myqiblaprayer.domain

import com.example.myqiblaprayer.data.cache.DaySchedule
import com.example.myqiblaprayer.data.cache.MonthSchedule
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class PrayerSlot(
    val title: String,
    val subtitle: String,
    val obligatory: Boolean,
) {
    FAJR("Subuh", "Fajr", true),
    SUNRISE("Syuruk", "Sunrise", false),
    DHUHR("Zohor", "Dhuhr", true),
    ASR("Asar", "Asr", true),
    MAGHRIB("Maghrib", "Maghrib", true),
    ISHA("Isyak", "Isha", true),
    ;

    companion object {
        val obligatorySlots: List<PrayerSlot> = entries.filter { it.obligatory }
    }
}

data class PrayerMoment(
    val slot: PrayerSlot,
    val dateTime: ZonedDateTime,
) {
    val timeLabel: String
        get() = "%02d:%02d".format(Locale.US, dateTime.hour, dateTime.minute)
}

data class PrayerRowModel(
    val slot: PrayerSlot,
    val timeLabel: String,
    val highlighted: Boolean,
)

data class PrayerBoard(
    val gregorian: String,
    val hijri: String,
    val rows: List<PrayerRowModel>,
    val next: PrayerMoment,
    val countdown: Duration,
    val nextIsTomorrow: Boolean,
)

data class WidgetPrayer(
    val name: String,
    val time: String,
    val highlighted: Boolean,
)

data class WidgetModel(
    val locationLabel: String,
    val authorityLabel: String,
    val nextName: String,
    val nextTime: String,
    val countdown: String,
    val prayers: List<WidgetPrayer>,
    val nextEpochMillis: Long = 0L,
    val nextIsTomorrow: Boolean = false,
)

data class WeekDay(
    val date: String,
    val title: String,
    val hijri: String,
    val isToday: Boolean,
    val prayers: List<PrayerRowModel>,
)

object PrayerSchedule {
    private val weekDayFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

    fun zoneOf(timezone: String): ZoneId {
        if (timezone.isBlank()) return ZoneId.systemDefault()
        return runCatching { ZoneId.of(timezone) }.getOrDefault(ZoneId.systemDefault())
    }

    fun findDay(months: List<MonthSchedule>, date: LocalDate): DaySchedule? {
        val key = date.toString()
        return months.firstNotNullOfOrNull { month -> month.days.firstOrNull { it.date == key } }
    }

    fun nextMoment(
        months: List<MonthSchedule>,
        now: ZonedDateTime,
        obligatoryOnly: Boolean = true,
    ): PrayerMoment? {
        val today = now.toLocalDate()
        val todaySchedule = findDay(months, today) ?: return null
        val todayMoments = moments(todaySchedule, now.zone).filter { !obligatoryOnly || it.slot.obligatory }
        todayMoments.firstOrNull { it.dateTime.isAfter(now) }?.let { return it }

        val tomorrow = today.plusDays(1)
        val tomorrowSchedule = findDay(months, tomorrow) ?: todaySchedule.copy(date = tomorrow.toString())
        return moments(tomorrowSchedule, now.zone)
            .filter { !obligatoryOnly || it.slot.obligatory }
            .firstOrNull()
    }

    fun followingMonth(today: LocalDate): YearMonth? {
        val later = today.plusDays(6)
        val current = YearMonth.from(today)
        val next = YearMonth.from(later)
        return if (next == current) null else next
    }

    fun week(months: List<MonthSchedule>, now: ZonedDateTime): List<WeekDay> {
        val today = now.toLocalDate()
        return (0L..6L).mapNotNull { offset ->
            val date = today.plusDays(offset)
            val day = findDay(months, date) ?: return@mapNotNull null
            val short = date.format(weekDayFormatter)
            WeekDay(
                date = date.toString(),
                title = if (offset == 0L) "Today · $short" else short,
                hijri = day.hijri,
                isToday = offset == 0L,
                prayers = moments(day, now.zone).map { moment ->
                    PrayerRowModel(
                        slot = moment.slot,
                        timeLabel = moment.timeLabel,
                        highlighted = false,
                    )
                },
            )
        }
    }

    fun board(months: List<MonthSchedule>, now: ZonedDateTime): PrayerBoard? {
        val today = findDay(months, now.toLocalDate()) ?: return null
        val next = nextMoment(months, now, obligatoryOnly = true) ?: return null
        val rows = moments(today, now.zone).map { moment ->
            PrayerRowModel(
                slot = moment.slot,
                timeLabel = moment.timeLabel,
                highlighted = moment.slot == next.slot,
            )
        }
        return PrayerBoard(
            gregorian = today.gregorian,
            hijri = today.hijri,
            rows = rows,
            next = next,
            countdown = Duration.between(now, next.dateTime).coerceAtLeast(Duration.ZERO),
            nextIsTomorrow = next.dateTime.toLocalDate() != now.toLocalDate(),
        )
    }

    fun widgetModel(
        city: String,
        authority: String,
        months: List<MonthSchedule>,
        now: ZonedDateTime,
    ): WidgetModel {
        val board = board(months, now)
        val next = nextMoment(months, now, obligatoryOnly = false)
        val epoch = next?.dateTime?.withSecond(0)?.withNano(0)?.toInstant()?.toEpochMilli() ?: 0L
        if (board == null || next == null) {
            return WidgetModel(
                locationLabel = city.ifBlank { "Prayer times" },
                authorityLabel = authority.ifBlank { "Open the app to load" },
                nextName = "—",
                nextTime = "",
                countdown = "",
                prayers = PrayerSlot.obligatorySlots.map { WidgetPrayer(it.title, "--:--", false) },
            )
        }
        val tomorrow = next.dateTime.toLocalDate() != now.toLocalDate()
        val remaining = Duration.between(now, next.dateTime).coerceAtLeast(Duration.ZERO)
        val countdown = if (hasReached(now.toInstant().toEpochMilli(), epoch)) {
            "now"
        } else {
            formatCountdown(remaining, withSeconds = false)
        }
        return WidgetModel(
            locationLabel = city.ifBlank { "Current location" },
            authorityLabel = authority,
            nextName = next.slot.title,
            nextTime = next.timeLabel,
            countdown = if (tomorrow && countdown != "now") "Tomorrow · $countdown" else countdown,
            prayers = board.rows.filter { it.slot.obligatory }.map {
                WidgetPrayer(it.slot.title, it.timeLabel, it.slot == next.slot)
            },
            nextEpochMillis = epoch,
            nextIsTomorrow = tomorrow,
        )
    }

    fun hasReached(nowMillis: Long, prayerEpochMs: Long): Boolean {
        return prayerEpochMs > 0L && nowMillis >= prayerEpochMs
    }

    fun nextWidgetAlarmMillis(months: List<MonthSchedule>, now: ZonedDateTime): Long? {
        val candidates = ArrayList<Long>(2)
        nextMoment(months, now, obligatoryOnly = false)?.let { moment ->
            candidates += moment.dateTime.withSecond(0).withNano(0).toInstant().toEpochMilli()
        }
        val todayGate = now.toLocalDate().atTime(0, 0, 1).atZone(now.zone)
        val midnight = if (todayGate.isAfter(now)) todayGate else todayGate.plusDays(1)
        candidates += midnight.toInstant().toEpochMilli()
        val nowMs = now.toInstant().toEpochMilli()
        return candidates.filter { it > nowMs }.minOrNull()
    }

    fun formatCountdown(duration: Duration, withSeconds: Boolean): String {
        val total = duration.seconds.coerceAtLeast(0)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        return when {
            withSeconds && hours > 0 -> "%dh %02dm %02ds".format(Locale.US, hours, minutes, seconds)
            withSeconds -> "%dm %02ds".format(Locale.US, minutes, seconds)
            hours > 0 -> "%dh %dm".format(Locale.US, hours, minutes)
            minutes > 0 -> "%dm".format(Locale.US, minutes)
            else -> "now"
        }
    }

    fun nextBoundaryMillis(months: List<MonthSchedule>, now: ZonedDateTime): Long? {
        val next = nextMoment(months, now, obligatoryOnly = true) ?: return null
        return next.dateTime.toInstant().toEpochMilli()
    }

    private fun moments(day: DaySchedule, zone: ZoneId): List<PrayerMoment> {
        val date = LocalDate.parse(day.date)
        return PrayerSlot.entries.map { slot ->
            val time = LocalTime.parse(day.timeFor(slot))
            PrayerMoment(slot, ZonedDateTime.of(date, time, zone))
        }
    }
}
