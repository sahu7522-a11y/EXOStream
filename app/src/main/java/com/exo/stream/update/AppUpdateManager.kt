package com.exo.stream.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.exo.stream.BuildConfig
import com.exo.stream.data.AppUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * In-place app update checker & APK installer using GitHub Releases + FileProvider.
 * Supports both public and private GitHub repos (via optional read-only token).
 * Paired with consistent applicationId + persistent release keystore signing in CI,
 * every update installs right on top of the existing app keeping Watch History,
 * Offline Downloads, Settings, and Google Sign-In cookies intact.
 */
class AppUpdateManager(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun checkForUpdate(
        githubRepo: String,
        githubToken: String = ""
    ): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        val cleanRepo = githubRepo.trim().removePrefix("https://github.com/").trim('/')
        if (cleanRepo.isBlank() || !cleanRepo.contains('/')) {
            return@withContext Result.failure(
                IllegalArgumentException("Enter your GitHub repository as owner/repo (e.g. sahu7522-a11y/EXOStream).")
            )
        }
        runCatching {
            val url = "https://api.github.com/repos/$cleanRepo/releases/latest"
            val reqBuilder = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
            val token = githubToken.trim()
            if (token.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $token")
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                if (response.code == 404) {
                    throw IllegalStateException(
                        "Release nahi mili (HTTP 404). Agar repo private hai to Settings mein read-only GitHub token dalein ya repo public karein."
                    )
                }
                if (response.code == 401 || response.code == 403) {
                    throw IllegalStateException("GitHub token invalid ya expired hai (HTTP ${response.code}).")
                }
                if (!response.isSuccessful) {
                    throw IllegalStateException("GitHub API returned HTTP ${response.code}.")
                }

                val json = JSONObject(response.body?.string().orEmpty())
                val tag = json.optString("tag_name", "").removePrefix("v").removePrefix("V")
                val title = json.optString("name", "Release $tag")
                val notes = json.optString("body", "Bug fixes and performance improvements.")
                val assets = json.optJSONArray("assets")

                var apkUrl = ""
                var apkName = "EXOStream-$tag.apk"
                var apkSize = 0L

                if (assets != null) {
                    var fallbackApkUrl = ""
                    var fallbackApkName = ""
                    var fallbackApkSize = 0L
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "")
                        if (!name.endsWith(".apk", ignoreCase = true)) continue
                        // Private repos require the API asset endpoint with Accept: application/octet-stream
                        val candidateUrl = if (token.isNotBlank()) {
                            asset.optString("url", asset.optString("browser_download_url", ""))
                        } else {
                            asset.optString("browser_download_url", "")
                        }
                        if (name.contains("release", ignoreCase = true)) {
                            apkUrl = candidateUrl
                            apkName = name
                            apkSize = asset.optLong("size", 0L)
                            break
                        } else if (fallbackApkUrl.isBlank()) {
                            fallbackApkUrl = candidateUrl
                            fallbackApkName = name
                            fallbackApkSize = asset.optLong("size", 0L)
                        }
                    }
                    if (apkUrl.isBlank() && fallbackApkUrl.isNotBlank()) {
                        apkUrl = fallbackApkUrl
                        apkName = fallbackApkName
                        apkSize = fallbackApkSize
                    }
                }

                val current = BuildConfig.VERSION_NAME
                val isNewer = compareVersions(tag, current) > 0 && apkUrl.isNotBlank()
                AppUpdateInfo(
                    latestVersion = tag.ifBlank { current },
                    currentVersion = current,
                    releaseTitle = title,
                    releaseNotes = notes,
                    apkDownloadUrl = apkUrl,
                    apkFileName = apkName,
                    apkSizeBytes = apkSize,
                    isUpdateAvailable = isNewer
                )
            }
        }
    }

    suspend fun downloadApk(
        update: AppUpdateInfo,
        githubToken: String = "",
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { it.delete() }
            val outFile = File(updatesDir, update.apkFileName.ifBlank { "EXOStream-update.apk" })

            val reqBuilder = Request.Builder().url(update.apkDownloadUrl)
            val token = githubToken.trim()
            if (token.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $token")
                reqBuilder.header("Accept", "application/octet-stream")
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("APK download failed: HTTP ${response.code}")
                }
                val body = response.body ?: throw IllegalStateException("Empty APK response")
                val total = body.contentLength().takeIf { it > 0L } ?: update.apkSizeBytes
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                        output.flush()
                    }
                }
            }
            onProgress(1f)
            outFile
        }
    }

    fun installApkInPlace(apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            return false
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
        return true
    }

    private fun compareVersions(a: String, b: String): Int {
        val partsA = a.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val partsB = b.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val pa = partsA.getOrElse(i) { 0 }
            val pb = partsB.getOrElse(i) { 0 }
            if (pa != pb) return pa.compareTo(pb)
        }
        return 0
    }
}
