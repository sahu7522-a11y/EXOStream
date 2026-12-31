package com.exo.stream.playback

import android.content.ComponentName
import android.content.Context
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.exo.stream.data.AppPreferences
import com.exo.stream.data.ExoDatabase
import com.exo.stream.data.MediaItemModel
import com.exo.stream.data.StreamSourceType
import com.exo.stream.data.WatchHistoryEntry
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val currentItem: MediaItemModel? = null,
    val queue: List<MediaItemModel> = emptyList(),
    val queueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val videoWidth: Int = 16,
    val videoHeight: Int = 9,
    val audioSessionId: Int = -1,
    val errorMessage: String? = null,
    val volume: Float = 1.0f,
    val playbackSpeed: Float = 1.0f,
    val repeatMode: Int = 0 // 0 = Off, 1 = Loop One, 2 = Repeat All
) {
    val hasPrev: Boolean get() = queueIndex > 0
    val hasNext: Boolean get() = queueIndex in 0 until queue.lastIndex
    val aspectRatio: Float
        get() = if (videoWidth > 0 && videoHeight > 0) {
            (videoWidth.toFloat() / videoHeight.toFloat()).coerceIn(0.45f, 2.35f)
        } else 16f / 9f
}

/**
 * Coordinates the UI with ExoPlaybackService's single ExoPlayer instance,
 * persisting Watch History & exact Resume Position automatically every few seconds.
 */
