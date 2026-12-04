package com.example.myqiblaprayer.data.remote

import com.example.myqiblaprayer.data.cache.DaySchedule
import com.example.myqiblaprayer.data.cache.MonthSchedule
import com.example.myqiblaprayer.domain.CalculationMethod
import com.example.myqiblaprayer.domain.ClockTimes
import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

interface AlAdhanApi {
    @GET("v1/calendar/{year}/{month}")
    suspend fun monthCalendar(
        @Path("year") year: Int,
        @Path("month") month: Int,
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("method") method: Int,
        @Query("school") school: Int,
        @Query("tune") tune: String? = null,
    ): AlAdhanResponse

    companion object {
        fun create(): AlAdhanApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val request = chain.request().newBuilder()
                        .header("Accept", "application/json")
                        .header("User-Agent", "MyQiblaPrayer/1.0 (Android)")
                        .build()
                    chain.proceed(request)
                }
                .build()
            return Retrofit.Builder()
                .baseUrl("https://api.aladhan.com/")
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(AlAdhanApi::class.java)
        }
    }
}

data class AlAdhanResponse(
    val code: Int? = null,
    val data: List<AlAdhanDay>? = null,
)

data class AlAdhanDay(
    val timings: Map<String, String>? = null,
    val date: AlAdhanDate? = null,
    val meta: AlAdhanMeta? = null,
)

data class AlAdhanDate(
    val gregorian: AlAdhanDateParts? = null,
    val hijri: AlAdhanDateParts? = null,
)

data class AlAdhanDateParts(
    val day: String? = null,
    val year: String? = null,
    val month: AlAdhanMonth? = null,
)

data class AlAdhanMonth(
    val number: Int? = null,
    val en: String? = null,
)

data class AlAdhanMeta(
    val timezone: String? = null,
    @SerializedName("method") val method: AlAdhanMethod? = null,
)

data class AlAdhanMethod(
    val id: Int? = null,
    val name: String? = null,
)

private val gregorianLabel: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH)

fun AlAdhanResponse.toMonthSchedule(
    year: Int,
    month: Int,
    latitude: Double,
    longitude: Double,
    method: CalculationMethod,
): MonthSchedule {
    val source = data.orEmpty()
    if (source.isEmpty()) error("Prayer calendar was empty")
    val days = source.map { it.toDay() }.sortedBy { it.date }
    val timezone = source.firstNotNullOfOrNull { day ->
        day.meta?.timezone?.takeIf { it.isNotBlank() }
    } ?: ZoneId.systemDefault().id
    return MonthSchedule(
        year = year,
        month = month,
        latitude = latitude,
        longitude = longitude,
        methodId = method.id,
        timezone = timezone,
        days = days,
    )
}

private fun AlAdhanDay.toDay(): DaySchedule {
    val timings = timings ?: error("Missing timings")
    val gregorian = date?.gregorian ?: error("Missing Gregorian date")
    val day = gregorian.day?.toIntOrNull() ?: error("Missing day")
    val month = gregorian.month?.number ?: error("Missing month")
    val year = gregorian.year?.toIntOrNull() ?: error("Missing year")
    val iso = LocalDate.of(year, month, day)
    val hijri = date?.hijri
    val hijriLabel = listOfNotNull(
        hijri?.day?.takeIf { it.isNotBlank() },
        hijri?.month?.en?.takeIf { it.isNotBlank() },
        hijri?.year?.takeIf { it.isNotBlank() },
    ).joinToString(" ").let { if (it.isBlank()) "" else "$it AH" }
    return DaySchedule(
        date = iso.toString(),
        gregorian = iso.format(gregorianLabel),
        hijri = hijriLabel,
        fajr = ClockTimes.normalize(timings.time("Fajr")),
        sunrise = ClockTimes.normalize(timings.time("Sunrise")),
        dhuhr = ClockTimes.normalize(timings.time("Dhuhr")),
        asr = ClockTimes.normalize(timings.time("Asr")),
        maghrib = ClockTimes.normalize(timings.time("Maghrib")),
        isha = ClockTimes.normalize(timings.time("Isha")),
    )
}

private fun Map<String, String>.time(key: String): String {
    return this[key]
        ?: entries.firstOrNull { it.key.startsWith(key, ignoreCase = true) }?.value
        ?: error("Missing $key")
}
