package com.exo.stream.data

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Curated online streaming catalog (verified HTTP 200 open-movie MP4/HLS streams + live portal shortcuts).
 * Every direct URL below was verified reachable so Home cards always show thumbnails and play smoothly
 * inside ExoPlayer with PiP, 8x zoom, background audio, and offline downloads (for MP4 items).
 */
object MediaCatalog {

    val categories: List<String> = listOf("All", "Explore", "Movies", "HLS Live", "4K & Demo", "Streams")

    val featuredItems: List<MediaItemModel> = listOf(
        MediaItemModel(
            id = "yt_home_portal",
            title = "EXO Live Feed — Sign In & Stream",
            channel = "✰ĖӾØ✰ Live",
            description = "Browse your full personalized video feed, playlists, and synced account inside ✰ĖӾØ✰ with PiP, floating mini-player, On-the-go audio, 8× zoom, and 200% volume boost.",
            streamUrl = "https://m.youtube.com/",
            webUrl = "https://m.youtube.com/",
            thumbnailUrl = "https://durian.blender.org/wp-content/uploads/2010/09/sintel_poster.jpg",
            durationMs = 0L,
            category = "Explore",
            sourceType = StreamSourceType.WEB_STREAM,
            isDownloadable = false
        ),
        MediaItemModel(
            id = "stream_big_buck_bunny",
            title = "Big Buck Bunny — Open Movie HD",
            channel = "Blender Foundation",
            description = "Full-length animated short streaming online in crisp HD with native ExoPlayer PiP, 8× zoom, background audio, and offline download.",
            streamUrl = "https://media.w3.org/2010/05/bunny/movie.mp4",
            webUrl = "https://peach.blender.org/",
            thumbnailUrl = "https://media.w3.org/2010/05/bunny/poster.png",
            durationMs = 596_000L,
            category = "Movies",
            sourceType = StreamSourceType.EXO_STREAM,
            isDownloadable = true
        ),
        MediaItemModel(
            id = "stream_sintel",
            title = "Sintel — Fantasy Short Film Trailer",
            channel = "Blender Open Movie",
            description = "Epic open-source cinema trailer ideal for testing clean big-screen framing, -10s/+10s seek, and On-the-go audio mode.",
            streamUrl = "https://media.w3.org/2010/05/sintel/trailer.mp4",
            webUrl = "https://durian.blender.org/",
            thumbnailUrl = "https://durian.blender.org/wp-content/uploads/2010/09/sintel_poster.jpg",
            durationMs = 52_000L,
            category = "Movies",
            sourceType = StreamSourceType.EXO_STREAM,
            isDownloadable = true
        ),
        MediaItemModel(
            id = "hls_tears_of_steel",
            title = "Tears of Steel — Adaptive HLS Stream",
            channel = "Blender Institute",
            description = "Live-action sci-fi multi-bitrate HLS stream with crystal-clear stereo mix and smooth quality switching.",
            streamUrl = "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8",
            webUrl = "https://mango.blender.org/",
            thumbnailUrl = "https://mango.blender.org/wp-content/uploads/2013/05/01_thom_celia_bridge.jpg",
            durationMs = 734_000L,
            category = "HLS Live",
            sourceType = StreamSourceType.EXO_STREAM,
            isDownloadable = false
        ),
        MediaItemModel(
            id = "hls_mux_bipbop",
            title = "Adaptive HLS Test Stream (Multi-Quality)",
            channel = "Mux / Open HLS",
            description = "Multi-bitrate adaptive HLS stream — switch between 144p, 360p, 720p, 1080p, or enable Data Saver mode seamlessly.",
            streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            webUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            thumbnailUrl = "https://orange.blender.org/wp-content/themes/orange/images/media/gallery/s1_proog.jpg",
            durationMs = 634_000L,
            category = "HLS Live",
            sourceType = StreamSourceType.EXO_STREAM,
            isDownloadable = false
        ),
        MediaItemModel(
            id = "hls_apple_bipbop",
            title = "BipBop Advanced HLS (Multi-Bitrate)",
            channel = "EXO HLS Showcase",
            description = "Fast-starting adaptive HLS stream with smooth bitrate switching, PiP, and background audio.",
            streamUrl = "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_ts/master.m3u8",
            webUrl = "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_ts/master.m3u8",
            thumbnailUrl = "https://media.w3.org/2010/05/sintel/poster.png",
            durationMs = 1_800_000L,
            category = "HLS Live",
            sourceType = StreamSourceType.EXO_STREAM,
            isDownloadable = false
        ),
        MediaItemModel(
            id = "stream_bbb_clip",
            title = "Big Buck Bunny — Fast HD Clip",
            channel = "EXO Showcase",
            description = "Fast-loading HD online clip for instant playback testing, offline download, and PiP checks.",
            streamUrl = "https://raw.githubusercontent.com/mediaelement/mediaelement-files/master/big_buck_bunny.mp4",
            webUrl = "https://peach.blender.org/",
            thumbnailUrl = "https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg",
            durationMs = 60_000L,
            category = "4K & Demo",
            sourceType = StreamSourceType.EXO_STREAM,
            isDownloadable = true
        ),
        MediaItemModel(
            id = "stream_w3_demo",
            title = "Open Video Sample — Quick Stream",
            channel = "W3C Media Demo",
            description = "Lightweight MP4 test clip ready for offline download and instant replay.",
            streamUrl = "https://media.w3.org/2010/05/video/movie_300.mp4",
            webUrl = "https://media.w3.org/2010/05/video/movie_300.mp4",
            thumbnailUrl = "https://media.w3.org/2010/05/bunny/poster.png",
            durationMs = 52_000L,
            category = "Streams",
            sourceType = StreamSourceType.EXO_STREAM,
            isDownloadable = true
        ),
        MediaItemModel(
            id = "yt_music_portal",
            title = "EXO Music — On-the-go Audio Mode",
            channel = "✰ĖӾØ✰ Music",
            description = "Stream music continuously with screen-off audio, visualizer overlay, 200% clean volume boost, and MediaSession controls.",
            streamUrl = "https://music.youtube.com/",
            webUrl = "https://music.youtube.com/",
            thumbnailUrl = "https://mango.blender.org/wp-content/uploads/2013/05/01_thom_celia_bridge.jpg",
            durationMs = 0L,
            category = "Explore",
            sourceType = StreamSourceType.WEB_STREAM,
            isDownloadable = false
        ),
        MediaItemModel(
            id = "yt_trending_portal",
            title = "EXO Trending & Short Clips",
            channel = "✰ĖӾØ✰ Explore",
            description = "Watch trending videos, creators, and live streams inside the ✰ĖӾØ✰ player.",
            streamUrl = "https://m.youtube.com/feed/trending",
            webUrl = "https://m.youtube.com/feed/trending",
            thumbnailUrl = "https://orange.blender.org/wp-content/themes/orange/images/media/gallery/s1_proog.jpg",
            durationMs = 0L,
            category = "Explore",
            sourceType = StreamSourceType.WEB_STREAM,
            isDownloadable = false
        )
    )

