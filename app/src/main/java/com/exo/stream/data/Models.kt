package com.exo.stream.data

enum class StreamSourceType {
    /** Direct playable online stream (MP4 / HLS .m3u8 / DASH .mpd) or downloaded local file played by ExoPlayer */
    EXO_STREAM,
    /** Online web video page (e.g. YouTube) played inside the hybrid WebView player */
    WEB_STREAM
}

enum class VideoQuality(
    val label: String,
    val maxHeight: Int,
    val maxBitrateBps: Int,
    val subtitle: String
) {
    AUTO("Auto", Int.MAX_VALUE, Int.MAX_VALUE, "Adaptive bitrate based on network"),
    Q_1080P("1080p HD", 1080, 6_000_000, "Sharp Full HD"),
    Q_720P("720p HD", 720, 3_000_000, "Balanced HD"),
    Q_480P("480p SD", 480, 1_400_000, "Good on mobile data"),
    Q_360P("360p", 360, 750_000, "Light data usage"),
    Q_240P("240p", 240, 400_000, "Low data usage"),
    Q_144P("144p", 144, 200_000, "Minimum data saver")
}

data class MediaItemModel(
    val id: String,
    val title: String,
    val channel: String,
    val description: String,
    val streamUrl: String,
    val webUrl: String = streamUrl,
    val thumbnailUrl: String,
    val durationMs: Long = 0L,
    val category: String = "Featured",
    val sourceType: StreamSourceType = StreamSourceType.EXO_STREAM,
    val isDownloadable: Boolean = false,
    val lastPositionMs: Long = 0L,
    val lastWatchedAt: Long = 0L
) {
    val shareUrl: String
        get() = webUrl.ifBlank { streamUrl }

    val resumeProgress: Float
        get() = if (durationMs > 0L && lastPositionMs > 0L) {
            (lastPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f

    val shouldResume: Boolean
        get() = lastPositionMs >= 3_000L && (durationMs <= 0L || lastPositionMs < (durationMs * 0.96).toLong())
}

data class WatchHistoryEntry(
    val id: String,
    val title: String,
    val channel: String,
    val streamUrl: String,
    val webUrl: String,
    val thumbnailUrl: String,
    val sourceType: StreamSourceType,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAt: Long
) {
    fun toMediaItem(): MediaItemModel = MediaItemModel(
        id = id,
        title = title,
        channel = channel,
        description = "Resume from history",
        streamUrl = streamUrl,
        webUrl = webUrl,
        thumbnailUrl = thumbnailUrl,
        durationMs = durationMs,
        category = "History",
        sourceType = sourceType,
        isDownloadable = sourceType == StreamSourceType.EXO_STREAM && isDirectDownloadUrl(streamUrl),
        lastPositionMs = positionMs,
        lastWatchedAt = watchedAt
    )

    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED
}

data class DownloadRecord(
    val id: String,
    val title: String,
    val channel: String,
    val sourceUrl: String,
    val thumbnailUrl: String,
    val localPath: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val status: DownloadStatus,
    val errorMessage: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class GoogleAccountProfile(
    val email: String,
    val displayName: String,
    val photoUrl: String? = null,
    val signedInViaWebView: Boolean = false
)

data class AppUpdateInfo(
    val latestVersion: String,
    val currentVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val isUpdateAvailable: Boolean
)

enum class VideoAspectMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM_16_9("16:9")
}

fun isDirectDownloadUrl(url: String): Boolean {
    val lower = url.substringBefore('?').lowercase()
    return lower.endsWith(".mp4") ||
        lower.endsWith(".webm") ||
        lower.endsWith(".mkv") ||
        lower.endsWith(".m4v") ||
        lower.endsWith(".mp3") ||
        lower.endsWith(".m4a") ||
        lower.endsWith(".ogg")
}

fun isYouTubeUrl(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains("youtube.com/") || lower.contains("youtu.be/") || lower.contains("music.youtube.com/")
}

fun formatTimeMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> "%.2f GB".format(gb)
        mb >= 1.0 -> "%.1f MB".format(mb)
        kb >= 1.0 -> "%.0f KB".format(kb)
        else -> "$bytes B"
    }
}
