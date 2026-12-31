package com.exo.stream.data

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Curated online streaming catalog (public Creative Commons open-movie streams + live YouTube portal shortcuts).
 * Every direct MP4/HLS URL is publicly reachable and plays cleanly inside ExoPlayer with background audio,
 * quality selection, data saver, 8x pinch zoom, PiP, and offline downloads (for MP4 items).
 */
object MediaCatalog {

    val categories: List<String> = listOf("All", "Streams", "Explore", "Movies", "HLS Live", "4K & Demo")

    val featuredItems: List<MediaItemModel> = listOf(
        MediaItemModel(
            id = "stream_big_buck_bunny",
            title = "Big Buck Bunny — Open Movie HD",
            channel = "Blender Foundation",
            description = "Full-length animated short streaming online in crisp HD with native ExoPlayer PiP, 8x zoom, background audio, and offline download.",
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            webUrl = "https://peach.blender.org/",
            thumbnailUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/BigBuckBunny.jpg",
            durationMs = 596_000L,
            category = "Movies",
            sourceType = StreamSourceType.EXO_STREAM,
            isDownloadable = true
        ),
        MediaItemModel(
            id = "stream_sintel",
            title = "Sintel — Fantasy Short Film",
            channel = "Blender Open Movie",
            description = "Epic open-source cinema stream ideal for testing clean big-screen framing, -10s/+10s seek, and black-screen audio mode.",
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
            webUrl = "https://durian.blender.org/",
            thumbnailUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/Sintel.jpg",
            durationMs = 888_000L,
            category = "Movies",
            sourceType = StreamSourceType.EXO_STREAM,
            isDownloadable = true
        ),
        MediaItemModel(
            id = "stream_tears_of_steel",
            title = "Tears of Steel — Sci-Fi VFX Stream",
            channel = "Blender Institute",
            description = "Live-action sci-fi short with crystal-clear stereo mix and smooth adaptive seeking.",
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
            webUrl = "https://mango.blender.org/",
            thumbnailUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/TearsOfSteel.jpg",
            durationMs = 734_000L,
            category = "4K & Demo",
            sourceType = StreamSourceType.EXO_STREAM,
            isDownloadable = true
        ),
        MediaItemModel(
            id = "hls_mux_bipbop",
            title = "Adaptive HLS Test Stream (Multi-Quality)",
            channel = "Mux / Apple HLS",
            description = "Multi-bitrate adaptive HLS stream — switch between 144p, 360p, 720p, 1080p, or enable Data Saver mode seamlessly.",
            streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            webUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            thumbnailUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerBlazes.jpg",
            durationMs = 634_000L,
            category = "HLS Live",
            sourceType = StreamSourceType.EXO_STREAM,
            isDownloadable = false
        ),
        MediaItemModel(
            id = "stream_elephants_dream",
            title = "Elephants Dream — First Open Movie",
            channel = "Orange Open Movie",
            description = "Classic surreal animation stream ready for offline download and continuous background audio.",
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
            webUrl = "https://orange.blender.org/",
            thumbnailUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ElephantsDream.jpg",
            durationMs = 653_000L,
            category = "Streams",
            sourceType = StreamSourceType.EXO_STREAM,
            isDownloadable = true
        ),
        MediaItemModel(
            id = "stream_for_bigger_escapes",
            title = "For Bigger Escapes — Dynamic HDR Demo",
            channel = "EXO Showcase",
            description = "Fast-loading HD online clip for instant playback testing, drag-down mini-player, and PiP checks.",
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
            webUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
            thumbnailUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerEscapes.jpg",
            durationMs = 15_000L,
            category = "4K & Demo",
            sourceType = StreamSourceType.EXO_STREAM,
            isDownloadable = true
        ),
        MediaItemModel(
            id = "stream_subaru_outback",
            title = "Subaru Outback On Street & Dirt",
            channel = "EXO Garage",
            description = "Scenic road trip clip with crisp audio and pinch-to-zoom clarity.",
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/SubaruOutbackOnStreetAndDirt.mp4",
            webUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/SubaruOutbackOnStreetAndDirt.mp4",
            thumbnailUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/SubaruOutbackOnStreetAndDirt.jpg",
            durationMs = 594_000L,
            category = "Streams",
            sourceType = StreamSourceType.EXO_STREAM,
            isDownloadable = true
        ),
        MediaItemModel(
            id = "yt_home_portal",
            title = "EXO Live Feed — Sign In & Stream",
            channel = "✰ĖӾØ✰ Live",
            description = "Browse your full personalized video feed, subscriptions, playlists, and synced account inside ✰ĖӾØ✰ with PiP, 8× zoom, 200% volume boost, and background audio.",
            streamUrl = "https://m.youtube.com/",
            webUrl = "https://m.youtube.com/",
            thumbnailUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerFun.jpg",
            durationMs = 0L,
            category = "Explore",
            sourceType = StreamSourceType.WEB_STREAM,
            isDownloadable = false
        ),
        MediaItemModel(
            id = "yt_music_portal",
            title = "EXO Music — Background Audio Mode",
            channel = "✰ĖӾØ✰ Music",
            description = "Stream music continuously with screen-off audio, visualizer overlay, 200% clean volume boost, and MediaSession controls.",
            streamUrl = "https://music.youtube.com/",
            webUrl = "https://music.youtube.com/",
            thumbnailUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerJoyrides.jpg",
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
            thumbnailUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerMeltdowns.jpg",
            durationMs = 0L,
            category = "Explore",
            sourceType = StreamSourceType.WEB_STREAM,
            isDownloadable = false
        )
    )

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
            thumbnailUrl = "",
            sourceType = if (isWeb) StreamSourceType.WEB_STREAM else StreamSourceType.EXO_STREAM,
            isDownloadable = !isWeb && isDirectDownloadUrl(clean)
        )
    }
}