    fun extractYouTubeVideoId(rawUrl: String): String? {
        val url = rawUrl.trim()
        if (url.isBlank()) return null
        val patterns = listOf(
            Regex("[?&]v=([a-zA-Z0-9_-]{11})"),
            Regex("youtu\\.be/([a-zA-Z0-9_-]{11})"),
            Regex("/shorts/([a-zA-Z0-9_-]{11})"),
            Regex("/live/([a-zA-Z0-9_-]{11})"),
            Regex("/embed/([a-zA-Z0-9_-]{11})")
        )
        for (p in patterns) {
            val match = p.find(url)
            if (match != null) return match.groupValues[1]
        }
        return null
    }

    fun extractYouTubeThumbnail(rawUrl: String): String {
        val id = extractYouTubeVideoId(rawUrl) ?: return ""
        return "https://i.ytimg.com/vi/$id/hqdefault.jpg"
    }

    fun buildYouTubeSearchUrl(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        return "https://m.youtube.com/results?search_query=$encoded"
    }

    fun fromCustomUrl(rawUrl: String, titleOverride: String? = null): MediaItemModel {
        val clean = rawUrl.trim().let {
            if (!it.startsWith("http://") && !it.startsWith("https://") && !it.startsWith("file://")) {
                "https://$it"
            } else it
        }
        val isWeb = isYouTubeUrl(clean) || (!clean.endsWith(".mp4", true) &&
            !clean.endsWith(".m3u8", true) &&
            !clean.endsWith(".mpd", true) &&
            !clean.endsWith(".webm", true) &&
            !clean.endsWith(".mkv", true) &&
            !clean.endsWith(".mp3", true) &&
            !clean.endsWith(".m4a", true) &&
            !clean.startsWith("file://"))
        val safeTitle = titleOverride?.takeIf { it.isNotBlank() }
            ?: clean.substringAfterLast('/').substringBefore('?').ifBlank { "Online Stream" }
        return MediaItemModel(
            id = "url_${clean.hashCode()}",
            title = safeTitle,
            channel = if (isWeb) "Web Stream" else "Direct Stream",
            description = clean,
            streamUrl = clean,
            webUrl = clean,
            thumbnailUrl = extractYouTubeThumbnail(clean),
            sourceType = if (isWeb) StreamSourceType.WEB_STREAM else StreamSourceType.EXO_STREAM,
            isDownloadable = !isWeb && isDirectDownloadUrl(clean)
        )
    }
}
