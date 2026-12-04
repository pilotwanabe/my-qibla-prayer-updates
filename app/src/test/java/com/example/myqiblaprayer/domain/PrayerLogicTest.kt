package com.example.myqiblaprayer.domain

import com.example.myqiblaprayer.data.cache.DaySchedule
import com.example.myqiblaprayer.data.cache.MonthSchedule
import com.example.myqiblaprayer.data.remote.AlAdhanDate
import com.example.myqiblaprayer.data.remote.AlAdhanDateParts
import com.example.myqiblaprayer.data.remote.AlAdhanDay
import com.example.myqiblaprayer.data.remote.AlAdhanMeta
import com.example.myqiblaprayer.data.remote.AlAdhanMonth
import com.example.myqiblaprayer.data.remote.AlAdhanResponse
import com.example.myqiblaprayer.data.remote.toMonthSchedule
import com.example.myqiblaprayer.ui.theme.AppThemePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

class PrayerLogicTest {
    @Test
    fun localCouncilsMapToAlAdhanMethods() {
        assertEquals(11, AuthorityResolver.resolve("SG", "Singapore", 1.35, 103.82).method.id)
        assertEquals("MUIS (Singapore)", AuthorityResolver.resolve("SG", "Singapore", 1.35, 103.82).label)
        assertEquals(17, AuthorityResolver.resolve("MY", "Malaysia", 3.1, 101.7).method.id)
        assertEquals("JAKIM (Malaysia)", AuthorityResolver.resolve("MY", "Malaysia", 3.1, 101.7).label)
        assertEquals(20, AuthorityResolver.resolve("ID", "Indonesia", -6.2, 106.8).method.id)
        assertEquals("Kemenag (Indonesia)", AuthorityResolver.resolve("ID", "Indonesia", -6.2, 106.8).label)
        val brunei = AuthorityResolver.resolve("BN", "Brunei", 4.9, 114.9)
        assertEquals(11, brunei.method.id)
        assertEquals("MUIS (Brunei)", brunei.label)
    }

    @Test
    fun regionalFallbackCoversTheRequestedExamples() {
        assertEquals(3, AuthorityResolver.resolve("JP", "Japan", 35.6, 139.7).method.id)
        assertEquals("Muslim World League (Japan)", AuthorityResolver.resolve("JP", "Japan", 35.6, 139.7).label)
        assertEquals(3, AuthorityResolver.resolve("AU", "Australia", -33.8, 151.2).method.id)
        assertEquals(3, AuthorityResolver.resolve("TH", "Thailand", 13.7, 100.5).method.id)
        assertEquals(3, AuthorityResolver.resolve("GB", "United Kingdom", 51.5, -0.12).method.id)
        assertEquals(8, AuthorityResolver.resolve("AE", "United Arab Emirates", 25.2, 55.3).method.id)
        assertEquals("Gulf / Dubai (UAE)", AuthorityResolver.resolve("AE", "United Arab Emirates", 25.2, 55.3).label)
        assertEquals(2, AuthorityResolver.resolve("US", "United States", 40.7, -74.0).method.id)
        assertEquals(4, AuthorityResolver.resolve("SA", "Saudi Arabia", 21.4, 39.8).method.id)
    }

    @Test
    fun manualOverrideWinsOverTheCountry() {
        val resolved = AuthorityResolver.resolve("MY", "Malaysia", 3.1, 101.7, overrideMethodId = 3)
        assertEquals(CalculationMethod.MWL, resolved.method)
        assertEquals("Muslim World League", resolved.label)
    }

    @Test
    fun coordinatesChooseARegionalMethodWhenTheCountryIsUnknown() {
        assertEquals(CalculationMethod.ISNA, AuthorityResolver.automatic(null, null, 40.7, -74.0).method)
        assertEquals(CalculationMethod.MWL, AuthorityResolver.automatic(null, null, 35.6, 139.7).method)
        assertEquals(CalculationMethod.MWL, AuthorityResolver.automatic(null, null, -33.8, 151.2).method)
        assertEquals(CalculationMethod.GULF, AuthorityResolver.automatic(null, null, 25.2, 55.3).method)
        assertEquals(CalculationMethod.MAKKAH, AuthorityResolver.automatic(null, null, 21.5, 39.8).method)
        assertEquals(CalculationMethod.MUIS, AuthorityResolver.automatic(null, null, 1.35, 103.82).method)
        assertEquals(CalculationMethod.JAKIM, AuthorityResolver.automatic(null, null, 3.14, 101.69).method)
        assertEquals(CalculationMethod.KEMENAG, AuthorityResolver.automatic(null, null, -6.2, 106.8).method)
    }

