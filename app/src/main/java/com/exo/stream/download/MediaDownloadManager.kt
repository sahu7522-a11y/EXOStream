package com.exo.stream.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Environment
import androidx.core.app.NotificationCompat
import com.exo.stream.R
import com.exo.stream.data.DownloadRecord
import com.exo.stream.data.DownloadStatus
import com.exo.stream.data.ExoDatabase
import com.exo.stream.data.MediaItemModel
import com.exo.stream.data.StreamSourceType
import com.exo.stream.data.formatBytes
import com.exo.stream.data.isDirectDownloadUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Real resumable HTTP offline downloader for direct playable media URLs (MP4/WebM/M4V/MKV/MP3).
 * Fixes:
 * - Cancels open OkHttp Call immediately on pause/delete so sockets close right away.
 * - Checks coroutine `ensureActive()` inside the read loop.
 * - Treats HTTP 416 Range Not Satisfiable as COMPLETED instead of FAILED.
 * - Handles non-range HTTP 200 overwrites cleanly.
 */
class MediaDownloadManager(
    private val context: Context,
    private val database: ExoDatabase
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeCalls = ConcurrentHashMap<String, Call>()
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val downloadDir: File
        get() {
            val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            return File(base, "exo_media").apply { mkdirs() }
        }

    init {
        ensureNotificationChannel()
    }

    fun startDownload(item: MediaItemModel): Result<Unit> {
        if (item.sourceType == StreamSourceType.WEB_STREAM || !isDirectDownloadUrl(item.streamUrl)) {
            return Result.failure(
                IllegalArgumentException(
                    "Only direct media links (MP4, WebM, MKV, M4V, MP3) can be downloaded offline. Online web streams play directly inside ✰ĖӾØ✰."
                )
            )
        }
        val extension = item.streamUrl.substringBefore('?').substringAfterLast('.', "mp4").lowercase()
        val safeName = item.id.replace(Regex("[^a-zA-Z0-9_-]"), "_") + ".$extension"
        val destFile = File(downloadDir, safeName)

        launchDownloadJob(
            id = item.id,
            title = item.title,
            channel = item.channel,
            sourceUrl = item.streamUrl,
            thumbnailUrl = item.thumbnailUrl,
            destFile = destFile
        )
        return Result.success(Unit)
    }

    fun resumeDownload(record: DownloadRecord) {
        launchDownloadJob(
            id = record.id,
            title = record.title,
            channel = record.channel,
            sourceUrl = record.sourceUrl,
            thumbnailUrl = record.thumbnailUrl,
            destFile = File(record.localPath)
        )
    }

    fun pauseDownload(id: String) {
        activeCalls.remove(id)?.cancel()
        activeJobs.remove(id)?.cancel()
        scope.launch {
            val current = database.downloadsFlow.value.firstOrNull { it.id == id } ?: return@launch
            val fileBytes = File(current.localPath).takeIf { it.exists() }?.length() ?: current.downloadedBytes
            database.upsertDownload(
                current.copy(
                    downloadedBytes = fileBytes,
                    status = DownloadStatus.PAUSED,
                    updatedAt = System.currentTimeMillis()
                )
            )
            notificationManager.cancel(id.hashCode())
        }
    }

    fun deleteDownload(record: DownloadRecord) {
        activeCalls.remove(record.id)?.cancel()
        activeJobs.remove(record.id)?.cancel()
        scope.launch {
            runCatching { File(record.localPath).delete() }
            database.deleteDownload(record.id)
            notificationManager.cancel(record.id.hashCode())
        }
    }

    fun toOfflineMediaItem(record: DownloadRecord): MediaItemModel = MediaItemModel(
        id = record.id,
        title = record.title,
        channel = "${record.channel} • Offline",
        description = "Downloaded offline (${formatBytes(record.downloadedBytes)})",
        streamUrl = "file://${record.localPath}",
        webUrl = record.sourceUrl,
        thumbnailUrl = record.thumbnailUrl,
        category = "Offline",
        sourceType = StreamSourceType.EXO_STREAM,
        isDownloadable = false
    )

    private fun launchDownloadJob(
        id: String,
        title: String,
        channel: String,
        sourceUrl: String,
        thumbnailUrl: String,
        destFile: File
    ) {
        activeCalls.remove(id)?.cancel()
        activeJobs.remove(id)?.cancel()
        val job = scope.launch {
            val existingBytes = if (destFile.exists()) destFile.length() else 0L
            database.upsertDownload(
                DownloadRecord(
                    id = id,
                    title = title,
                    channel = channel,
                    sourceUrl = sourceUrl,
                    thumbnailUrl = thumbnailUrl,
                    localPath = destFile.absolutePath,
                    downloadedBytes = existingBytes,
                    totalBytes = 0L,
                    status = DownloadStatus.DOWNLOADING
                )
            )

            try {
                val requestBuilder = Request.Builder().url(sourceUrl)
                if (existingBytes > 0L) {
                    requestBuilder.header("Range", "bytes=$existingBytes-")
                }

                val call = client.newCall(requestBuilder.build())
                activeCalls[id] = call

                call.execute().use { response ->
                    // HTTP 416 means our local file already matches or exceeds the full remote file size
                    if (response.code == 416 && existingBytes > 0L) {
                        database.upsertDownload(
                            DownloadRecord(
                                id = id,
                                title = title,
                                channel = channel,
                                sourceUrl = sourceUrl,
                                thumbnailUrl = thumbnailUrl,
                                localPath = destFile.absolutePath,
                                downloadedBytes = existingBytes,
                                totalBytes = existingBytes,
                                status = DownloadStatus.COMPLETED,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        showProgressNotification(id, title, existingBytes, existingBytes, true)
                        return@use
                    }

                    if (!response.isSuccessful && response.code != 206) {
                        throw IllegalStateException("HTTP ${response.code}: ${response.message}")
                    }
                    val body = response.body ?: throw IllegalStateException("Empty response body")
                    val append = response.code == 206 && existingBytes > 0L
                    val totalBytes = if (append) {
                        existingBytes + body.contentLength().coerceAtLeast(0L)
                    } else {
                        body.contentLength().coerceAtLeast(0L)
                    }

                    var downloaded = if (append) existingBytes else 0L
                    var lastReportTime = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(destFile, append).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read

                                val now = System.currentTimeMillis()
                                if (now - lastReportTime >= 350L) {
                                    lastReportTime = now
                                    database.upsertDownload(
                                        DownloadRecord(
                                            id = id,
                                            title = title,
                                            channel = channel,
                                            sourceUrl = sourceUrl,
                                            thumbnailUrl = thumbnailUrl,
                                            localPath = destFile.absolutePath,
                                            downloadedBytes = downloaded,
                                            totalBytes = totalBytes,
                                            status = DownloadStatus.DOWNLOADING,
                                            updatedAt = now
                                        )
                                    )
                                    showProgressNotification(id, title, downloaded, totalBytes, false)
                                }
                            }
                            output.flush()
                        }
                    }

                    val finalSize = destFile.length().coerceAtLeast(downloaded)
                    database.upsertDownload(
                        DownloadRecord(
                            id = id,
                            title = title,
                            channel = channel,
                            sourceUrl = sourceUrl,
                            thumbnailUrl = thumbnailUrl,
                            localPath = destFile.absolutePath,
                            downloadedBytes = finalSize,
                            totalBytes = finalSize,
                            status = DownloadStatus.COMPLETED,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    showProgressNotification(id, title, finalSize, finalSize, true)
                }
            } catch (_: CancellationException) {
                // Handled by pause/delete
            } catch (e: Exception) {
                if (activeCalls[id]?.isCanceled() == true) {
                    // User paused/cancelled intentionally
                } else {
                    database.upsertDownload(
                        DownloadRecord(
                            id = id,
                            title = title,
                            channel = channel,
                            sourceUrl = sourceUrl,
                            thumbnailUrl = thumbnailUrl,
                            localPath = destFile.absolutePath,
                            downloadedBytes = destFile.takeIf { it.exists() }?.length() ?: 0L,
                            totalBytes = 0L,
                            status = DownloadStatus.FAILED,
                            errorMessage = e.message ?: "Download failed",
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    notificationManager.cancel(id.hashCode())
                }
            } finally {
                activeCalls.remove(id)
                activeJobs.remove(id)
            }
        }
        activeJobs[id] = job
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.download_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.download_channel_description)
                setSound(null, null)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun showProgressNotification(
        id: String,
        title: String,
        downloaded: Long,
        total: Long,
        completed: Boolean
    ) {
        val percent = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setOngoing(!completed)
            .setOnlyAlertOnce(true)
            .setContentText(
                if (completed) "Saved offline (${formatBytes(downloaded)})"
                else if (total > 0L) "${formatBytes(downloaded)} / ${formatBytes(total)} ($percent%)"
                else "Downloading ${formatBytes(downloaded)}…"
            )
        if (!completed) {
            builder.setProgress(100, percent, total <= 0L)
        }
        runCatching { notificationManager.notify(id.hashCode(), builder.build()) }
    }

    companion object {
        const val CHANNEL_ID = "exo_downloads_channel"
    }
}
