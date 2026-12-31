package com.exo.stream.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.exo.stream.MainActivity
import com.exo.stream.R
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Foreground MediaSessionService powering continuous background audio and smooth PiP playback.
 * Uses DefaultDataSource wrapping OkHttpDataSource so BOTH online streams (HTTP/HTTPS/HLS/DASH)
 * AND downloaded offline local files (file:// / content://) play seamlessly!
 * Uses clean unmodified audio attributes (USAGE_MEDIA / AUDIO_CONTENT_TYPE_MOVIE, volume 1.0f)
 * with network WakeLock so audio stays crisp and uninterrupted when minimized or screen-off.
 */
@OptIn(UnstableApi::class)
class ExoPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null

    override fun onCreate() {
        super.onCreate()
        ensurePlaybackChannel()

        val httpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        val okHttpFactory = OkHttpDataSource.Factory(httpClient)
            .setUserAgent("EXOStream/1.0 (Android; Media3)")

        // Wrap in DefaultDataSource so offline file:// downloads play without HttpDataSourceException!
        val dataSourceFactory = DefaultDataSource.Factory(this, okHttpFactory)

        // Balanced buffer profile for fast start and uninterrupted screen-off streaming
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 50_000,
                /* bufferForPlaybackMs = */ 1_500,
                /* bufferForPlaybackAfterRebufferMs = */ 3_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        // Clean unmodified audio output — no compression or muffling filters
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .build().apply {
                volume = 1.0f
                repeatMode = Player.REPEAT_MODE_OFF
            }

        exoPlayer = player

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val seekBackButton = CommandButton.Builder()
            .setDisplayName("-10s")
            .setIconResId(R.drawable.ic_pip_prev)
            .setSessionCommand(SessionCommand(CMD_SEEK_BACK_10, Bundle.EMPTY))
            .build()

        val seekForwardButton = CommandButton.Builder()
            .setDisplayName("+10s")
            .setIconResId(R.drawable.ic_pip_next)
            .setSessionCommand(SessionCommand(CMD_SEEK_FORWARD_10, Bundle.EMPTY))
            .build()

        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                    .add(SessionCommand(CMD_SEEK_BACK_10, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SEEK_FORWARD_10, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(commands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    CMD_SEEK_BACK_10 -> player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L))
                    CMD_SEEK_FORWARD_10 -> {
                        val dur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                        player.seekTo((player.currentPosition + 10_000L).coerceAtMost(dur))
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(openAppIntent)
            .setCallback(sessionCallback)
            .setCustomLayout(listOf(seekBackButton, seekForwardButton))
            .build()

        activePlayerRef = player
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = exoPlayer
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        activePlayerRef = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        exoPlayer = null
        super.onDestroy()
    }

    private fun ensurePlaybackChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                PLAYBACK_CHANNEL_ID,
                getString(R.string.playback_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.playback_channel_description)
                setSound(null, null)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val PLAYBACK_CHANNEL_ID = "exo_playback_channel"
        const val CMD_SEEK_BACK_10 = "com.exo.stream.SEEK_BACK_10"
        const val CMD_SEEK_FORWARD_10 = "com.exo.stream.SEEK_FORWARD_10"

        @Volatile
        var activePlayerRef: ExoPlayer? = null
            private set
    }
}
