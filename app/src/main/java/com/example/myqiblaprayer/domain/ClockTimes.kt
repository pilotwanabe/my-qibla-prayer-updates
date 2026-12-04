package com.example.myqiblaprayer.domain

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object ClockTimes {
    private val display: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val pattern = Regex("""(\d{1,2}):(\d{2})""")

    fun normalize(raw: String): String = display.format(parse(raw))

    fun parse(raw: String): LocalTime {
        val match = pattern.find(raw.trim())
            ?: throw IllegalArgumentException("Unrecognised time: $raw")
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        require(hour in 0..24 && minute in 0..59) { "Unrecognised time: $raw" }
        return LocalTime.of(hour % 24, minute)
    }
}