    @Test
    fun muisAfternoonTimesNormalizeToTwentyFourHour() {
        assertEquals("13:00", MuisTimes.normalize("Zohor", "01:00"))
        assertEquals("13:10", MuisTimes.normalize("Zohor", "1:10"))
        assertEquals("12:53", MuisTimes.normalize("Zohor", "12:53"))
        assertEquals("13:00", MuisTimes.normalize("Zohor", "13:00"))
        assertEquals("16:16", MuisTimes.normalize("Asar", "04:16"))
        assertEquals("16:16", MuisTimes.normalize("Asar", "16:16"))
        assertEquals("18:54", MuisTimes.normalize("Maghrib", "06:54"))
        assertEquals("18:54", MuisTimes.normalize("Maghrib", "18:54"))
        assertEquals("20:07", MuisTimes.normalize("Isyak", "08:07"))
        assertEquals("20:07", MuisTimes.normalize("Isyak", "20:07"))
        assertEquals("05:28", MuisTimes.normalize("Subuh", "05:28"))
        assertEquals("06:50", MuisTimes.normalize("Syuruk", "06:50"))
    }

    @Test
    fun muisCsvKeepsOfficialNovemberTimes() {
        val csv = """
            Date,Day,Subuh,Syuruk,Zohor,Asar,Maghrib,Isyak
            2024-01-01,Mon,05:44,07:07,01:10,04:34,07:10,08:25
            2026-11-24,Tues,05:28,06:50,12:53,16:16,18:54,20:07
        """.trimIndent()
        val days = MuisTimes.daysFromCsv(csv, 2026, 11)
        assertEquals(1, days.size)
        assertEquals("2026-11-24", days.single().date)
        assertEquals("05:28", days.single().fajr)
        assertEquals("06:50", days.single().sunrise)
        assertEquals("12:53", days.single().dhuhr)
        assertEquals("16:16", days.single().asr)
        assertEquals("18:54", days.single().maghrib)
        assertEquals("20:07", days.single().isha)
        val january = MuisTimes.daysFromCsv(csv, 2024, 1).single()
        assertEquals("13:10", january.dhuhr)
        assertEquals("16:34", january.asr)
        assertEquals("19:10", january.maghrib)
        assertEquals("20:25", january.isha)
    }

    @Test
    fun muisParsesSlashDatesMeridiemAndSeconds() {
        val csv = """
            "Date","Subuh","Syuruk","Zohor","Asar","Maghrib","Isyak"
            "28/11/2026","05:29:00","06:52:00","1:10 PM","4:18 PM","6:55 PM","8:09 PM"
            2026-11-29T00:00:00,05:29,06:52,12:54:00,16:18:00,18:55:00,20:09:00
        """.trimIndent()
        val days = MuisTimes.daysFromCsv(csv, 2026, 11)
        assertEquals(listOf("2026-11-28", "2026-11-29"), days.map { it.date })
        assertEquals("13:10", days[0].dhuhr)
        assertEquals("16:18", days[0].asr)
        assertEquals("18:55", days[0].maghrib)
        assertEquals("20:09", days[0].isha)
        assertEquals("12:54", days[1].dhuhr)
        assertEquals("18:55", days[1].maghrib)
        assertEquals("20:09", days[1].isha)
        val rows = listOf(
            mapOf(
                "Date" to "28 Nov 2026",
                "Subuh" to "05:29",
                "Syuruk" to "06:52",
                "Zohor" to "12:54 PM",
                "Asar" to "16:18",
                "Maghrib" to "06:55 PM",
                "Isyak" to "08:09 pm",
            ),
        )
        val named = MuisTimes.daysFromRows(rows, 2026, 11).single()
        assertEquals("2026-11-28", named.date)
        assertEquals("12:54", named.dhuhr)
        assertEquals("18:55", named.maghrib)
        assertEquals("20:09", named.isha)
    }

    @Test
    fun clockTimesDropTheTimezoneSuffix() {
        assertEquals("05:32", ClockTimes.normalize("05:32 (+08)"))
        assertEquals("05:07", ClockTimes.normalize("5:07 (WIB)"))
    }

    @Test
    fun smootherCrossesMidnightOnTheShortArc() {
        val smoother = AngleSmoother(alpha = 0.5f)
        smoother.smooth(350f)
        assertEquals(0f, smoother.smooth(10f), 0.01f)
    }

