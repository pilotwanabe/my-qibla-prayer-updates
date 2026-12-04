package com.example.myqiblaprayer.data.remote

import com.example.myqiblaprayer.data.cache.MonthSchedule
import com.example.myqiblaprayer.domain.CalculationMethod
import com.example.myqiblaprayer.domain.MuisTimes
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.HttpURLConnection
import java.net.URI
import java.time.YearMonth
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Official MUIS timetable from data.gov.sg. Datastore search is exact-match, so a month
 * is requested as the full list of dates. The open dataset download is the full timetable
 * used when that search is blocked or empty. The signed CSV link is fetched without
 * OkHttp, which would re-encode the signature and make S3 reject it.
 */
class MuisTimetable(
    private val client: OkHttpClient,
    private val gson: Gson,
) {
    fun fetchMonth(year: Int, month: Int, latitude: Double, longitude: Double): MonthSchedule {
        val expected = YearMonth.of(year, month).lengthOfMonth()
        val searched = runCatching { searchExactMonth(year, month) }.getOrDefault(emptyList())
        val days = if (searched.size >= expected) {
            searched
        } else {
            val downloaded = runCatching { downloadCsv(year, month) }.getOrDefault(emptyList())
            when {
                downloaded.size >= searched.size && downloaded.isNotEmpty() -> downloaded
                searched.isNotEmpty() -> searched
                else -> emptyList()
            }
        }
        if (days.isEmpty()) {
            error("MUIS timetable had no days for %04d-%02d".format(Locale.US, year, month))
        }
        return MonthSchedule(
            year = year,
            month = month,
            latitude = latitude,
            longitude = longitude,
            methodId = CalculationMethod.MUIS.id,
            timezone = "Asia/Singapore",
            days = days,
        )
    }

    private fun searchExactMonth(year: Int, month: Int): List<com.example.myqiblaprayer.data.cache.DaySchedule> {
        val length = YearMonth.of(year, month).lengthOfMonth()
        val filters = buildString {
            append("{\"Date\":[")
            for (day in 1..length) {
                if (day > 1) append(',')
                append('"')
                append("%04d-%02d-%02d".format(Locale.US, year, month, day))
                append('"')
            }
            append("]}")
        }
        val url = "https://data.gov.sg/api/action/datastore_search".toHttpUrl().newBuilder()
            .addQueryParameter("resource_id", RESOURCE_ID)
            .addQueryParameter("limit", "40")
            .addQueryParameter("filters", filters)
            .build()
        val rows = parseRecords(get(url.toString()))
        return MuisTimes.daysFromRows(rows, year, month)
    }

    private fun downloadCsv(year: Int, month: Int): List<com.example.myqiblaprayer.data.cache.DaySchedule> {
        val csv = getPresigned(awaitDownloadUrl())
        return MuisTimes.daysFromCsv(csv, year, month)
    }

    private fun awaitDownloadUrl(): String {
        pollUrl()?.let { return it }
        runCatching { get("$OPEN_API/initiate-download") }
        repeat(5) { attempt ->
            if (attempt > 0) Thread.sleep(400L * attempt)
            pollUrl()?.let { return it }
        }
        error("MUIS dataset download was not ready")
    }

    private fun pollUrl(): String? {
        val envelope = runCatching { poll() }.getOrNull() ?: return null
        val data = envelope.data ?: return null
        val status = data.status?.uppercase(Locale.US)
        if (status == "DOWNLOAD_FAILED" || status == "FAILURE" || status == "FAILED") return null
        val url = data.url?.takeIf { it.startsWith("http") } ?: return null
        if (status != null && status != "DOWNLOAD_SUCCESS" && status != "SUCCESS") return null
        return url
    }

    private fun poll(): PollEnvelope? {
        val body = get("$OPEN_API/poll-download")
        return gson.fromJson(body, PollEnvelope::class.java)
    }

    private fun parseRecords(body: String): List<Map<String, String>> {
        val root = JsonParser.parseString(body).asJsonObject
        val success = root.get("success")
        if (success != null && success.isJsonPrimitive && success.asJsonPrimitive.isBoolean && !success.asBoolean) {
            return emptyList()
        }
        val records = root.getAsJsonObject("result")?.getAsJsonArray("records") ?: return emptyList()
        return records.mapNotNull { element ->
            if (!element.isJsonObject) return@mapNotNull null
            element.asJsonObject.entrySet().associate { (key, value) -> key to jsonText(value) }
        }
    }

    private fun jsonText(value: JsonElement?): String {
        if (value == null || value.isJsonNull || !value.isJsonPrimitive) return ""
        val primitive = value.asJsonPrimitive
        return when {
            primitive.isString -> primitive.asString
            primitive.isNumber -> primitive.asNumber.toString()
            primitive.isBoolean -> primitive.asBoolean.toString()
            else -> ""
        }
    }

    private fun get(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/csv, */*")
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful || looksLikeHtml(body)) {
                error("MUIS request failed (${response.code})")
            }
            return body
        }
    }

    private fun getPresigned(url: String): String {
        val connection = openPresigned(url)
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299 || looksLikeHtml(body)) {
                error("MUIS dataset download failed ($code)")
            }
            return body
        } finally {
            connection.disconnect()
        }
    }

    private fun openPresigned(url: String): HttpURLConnection {
        val connection = try {
            URI(url).toURL().openConnection()
        } catch (_: Exception) {
            java.net.URL(url).openConnection()
        }
        return (connection as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("Accept", "text/csv, */*")
            setRequestProperty("User-Agent", USER_AGENT)
        }
    }

    private fun looksLikeHtml(body: String): Boolean {
        val trimmed = body.trimStart()
        return trimmed.startsWith("<!DOCTYPE", ignoreCase = true) ||
            trimmed.startsWith("<html", ignoreCase = true)
    }

    companion object {
        const val RESOURCE_ID = "d_a6a206cba471fe04b62dd886ef5eaf22"
        private const val OPEN_API =
            "https://api-open.data.gov.sg/v1/public/api/datasets/$RESOURCE_ID"
        private const val USER_AGENT = "MyQiblaPrayer/1.0.2 (Android)"

        /** AlAdhan minute offsets that follow MUIS rounding: Imsak, Fajr, Sunrise, Dhuhr, Asr, Maghrib, Sunset, Isha, Midnight. */
        const val ALADHAN_TUNE = "0,1,1,2,1,2,1,0,0"

        fun create(): MuisTimetable {
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .build()
            return MuisTimetable(client, Gson())
        }
    }
}

data class PollEnvelope(
    val code: Int? = null,
    val data: PollData? = null,
)

data class PollData(
    val status: String? = null,
    val url: String? = null,
)
