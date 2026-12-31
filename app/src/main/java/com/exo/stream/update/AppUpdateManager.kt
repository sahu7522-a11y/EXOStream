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
 * Paired with consistent applicationId + persistent release keystore signing in CI,
 * users update seamlessly without ever uninstalling or losing Watch History / Google Sign-In.
 */
class AppUpdateManager(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun checkForUpdate(githubRepo: String): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        val cleanRepo = githubRepo.trim().removePrefix("https://github.com/").trim('/')
        if (cleanRepo.isBlank() || !cleanRepo.contains('/')) {
            return@withContext Result.failure(
                IllegalArgumentException("Enter your GitHub repository as owner/repo (e.g. username/EXOStream).")
            )
        }
        runCatching {
            val url = "https://api.github.com/repos/$cleanRepo/releases/latest"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .build()

            client.newCall(request).execute().use { response ->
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
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "")
                            apkName = name
                            apkSize = asset.optLong("size", 0L)
                            break
                        }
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
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { it.delete() }
            val outFile = File(updatesDir, update.apkFileName.ifBlank { "EXOStream-update.apk" })

            val request = Request.Builder().url(update.apkDownloadUrl).build()
            client.newCall(request).execute().use { response ->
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
