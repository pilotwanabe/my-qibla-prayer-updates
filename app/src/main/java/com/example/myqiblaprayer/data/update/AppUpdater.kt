package com.example.myqiblaprayer.data.update

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.myqiblaprayer.BuildConfig
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Headers
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

sealed class UpdateCheckResult {
    data class UpdateAvailable(
        val version: String,
        val notes: String,
        val downloadUrl: String,
    ) : UpdateCheckResult()

    data object UpToDate : UpdateCheckResult()
}

enum class InstallResult {
    OpenedInstaller,
    NeedsPermission,
}

internal data class GithubRelease(
    @SerializedName("tag_name") val tagName: String? = null,
    val body: String? = null,
    val assets: List<GithubAsset>? = null,
)

internal data class GithubAsset(
    val name: String? = null,
    @SerializedName("browser_download_url") val browserDownloadUrl: String? = null,
)

class AppUpdater {
    private val api: GithubReleasesApi = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(sharedClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(GithubReleasesApi::class.java)

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME,
    ): UpdateCheckResult {
        val release = api.latest()
        return interpretRelease(release, currentVersion)
    }

    suspend fun downloadAndInstallApk(
        context: Context,
        downloadUrl: String,
        onProgress: (Float) -> Unit,
    ): InstallResult {
        val apk = withContext(Dispatchers.IO) {
            downloadApk(sharedClient, context, downloadUrl, onProgress)
        }
        return withContext(Dispatchers.Main.immediate) {
            if (!context.packageManager.canRequestPackageInstalls()) {
                openInstallPermissionSettings(context)
                InstallResult.NeedsPermission
            } else {
                startPackageInstaller(context, apk)
                InstallResult.OpenedInstaller
            }
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun launchInstaller(context: Context) {
        val apk = cachedApk(context)
        if (!apk.isFile || apk.length() <= 0L) {
            error("Update file is missing. Check for updates again.")
        }
        startPackageInstaller(context, apk)
    }

    private fun startPackageInstaller(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            clipData = ClipData.newRawUri("update", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private companion object {
        const val APK_MIME = "application/vnd.android.package-archive"

        val sharedClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", "MyQiblaPrayer/${BuildConfig.VERSION_NAME} (Android)")
                    .build()
                chain.proceed(request)
            }
            .build()
    }
}

private interface GithubReleasesApi {
    @Headers(
        "Accept: application/vnd.github+json",
        "X-GitHub-Api-Version: 2022-11-28",
    )
    @GET("repos/pilotwanabe/my-qibla-prayer-updates/releases/latest")
    suspend fun latest(): GithubRelease
}

internal fun interpretRelease(release: GithubRelease, currentVersion: String): UpdateCheckResult {
    val latest = normalizeVersion(release.tagName.orEmpty())
    if (latest.isEmpty()) error("Release is missing a version tag.")
    val apkUrl = release.assets.orEmpty().firstOrNull { it.isApk() }?.browserDownloadUrl
    if (isNewerVersion(latest, currentVersion) && !apkUrl.isNullOrBlank()) {
        return UpdateCheckResult.UpdateAvailable(
            version = latest,
            notes = release.body.orEmpty().trim(),
            downloadUrl = apkUrl,
        )
    }
    return UpdateCheckResult.UpToDate
}

internal fun isNewerVersion(latest: String, current: String): Boolean {
    val left = versionNumbers(normalizeVersion(latest))
    val right = versionNumbers(normalizeVersion(current))
    if (left.isEmpty()) return false
    val count = maxOf(left.size, right.size)
    for (index in 0 until count) {
        val leftPart = left.getOrElse(index) { 0 }
        val rightPart = right.getOrElse(index) { 0 }
        if (leftPart != rightPart) return leftPart > rightPart
    }
    return false
}

internal fun normalizeVersion(raw: String): String {
    return raw.trim()
        .removePrefix("v")
        .removePrefix("V")
        .substringBefore('+')
        .substringBefore('-')
        .trim()
}

private fun versionNumbers(normalized: String): List<Int> {
    if (normalized.isEmpty()) return emptyList()
    return normalized.split('.').map { part ->
        if (part.isEmpty() || part.any { !it.isDigit() }) return emptyList()
        part.toIntOrNull() ?: return emptyList()
    }
}

private fun GithubAsset.isApk(): Boolean {
    if (browserDownloadUrl.isNullOrBlank()) return false
    val name = name?.substringBefore('?').orEmpty()
    if (name.endsWith(".apk", ignoreCase = true)) return true
    return browserDownloadUrl.substringBefore('?').endsWith(".apk", ignoreCase = true)
}

private suspend fun downloadApk(
    client: OkHttpClient,
    context: Context,
    downloadUrl: String,
    onProgress: (Float) -> Unit,
): File {
    if (downloadUrl.isBlank()) error("Update is missing a download link.")
    val directory = File(context.cacheDir, "updates").apply { mkdirs() }
    val target = File(directory, "update.apk")
    val partial = File(directory, "update.apk.partial")
    if (partial.exists()) partial.delete()
    try {
        val request = okhttp3.Request.Builder()
            .url(downloadUrl)
            .header("Accept", "*/*")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Download failed (${response.code})")
            val body = response.body ?: error("Download was empty")
            val total = body.contentLength()
            onProgress(0f)
            body.byteStream().use { input ->
                partial.outputStream().buffered().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var downloaded = 0L
                    var lastPercent = -1
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0L) {
                            val percent = ((downloaded * 100L) / total).toInt().coerceIn(0, 99)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent / 100f)
                            }
                        }
                    }
                }
            }
        }
        if (partial.length() < 4L || !partial.startsWithZipMagic()) {
            partial.delete()
            error("Downloaded file is not an APK")
        }
        if (target.exists() && !target.delete()) {
            error("Couldn't replace the previous update file")
        }
        if (!partial.renameTo(target)) {
            partial.copyTo(target, overwrite = true)
            partial.delete()
        }
        onProgress(1f)
        return target
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        partial.delete()
        throw cancelled
    } catch (error: Exception) {
        partial.delete()
        throw error
    }
}

private fun File.startsWithZipMagic(): Boolean {
    return inputStream().use { input ->
        val header = ByteArray(2)
        input.read(header) == 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()
    }
}

private fun cachedApk(context: Context): File = File(context.cacheDir, "updates/update.apk")
