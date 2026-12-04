package com.example.myqiblaprayer.domain

import com.example.myqiblaprayer.data.cache.DaySchedule
import java.time.LocalDate
import java.time.LocalTime
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoField
import java.util.Locale

/**
 * Official MUIS columns. Afternoon prayers are sometimes published in 12-hour clock
 * (Zohor 01:00, Asar 04:16, Maghrib 06:54, Isyak 08:07), sometimes with an AM/PM
 * marker, and from 2026 onwards already in 24-hour. Seconds may be included.
 */
object MuisTimes {
    private val gregorianLabel: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH)
    private val clock = Regex("""(\d{1,2})[:.](\d{2})""")
    private val meridiem = Regex("""(?i)\b([ap])\.?\s*m\.?\b""")
    private val isoDate = Regex("""(\d{4})-(\d{2})-(\d{2})""")
    private val slashYmd = Regex("""(\d{4})/(\d{1,2})/(\d{1,2})""")
    private val slashDmy = Regex("""(\d{1,2})/(\d{1,2})/(\d{4})""")
    private val dashDmy = Regex("""(\d{1,2})-(\d{1,2})-(\d{4})""")
    private val namedDates = listOf(
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d-MMM-yyyy", Locale.ENGLISH),
    )

    private val hijriMonths = listOf(
        "Muharram",
        "Safar",
        "Rabi' al-Awwal",
        "Rabi' al-Thani",
        "Jumada al-Ula",
        "Jumada al-Akhirah",
        "Rajab",
        "Sha'ban",
        "Ramadan",
        "Shawwal",
        "Dhu'l-Qi'dah",
        "Dhu'l-Hijjah",
    )

    fun normalize(column: String, raw: String): String = format(parseClock(column, raw))

    fun daysFromRows(rows: List<Map<String, String>>, year: Int, month: Int): List<DaySchedule> {
        return rows.mapNotNull { row -> dayOrNull(row, year, month) }
            .sortedBy { it.date }
            .distinctBy { it.date }
    }

    fun daysFromCsv(csv: String, year: Int, month: Int): List<DaySchedule> {
        val lines = csv.replace("\uFEFF", "")
            .lineSequence()
            .map { it.trim().trimEnd(',') }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) return emptyList()
        val header = splitCsv(lines.first()).map { it.trim().trim('"') }
        return lines.drop(1).mapNotNull { line ->
            val cells = splitCsv(line)
            val row = header.mapIndexedNotNull { index, name ->
                cells.getOrNull(index)?.trim()?.let { name to it }
            }.toMap()
            dayOrNull(row, year, month)
        }.sortedBy { it.date }.distinctBy { it.date }
    }

    private fun dayOrNull(row: Map<String, String>, year: Int, month: Int): DaySchedule? {
        return runCatching { day(row, year, month) }.getOrNull()
    }

    private fun day(row: Map<String, String>, year: Int, month: Int): DaySchedule? {
        val dateText = value(row, "date") ?: return null
        val date = parseDate(dateText) ?: return null
        if (date.year != year || date.monthValue != month) return null
        val subuh = value(row, "subuh", "fajr") ?: return null
        val syuruk = value(row, "syuruk", "sunrise") ?: return null
        val zohor = value(row, "zohor", "zuhur", "dhuhr") ?: return null
        val asar = value(row, "asar", "asr") ?: return null
        val maghrib = value(row, "maghrib") ?: return null
        val isyak = value(row, "isyak", "isha") ?: return null
        return DaySchedule(
            date = date.toString(),
            gregorian = date.format(gregorianLabel),
            hijri = hijriLabel(date),
            fajr = normalize("subuh", subuh),
            sunrise = normalize("syuruk", syuruk),
            dhuhr = normalize("zohor", zohor),
            asr = normalize("asar", asar),
            maghrib = normalize("maghrib", maghrib),
            isha = normalize("isyak", isyak),
        )
    }

    private fun parseDate(raw: String): LocalDate? {
        val text = raw.trim().trim('"').substringBefore('T').trim()
        isoDate.find(text)?.let { match ->
            return localDate(match.groupValues[1].toInt(), match.groupValues[2].toInt(), match.groupValues[3].toInt())
        }
        slashYmd.find(text)?.let { match ->
            return localDate(match.groupValues[1].toInt(), match.groupValues[2].toInt(), match.groupValues[3].toInt())
        }
        slashDmy.find(text)?.let { match ->
            return localDate(match.groupValues[3].toInt(), match.groupValues[2].toInt(), match.groupValues[1].toInt())
        }
        dashDmy.find(text)?.let { match ->
            return localDate(match.groupValues[3].toInt(), match.groupValues[2].toInt(), match.groupValues[1].toInt())
        }
        val named = text.replace(',', ' ').replace(Regex("\\s+"), " ")
        return namedDates.firstNotNullOfOrNull { formatter ->
            runCatching { LocalDate.parse(named, formatter) }.getOrNull()
        }
    }

    private fun localDate(year: Int, month: Int, day: Int): LocalDate? {
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }

    private fun parseClock(column: String, raw: String): LocalTime {
        val cleaned = raw.trim().trim('"').replace('\u00A0', ' ')
        val marker = meridiem.find(cleaned)?.groupValues?.get(1)?.lowercase(Locale.US)?.firstOrNull()
        val clockText = meridiem.find(cleaned)?.let { cleaned.removeRange(it.range) } ?: cleaned
        val match = clock.find(clockText)
            ?: throw IllegalArgumentException("Unrecognised time: $raw")
        var hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        require(hour in 0..24 && minute in 0..59) { "Unrecognised time: $raw" }
        if (marker == 'p' && hour < 12) hour += 12
        if (marker == 'a' && hour == 12) hour = 0
        if (marker == null && hour < 24) {
            hour = when (column.lowercase(Locale.US)) {
                "zohor", "zuhur", "dhuhr" -> if (hour == 1) hour + 12 else hour
                "asar", "asr", "maghrib", "isyak", "isha" -> if (hour < 12) hour + 12 else hour
                else -> hour
            }
        }
        if (hour == 24) hour = 0
        return LocalTime.of(hour, minute)
    }

    private fun value(row: Map<String, String>, vararg names: String): String? {
        val match = row.entries.firstOrNull { entry ->
            val key = entry.key.trim().trim('"')
            names.any { it.equals(key, ignoreCase = true) }
        }?.value?.trim()?.trim('"')
        return match?.takeIf { it.isNotEmpty() }
    }

    private fun splitCsv(line: String): List<String> {
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var quoted = false
        var index = 0
        while (index < line.length) {
            val char = line[index]
            when {
                char == '"' && quoted && index + 1 < line.length && line[index + 1] == '"' -> {
                    current.append('"')
                    index++
                }
                char == '"' -> quoted = !quoted
                char == ',' && !quoted -> {
                    cells += current.toString()
                    current.clear()
                }
                else -> current.append(char)
            }
            index++
        }
        cells += current.toString()
        return cells
    }

    private fun hijriLabel(date: LocalDate): String {
        val hijri = HijrahDate.from(date)
        val day = hijri.get(ChronoField.DAY_OF_MONTH)
        val month = hijri.get(ChronoField.MONTH_OF_YEAR)
        val year = hijri.get(ChronoField.YEAR)
        return "$day ${hijriMonths[month - 1]} $year AH"
    }

    private fun format(time: LocalTime): String =
        "%02d:%02d".format(Locale.US, time.hour, time.minute)
}
