package com.exo.stream

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.exo.stream.auth.AuthResult
import com.exo.stream.data.AppUpdateInfo
import com.exo.stream.data.MediaCatalog
import com.exo.stream.data.MediaItemModel
import com.exo.stream.data.StreamSourceType
import com.exo.stream.data.VideoAspectMode
import com.exo.stream.data.WatchHistoryEntry
import com.exo.stream.ui.components.BlackScreenAudioMode
import com.exo.stream.ui.components.ExoBrandHeader
import com.exo.stream.ui.components.FullscreenPlayer
import com.exo.stream.ui.components.MiniPlayerBar
import com.exo.stream.ui.components.QualitySheet
import com.exo.stream.ui.components.ShareCopyActions
import com.exo.stream.ui.screens.DownloadsScreen
import com.exo.stream.ui.screens.HistoryScreen
import com.exo.stream.ui.screens.HomeScreen
import com.exo.stream.ui.screens.SettingsScreen
import com.exo.stream.ui.screens.WebStreamScreen
import com.exo.stream.ui.state.AppTab
import com.exo.stream.ui.state.PlayerDisplayMode
import com.exo.stream.ui.theme.ExoColors
import com.exo.stream.ui.theme.ExoStreamTheme
import com.exo.stream.webview.HybridWebPlayerController
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class MainActivity : ComponentActivity() {

    private val app: ExoApplication
        get() = application as ExoApplication

    private lateinit var webController: HybridWebPlayerController
    private val isInPipState = mutableStateOf(false)
    private val isWebMiniFloatingState = mutableStateOf(false)
    private val activeTabState = mutableStateOf(AppTab.HOME)
    private val playerDisplayModeState = mutableStateOf(PlayerDisplayMode.HIDDEN)
    private var videoBoundsRect: Rect? = null

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val webActive = isWebPipTarget()
            when (intent?.action) {
                ACTION_PIP_PLAY_PAUSE -> {
                    if (webActive || app.playbackController.state.value.currentItem == null) {
                        webController.togglePlayPause()
                    } else {
                        app.playbackController.togglePlayPause()
                    }
                    updatePipParams()
                }
                ACTION_PIP_NEXT -> {
                    if (webActive || app.playbackController.state.value.currentItem == null) {
                        webController.skipNext()
                    } else {
                        app.playbackController.skipNext()
                    }
                }
                ACTION_PIP_PREV -> {
                    if (webActive || app.playbackController.state.value.currentItem == null) {
                        webController.skipPrev()
                    } else {
                        app.playbackController.skipPrev()
                    }
                }
            }
        }
    }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val audioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                val pState = app.playbackController.state.value
                app.visualizerEngine.attach(pState.audioSessionId, pState.isPlaying)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        app.playbackController.connect()
        requestNotificationPermissionIfNeeded()

        webController = HybridWebPlayerController(
            context = this,
            onScrollDirection = { isDown ->
                searchVisibleHint?.invoke(!isDown)
            },
            onHistoryTick = { url, title, posMs, durMs ->
                lifecycleScope.launch {
                    app.database.upsertHistory(
                        WatchHistoryEntry(
                            id = "web_${url.hashCode()}",
                            title = title,
                            channel = "✰ĖӾØ✰ Stream",
                            streamUrl = url,
                            webUrl = url,
                            thumbnailUrl = MediaCatalog.extractYouTubeThumbnail(url),
                            sourceType = StreamSourceType.WEB_STREAM,
                            positionMs = posMs,
                            durationMs = durMs,
                            watchedAt = System.currentTimeMillis()
                        )
                    )
                }
            },
            onGoogleLoginDetected = {
                app.googleAuthManager.markWebViewGoogleSession()
            },
            onSwipeDownToMini = { enterWebMiniPlayer() }
        ).apply {
            adBlockEnabled = app.preferences.adBlockEnabled.value
            setBackgroundAudioEnabled(app.preferences.backgroundAudioEnabled.value)
            loadUrl("https://m.youtube.com/")
        }

        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_NEXT)
            addAction(ACTION_PIP_PREV)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(pipActionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(pipActionReceiver, filter)
        }

        handleIncomingIntent(intent)

        setContent {
            ExoStreamTheme {
                ExoStreamRoot()
            }
        }
    }

    private var searchVisibleHint: ((Boolean) -> Unit)? = null

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        val sharedText = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        } ?: return

        val urlRegex = Regex("https?://\\S+")
        val matchedUrl = urlRegex.find(sharedText)?.value ?: return
        val item = MediaCatalog.fromCustomUrl(matchedUrl)
        if (item.sourceType == StreamSourceType.EXO_STREAM) {
            app.playbackController.playItem(item, listOf(item) + MediaCatalog.featuredItems)
            playerDisplayModeState.value = PlayerDisplayMode.EXPANDED
        } else {
            webController.loadUrl(item.webUrl)
            activeTabState.value = AppTab.WEB
        }
    }

    private fun isWebPipTarget(): Boolean {
        val exoActive = playerDisplayModeState.value == PlayerDisplayMode.EXPANDED &&
            app.playbackController.state.value.currentItem != null
        return !exoActive && (
            activeTabState.value == AppTab.WEB ||
                isWebMiniFloatingState.value ||
                webController.state.value.isVideoPlaying
            )
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!isInPictureInPictureMode &&
            app.preferences.autoPipEnabled.value &&
            isAnyMediaPlaying()
        ) {
            enterPipModeNow()
        }
    }

    override fun onResume() {
        super.onResume()
        com.exo.stream.playback.WebAudioKeepAliveService.stop(this)
        if (!isInPictureInPictureMode) {
            webController.setPipCssMode(false)
        }
    }

    override fun onPause() {
        super.onPause()
        val webTarget = isWebPipTarget()
        if (webTarget && webController.state.value.isVideoPlaying && app.preferences.autoPipEnabled.value) {
            webController.armPipGuard(3500L)
        }
        if (app.preferences.backgroundAudioEnabled.value) {
            webController.keepAliveInBackground()
            if (webTarget && webController.state.value.isVideoPlaying) {
                com.exo.stream.playback.WebAudioKeepAliveService.start(
                    this,
                    webController.state.value.videoTitle.ifBlank { webController.state.value.pageTitle }
                )
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipState.value = isInPictureInPictureMode
        val webTarget = isWebPipTarget()
        if (isInPictureInPictureMode) {
            WindowCompat.getInsetsController(window, window.decorView)
                .hide(WindowInsetsCompat.Type.systemBars())
            if (webTarget) {
                if (isWebMiniFloatingState.value) {
                    isWebMiniFloatingState.value = false
                    webController.setMiniPlayerMode(false)
                }
                webController.setAudioOnlyMode(false)
                if (webController.state.value.customFullscreenView != null) {
                    webController.exitFullscreenCustomView()
                }
                webController.setPipCssMode(true)
                webController.ensurePlayingForPip()
                // Retry play after Chromium's async onHideCustomView / focus loss finishes
                window.decorView.postDelayed({ if (isInPictureInPictureMode) webController.ensurePlayingForPip() }, 150L)
                window.decorView.postDelayed({ if (isInPictureInPictureMode) webController.ensurePlayingForPip() }, 400L)
                window.decorView.postDelayed({ if (isInPictureInPictureMode) webController.ensurePlayingForPip() }, 900L)
            }
        } else {
            webController.setPipCssMode(false)
            if (webController.state.value.customFullscreenView == null) {
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Intentionally DO NOT pause ExoPlayer or WebView here:
        // playback must continue seamlessly in PiP and background audio mode!
        if (app.preferences.backgroundAudioEnabled.value) {
            webController.keepAliveInBackground()
            if (webController.state.value.isVideoPlaying &&
                app.playbackController.state.value.isPlaying.not()
            ) {
                com.exo.stream.playback.WebAudioKeepAliveService.start(
                    this,
                    webController.state.value.videoTitle.ifBlank { webController.state.value.pageTitle }
                )
            }
        }
        app.playbackController.saveHistoryNow()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipActionReceiver) }
        app.visualizerEngine.release()
        webController.destroy()
        super.onDestroy()
    }

    private fun isAnyMediaPlaying(): Boolean {
        val exoPlaying = app.playbackController.state.value.isPlaying
        val webPlaying = webController.state.value.isVideoPlaying
        return exoPlaying || webPlaying
    }

    private fun buildPipParams(): PictureInPictureParams {
        val webTarget = isWebPipTarget()
        val pState = app.playbackController.state.value
        val wState = webController.state.value
        val vw = if (webTarget) wState.videoWidth else pState.videoWidth
        val vh = if (webTarget) wState.videoHeight else pState.videoHeight

        val aspect = if (vw > 0 && vh > 0) {
            val raw = vw.toFloat() / vh.toFloat()
            val clamped = raw.coerceIn(0.45f, 2.35f)
            Rational((clamped * 1000).toInt(), 1000)
        } else {
            Rational(16, 9)
        }

        val playing = isAnyMediaPlaying()
        val prevAction = RemoteAction(
            Icon.createWithResource(this, R.drawable.ic_pip_prev),
            getString(R.string.pip_action_prev),
            getString(R.string.pip_action_prev),
            PendingIntent.getBroadcast(
                this, 101, Intent(ACTION_PIP_PREV).setPackage(packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )
        val playPauseAction = RemoteAction(
            Icon.createWithResource(
                this,
                if (playing) R.drawable.ic_pip_pause else R.drawable.ic_pip_play
            ),
            getString(if (playing) R.string.pip_action_pause else R.string.pip_action_play),
            getString(if (playing) R.string.pip_action_pause else R.string.pip_action_play),
            PendingIntent.getBroadcast(
                this, 102, Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )
        val nextAction = RemoteAction(
            Icon.createWithResource(this, R.drawable.ic_pip_next),
            getString(R.string.pip_action_next),
            getString(R.string.pip_action_next),
            PendingIntent.getBroadcast(
                this, 103, Intent(ACTION_PIP_NEXT).setPackage(packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(aspect)
            .setActions(listOf(prevAction, playPauseAction, nextAction))

        if (!webTarget) {
            videoBoundsRect?.takeIf { !it.isEmpty }?.let {
                builder.setSourceRectHint(it)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(app.preferences.autoPipEnabled.value && playing)
            builder.setSeamlessResizeEnabled(true)
        }

        return builder.build()
    }

    private fun updatePipParams() {
        if (packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            runCatching { setPictureInPictureParams(buildPipParams()) }
        }
    }

    private fun enterPipModeNow() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            android.widget.Toast.makeText(this, "PiP supported nahi hai is device par", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (isInPictureInPictureMode) return
        val webTarget = isWebPipTarget()
        val launchPip = {
            runCatching {
                val entered = enterPictureInPictureMode(buildPipParams())
                if (!entered) {
                    android.widget.Toast.makeText(
                        this,
                        "PiP permission allow karo: Settings -> Apps -> ✰ĖӾØ✰ -> Picture-in-picture",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }.onFailure { err ->
                android.widget.Toast.makeText(
                    this,
                    "PiP failed: ${err.localizedMessage ?: "Enable PiP in App Settings"}",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
        if (webTarget) {
            val hadCustomFs = webController.state.value.customFullscreenView != null
            isWebMiniFloatingState.value = false
            webController.setMiniPlayerMode(false)
            webController.setAudioOnlyMode(false)
            activeTabState.value = AppTab.WEB
            playerDisplayModeState.value = PlayerDisplayMode.HIDDEN
            webController.setPipCssMode(true)
            webController.ensurePlayingForPip()
            if (hadCustomFs) {
                // Exit Chromium's detached fullscreen SurfaceView first, then wait 1 frame before PiP
                // (DO NOT call setLandscapeMode(false) synchronously — it cancels PiP on MIUI/HyperOS!)
                webController.exitFullscreenCustomView()
                window.decorView.postDelayed({ launchPip() }, 80L)
                return
            }
        } else if (app.playbackController.state.value.currentItem != null) {
            playerDisplayModeState.value = PlayerDisplayMode.EXPANDED
        }
        launchPip()
    }

    private fun enterWebMiniPlayer() {
        if (isInPictureInPictureMode) return
        if (webController.state.value.customFullscreenView != null) {
            webController.exitFullscreenCustomView()
        }
        webController.setCleanCinemaMode(false)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        WindowCompat.getInsetsController(window, window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
        webController.setMiniPlayerMode(true)
        isWebMiniFloatingState.value = true
        if (activeTabState.value == AppTab.WEB) {
            activeTabState.value = AppTab.HOME
        }
    }

    private fun expandWebMiniPlayer() {
        isWebMiniFloatingState.value = false
        webController.setMiniPlayerMode(false)
        activeTabState.value = AppTab.WEB
    }

    private fun closeWebMiniPlayer() {
        webController.pause()
        webController.setMiniPlayerMode(false)
        isWebMiniFloatingState.value = false
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun setLandscapeMode(landscape: Boolean) {
        requestedOrientation = if (landscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (landscape) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    @Composable
    private fun ExoStreamRoot() {
        val scope = rememberCoroutineScope()
        val snackbarHostState = remember { SnackbarHostState() }

        val playbackState by app.playbackController.state.collectAsState()
        val webState by webController.state.collectAsState()
        val history by app.database.historyFlow.collectAsState()
        val downloads by app.database.downloadsFlow.collectAsState()
        val selectedQuality by app.preferences.selectedQuality.collectAsState()
        val dataSaverEnabled by app.preferences.dataSaverEnabled.collectAsState()
        val backgroundAudioEnabled by app.preferences.backgroundAudioEnabled.collectAsState()
        val autoPipEnabled by app.preferences.autoPipEnabled.collectAsState()
        val aspectMode by app.preferences.aspectMode.collectAsState()
        val adBlockEnabled by app.preferences.adBlockEnabled.collectAsState()
        val account by app.preferences.googleAccount.collectAsState()
        val updateRepo by app.preferences.updateRepo.collectAsState()
        val autoCheckUpdates by app.preferences.autoCheckUpdates.collectAsState()
        val updateGithubToken by app.preferences.updateGithubToken.collectAsState()
        val webClientId by app.preferences.webClientId.collectAsState()
        val visualizerLevels by app.visualizerEngine.levels.collectAsState()

        val activeTab by activeTabState
        val playerDisplayMode by playerDisplayModeState
        val inPip by isInPipState

        var searchQuery by remember { mutableStateOf("") }
        var searchBarVisible by remember { mutableStateOf(true) }
        var showQualitySheet by remember { mutableStateOf(false) }
        var showPremiumTools by remember { mutableStateOf(false) }
        var screenLocked by remember { mutableStateOf(false) }
        var sleepRemainingSeconds by remember { mutableStateOf(0L) }
        var showBlackScreenAudio by remember { mutableStateOf(false) }
        var isLandscapeFullscreen by remember { mutableStateOf(false) }

        // Live Sleep Timer — automatically pauses both ExoPlayer & WebView when timer reaches 0
        LaunchedEffect(sleepRemainingSeconds > 0L) {
            while (sleepRemainingSeconds > 0L) {
                kotlinx.coroutines.delay(1_000L)
                sleepRemainingSeconds = (sleepRemainingSeconds - 1L).coerceAtLeast(0L)
                if (sleepRemainingSeconds == 0L) {
                    app.playbackController.pause()
                    webController.pause()
                    snackbarHostState.showSnackbar("Sleep timer ended — playback paused")
                }
            }
        }

        var updateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
        var updateChecking by remember { mutableStateOf(false) }
        var updateProgress by remember { mutableStateOf<Float?>(null) }
        var updateMessage by remember { mutableStateOf<String?>(null) }
        var showUpdateDialog by remember { mutableStateOf(false) }

        // Silent auto-check on launch — pops up in-place update dialog if a newer release exists
        LaunchedEffect(Unit) {
            if (autoCheckUpdates && updateRepo.isNotBlank()) {
                app.updateManager.checkForUpdate(updateRepo, updateGithubToken)
                    .onSuccess { info ->
                        if (info.isUpdateAvailable) {
                            updateInfo = info
                            updateMessage = "Update v${info.latestVersion} ready!"
                            showUpdateDialog = true
                        }
                    }
            }
        }

        // Hook WebView scroll callback to auto-hiding search bar
        DisposableEffect(Unit) {
            searchVisibleHint = { visible ->
                if (searchQuery.isBlank()) searchBarVisible = visible
            }
            onDispose { searchVisibleHint = null }
        }

        // Keep Android 12+ PiP params synced live with BOTH ExoPlayer & WebView playing state & exact aspect ratio
        LaunchedEffect(
            playbackState.isPlaying,
            playbackState.videoWidth,
            playbackState.videoHeight,
            webState.isVideoPlaying,
            webState.videoWidth,
            webState.videoHeight,
            activeTab,
            playerDisplayMode,
            autoPipEnabled
        ) {
            updatePipParams()
        }

        // Detect physical phone rotation to landscape automatically
        val configuration = androidx.compose.ui.platform.LocalConfiguration.current
        val isPhoneLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val isWebCleanLandscape = activeTab == AppTab.WEB &&
            isPhoneLandscape &&
            (webState.isWatchPage || webState.isVideoPlaying) &&
            playerDisplayMode != PlayerDisplayMode.EXPANDED

        // Auto-rotate to landscape & strip Like/Comment/Subscribe/Channel Logo whenever rotated or fullscreen
        var webFsManualPortrait by remember { mutableStateOf(false) }
        var webManualExitLandscape by remember { mutableStateOf(false) }
        var webFsControlsVisible by remember { mutableStateOf(true) }
        var webFsShowZoomHud by remember { mutableStateOf(false) }
        LaunchedEffect(webState.currentUrl) {
            if (!webState.isWatchPage) {
                webManualExitLandscape = false
            }
        }
        LaunchedEffect(webState.customFullscreenView, isWebCleanLandscape, inPip, webFsManualPortrait, webManualExitLandscape) {
            val fsActive = webState.customFullscreenView != null
            val cleanCinema = fsActive || isWebCleanLandscape || (inPip && isWebPipTarget())
            webController.setCleanCinemaMode(cleanCinema)
            if (fsActive && !inPip) {
                webFsControlsVisible = true
                setLandscapeMode(!webFsManualPortrait)
                WindowCompat.getInsetsController(window, window.decorView)
                    .hide(WindowInsetsCompat.Type.systemBars())
            } else if (isWebCleanLandscape && !inPip) {
                WindowCompat.getInsetsController(window, window.decorView)
                    .hide(WindowInsetsCompat.Type.systemBars())
            } else if (!fsActive && !isLandscapeFullscreen && !inPip && !isPhoneLandscape && !webManualExitLandscape) {
                webFsManualPortrait = false
                webFsShowZoomHud = false
                setLandscapeMode(false)
            }
        }

        // Attach visualizer engine + audio-only frame blanking when On-the-go Audio Mode is active
        LaunchedEffect(showBlackScreenAudio, playbackState.isPlaying, playbackState.audioSessionId, webState.isVideoPlaying, playerDisplayMode) {
            if (showBlackScreenAudio) {
                val usingExo = playbackState.currentItem != null && playerDisplayMode != PlayerDisplayMode.HIDDEN
                val isPlaying = if (usingExo) playbackState.isPlaying else webState.isVideoPlaying
                val sessionId = if (usingExo) playbackState.audioSessionId else -1
                app.visualizerEngine.attach(sessionId, isPlaying)
                if (!usingExo) {
                    webController.setAudioOnlyMode(true)
                }
            } else {
                app.visualizerEngine.release()
                webController.setAudioOnlyMode(false)
            }
        }

        // Single persistent PlayerView backed by TextureView (via XML surface_type="texture_view")
        // so switching Expanded <-> MiniPlayer <-> Landscape <-> PiP NEVER flashes black!
        val playerView = remember {
            (LayoutInflater.from(this@MainActivity)
                .inflate(R.layout.exo_texture_player_view, null, false) as PlayerView).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
        }

        LaunchedEffect(app.playbackController.exoPlayer, playbackState.currentItem?.id) {
            val exo = app.playbackController.exoPlayer
            if (exo != null && playerView.player !== exo) {
                playerView.player = exo
            }
        }

        LaunchedEffect(aspectMode) {
            playerView.resizeMode = when (aspectMode) {
                VideoAspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                VideoAspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                VideoAspectMode.ZOOM_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
            }
        }

        val exoSurfaceContent: @Composable () -> Unit = {
            AndroidView(
                factory = {
                    (playerView.parent as? ViewGroup)?.removeView(playerView)
                    playerView
                },
                update = { pv ->
                    val exo = app.playbackController.exoPlayer
                    if (exo != null && pv.player !== exo) {
                        pv.player = exo
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Back button handling: exit audio mode -> exit HTML5 fullscreen -> exit landscape -> collapse player -> web back -> exit
        BackHandler(
            enabled = showBlackScreenAudio ||
                webState.customFullscreenView != null ||
                isWebCleanLandscape ||
                isLandscapeFullscreen ||
                playerDisplayMode == PlayerDisplayMode.EXPANDED ||
                (activeTab == AppTab.WEB && webState.canGoBack)
        ) {
            when {
                showBlackScreenAudio -> showBlackScreenAudio = false
                webState.customFullscreenView != null -> {
                    webController.exitFullscreenCustomView()
                    setLandscapeMode(false)
                }
                isWebCleanLandscape -> {
                    webManualExitLandscape = true
                    webController.setCleanCinemaMode(false)
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    WindowCompat.getInsetsController(window, window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
                isLandscapeFullscreen -> {
                    isLandscapeFullscreen = false
                    setLandscapeMode(false)
                }
                playerDisplayMode == PlayerDisplayMode.EXPANDED -> {
                    playerDisplayModeState.value = PlayerDisplayMode.MINI
                }
                activeTab == AppTab.WEB -> webController.goBack()
            }
        }

        fun showToast(msg: String) {
            scope.launch { snackbarHostState.showSnackbar(msg) }
        }

        fun playMediaItem(item: MediaItemModel) {
            if (item.sourceType == StreamSourceType.WEB_STREAM) {
                isWebMiniFloatingState.value = false
                webController.setMiniPlayerMode(false)
                webController.loadUrl(item.webUrl, item.lastPositionMs)
                activeTabState.value = AppTab.WEB
                searchBarVisible = false
                if (playerDisplayModeState.value == PlayerDisplayMode.EXPANDED) {
                    playerDisplayModeState.value = PlayerDisplayMode.MINI
                }
            } else {
                if (isWebMiniFloatingState.value) {
                    closeWebMiniPlayer()
                }
                app.playbackController.playItem(item, MediaCatalog.featuredItems)
                playerDisplayModeState.value = PlayerDisplayMode.EXPANDED
                searchBarVisible = false
            }
        }

        fun handleDownload(item: MediaItemModel) {
            app.downloadManager.startDownload(item)
                .onSuccess { showToast("Downloading: ${item.title}") }
                .onFailure { showToast(it.message ?: "Cannot download this link.") }
        }

        fun enterBlackScreenAudio() {
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
            showBlackScreenAudio = true
        }

        // ─── 1. MAIN APP SHELL (STAYS MOUNTED IN PiP — ZERO REPARENTING, ZERO BLACK SCREEN!) ───
        val isWebCustomFullscreen = webState.customFullscreenView != null
        val isExoCleanLandscape = isPhoneLandscape &&
            playerDisplayMode == PlayerDisplayMode.EXPANDED &&
            playbackState.currentItem != null
        val hideChrome = inPip ||
            playerDisplayMode == PlayerDisplayMode.EXPANDED ||
            isLandscapeFullscreen ||
            isWebCustomFullscreen ||
            isWebCleanLandscape
        val hideTopBar = hideChrome || (activeTab == AppTab.WEB && webState.isWatchPage)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (inPip) Color.Black else ExoColors.Background)
        ) {
            Scaffold(
                containerColor = if (inPip) Color.Black else ExoColors.Background,
                snackbarHost = { if (!inPip) SnackbarHost(snackbarHostState) },
                topBar = {
                    if (!hideTopBar) {
                        ExoBrandHeader(
                            searchVisible = searchBarVisible,
                            searchQuery = searchQuery,
                            dataSaverEnabled = dataSaverEnabled,
                            account = account,
                            onSearchQueryChange = { searchQuery = it },
                            onSearchSubmit = { query ->
                                val q = query.trim()
                                if (q.isBlank()) return@ExoBrandHeader
                                if (q.startsWith("http://") || q.startsWith("https://") || q.contains(".mp4") || q.contains(".m3u8")) {
                                    playMediaItem(MediaCatalog.fromCustomUrl(q))
                                } else {
                                    webController.loadUrl(MediaCatalog.buildYouTubeSearchUrl(q))
                                    activeTabState.value = AppTab.WEB
                                    searchBarVisible = false
                                }
                            },
                            onToggleSearch = { searchBarVisible = !searchBarVisible },
                            onAccountClick = { activeTabState.value = AppTab.SETTINGS },
                            onDataSaverClick = { showQualitySheet = true },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }
                },
                bottomBar = {
                    if (!hideChrome) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ExoColors.Background)
                        ) {
                            if (playerDisplayMode == PlayerDisplayMode.MINI && playbackState.currentItem != null) {
                                val miniItem = playbackState.currentItem!!
                                val progress = if (playbackState.durationMs > 0L) {
                                    playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()
                                } else 0f
                                MiniPlayerBar(
                                    title = miniItem.title,
                                    subtitle = miniItem.channel,
                                    isPlaying = playbackState.isPlaying,
                                    progress = progress,
                                    videoPreview = { exoSurfaceContent() },
                                    onExpand = { playerDisplayModeState.value = PlayerDisplayMode.EXPANDED },
                                    onPlayPause = { app.playbackController.togglePlayPause() },
                                    onNext = { app.playbackController.skipNext() },
                                    onClose = {
                                        app.playbackController.stopAndClear()
                                        playerDisplayModeState.value = PlayerDisplayMode.HIDDEN
                                    }
                                )
                            }

                            com.exo.stream.ui.components.ExoBottomNavBar(
                                activeTab = activeTab,
                                onTabSelected = { tab ->
                                    if (tab == AppTab.WEB && isWebMiniFloatingState.value) {
                                        expandWebMiniPlayer()
                                    } else {
                                        activeTabState.value = tab
                                    }
                                }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (inPip || isWebCleanLandscape) Modifier else Modifier.padding(innerPadding))
                ) {
                    when (activeTab) {
                        AppTab.HOME -> HomeScreen(
                            searchQuery = searchQuery,
                            history = history,
                            onScrollDirection = { isDown ->
                                if (searchQuery.isBlank()) searchBarVisible = !isDown
                            },
                            onPlayItem = { playMediaItem(it) },
                            onShareItem = { ShareCopyActions.shareVideo(this@MainActivity, it.title, it.shareUrl) },
                            onCopyLinkItem = {
                                if (ShareCopyActions.copyLink(this@MainActivity, it.shareUrl)) {
                                    showToast("Link copied to clipboard")
                                }
                            },
                            onDownloadItem = { handleDownload(it) },
                            bottomPaddingDp = 16
                        )

                        AppTab.WEB -> WebStreamScreen(
                            controller = webController,
                            webState = webState,
                            inPipMode = inPip,
                            isCleanLandscape = isWebCleanLandscape,
                            onEnterPip = { enterPipModeNow() },
                            onEnterFullscreen = {
                                webManualExitLandscape = false
                                setLandscapeMode(true)
                                webController.triggerPageFullscreen()
                            },
                            onExitLandscape = {
                                webManualExitLandscape = true
                                webController.setCleanCinemaMode(false)
                                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                WindowCompat.getInsetsController(window, window.decorView)
                                    .show(WindowInsetsCompat.Type.systemBars())
                            },
                            onExitToHome = {
                                webManualExitLandscape = true
                                webController.exitFullscreenCustomView()
                                webController.setCleanCinemaMode(false)
                                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                WindowCompat.getInsetsController(window, window.decorView)
                                    .show(WindowInsetsCompat.Type.systemBars())
                                activeTabState.value = AppTab.HOME
                            },
                            onOpenDownloads = { activeTabState.value = AppTab.DOWNLOADS },
                            onMinimizeToMini = { enterWebMiniPlayer() },
                            onOpenBlackScreenAudio = { enterBlackScreenAudio() },
                            onOpenPremiumTools = { showPremiumTools = true },
                            onShare = { t, u -> ShareCopyActions.shareVideo(this@MainActivity, t, u) },
                            onCopyLink = { u ->
                                if (ShareCopyActions.copyLink(this@MainActivity, u)) {
                                    showToast("Link copied to clipboard")
                                }
                            }
                        )

                        AppTab.HISTORY -> HistoryScreen(
                            history = history,
                            onResumeItem = { playMediaItem(it) },
                            onRemoveEntry = { id ->
                                scope.launch { app.database.removeHistoryItem(id) }
                            },
                            onClearAll = {
                                scope.launch {
                                    app.database.clearHistory()
                                    showToast("Watch history cleared")
                                }
                            },
                            onShare = { ShareCopyActions.shareVideo(this@MainActivity, it.title, it.shareUrl) },
                            onCopyLink = {
                                if (ShareCopyActions.copyLink(this@MainActivity, it.shareUrl)) {
                                    showToast("Link copied to clipboard")
                                }
                            }
                        )

                        AppTab.DOWNLOADS -> DownloadsScreen(
                            downloads = downloads,
                            onStartCustomDownload = { handleDownload(it) },
                            onPlayOffline = { record ->
                                val offlineItem = app.downloadManager.toOfflineMediaItem(record)
                                val offlineQueue = downloads
                                    .filter { it.status == com.exo.stream.data.DownloadStatus.COMPLETED }
                                    .map { app.downloadManager.toOfflineMediaItem(it) }
                                app.playbackController.playItem(offlineItem, offlineQueue)
                                playerDisplayModeState.value = PlayerDisplayMode.EXPANDED
                            },
                            onPause = { app.downloadManager.pauseDownload(it) },
                            onResume = { app.downloadManager.resumeDownload(it) },
                            onDelete = {
                                app.downloadManager.deleteDownload(it)
                                showToast("Deleted: ${it.title}")
                            }
                        )

                        AppTab.SETTINGS -> SettingsScreen(
                            account = account,
                            webClientId = webClientId,
                            selectedQuality = selectedQuality,
                            dataSaverEnabled = dataSaverEnabled,
                            backgroundAudioEnabled = backgroundAudioEnabled,
                            autoPipEnabled = autoPipEnabled,
                            adBlockEnabled = adBlockEnabled,
                            updateRepo = updateRepo,
                            updateGithubToken = updateGithubToken,
                            autoCheckUpdates = autoCheckUpdates,
                            updateInfo = updateInfo,
                            updateChecking = updateChecking,
                            updateProgress = updateProgress,
                            updateMessage = updateMessage,
                            onGoogleSignInClick = {
                                scope.launch {
                                    when (val res = app.googleAuthManager.signInWithCredentialManager(this@MainActivity)) {
                                        is AuthResult.Success -> showToast("Signed in as ${res.profile.displayName}")
                                        is AuthResult.UseWebViewFallback -> {
                                            showToast(res.reason)
                                            webController.openGoogleSignIn()
                                            activeTabState.value = AppTab.WEB
                                        }
                                        is AuthResult.Error -> showToast(res.message)
                                    }
                                }
                            },
                            onWebSignInClick = {
                                webController.openGoogleSignIn()
                                activeTabState.value = AppTab.WEB
                            },
                            onSignOutClick = {
                                scope.launch {
                                    app.googleAuthManager.signOut()
                                    showToast("Signed out")
                                }
                            },
                            onSaveWebClientId = { app.preferences.setWebClientId(it) },
                            onOpenQualitySheet = { showQualitySheet = true },
                            onDataSaverToggle = { enabled ->
                                app.preferences.setDataSaverEnabled(enabled)
                                app.playbackController.applyQualitySettings()
                                webController.applyDataSaverHint(enabled)
                            },
                            onBackgroundAudioToggle = { enabled ->
                                app.preferences.setBackgroundAudioEnabled(enabled)
                                webController.setBackgroundAudioEnabled(enabled)
                            },
                            onAutoPipToggle = {
                                app.preferences.setAutoPipEnabled(it)
                                updatePipParams()
                            },
                            onAdBlockToggle = {
                                app.preferences.setAdBlockEnabled(it)
                                webController.adBlockEnabled = it
                            },
                            onAutoCheckUpdatesToggle = { app.preferences.setAutoCheckUpdates(it) },
                            onSaveUpdateRepo = { app.preferences.setUpdateRepo(it) },
                            onSaveUpdateToken = { app.preferences.setUpdateGithubToken(it) },
                            onCheckForUpdate = { repo ->
                                scope.launch {
                                    updateChecking = true
                                    updateMessage = null
                                    app.preferences.setUpdateRepo(repo)
                                    app.updateManager.checkForUpdate(repo, updateGithubToken)
                                        .onSuccess { info ->
                                            updateInfo = info
                                            updateMessage = if (info.isUpdateAvailable) {
                                                showUpdateDialog = true
                                                "Update v${info.latestVersion} ready!"
                                            } else {
                                                "You are up to date (v${info.currentVersion})."
                                            }
                                        }
                                        .onFailure {
                                            updateMessage = it.message ?: "Update check failed."
                                        }
                                    updateChecking = false
                                }
                            },
                            onInstallUpdate = { info ->
                                scope.launch {
                                    updateProgress = 0f
                                    app.updateManager.downloadApk(info, updateGithubToken) { prog ->
                                        updateProgress = prog
                                    }.onSuccess { apkFile ->
                                        updateProgress = null
                                        val started = app.updateManager.installApkInPlace(apkFile)
                                        if (!started) {
                                            updateMessage = "Allow 'Install unknown apps' and tap Update Now again."
                                        }
                                    }.onFailure {
                                        updateProgress = null
                                        updateMessage = it.message ?: "APK download failed."
                                    }
                                }
                            },
                            onOpenYouTubeMenu = {
                                activeTabState.value = AppTab.WEB
                                webController.openYouTubeNativeMenu()
                            },
                            onOpenPlayerSettings = {
                                activeTabState.value = AppTab.WEB
                                webController.openYouTubePlayerSettings()
                            },
                            onOpenYouTubeSubscriptions = {
                                activeTabState.value = AppTab.WEB
                                webController.openYouTubeFeed("https://m.youtube.com/feed/subscriptions")
                            },
                            onOpenYouTubeAccount = {
                                activeTabState.value = AppTab.WEB
                                webController.openYouTubeFeed("https://m.youtube.com/feed/you")
                            },
                            onClearYouTubeCache = {
                                webController.clearYouTubeCache()
                                showToast("Stream cache cleared")
                            }
                        )
                    }
                }
            }

            // ─── 3. EXPANDED FULLSCREEN EXOPLAYER OVERLAY (direct conditional = zero dual-PlayerView race!) ───
            if (playerDisplayMode == PlayerDisplayMode.EXPANDED && playbackState.currentItem != null) {
                val exoLandscape = isLandscapeFullscreen || isExoCleanLandscape
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (exoLandscape || inPip) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
                ) {
                    FullscreenPlayer(
                        playbackState = playbackState,
                        selectedQuality = selectedQuality,
                        dataSaverEnabled = dataSaverEnabled,
                        isFullscreenLandscape = exoLandscape,
                        inPipMode = inPip,
                        screenLocked = screenLocked,
                        onToggleLock = { screenLocked = !screenLocked },
                        onOpenPremiumTools = { showPremiumTools = true },
                        videoSurface = { exoSurfaceContent() },
                        onMinimize = {
                            if (isLandscapeFullscreen) {
                                isLandscapeFullscreen = false
                                setLandscapeMode(false)
                            }
                            playerDisplayModeState.value = PlayerDisplayMode.MINI
                        },
                        onEnterPip = { enterPipModeNow() },
                        onToggleFullscreen = {
                            isLandscapeFullscreen = !isLandscapeFullscreen
                            setLandscapeMode(isLandscapeFullscreen)
                        },
                        onOpenQualitySheet = { showQualitySheet = true },
                        onOpenBlackScreenAudio = { enterBlackScreenAudio() },
                        onPlayPause = { app.playbackController.togglePlayPause() },
                        onSeekBack10 = { app.playbackController.seekBy(-10_000L) },
                        onSeekForward10 = { app.playbackController.seekBy(10_000L) },
                        onSeekTo = { app.playbackController.seekTo(it) },
                        onPrev = { app.playbackController.skipPrev() },
                        onNext = { app.playbackController.skipNext() },
                        onShare = { ShareCopyActions.shareVideo(this@MainActivity, it.title, it.shareUrl) },
                        onCopyLink = {
                            if (ShareCopyActions.copyLink(this@MainActivity, it.shareUrl)) {
                                showToast("Link copied to clipboard")
                            }
                        },
                        onDownload = { handleDownload(it) },
                        onQueueItemClick = { app.playbackController.playItem(it, playbackState.queue) },
                        onVideoBoundsChanged = { rect ->
                            videoBoundsRect = rect
                            updatePipParams()
                        }
                    )
                }
            }

            // ─── 4. HTML5 WEBVIEW FULLSCREEN VIEW (HOME + EXIT + BIG PROGRESS BAR + 8× ZOOM HUD!) ───
            webState.customFullscreenView?.let { customView ->
                LaunchedEffect(webFsControlsVisible, webState.isVideoPlaying, webFsShowZoomHud) {
                    if (webFsControlsVisible && webState.isVideoPlaying && !webFsShowZoomHud) {
                        kotlinx.coroutines.delay(4_500L)
                        webFsControlsVisible = false
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { webFsControlsVisible = !webFsControlsVisible },
                                onDoubleTap = { offset ->
                                    if (offset.x < size.width / 2f) webController.seekBySeconds(-10)
                                    else webController.seekBySeconds(10)
                                    webFsControlsVisible = true
                                }
                            )
                        }
                ) {
                    com.exo.stream.ui.components.ZoomableVideoContainer(
                        modifier = Modifier.fillMaxSize(),
                        enabled = !inPip,
                        maxScale = 8f,
                        resetKey = "webfs",
                        showZoomHud = webFsShowZoomHud && !inPip,
                        onZoomHudDismiss = { webFsShowZoomHud = false }
                    ) {
                        AndroidView(
                            factory = {
                                (customView.parent as? ViewGroup)?.removeView(customView)
                                customView
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = webFsControlsVisible && !inPip,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.72f),
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.78f)
                                        )
                                    )
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.TopCenter)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                                        .background(ExoColors.Accent.copy(alpha = 0.9f))
                                        .clickable {
                                            webManualExitLandscape = true
                                            webController.exitFullscreenCustomView()
                                            webController.setCleanCinemaMode(false)
                                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                            WindowCompat.getInsetsController(window, window.decorView)
                                                .show(WindowInsetsCompat.Type.systemBars())
                                            activeTabState.value = AppTab.HOME
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Home, "Home", tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Home", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                IconButton(
                                    onClick = {
                                        webManualExitLandscape = true
                                        webController.exitFullscreenCustomView()
                                        webController.setCleanCinemaMode(false)
                                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                        WindowCompat.getInsetsController(window, window.decorView)
                                            .show(WindowInsetsCompat.Type.systemBars())
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.FullscreenExit, "Exit Fullscreen", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                Text(
                                    text = webState.videoTitle.ifBlank { webState.pageTitle },
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 6.dp)
                                )
                                IconButton(onClick = { webFsShowZoomHud = !webFsShowZoomHud }, modifier = Modifier.size(34.dp)) {
                                    Icon(
                                        Icons.Default.ZoomIn,
                                        "8× Zoom",
                                        tint = if (webFsShowZoomHud) ExoColors.Cyan else Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(onClick = { webFsManualPortrait = !webFsManualPortrait }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.ScreenRotation, "Rotate", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { enterBlackScreenAudio() }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.Headphones, "On-the-go", tint = ExoColors.Cyan, modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = { enterPipModeNow() }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.PictureInPictureAlt, "PiP", tint = ExoColors.Accent, modifier = Modifier.size(20.dp))
                                }
                            }

                            Row(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { webController.skipPrev() }) {
                                    Icon(Icons.Default.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                                }
                                IconButton(onClick = { webController.seekBySeconds(-10) }) {
                                    Icon(Icons.Default.Replay10, "-10s", tint = Color.White, modifier = Modifier.size(32.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(ExoColors.Accent.copy(alpha = 0.9f))
                                        .clickable { webController.togglePlayPause() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        if (webState.isVideoPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        "Play/Pause",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                IconButton(onClick = { webController.seekBySeconds(10) }) {
                                    Icon(Icons.Default.Forward10, "+10s", tint = Color.White, modifier = Modifier.size(32.dp))
                                }
                                IconButton(onClick = { webController.skipNext() }) {
                                    Icon(Icons.Default.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                                }
                            }

                            // Working BigProgressBar in HTML5 fullscreen!
                            com.exo.stream.ui.components.BigProgressBar(
                                positionMs = webState.positionMs,
                                bufferedPositionMs = webState.positionMs,
                                durationMs = webState.durationMs,
                                onSeekTo = { webController.seekToMs(it) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 18.dp, vertical = 10.dp)
                            )
                        }
                    }

                    // Always-reachable corner Home & Controls pills when overlay hides
                    if (!webFsControlsVisible && !inPip) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 10.dp, top = 8.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                                .background(Color(0x990A0A0E))
                                .clickable {
                                    webManualExitLandscape = true
                                    webController.exitFullscreenCustomView()
                                    webController.setCleanCinemaMode(false)
                                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                    WindowCompat.getInsetsController(window, window.decorView)
                                        .show(WindowInsetsCompat.Type.systemBars())
                                    activeTabState.value = AppTab.HOME
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Home, "Home", tint = Color.White, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Home", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = 10.dp, top = 8.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                                .background(Color(0x990A0A0E))
                                .clickable { webFsControlsVisible = true }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Controls", color = ExoColors.Cyan, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // ─── 4B. DRAGGABLE & RESIZABLE IN-APP FLOATING MINI-PLAYER (YouTube Premium style!) ───
            val isWebMiniFloating by isWebMiniFloatingState
            if (isWebMiniFloating && !inPip && !showBlackScreenAudio && webState.customFullscreenView == null) {
                val miniProgress = if (webState.durationMs > 0L) {
                    (webState.positionMs.toFloat() / webState.durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                com.exo.stream.ui.components.FloatingMiniPlayer(
                    isPlaying = webState.isVideoPlaying,
                    progress = miniProgress,
                    videoWidth = webState.videoWidth,
                    videoHeight = webState.videoHeight,
                    onExpand = { expandWebMiniPlayer() },
                    onPlayPause = { webController.togglePlayPause() },
                    onClose = { closeWebMiniPlayer() }
                ) {
                    AndroidView(
                        factory = {
                            webController.webView.apply {
                                (parent as? ViewGroup)?.removeView(this)
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { view ->
                            if (view.layoutParams == null) {
                                view.layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // ─── 5. BLACK-SCREEN AUDIO MODE WITH VISUALIZER ───
            if (showBlackScreenAudio && !inPip) {
                val usingExo = playbackState.currentItem != null && playerDisplayMode != PlayerDisplayMode.HIDDEN
                BlackScreenAudioMode(
                    title = if (usingExo) playbackState.currentItem?.title.orEmpty() else webState.videoTitle.ifBlank { webState.pageTitle },
                    subtitle = if (usingExo) playbackState.currentItem?.channel.orEmpty() else "✰ĖӾØ✰ Audio Stream",
                    isPlaying = if (usingExo) playbackState.isPlaying else webState.isVideoPlaying,
                    visualizerLevels = visualizerLevels,
                    volume = if (usingExo) playbackState.volume else webState.volume,
                    positionMs = if (usingExo) playbackState.positionMs else webState.positionMs,
                    durationMs = if (usingExo) playbackState.durationMs else webState.durationMs,
                    onSeekTo = { targetMs ->
                        if (usingExo) app.playbackController.seekTo(targetMs)
                        else webController.seekToMs(targetMs)
                    },
                    onVolumeChange = { vol ->
                        if (usingExo) app.playbackController.setVolume(vol)
                        else webController.setVideoVolume(vol)
                    },
                    onPlayPause = {
                        if (usingExo) app.playbackController.togglePlayPause()
                        else webController.togglePlayPause()
                    },
                    onSeekBack = {
                        if (usingExo) app.playbackController.seekBy(-10_000L)
                        else webController.seekBySeconds(-10)
                    },
                    onSeekForward = {
                        if (usingExo) app.playbackController.seekBy(10_000L)
                        else webController.seekBySeconds(10)
                    },
                    onPrev = {
                        if (usingExo) app.playbackController.skipPrev()
                        else webController.skipPrev()
                    },
                    onNext = {
                        if (usingExo) app.playbackController.skipNext()
                        else webController.skipNext()
                    },
                    onExit = { showBlackScreenAudio = false }
                )
            }

            // ─── 5B. REAL SCREEN LOCK SHIELD (works over WebView Stream too — zero accidental touches!) ───
            if (screenLocked && !inPip && playerDisplayMode != PlayerDisplayMode.EXPANDED && !showBlackScreenAudio) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.08f))
                        .pointerInput(Unit) { detectTapGestures { } }
                ) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 26.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                            .background(Color.Black.copy(alpha = 0.85f))
                            .clickable { screenLocked = false }
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            androidx.compose.material.icons.Icons.Default.LockOpen,
                            "Unlock screen",
                            tint = ExoColors.Gold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.padding(start = 6.dp))
                        Text("Screen Locked • Tap to Unlock", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // ─── 6. PREMIUM CONTROLS SHEET (200% Boost, Speed, Sleep Timer, Loop, Screen Lock) ───
            if (showPremiumTools && !inPip) {
                val usingExo = playbackState.currentItem != null && playerDisplayMode != PlayerDisplayMode.HIDDEN
                com.exo.stream.ui.components.PremiumToolsSheet(
                    currentVolume = if (usingExo) playbackState.volume else webState.volume,
                    onVolumeChange = { vol ->
                        if (usingExo) app.playbackController.setVolume(vol)
                        else webController.setVideoVolume(vol)
                    },
                    currentSpeed = if (usingExo) playbackState.playbackSpeed else webState.playbackSpeed,
                    loopMode = if (usingExo) playbackState.repeatMode else if (webState.loopEnabled) 1 else 0,
                    sleepRemainingSeconds = sleepRemainingSeconds,
                    onSpeedSelected = { spd ->
                        if (usingExo) app.playbackController.setPlaybackSpeed(spd)
                        else webController.setPlaybackSpeed(spd)
                        showToast("Speed set to ${if (spd % 1f == 0f) spd.toInt().toString() else spd.toString()}×")
                    },
                    onLoopModeToggle = {
                        if (usingExo) {
                            app.playbackController.cycleRepeatMode()
                            val label = when (app.playbackController.state.value.repeatMode) {
                                1 -> "Loop One enabled"
                                2 -> "Repeat Queue enabled"
                                else -> "Loop disabled"
                            }
                            showToast(label)
                        } else {
                            val looped = webController.toggleLoop()
                            showToast(if (looped) "Loop enabled" else "Loop disabled")
                        }
                    },
                    onSleepTimerSelected = { minutes ->
                        sleepRemainingSeconds = minutes * 60L
                        showToast(if (minutes == 0) "Sleep timer turned off" else "Sleep timer set for $minutes min")
                    },
                    onOpenQualitySheet = { showQualitySheet = true },
                    onOpenBlackScreenAudio = { enterBlackScreenAudio() },
                    onLockScreen = {
                        screenLocked = true
                        showToast("Screen locked — tap Unlock pill anytime")
                    },
                    onEnterPip = { enterPipModeNow() },
                    onShare = {
                        val title = if (usingExo) playbackState.currentItem?.title.orEmpty() else webState.videoTitle.ifBlank { webState.pageTitle }
                        val url = if (usingExo) playbackState.currentItem?.shareUrl.orEmpty() else webState.currentUrl
                        ShareCopyActions.shareVideo(this@MainActivity, title, url)
                    },
                    onCopyLink = {
                        val url = if (usingExo) playbackState.currentItem?.shareUrl.orEmpty() else webState.currentUrl
                        if (ShareCopyActions.copyLink(this@MainActivity, url)) {
                            showToast("Link copied to clipboard")
                        }
                    },
                    onDismiss = { showPremiumTools = false }
                )
            }

            // ─── 7. QUALITY & DATA SAVER SHEET ───
            if (showQualitySheet && !inPip) {
                QualitySheet(
                    selectedQuality = selectedQuality,
                    dataSaverEnabled = dataSaverEnabled,
                    aspectMode = aspectMode,
                    onQualitySelected = {
                        app.preferences.setQuality(it)
                        app.playbackController.applyQualitySettings()
                        showToast("Quality set to ${it.label}")
                    },
                    onDataSaverToggle = { enabled ->
                        app.preferences.setDataSaverEnabled(enabled)
                        app.playbackController.applyQualitySettings()
                        webController.applyDataSaverHint(enabled)
                    },
                    onAspectModeSelected = {
                        app.preferences.setAspectMode(it)
                    },
                    onDismiss = { showQualitySheet = false }
                )
            }

            // ─── 7. IN-PLACE APP UPDATE DIALOG ───
            val pendingUpdate = updateInfo
            if (!inPip && showUpdateDialog && pendingUpdate != null && pendingUpdate.isUpdateAvailable) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { if (updateProgress == null) showUpdateDialog = false },
                    containerColor = ExoColors.Surface,
                    title = {
                        Text(
                            text = "Naya Update v${pendingUpdate.latestVersion} Available!",
                            color = ExoColors.Green
                        )
                    },
                    text = {
                        Column {
                            Text(
                                text = "Ye update purane app ke upar seedha install hoga — aapki Watch History, Downloads, Settings aur Google login safe rahenge.",
                                color = ExoColors.TextPrimary
                            )
                            if (pendingUpdate.releaseNotes.isNotBlank()) {
                                androidx.compose.foundation.layout.Spacer(
                                    androidx.compose.ui.Modifier.padding(top = 8.dp)
                                )
                                Text(
                                    text = pendingUpdate.releaseNotes.take(280),
                                    color = ExoColors.TextSecondary
                                )
                            }
                            if (updateProgress != null) {
                                androidx.compose.foundation.layout.Spacer(
                                    androidx.compose.ui.Modifier.padding(top = 12.dp)
                                )
                                androidx.compose.material3.LinearProgressIndicator(
                                    progress = { updateProgress ?: 0f },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = ExoColors.Green
                                )
                                Text(
                                    text = "Downloading APK… ${((updateProgress ?: 0f) * 100).toInt()}%",
                                    color = ExoColors.Cyan
                                )
                            }
                        }
                    },
                    confirmButton = {
                        androidx.compose.material3.Button(
                            enabled = updateProgress == null,
                            onClick = {
                                scope.launch {
                                    updateProgress = 0f
                                    app.updateManager.downloadApk(pendingUpdate, updateGithubToken) { prog ->
                                        updateProgress = prog
                                    }.onSuccess { apkFile ->
                                        updateProgress = null
                                        val started = app.updateManager.installApkInPlace(apkFile)
                                        if (started) {
                                            showUpdateDialog = false
                                        } else {
                                            showToast("Allow 'Install unknown apps' and tap Update Now again.")
                                        }
                                    }.onFailure {
                                        updateProgress = null
                                        showToast(it.message ?: "APK download failed.")
                                    }
                                }
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = ExoColors.Green
                            )
                        ) {
                            Text(
                                text = if (updateProgress != null) "Downloading…" else "Update Now",
                                color = Color.Black
                            )
                        }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(
                            enabled = updateProgress == null,
                            onClick = { showUpdateDialog = false }
                        ) {
                            Text("Later", color = ExoColors.TextSecondary)
                        }
                    }
                )
            }
        }
    }

    companion object {
        private const val ACTION_PIP_PLAY_PAUSE = "com.exo.stream.PIP_PLAY_PAUSE"
        private const val ACTION_PIP_NEXT = "com.exo.stream.PIP_NEXT"
        private const val ACTION_PIP_PREV = "com.exo.stream.PIP_PREV"
    }
}
