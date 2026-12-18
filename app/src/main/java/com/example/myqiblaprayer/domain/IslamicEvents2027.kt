package com.example.myqiblaprayer.domain

import java.time.LocalDate

/**
 * Official MUIS Takwim 2027 dates for 1448H–1449H.
 * Gregorian dates are the civil dates published by MUIS; the weekday follows the date.
 */
data class IslamicCalendarDate(
    val name: String,
    val hijri: String,
    val date: LocalDate,
)

object IslamicEvents2027 {
    val majorEvents: List<IslamicCalendarDate> = listOf(
        IslamicCalendarDate("Israk Mikraj", "27 Rejab 1448H", LocalDate.of(2027, 1, 6)),
        IslamicCalendarDate("Nisfu Syaaban", "15 Syaaban 1448H", LocalDate.of(2027, 1, 24)),
        IslamicCalendarDate("Beginning of Fasting", "1 Ramadan 1448H", LocalDate.of(2027, 2, 8)),
        IslamicCalendarDate("Nuzul Al-Quran", "17 Ramadan 1448H", LocalDate.of(2027, 2, 24)),
        IslamicCalendarDate("Hari Raya Aidilfitri", "1 Syawal 1448H", LocalDate.of(2027, 3, 10)),
        IslamicCalendarDate("Hari Raya Aidiladha", "10 Zulhijjah 1448H", LocalDate.of(2027, 5, 17)),
        IslamicCalendarDate("Islamic New Year (1449H)", "1 Muharram 1449H", LocalDate.of(2027, 6, 6)),
        IslamicCalendarDate("Asyura Day", "10 Muharram 1449H", LocalDate.of(2027, 6, 15)),
        IslamicCalendarDate("Maulidur Rasul s.a.w", "12 Rabiulawal 1449H", LocalDate.of(2027, 8, 15)),
        IslamicCalendarDate("Israk Mikraj", "27 Rejab 1449H", LocalDate.of(2027, 12, 26)),
    )

    val hijriMonthStarts: List<IslamicCalendarDate> = listOf(
        IslamicCalendarDate("1 Syaaban 1448H", "1 Syaaban 1448H", LocalDate.of(2027, 1, 10)),
        IslamicCalendarDate("1 Ramadan 1448H", "1 Ramadan 1448H", LocalDate.of(2027, 2, 8)),
        IslamicCalendarDate("1 Syawal 1448H", "1 Syawal 1448H", LocalDate.of(2027, 3, 10)),
        IslamicCalendarDate("1 Zulkaedah 1448H", "1 Zulkaedah 1448H", LocalDate.of(2027, 4, 9)),
        IslamicCalendarDate("1 Zulhijjah 1448H", "1 Zulhijjah 1448H", LocalDate.of(2027, 5, 8)),
        IslamicCalendarDate("1 Muharram 1449H", "1 Muharram 1449H", LocalDate.of(2027, 6, 6)),
        IslamicCalendarDate("1 Safar 1449H", "1 Safar 1449H", LocalDate.of(2027, 7, 6)),
        IslamicCalendarDate("1 Rabiulawal 1449H", "1 Rabiulawal 1449H", LocalDate.of(2027, 8, 4)),
        IslamicCalendarDate("1 Rabiulakhir 1449H", "1 Rabiulakhir 1449H", LocalDate.of(2027, 9, 2)),
        IslamicCalendarDate("1 Jamadilawal 1449H", "1 Jamadilawal 1449H", LocalDate.of(2027, 10, 2)),
        IslamicCalendarDate("1 Jamadilakhir 1449H", "1 Jamadilakhir 1449H", LocalDate.of(2027, 10, 31)),
        IslamicCalendarDate("1 Rejab 1449H", "1 Rejab 1449H", LocalDate.of(2027, 11, 30)),
        IslamicCalendarDate("1 Syaaban 1449H", "1 Syaaban 1449H", LocalDate.of(2027, 12, 30)),
    )
}