    @Test
    fun nextPrayerSkipsSunriseAndRollsToTomorrow() {
        val zone = ZoneId.of("Asia/Singapore")
        val months = listOf(sampleMonth())
        val beforeFajr = ZonedDateTime.of(2026, 11, 24, 5, 0, 0, 0, zone)
        assertEquals(PrayerSlot.FAJR, PrayerSchedule.nextMoment(months, beforeFajr)?.slot)

        val afterFajr = ZonedDateTime.of(2026, 11, 24, 6, 0, 0, 0, zone)
        assertEquals(PrayerSlot.DHUHR, PrayerSchedule.nextMoment(months, afterFajr)?.slot)

        val afterIsha = ZonedDateTime.of(2026, 11, 24, 21, 0, 0, 0, zone)
        val next = PrayerSchedule.nextMoment(months, afterIsha)
        assertEquals(PrayerSlot.FAJR, next?.slot)
        assertEquals(25, next?.dateTime?.dayOfMonth)

        val board = PrayerSchedule.board(months, afterFajr)
        assertEquals("Zohor", board?.next?.slot?.title)
        assertTrue(board?.rows?.first { it.slot == PrayerSlot.DHUHR }?.highlighted == true)
        assertFalse(board?.rows?.first { it.slot == PrayerSlot.SUNRISE }?.highlighted == true)
        assertEquals(6, board?.rows?.size)
    }

    @Test
    fun countdownFormatsHoursAndMinutes() {
        assertEquals("2h 05m 09s", PrayerSchedule.formatCountdown(Duration.ofSeconds(2 * 3600 + 5 * 60 + 9), true))
        assertEquals("2h 5m", PrayerSchedule.formatCountdown(Duration.ofSeconds(2 * 3600 + 5 * 60 + 9), false))
        assertEquals("now", PrayerSchedule.formatCountdown(Duration.ZERO, false))
    }