@OptIn(UnstableApi::class)
class PlaybackController(
    private val context: Context,
    private val database: ExoDatabase,
    private val preferences: AppPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var enhancedSessionId: Int = -1
    private var tickerJob: Job? = null
    private var lastHistorySaveMs: Long = 0L
    private var pendingPlayRequest: Pair<List<MediaItemModel>, Int>? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    val exoPlayer: ExoPlayer?
        get() = ExoPlaybackService.activePlayerRef

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val sessionId = exoPlayer?.audioSessionId ?: -1
            _state.value = _state.value.copy(
                isPlaying = isPlaying,
                audioSessionId = sessionId
            )
            if (isPlaying && _state.value.volume > 1.0f) {
                applyLoudnessBoost(sessionId, _state.value.volume)
            }
            if (!isPlaying) {
                saveHistoryNow()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            _state.value = _state.value.copy(
                isBuffering = buffering,
                durationMs = (exoPlayer?.duration ?: 0L).coerceAtLeast(0L),
                errorMessage = if (playbackState == Player.STATE_READY) null else _state.value.errorMessage
            )
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _state.value = _state.value.copy(
                    videoWidth = videoSize.width,
                    videoHeight = videoSize.height
                )
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val idx = exoPlayer?.currentMediaItemIndex ?: -1
            val currentList = _state.value.queue
            if (idx in currentList.indices) {
                val item = currentList[idx]
                _state.value = _state.value.copy(
                    currentItem = item,
                    queueIndex = idx,
                    durationMs = (exoPlayer?.duration ?: item.durationMs).coerceAtLeast(0L)
                )
                saveHistoryNow()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.value = _state.value.copy(
                isBuffering = false,
                errorMessage = error.localizedMessage ?: "Playback error (${error.errorCodeName})"
            )
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(context, ComponentName(context, ExoPlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, sessionToken).buildAsync().also { future ->
            future.addListener({
                runCatching {
                    val controller = future.get()
                    mediaController = controller
                    exoPlayer?.addListener(playerListener)
                    VideoQualityManager.applyQuality(
                        exoPlayer,
                        preferences.selectedQuality.value,
                        preferences.dataSaverEnabled.value
                    )
                    pendingPlayRequest?.let { (items, idx) ->
                        pendingPlayRequest = null
                        playQueueInternal(items, idx)
                    }
                    startTicker()
                }
            }, ContextCompat.getMainExecutor(context))
        }
    }

    fun playItem(item: MediaItemModel, queue: List<MediaItemModel> = listOf(item)) {
        val streamQueue = queue.filter { it.sourceType == StreamSourceType.EXO_STREAM }
            .ifEmpty { listOf(item) }
        val targetIndex = streamQueue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        if (mediaController == null || exoPlayer == null) {
            pendingPlayRequest = streamQueue to targetIndex
            connect()
            return
        }
        playQueueInternal(streamQueue, targetIndex)
    }

    private fun playQueueInternal(items: List<MediaItemModel>, startIndex: Int) {
        val player = exoPlayer ?: return
        scope.launch {
            val targetItem = items.getOrNull(startIndex) ?: return@launch
            val savedPos = database.getSavedPosition(targetItem.id)
            val resumePos = if (savedPos >= 3_000L && (targetItem.durationMs <= 0L || savedPos < (targetItem.durationMs * 0.96).toLong())) {
                savedPos
            } else {
                targetItem.lastPositionMs.takeIf { it >= 3_000L } ?: 0L
            }

            val mediaItems = items.map { item ->
                MediaItem.Builder()
                    .setMediaId(item.id)
                    .setUri(Uri.parse(item.streamUrl))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(item.title)
                            .setArtist(item.channel)
                            .setArtworkUri(item.thumbnailUrl.takeIf { it.isNotBlank() }?.let(Uri::parse))
                            .build()
                    )
                    .build()
            }

            VideoQualityManager.applyQuality(
                player,
                preferences.selectedQuality.value,
                preferences.dataSaverEnabled.value
            )

            player.volume = _state.value.volume
            player.setMediaItems(mediaItems, startIndex, resumePos)
            player.prepare()
            player.play()

            _state.value = _state.value.copy(
                currentItem = targetItem,
                queue = items,
                queueIndex = startIndex,
                positionMs = resumePos,
                durationMs = targetItem.durationMs,
                isPlaying = true,
                isBuffering = true,
                errorMessage = null,
                audioSessionId = player.audioSessionId
            )
            saveHistoryNow()
        }
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.play()
        }
    }

    fun pause() {
        exoPlayer?.pause()
    }

    fun resume() {
        exoPlayer?.play()
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val maxDur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val clamped = positionMs.coerceIn(0L, maxDur)
        player.seekTo(clamped)
        _state.value = _state.value.copy(positionMs = clamped)
        saveHistoryNow()
    }

    fun seekBy(deltaMs: Long) {
        val player = exoPlayer ?: return
        seekTo(player.currentPosition + deltaMs)
    }

    fun skipNext() {
        val player = exoPlayer ?: return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            player.play()
        }
    }

    fun skipPrev() {
        val player = exoPlayer ?: return
        if (player.currentPosition > 4_000L) {
            player.seekTo(0L)
        } else if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
            player.play()
        }
    }

    fun setVolume(volume: Float) {
        val clean = volume.coerceIn(0f, 2.0f)
        val player = exoPlayer
        player?.volume = clean.coerceIn(0f, 1.0f)
        applyLoudnessBoost(player?.audioSessionId ?: -1, clean)
        _state.value = _state.value.copy(volume = clean)
    }

    private fun applyLoudnessBoost(sessionId: Int, volume: Float) {
        val boostFactor = (volume - 1.0f).coerceIn(0f, 1.0f)
        if (boostFactor <= 0.01f || sessionId <= 0) {
            runCatching { loudnessEnhancer?.enabled = false }
            return
        }
        runCatching {
            if (loudnessEnhancer == null || enhancedSessionId != sessionId) {
                loudnessEnhancer?.release()
                loudnessEnhancer = LoudnessEnhancer(sessionId)
                enhancedSessionId = sessionId
            }
            // Transparent clean digital boost: 0 to +1200 mB (+12 dB max), zero muffling
            loudnessEnhancer?.setTargetGain((boostFactor * 1200f).toInt())
            loudnessEnhancer?.enabled = true
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clean = speed.coerceIn(0.25f, 4.0f)
        exoPlayer?.setPlaybackSpeed(clean)
        _state.value = _state.value.copy(playbackSpeed = clean)
    }

    fun cycleRepeatMode() {
        val next = (_state.value.repeatMode + 1) % 3
        exoPlayer?.repeatMode = when (next) {
            1 -> Player.REPEAT_MODE_ONE
            2 -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        _state.value = _state.value.copy(repeatMode = next)
    }

    fun applyQualitySettings() {
        VideoQualityManager.applyQuality(
            exoPlayer,
            preferences.selectedQuality.value,
            preferences.dataSaverEnabled.value
        )
    }

    fun stopAndClear() {
        saveHistoryNow()
        exoPlayer?.stop()
        exoPlayer?.clearMediaItems()
        _state.value = PlaybackUiState()
    }

    fun saveHistoryNow() {
        val item = _state.value.currentItem ?: return
        val pos = exoPlayer?.currentPosition ?: _state.value.positionMs
        val dur = (exoPlayer?.duration ?: _state.value.durationMs).coerceAtLeast(item.durationMs)
        scope.launch {
            database.upsertHistory(
                WatchHistoryEntry(
                    id = item.id,
                    title = item.title,
                    channel = item.channel,
                    streamUrl = item.streamUrl,
                    webUrl = item.webUrl,
                    thumbnailUrl = item.thumbnailUrl,
                    sourceType = StreamSourceType.EXO_STREAM,
                    positionMs = pos.coerceAtLeast(0L),
                    durationMs = dur.coerceAtLeast(0L),
                    watchedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val player = exoPlayer
                if (player != null && _state.value.currentItem != null) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val buf = player.bufferedPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it > 0L } ?: _state.value.durationMs
                    _state.value = _state.value.copy(
                        positionMs = pos,
                        bufferedPositionMs = buf,
                        durationMs = dur,
                        isPlaying = player.isPlaying,
                        audioSessionId = player.audioSessionId
                    )
                    val now = System.currentTimeMillis()
                    if (player.isPlaying && now - lastHistorySaveMs >= 5_000L) {
                        lastHistorySaveMs = now
                        saveHistoryNow()
                    }
                }
                delay(400L)
            }
        }
    }

    fun release() {
        saveHistoryNow()
        tickerJob?.cancel()
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        enhancedSessionId = -1
        exoPlayer?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }
}