    @Test
    fun widgetShowsFiveObligatoryTimesAndHighlightsTheNext() {
        val zone = ZoneId.of("Asia/Singapore")
        val model = PrayerSchedule.widgetModel(
            city = "Singapore",
            authority = "MUIS (Singapore)",
            months = listOf(sampleMonth()),
            now = ZonedDateTime.of(2026, 11, 24, 7, 0, 0, 0, zone),
        )
        assertEquals(listOf("Subuh", "Zohor", "Asar", "Maghrib", "Isyak"), model.prayers.map { it.name })
        assertEquals("Zohor", model.nextName)
        assertEquals("13:00", model.nextTime)
        assertTrue(model.prayers.first { it.name == "Zohor" }.highlighted)
        assertEquals("Singapore", model.locationLabel)
        assertEquals("MUIS (Singapore)", model.authorityLabel)
        val zohor = ZonedDateTime.of(2026, 11, 24, 13, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(zohor, model.nextEpochMillis)
        assertFalse(PrayerSchedule.hasReached(zohor - 1, zohor))
        assertTrue(PrayerSchedule.hasReached(zohor, zohor))
    }

    @Test
    fun widgetCountsDownToSyurukAndAlarmsAtMidnight() {
        val zone = ZoneId.of("Asia/Singapore")
        val months = listOf(sampleMonth())
        val beforeSunrise = ZonedDateTime.of(2026, 11, 24, 6, 0, 0, 0, zone)
        val model = PrayerSchedule.widgetModel(
            city = "Singapore",
            authority = "MUIS (Singapore)",
            months = months,
            now = beforeSunrise,
        )
        val syuruk = ZonedDateTime.of(2026, 11, 24, 6, 50, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("Syuruk", model.nextName)
        assertEquals(syuruk, model.nextEpochMillis)
        assertEquals(syuruk, PrayerSchedule.nextWidgetAlarmMillis(months, beforeSunrise))
        assertFalse(model.prayers.any { it.highlighted })
        assertFalse(PrayerSchedule.hasReached(syuruk - 60_000L, syuruk))

        val afterIsha = ZonedDateTime.of(2026, 11, 24, 21, 0, 0, 0, zone)
        val midnight = ZonedDateTime.of(2026, 11, 25, 0, 0, 1, 0, zone).toInstant().toEpochMilli()
        assertEquals(midnight, PrayerSchedule.nextWidgetAlarmMillis(months, afterIsha))
    }

    @Test
    fun weekListsSevenDaysAndCrossesIntoTheNextMonth() {
        val zone = ZoneId.of("Asia/Singapore")
        val november = MonthSchedule(
            year = 2026,
            month = 11,
            latitude = 1.35,
            longitude = 103.82,
            methodId = 11,
            timezone = "Asia/Singapore",
            days = (25..30).map { dated(2026, 11, it) },
        )
        val december = MonthSchedule(
            year = 2026,
            month = 12,
            latitude = 1.35,
            longitude = 103.82,
            methodId = 11,
            timezone = "Asia/Singapore",
            days = (1..6).map { dated(2026, 12, it) },
        )
        val week = PrayerSchedule.week(
            months = listOf(november, december),
            now = ZonedDateTime.of(2026, 11, 25, 9, 0, 0, 0, zone),
        )
        assertEquals(7, week.size)
        assertEquals("Today · Wed, 25 Nov", week.first().title)
        assertEquals("Hijri 25", week.first().hijri)
        assertTrue(week.first().isToday)
        assertEquals(
            listOf("Subuh", "Syuruk", "Zohor", "Asar", "Maghrib", "Isyak"),
            week.first().prayers.map { it.slot.title },
        )
        assertEquals("05:30", week.first().prayers.first().timeLabel)
        assertEquals("2026-12-01", week.last().date)
        assertEquals("Tue, 1 Dec", week.last().title)
        assertFalse(week.last().isToday)
    }

    @Test
    fun followingMonthIsRequestedOnlyWhenTheWeekLeavesThisMonth() {
        assertEquals(null, PrayerSchedule.followingMonth(LocalDate.of(2026, 11, 24)))
        assertEquals(YearMonth.of(2026, 12), PrayerSchedule.followingMonth(LocalDate.of(2026, 11, 25)))
        assertEquals(YearMonth.of(2027, 1), PrayerSchedule.followingMonth(LocalDate.of(2026, 12, 28)))
    }

    @Test
    fun storedThemeFallsBackToEmeraldGold() {
        assertEquals(AppThemePalette.EMERALD_GOLD, AppThemePalette.fromStored(null))
        assertEquals(AppThemePalette.EMERALD_GOLD, AppThemePalette.fromStored("unknown"))
        assertEquals(AppThemePalette.ROSE_PEARL, AppThemePalette.fromStored("ROSE_PEARL"))
        assertTrue(AppThemePalette.EMERALD_GOLD.isDark)
        assertTrue(AppThemePalette.MIDNIGHT_SAPPHIRE.isDark)
        assertFalse(AppThemePalette.ROSE_PEARL.isDark)
        assertFalse(AppThemePalette.ALABASTER_SAGE.isDark)
    }

    @Test
    fun apiTimingsAreNormalisedIntoAMonthSchedule() {
        val response = AlAdhanResponse(
            code = 200,
            data = listOf(
                AlAdhanDay(
                    timings = mapOf(
                        "Fajr" to "05:32 (+08)",
                        "Sunrise" to "06:55 (+08)",
                        "Dhuhr" to "13:04 (+08)",
                        "Asr" to "16:21 (+08)",
                        "Maghrib" to "19:10 (+08)",
                        "Isha" to "20:24 (+08)",
                    ),
                    date = AlAdhanDate(
                        gregorian = AlAdhanDateParts(day = "24", year = "2026", month = AlAdhanMonth(11, "November")),
                        hijri = AlAdhanDateParts(day = "14", year = "1448", month = AlAdhanMonth(6, "Jumada al-Akhirah")),
                    ),
                    meta = AlAdhanMeta(timezone = "Asia/Singapore"),
                ),
            ),
        )
        val month = response.toMonthSchedule(2026, 11, 1.35, 103.82, CalculationMethod.MUIS)
        assertEquals("Asia/Singapore", month.timezone)
        assertEquals("2026-11-24", month.days.single().date)
        assertEquals("05:32", month.days.single().fajr)
        assertEquals("14 Jumada al-Akhirah 1448 AH", month.days.single().hijri)
        assertEquals(11, month.methodId)
    }

    private fun sampleMonth(): MonthSchedule {
        return MonthSchedule(
            year = 2026,
            month = 11,
            latitude = 1.35,
            longitude = 103.82,
            methodId = 11,
            timezone = "Asia/Singapore",
            days = listOf(
                day(24),
                day(25),
            ),
        )
    }

    private fun day(day: Int) = dated(2026, 11, day)

    private fun dated(year: Int, month: Int, day: Int) = DaySchedule(
        date = "%04d-%02d-%02d".format(year, month, day),
        gregorian = "Day $day",
        hijri = "Hijri $day",
        fajr = "05:30",
        sunrise = "06:50",
        dhuhr = "13:00",
        asr = "16:20",
        maghrib = "19:05",
        isha = "20:20",
    )
}
