package com.exo.stream.webview

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayInputStream

data class WebPlaybackState(
    val currentUrl: String = "https://m.youtube.com/",
    val pageTitle: String = "✰ĖӾØ✰ Stream",
    val videoTitle: String = "",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isVideoPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val videoWidth: Int = 16,
    val videoHeight: Int = 9,
    val customFullscreenView: View? = null,
    val isSignedIn: Boolean = false,
    val isWatchPage: Boolean = false,
    val volume: Float = 1.0f,
    val playbackSpeed: Float = 1.0f,
    val loopEnabled: Boolean = false,
    val hasLoadError: Boolean = false,
    val errorTitle: String = "",
    val errorMessage: String = "",
    val failedUrl: String = ""
)

/**
 * Custom WebView subclass that keeps audio/video playback running when the app is minimized,
 * in PiP, or when the screen is turned off (whenever background audio mode is enabled).
 */
class ExoBackgroundWebView(context: Context) : WebView(context) {
    @Volatile
    var keepPlayingInBackground: Boolean = true

    @Volatile
    var inPipMode: Boolean = false

    override fun onWindowVisibilityChanged(visibility: Int) {
        if ((keepPlayingInBackground || inPipMode) && (visibility == View.GONE || visibility == View.INVISIBLE)) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        if ((keepPlayingInBackground || inPipMode) && (visibility == View.GONE || visibility == View.INVISIBLE)) {
            super.onVisibilityChanged(changedView, View.VISIBLE)
        } else {
            super.onVisibilityChanged(changedView, visibility)
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        if (inPipMode && !hasWindowFocus) {
            super.onWindowFocusChanged(true)
        } else {
            super.onWindowFocusChanged(hasWindowFocus)
        }
    }
}

/**
 * JavaScript bridge invoked periodically from injected telemetry script inside WebView
 * to sync playback status, exact video dimensions (for PiP aspect ratio), Watch History
 * resume positions, and auto-hide scroll state.
 */
class ExoJsBridge(
    private val onVideoUpdate: (
        url: String,
        title: String,
        positionSec: Double,
        durationSec: Double,
        playing: Boolean,
        videoWidth: Int,
        videoHeight: Int
    ) -> Unit,
    private val onScrollDelta: (deltaY: Float) -> Unit,
    private val onSwipeDownToMini: () -> Unit = {}
) {
    @JavascriptInterface
    fun postVideoState(
        url: String,
        title: String,
        positionSec: Double,
        durationSec: Double,
        playing: Boolean,
        videoWidth: Int,
        videoHeight: Int
    ) {
        onVideoUpdate(url, title, positionSec, durationSec, playing, videoWidth, videoHeight)
    }

    @JavascriptInterface
    fun postScroll(deltaY: Float) {
        onScrollDelta(deltaY)
    }

    @JavascriptInterface
    fun postSwipeDownToMini() {
        onSwipeDownToMini()
    }
}

/**
 * Controller encapsulating the single reusable Hybrid WebView instance.
 *
 * Key PiP & Fullscreen fixes:
 * - Zero SurfaceView reparenting during PiP: [setPipCssMode] pins the active `<video>`
 *   full-bleed inside the exact same live hardware-accelerated WebView (eliminates black PiP
 *   window on MIUI / HyperOS / Android 12-15).
 * - Reports real videoWidth/videoHeight for exact PiP Rational aspect ratio (16:9 or 9:16 Shorts).
 * - Disables competing native viewport pinch-zoom so GPU ZoomableVideoContainer handles 1x-8x smoothly.
 * - Survives YouTube SPA navigations and protects against renderer OOM crashes.
 */
class HybridWebPlayerController(
    context: Context,
    private val onScrollDirection: (isScrollingDown: Boolean) -> Unit,
    private val onHistoryTick: (url: String, title: String, positionMs: Long, durationMs: Long) -> Unit,
    private val onGoogleLoginDetected: () -> Unit,
    private val onSwipeDownToMini: () -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(WebPlaybackState())
    val state: StateFlow<WebPlaybackState> = _state.asStateFlow()

    var adBlockEnabled: Boolean = true
    var dataSaverEnabled: Boolean = false
    var darkThemeForced: Boolean = true
    private var pendingResumeSec: Double = 0.0
    private var lastScrollY: Float = 0f
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var userExplicitlyPaused: Boolean = false
    private var pipCssActive: Boolean = false
    private var cleanCinemaActive: Boolean = false
    private var miniCssActive: Boolean = false

    private val adDomains = setOf(
        "doubleclick.net",
        "googleads.g.doubleclick.net",
        "static.doubleclick.net",
        "pubads.g.doubleclick.net",
        "securepubads.g.doubleclick.net",
        "googlesyndication.com",
        "tpc.googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "adservice.google.co.in",
        "pagead2.googlesyndication.com",
        "imasdk.googleapis.com",
        "fundingchoicesmessages.google.com",
        "ads.youtube.com",
        "ad.youtube.com",
        "analytics.google.com",
        "google-analytics.com",
        "2mdn.net",
        "innovid.com",
        "moatads.com",
        "adsafeprotected.com"
    )

    private val adPathFragments = listOf(
        "/pagead/",
        "/api/stats/ads",
        "/ptracking",
        "/get_midroll_info",
        "/youtubei/v1/log_event",
        "/pcs/activeview"
    )

    val webView: ExoBackgroundWebView = createConfiguredWebView()

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(): ExoBackgroundWebView {
        return ExoBackgroundWebView(appContext).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            // Rely on manifest android:hardwareAccelerated="true"; explicit LAYER_TYPE_HARDWARE FBO
            // causes solid-black video textures on MIUI/HyperOS during GPU scaling/mini-player/PiP.
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                // Disable competing native viewport pinch so our smooth 1x-8x GPU zoom works cleanly
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                cacheMode = WebSettings.LOAD_DEFAULT
                // Remove "; wv" token so Google Sign-In works cleanly without disallowed_useragent error
                val defaultUa = userAgentString ?: ""
                userAgentString = defaultUa.replace("; wv", "").replace("Version/4.0 ", "")
            }

            val webViewRef = this
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(webViewRef, true)
            }

            addJavascriptInterface(
                ExoJsBridge(
                    onVideoUpdate = { url, title, posSec, durSec, playing, vw, vh ->
                        post {
                            val cleanTitle = title.replace(Regex("\\s*[-|•]\\s*YouTube", RegexOption.IGNORE_CASE), "").trim()
                            val posMs = (posSec * 1000.0).toLong().coerceAtLeast(0L)
                            val durMs = (durSec * 1000.0).toLong().coerceAtLeast(0L)
                            val watchUrl = url.ifBlank { _state.value.currentUrl }
                            val isWatch = checkIsWatchPage(watchUrl)
                            val safeW = if (vw > 0) vw else _state.value.videoWidth
                            val safeH = if (vh > 0) vh else _state.value.videoHeight

                            _state.value = _state.value.copy(
                                currentUrl = watchUrl,
                                videoTitle = cleanTitle.ifBlank { _state.value.pageTitle },
                                isVideoPlaying = playing,
                                positionMs = posMs,
                                durationMs = durMs,
                                videoWidth = safeW,
                                videoHeight = safeH,
                                isWatchPage = isWatch
                            )
                            if (durMs > 0L && (isWatch || posMs >= 3_000L)) {
                                onHistoryTick(watchUrl, cleanTitle.ifBlank { "Web Video" }, posMs, durMs)
                            }
                            if (pendingResumeSec > 3.0 && durSec > 0.0 && posSec < 2.0) {
                                val target = pendingResumeSec
                                pendingResumeSec = 0.0
                                evaluateJavascript(
                                    "(function(){var v=document.querySelector('video');if(v&&v.duration>$target){v.currentTime=$target;}})();",
                                    null
                                )
                            }
                        }
                    },
                    onScrollDelta = { scrollY ->
                        post {
                            if (pipCssActive || miniCssActive) return@post
                            val delta = scrollY - lastScrollY
                            if (kotlin.math.abs(delta) > 18f) {
                                onScrollDirection(delta > 0f && scrollY > 40f)
                                lastScrollY = scrollY
                            }
                        }
                    },
                    onSwipeDownToMini = {
                        post {
                            if (!pipCssActive && !miniCssActive && (_state.value.isWatchPage || _state.value.isVideoPlaying)) {
                                onSwipeDownToMini()
                            }
                        }
                    }
                ),
                "ExoBridge"
            )

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    if (url == "about:blank") return
                    val u = url ?: _state.value.currentUrl
                    _state.value = _state.value.copy(
                        currentUrl = u,
                        isLoading = true,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false,
                        isWatchPage = checkIsWatchPage(u),
                        hasLoadError = false,
                        errorTitle = "",
                        errorMessage = ""
                    )
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (url == "about:blank") {
                        _state.value = _state.value.copy(isLoading = false)
                        return
                    }
                    runCatching { CookieManager.getInstance().flush() }
                    val signedIn = checkAuthCookies()
                    if (signedIn && !_state.value.isSignedIn) {
                        onGoogleLoginDetected()
                    }
                    val u = url ?: _state.value.currentUrl
                    _state.value = _state.value.copy(
                        currentUrl = u,
                        pageTitle = view?.title.orEmpty().replace(Regex("\\s*[-|•]\\s*YouTube", RegexOption.IGNORE_CASE), "").ifBlank { "✰ĖӾØ✰" },
                        isLoading = false,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false,
                        isSignedIn = signedIn,
                        isWatchPage = checkIsWatchPage(u)
                    )
                    view?.evaluateJavascript("window.__exoAdBlockEnabled = ${adBlockEnabled};", null)
                    view?.evaluateJavascript(TELEMETRY_JS, null)
                    applyCleanCssIfNeeded()
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame != true) return
                    val failing = request.url?.toString().orEmpty()
                    if (failing == "about:blank") return
                    val desc = error?.description?.toString().orEmpty()
                    val code = error?.errorCode ?: 0
                    val isOffline = code == ERROR_HOST_LOOKUP ||
                        code == ERROR_CONNECT ||
                        code == ERROR_TIMEOUT ||
                        desc.contains("ERR_NAME_NOT_RESOLVED", ignoreCase = true) ||
                        desc.contains("ERR_INTERNET_DISCONNECTED", ignoreCase = true) ||
                        desc.contains("ERR_ADDRESS_UNREACHABLE", ignoreCase = true) ||
                        desc.contains("ERR_CONNECTION", ignoreCase = true) ||
                        !isNetworkAvailable()

                    _state.value = _state.value.copy(
                        isLoading = false,
                        hasLoadError = true,
                        failedUrl = failing.ifBlank { _state.value.currentUrl },
                        errorTitle = if (isOffline) "Internet connection nahi hai" else "Stream load nahi ho paaya",
                        errorMessage = if (isOffline) {
                            "Mobile data ya Wi-Fi ON karke Retry dabao. Tab tak Saved tab se offline videos dekh sakte ho."
                        } else {
                            "Network response slow ya unavailable hai. Retry dabakar dobara koshish karo."
                        }
                    )
                    // Replace Android's default white "Web page not available" page immediately
                    post {
                        runCatching {
                            view?.stopLoading()
                            view?.loadUrl("about:blank")
                        }
                    }
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    if (adBlockEnabled) {
                        val uri = request?.url
                        val host = uri?.host?.lowercase().orEmpty()
                        val path = uri?.path?.lowercase().orEmpty()
                        if (adDomains.any { host == it || host.endsWith(".$it") } ||
                            adPathFragments.any { path.contains(it) }
                        ) {
                            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        }
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    // Gracefully recover from low-memory WebView renderer kills instead of crashing app
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val lastUrl = _state.value.currentUrl.ifBlank { "https://m.youtube.com/" }
                        post { runCatching { view?.loadUrl(lastUrl) } }
                    }
                    return true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    _state.value = _state.value.copy(progress = newProgress)
                    if (newProgress >= 45) {
                        view?.evaluateJavascript(TELEMETRY_JS, null)
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) {
                        _state.value = _state.value.copy(
                            pageTitle = title.replace(" - YouTube", "").trim()
                        )
                    }
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    customViewCallback = callback
                    _state.value = _state.value.copy(customFullscreenView = view)
                }

                override fun onHideCustomView() {
                    customViewCallback?.onCustomViewHidden()
                    customViewCallback = null
                    _state.value = _state.value.copy(customFullscreenView = null)
                }
            }
        }
    }

    fun isNetworkAvailable(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(true)
    }

    private fun showOfflineError(targetUrl: String) {
        _state.value = _state.value.copy(
            isLoading = false,
            hasLoadError = true,
            failedUrl = targetUrl.takeIf { it.isNotBlank() && it != "about:blank" } ?: _state.value.currentUrl,
            errorTitle = "Internet connection nahi hai",
            errorMessage = "Mobile data ya Wi-Fi ON karke Retry dabao. Tab tak Saved tab se offline videos dekh sakte ho."
        )
        webView.post {
            runCatching {
                webView.stopLoading()
                webView.loadUrl("about:blank")
            }
        }
    }

    fun loadUrl(url: String, resumePositionMs: Long = 0L) {
        pendingResumeSec = if (resumePositionMs >= 3_000L) resumePositionMs / 1000.0 else 0.0
        userExplicitlyPaused = false
        if (!isNetworkAvailable() && (url.startsWith("http://") || url.startsWith("https://"))) {
            showOfflineError(url)
            return
        }
        _state.value = _state.value.copy(
            hasLoadError = false,
            errorTitle = "",
            errorMessage = "",
            failedUrl = ""
        )
        webView.loadUrl(url)
    }

    fun retryLastUrl() {
        val target = _state.value.failedUrl
            .ifBlank { _state.value.currentUrl }
            .takeIf { it.isNotBlank() && it != "about:blank" }
            ?: "https://m.youtube.com/"
        loadUrl(target)
    }

    fun openGoogleSignIn() {
        webView.loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fm.youtube.com%2F")
    }

    fun seekBySeconds(seconds: Int) {
        webView.evaluateJavascript(
            """
            (function() {
                var v = document.querySelector('video');
                if (v) {
                    var target = Math.max(0, Math.min(v.duration || 999999, v.currentTime + ($seconds)));
                    v.currentTime = target;
                }
            })();
            """.trimIndent(),
            null
        )
    }

    fun seekToMs(positionMs: Long) {
        val sec = (positionMs.coerceAtLeast(0L) / 1000.0)
        _state.value = _state.value.copy(positionMs = positionMs.coerceAtLeast(0L))
        webView.evaluateJavascript(
            """
            (function() {
                var v = document.querySelector('video');
                if (v && isFinite(v.duration) && v.duration > 0) {
                    v.currentTime = Math.max(0, Math.min(v.duration, $sec));
                }
            })();
            """.trimIndent(),
            null
        )
    }

    fun togglePlayPause() {
        webView.evaluateJavascript(
            """
            (function() {
                var v = document.querySelector('video');
                if (v) {
                    if (v.paused) {
                        window.__exoUserPaused = false;
                        v.play().catch(function(){});
                    } else {
                        window.__exoUserPaused = true;
                        var p = window.__exoOrigPause || v.pause;
                        p.call(v);
                    }
                }
            })();
            """.trimIndent(),
            null
        )
        userExplicitlyPaused = !userExplicitlyPaused
    }

    fun armPipGuard(durationMs: Long = 3500L) {
        webView.inPipMode = true
        webView.onResume()
        webView.resumeTimers()
        webView.evaluateJavascript(
            "(function(){window.__exoPipLockUntil=Date.now()+$durationMs;window.__exoInPip=true;window.__exoUserPaused=false;var v=document.querySelector('video');if(v&&v.paused&&!v.ended){v.play().catch(function(){});}})();",
            null
        )
    }

    fun ensurePlayingForPip() {
        webView.inPipMode = true
        webView.onResume()
        webView.resumeTimers()
        if (!userExplicitlyPaused) {
            webView.evaluateJavascript(
                "(function(){window.__exoInPip=true;window.__exoPipLockUntil=Math.max(window.__exoPipLockUntil||0,Date.now()+2000);var v=document.querySelector('video');if(v&&v.paused&&!v.ended){v.play().catch(function(){});}})();",
                null
            )
        }
    }

    fun keepAliveInBackground() {
        if (webView.keepPlayingInBackground) {
            webView.onResume()
            webView.resumeTimers()
        }
    }

    fun setVideoVolume(volume: Float) {
        val clean = volume.coerceIn(0f, 2.0f)
        val elVol = clean.coerceIn(0f, 1.0f)
        val gainBoost = if (clean > 1.0f) clean else 1.0f
        _state.value = _state.value.copy(volume = clean)
        webView.evaluateJavascript(
            """
            (function() {
                try {
                    var v = document.querySelector('video');
                    if (!v) return;
                    v.muted = false;
                    v.volume = $elVol;
                    if ($gainBoost > 1.01) {
                        if (!window.__exoAudioCtx) {
                            var AC = window.AudioContext || window.webkitAudioContext;
                            if (AC) {
                                window.__exoAudioCtx = new AC();
                                window.__exoGain = window.__exoAudioCtx.createGain();
                                window.__exoGain.connect(window.__exoAudioCtx.destination);
                            }
                        }
                        if (window.__exoAudioCtx && window.__exoGain && window.__exoGainVideo !== v) {
                            try { if (window.__exoSrc) window.__exoSrc.disconnect(); } catch(err) {}
                            window.__exoSrc = window.__exoAudioCtx.createMediaElementSource(v);
                            window.__exoSrc.connect(window.__exoGain);
                            window.__exoGainVideo = v;
                        }
                        if (window.__exoAudioCtx && window.__exoAudioCtx.state === 'suspended') {
                            window.__exoAudioCtx.resume().catch(function(){});
                        }
                        if (window.__exoGain) {
                            window.__exoGain.gain.value = $gainBoost;
                        }
                    } else if (window.__exoGain) {
                        window.__exoGain.gain.value = 1.0;
                    }
                } catch(e) {}
            })();
            """.trimIndent(),
            null
        )
    }

    fun pause() {
        userExplicitlyPaused = true
        webView.evaluateJavascript(
            "(function(){var v=document.querySelector('video');if(v){window.__exoUserPaused=true;var p=window.__exoOrigPause||v.pause;p.call(v);}})();",
            null
        )
    }

    fun setPlaybackSpeed(speed: Float) {
        val clean = speed.coerceIn(0.25f, 4.0f)
        _state.value = _state.value.copy(playbackSpeed = clean)
        webView.evaluateJavascript(
            "(function(){var v=document.querySelector('video');if(v){v.playbackRate=$clean;}})();",
            null
        )
    }

    fun toggleLoop(): Boolean {
        val next = !_state.value.loopEnabled
        _state.value = _state.value.copy(loopEnabled = next)
        webView.evaluateJavascript(
            "(function(){var v=document.querySelector('video');if(v){v.loop=$next;}})();",
            null
        )
        return next
    }

    /**
     * Toggles full-bleed ultra-clean cinema CSS inside the SAME live WebView (used for both
     * rotated/landscape fullscreen and PiP). Removes Like, Dislike, Comment, Subscribe,
     * Channel Logo, Watermarks, Endscreens, Related Videos, Top Bar, and Bottom Pivot Bar —
     * leaving 100% pure video on #000000 with zero reparenting and zero black screen!
     */
    fun setPipCssMode(enabled: Boolean) {
        pipCssActive = enabled
        webView.inPipMode = enabled
        webView.post {
            val js = if (enabled) {
                "(function(){window.__exoInPip=true;window.__exoPipLockUntil=Date.now()+3500;window.__exoUserPaused=false;var v=document.querySelector('video');if(v&&v.paused&&!v.ended){v.play().catch(function(){});}})();"
            } else {
                "(function(){window.__exoInPip=false;window.__exoPipLockUntil=0;})();"
            }
            webView.evaluateJavascript(js, null)
        }
        applyCleanCssIfNeeded()
    }

    /**
     * One-tap "On-the-go" audio-only mode: hides video frame painting via opacity: 0
     * (never display: none, which can pause audio on MIUI/HyperOS) and hints metadata preload
     * so audio plays continuously with lower battery/GPU overhead.
     */
    fun setAudioOnlyMode(enabled: Boolean) {
        if (enabled) {
            webView.keepPlayingInBackground = true
            webView.onResume()
            webView.resumeTimers()
        }
        val script = if (enabled) {
            """
            (function() {
                window.__exoAudioOnly = true;
                var id = '__exo_audio_only_style';
                if (!document.getElementById(id)) {
                    var s = document.createElement('style');
                    s.id = id;
                    s.textContent = 'video { opacity: 0 !important; pointer-events: none !important; }';
                    (document.head || document.documentElement).appendChild(s);
                }
                var v = document.querySelector('video');
                if (v) {
                    v.preload = 'metadata';
                    if (v.paused && !v.ended && !window.__exoUserPaused) v.play().catch(function(){});
                }
            })();
            """.trimIndent()
        } else {
            """
            (function() {
                window.__exoAudioOnly = false;
                var s = document.getElementById('__exo_audio_only_style');
                if (s && s.parentNode) s.parentNode.removeChild(s);
                var v = document.querySelector('video');
                if (v) {
                    v.style.removeProperty('opacity');
                    v.style.removeProperty('pointer-events');
                    v.style.visibility = 'visible';
                }
            })();
            """.trimIndent()
        }
        webView.post { webView.evaluateJavascript(script, null) }
    }

    fun setMiniPlayerMode(enabled: Boolean) {
        miniCssActive = enabled
        if (enabled) {
            setAudioOnlyMode(false)
        }
        webView.post {
            webView.onResume()
            webView.resumeTimers()
            webView.postInvalidate()
            val repaintJs = if (enabled) {
                "(function(){window.__exoPipLockUntil=Date.now()+2200;window.__exoAudioOnly=false;var v=document.querySelector('video');if(v){v.style.visibility='visible';v.style.removeProperty('opacity');v.style.removeProperty('pointer-events');if(v.paused&&!v.ended&&!window.__exoUserPaused){v.play().catch(function(){});}v.style.transform='translateZ(0)';setTimeout(function(){v.style.removeProperty('transform');},80);}})();"
            } else {
                "(function(){window.__exoAudioOnly=false;var v=document.querySelector('video');if(v){v.style.visibility='visible';v.style.removeProperty('opacity');v.style.removeProperty('pointer-events');v.style.transform='translateZ(0)';setTimeout(function(){v.style.removeProperty('transform');},80);}})();"
            }
            webView.evaluateJavascript(repaintJs, null)
        }
        applyCleanCssIfNeeded()
    }

    fun setCleanCinemaMode(enabled: Boolean) {
        if (cleanCinemaActive == enabled && !pipCssActive && !miniCssActive) return
        cleanCinemaActive = enabled
        applyCleanCssIfNeeded()
    }

    private fun applyCleanCssIfNeeded() {
        val active = pipCssActive || cleanCinemaActive || miniCssActive
        val script = if (active) {
            """
            (function() {
                var id = '__exo_clean_cinema_style';
                var existing = document.getElementById(id);
                if (!existing) {
                    var s = document.createElement('style');
                    s.id = id;
                    s.textContent = [
                        'html, body, ytm-app, #app, #page-manager, ytm-watch, .page-container, ytm-player { background: #000 !important; overflow: hidden !important; margin: 0 !important; padding: 0 !important; transform: none !important; contain: none !important; filter: none !important; perspective: none !important; will-change: auto !important; }',
                        'ytm-mobile-topbar-renderer, header, #header-bar, ytm-pivot-bar-renderer, .mobile-topbar-header, ytm-topbar-logo-renderer, ytm-searchbox, .ytm-pivot-bar-renderer { display: none !important; opacity: 0 !important; pointer-events: none !important; }',
                        'ytm-slim-owner-renderer, ytm-subscribe-button-renderer, .slim-owner-icon-and-title, .slim-owner-profile-icon, .slim-video-information-content, .slim-video-metadata-header, ytm-slim-video-metadata-section-renderer, ytm-slim-video-metadata-header-renderer { display: none !important; opacity: 0 !important; pointer-events: none !important; }',
                        'ytm-slim-video-action-bar-renderer, .slim-video-action-bar-actions, segmented-like-dislike-button-view-model, like-button-view-model, dislike-button-view-model, toggle-button-view-model, ytm-toggle-button-renderer, ytm-slim-video-action-bar-renderer * { display: none !important; opacity: 0 !important; pointer-events: none !important; }',
                        'ytm-comments-entry-point-header-renderer, ytm-comments-entry-point-teaser-renderer, ytm-comment-section-renderer, ytm-engagement-panel-section-list-renderer, #comments, #below, #secondary, #related, ytm-item-section-renderer, ytm-single-column-watch-next-results-renderer, ytm-watch-next-secondary-results-renderer, .watch-below-the-player, ytm-video-description-header-renderer { display: none !important; opacity: 0 !important; pointer-events: none !important; }',
                        '.ytp-watermark, .branding-img, .iv-branding, .ytp-ce-element, .ytp-cards-button, .ytp-cards-teaser, .ytp-endscreen-content, .ytp-pause-overlay, .ytp-chrome-top, .ytp-title, .ytp-title-channel, .ytp-suggested-action, .ytp-fullscreen-grid, .ytm-paid-content-overlay-renderer, .ytm-endscreen-renderer, .ytm-player-endscreen, .player-controls-content, .player-controls-top, .player-controls-middle, .player-controls-bottom, ytm-custom-control, .ytp-bezel { display: none !important; opacity: 0 !important; pointer-events: none !important; }',
                        '.html5-video-player, #movie_player, #player-container-id, .player-container, .html5-video-container, #player { position: fixed !important; inset: 0 !important; top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; z-index: 2147483644 !important; background: #000 !important; transform: none !important; contain: none !important; overflow: visible !important; margin: 0 !important; padding: 0 !important; }',
                        'video { position: fixed !important; inset: 0 !important; top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; object-fit: contain !important; background: #000 !important; z-index: 2147483645 !important; transform: none !important; margin: 0 !important; padding: 0 !important; visibility: visible !important; opacity: 1 !important; }',
                        'ytm-bottom-sheet-renderer, .ytm-bottom-sheet-layout-container, .modern-dialog-content, tp-yt-paper-dialog { z-index: 2147483647 !important; }'
                    ].join('\n');
                    (document.head || document.documentElement).appendChild(s);
                }
                var v = document.querySelector('video');
                if (v && v.paused && !v.ended && !window.__exoUserPaused) {
                    v.play().catch(function(){});
                }
            })();
            """.trimIndent()
        } else {
            """
            (function() {
                var s = document.getElementById('__exo_clean_cinema_style');
                if (s && s.parentNode) s.parentNode.removeChild(s);
                var resetEls = document.querySelectorAll('video, .html5-video-container, #movie_player, .html5-video-player, #player-container-id, .player-container, #player');
                for (var i = 0; i < resetEls.length; i++) {
                    var el = resetEls[i];
                    el.style.removeProperty('width');
                    el.style.removeProperty('height');
                    el.style.removeProperty('max-width');
                    el.style.removeProperty('max-height');
                    el.style.removeProperty('top');
                    el.style.removeProperty('left');
                    el.style.removeProperty('inset');
                    el.style.removeProperty('position');
                    el.style.removeProperty('transform');
                }
                var fireResize = function() {
                    try { window.dispatchEvent(new Event('resize')); } catch(e) {}
                };
                fireResize();
                setTimeout(fireResize, 120);
                setTimeout(fireResize, 350);
            })();
            """.trimIndent()
        }
        webView.post { webView.evaluateJavascript(script, null) }
    }

    /**
     * Triggers full-screen theater/video mode cleanly inside the SAME WebView DOM
     * (reliable landscape fullscreen with our 8x zoom HUD).
     */
    fun triggerPageFullscreen() {
        webView.evaluateJavascript(
            """
            (function() {
                var btn = document.querySelector('.fullscreen-icon, button[aria-label*="Full screen" i], .ytp-fullscreen-button');
                if (btn) btn.click();
            })();
            """.trimIndent(),
            null
        )
    }

    fun skipNext() {
        webView.evaluateJavascript(
            """
            (function() {
                var btn = document.querySelector('.ytp-next-button, button[aria-label*="Next" i]');
                if (btn) btn.click(); else window.history.forward();
            })();
            """.trimIndent(),
            null
        )
    }

    fun skipPrev() {
        webView.evaluateJavascript(
            """
            (function() {
                var btn = document.querySelector('.ytp-prev-button, button[aria-label*="Previous" i]');
                if (btn) btn.click(); else window.history.back();
            })();
            """.trimIndent(),
            null
        )
    }

    fun goBack(): Boolean {
        return if (webView.canGoBack()) {
            webView.goBack()
            true
        } else false
    }

    fun reload() {
        if (_state.value.hasLoadError || webView.url == "about:blank") {
            retryLastUrl()
        } else if (!isNetworkAvailable()) {
            showOfflineError(_state.value.currentUrl)
        } else {
            webView.reload()
        }
    }

    fun setBackgroundAudioEnabled(enabled: Boolean) {
        webView.keepPlayingInBackground = enabled
    }

    fun applyDataSaverHint(enabled: Boolean) {
        dataSaverEnabled = enabled
        val script = if (enabled) {
            "(function(){var v=document.querySelector('video');if(v){v.preload='metadata';}})();"
        } else {
            "(function(){var v=document.querySelector('video');if(v){v.preload='auto';}})();"
        }
        webView.evaluateJavascript(script, null)
    }

    fun exitFullscreenCustomView() {
        val cb = customViewCallback
        customViewCallback = null
        _state.value = _state.value.copy(customFullscreenView = null)
        runCatching { cb?.onCustomViewHidden() }
        webView.post {
            webView.evaluateJavascript(
                "(function(){try{if(document.fullscreenElement)document.exitFullscreen().catch(function(){});}catch(e){}})();",
                null
            )
        }
    }

    /** Opens YouTube's native 3-dot / settings menu triggered cleanly from our app's Settings screen */
    fun openYouTubeNativeMenu() {
        webView.post {
            webView.evaluateJavascript(
                """
                (function() {
                    var btn = document.querySelector(
                        'ytm-mobile-topbar-renderer ytm-topbar-menu-button-renderer button,' +
                        'ytm-mobile-topbar-renderer button[aria-label*="More" i],' +
                        'ytm-mobile-topbar-renderer button[aria-label*="Menu" i],' +
                        'ytm-mobile-topbar-renderer button[aria-label*="Account" i],' +
                        'header button[aria-label*="More" i]'
                    );
                    if (btn) {
                        btn.style.setProperty('display', 'inline-flex', 'important');
                        btn.click();
                        setTimeout(function(){ if (window.__exoCleanHeader) window.__exoCleanHeader(); }, 50);
                    } else {
                        window.location.href = 'https://m.youtube.com/account';
                    }
                })();
                """.trimIndent(),
                null
            )
        }
    }

    /** Opens YouTube's player quality/speed/captions gear menu */
    fun openYouTubePlayerSettings() {
        webView.post {
            webView.evaluateJavascript(
                """
                (function() {
                    var btn = document.querySelector(
                        '.player-settings-icon, button[aria-label*="Playback settings" i], button[aria-label*="Settings" i], .ytp-settings-button'
                    );
                    if (btn) btn.click();
                })();
                """.trimIndent(),
                null
            )
        }
    }

    fun openYouTubeFeed(url: String) {
        loadUrl(url)
    }

    fun clearYouTubeCache() {
        webView.post {
            runCatching { webView.clearCache(true) }
            webView.reload()
        }
    }

    private fun checkIsWatchPage(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("/watch") || lower.contains("/shorts/") || lower.contains("/live/")
    }

    private fun checkAuthCookies(): Boolean {
        val cookies = runCatching {
            CookieManager.getInstance().getCookie("https://www.youtube.com").orEmpty() +
                ";" +
                CookieManager.getInstance().getCookie("https://m.youtube.com").orEmpty()
        }.getOrDefault("")
        return cookies.contains("SID=") || cookies.contains("SAPISID=") || cookies.contains("LOGIN_INFO=")
    }

    fun destroy() {
        runCatching {
            webView.stopLoading()
            webView.removeJavascriptInterface("ExoBridge")
            webView.destroy()
        }
    }

    companion object {
        private val TELEMETRY_JS = """
            (function() {
                if (window.__exoInjected) return;
                window.__exoInjected = true;
                window.__exoUserPaused = false;
                window.__exoInPip = false;
                window.__exoPipLockUntil = 0;

                // Block automatic YouTube / Chromium pause() during PiP entry & while floating in PiP
                try {
                    if (!window.__exoOrigPause && typeof HTMLMediaElement !== 'undefined') {
                        window.__exoOrigPause = HTMLMediaElement.prototype.pause;
                        HTMLMediaElement.prototype.pause = function() {
                            if ((window.__exoInPip || Date.now() < (window.__exoPipLockUntil || 0)) && !window.__exoUserPaused) {
                                return;
                            }
                            return window.__exoOrigPause.apply(this, arguments);
                        };
                    }
                    ['blur', 'freeze', 'fullscreenchange', 'webkitfullscreenchange'].forEach(function(evt) {
                        window.addEventListener(evt, function(e) {
                            if (window.__exoInPip || Date.now() < (window.__exoPipLockUntil || 0)) {
                                e.stopImmediatePropagation();
                            }
                        }, true);
                    });
                } catch(e) {}

                // Keep video audio alive on visibility changes inside mobile browsers & MIUI/HyperOS
                try {
                    Object.defineProperty(document, 'hidden', { get: function() { return false; } });
                    Object.defineProperty(document, 'visibilityState', { get: function() { return 'visible'; } });
                    Object.defineProperty(document, 'webkitHidden', { get: function() { return false; } });
                    Object.defineProperty(document, 'webkitVisibilityState', { get: function() { return 'visible'; } });
                    document.addEventListener('visibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
                    document.addEventListener('webkitvisibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
                    window.addEventListener('pagehide', function(e) { e.stopImmediatePropagation(); }, true);
                } catch(e) {}

                // Scroll listener for auto-hiding search bar
                window.addEventListener('scroll', function() {
                    try { window.ExoBridge.postScroll(window.scrollY || 0); } catch(e) {}
                }, { passive: true });

                // Swipe-down directly on playing video -> Floating Resizable Mini-Player (YouTube Premium style!)
                try {
                    var __exoTouchStartX = 0, __exoTouchStartY = 0, __exoTouchOnPlayer = false, __exoMulti = false;
                    document.addEventListener('touchstart', function(e) {
                        if (window.__exoInPip || !e.touches) return;
                        if (e.touches.length > 1) { __exoMulti = true; return; }
                        __exoMulti = false;
                        var t = e.touches[0];
                        __exoTouchStartX = t.clientX;
                        __exoTouchStartY = t.clientY;
                        var el = e.target;
                        var onPlayer = !!(el && el.closest && el.closest('#player-container-id, .html5-video-player, #movie_player, ytm-player'));
                        var isWatch = /\/(watch|shorts|live)/.test(location.pathname || '');
                        __exoTouchOnPlayer = onPlayer && isWatch;
                    }, { passive: true, capture: true });
                    document.addEventListener('touchmove', function(e) {
                        if (e.touches && e.touches.length > 1) __exoMulti = true;
                    }, { passive: true, capture: true });
                    document.addEventListener('touchend', function(e) {
                        if (!__exoTouchOnPlayer || __exoMulti || window.__exoInPip) return;
                        __exoTouchOnPlayer = false;
                        var t = (e.changedTouches && e.changedTouches[0]);
                        if (!t) return;
                        var dx = t.clientX - __exoTouchStartX;
                        var dy = t.clientY - __exoTouchStartY;
                        if (dy > 75 && Math.abs(dy) > Math.abs(dx) * 1.4) {
                            try { window.ExoBridge.postSwipeDownToMini(); } catch(err) {}
                        }
                    }, { passive: true, capture: true });
                } catch(e) {}

                // ✰ĖӾØ✰ Original Brand Skin (Portrait + Landscape):
                // - Removes external top bar, red logo, wordmark, Search, 3-dot, Open App, bottom pivot bar
                // - Removes Like, Dislike, Subscribe, Channel Logo/Owner row, Share/Remix/Download action bar, Comments
                // - Removes Sponsored banner slots & white "Next:" backgrounds with crisp AMOLED dark styling
                window.__exoCleanHeader = function() {
                    try {
                        var sid = '__exo_clean_header_style';
                        if (!document.getElementById(sid)) {
                            var st = document.createElement('style');
                            st.id = sid;
                            st.textContent = [
                                ':root, html, body, ytm-app, #app, #page-manager, ytm-watch, ytm-browse { color-scheme: dark !important; background: #07070A !important; color: #F5F5F7 !important; --ytm-mobile-topbar-height: 0px !important; --yt-mobile-topbar-height: 0px !important; --ytm-header-height: 0px !important; --yt-spec-base-background: #07070A !important; --yt-spec-raised-background: #101016 !important; --yt-spec-menu-background: #12121A !important; --yt-spec-general-background-a: #07070A !important; --yt-spec-general-background-b: #0C0C12 !important; --yt-spec-general-background-c: #12121A !important; --yt-spec-brand-background-primary: #0A0A0F !important; --yt-spec-brand-background-secondary: #101016 !important; --yt-spec-text-primary: #F5F5F7 !important; --yt-spec-text-secondary: #9E9EB3 !important; --ytm-spec-base-background: #07070A !important; }',
                                // Hide ENTIRE external header bar, red logo, wordmark, Search, 3-dot, Open App, upsells & bottom pivot bar
                                'ytm-mobile-topbar-renderer, header.mobile-topbar-header, #header-bar, ytm-home-logo, ytm-topbar-logo-renderer, a#logo, ytm-topbar-menu-button-renderer, ytm-searchbox, ytm-app-upsell-dialog-renderer, ytm-mealbar-promo-renderer, ytm-pivot-bar-renderer, .ytp-youtube-button, .ytp-watermark, .branding-img, .iv-branding { display: none !important; visibility: hidden !important; height: 0 !important; max-height: 0 !important; overflow: hidden !important; pointer-events: none !important; }',
                                // Remove the 48px empty top gap above the sticky portrait watch player
                                '#player-container-id, .player-container.sticky-player, ytm-watch #player-container-id, ytm-watch .player-container { top: 0 !important; z-index: 60 !important; background: #000 !important; }',
                                'ytm-watch, #page-manager, ytm-browse { margin-top: 0 !important; }',
                                // Hide ONLY Like, Dislike, Subscribe, Channel Logo/Owner Row & ALL Comments (including modern 2026 carousel teasers!)
                                'ytm-slim-owner-renderer, ytm-subscribe-button-renderer, .slim-owner-icon-and-title, .slim-owner-profile-icon, segmented-like-dislike-button-view-model, like-button-view-model, dislike-button-view-model, ytm-comments-entry-point-renderer, ytm-comments-entry-point-header-renderer, ytm-comments-entry-point-teaser-renderer, ytm-comments-entry-point-simple-box-renderer, ytm-comments-header-renderer, ytm-comment-teaser-renderer, ytm-comment-section-renderer, ytm-comment-thread-renderer, ytm-video-metadata-carousel-view-model, ytm-item-section-renderer[section-identifier*="comment"], ytm-engagement-panel-section-list-renderer[target-id*="comment"], [section-identifier="comment-item-section"], .comment-section-renderer, .comments-entry-point-teaser, .entry-point-teaser, .modern-entry-point, .teaser-content, #comments, ytm-channel-thumbnail-with-link-renderer, ytm-media-channel-thumbnail-renderer, .channel-thumbnail-icon, .media-item-metadata-channel-logo, decorated-avatar-view-model, yt-avatar-shape, .ytm-media-item-metadata-channel-logo, img[src*="yt3.ggpht.com"], img[src*="yt3.googleusercontent.com"] { display: none !important; visibility: hidden !important; width: 0 !important; height: 0 !important; max-height: 0 !important; margin: 0 !important; padding: 0 !important; overflow: hidden !important; pointer-events: none !important; }',
                                // Hide sponsored / promo / ad banner clutter in feed, search & player overlays
                                'ytm-ad-slot-renderer, ad-slot-renderer, ytm-ad-video-renderer, ytm-promoted-sparkles-web-renderer, ytm-promoted-video-renderer, ytm-compact-promoted-video-renderer, ytm-companion-ad-renderer, ytm-in-feed-ad-layout-renderer, ytm-search-pyv-renderer, ytm-promoted-sparkles-text-search-renderer, ytm-display-ad-renderer, ytm-banner-promo-renderer, ytm-statement-banner-renderer, ytm-brand-video-shelf-renderer, .ytp-ad-overlay-container, .ytp-ad-image-overlay, .ytp-ad-text-overlay, .ytm-paid-content-overlay-renderer { display: none !important; visibility: hidden !important; height: 0 !important; overflow: hidden !important; pointer-events: none !important; }',
                                // Clean ✰ĖӾØ✰ dark card look (zero layout breakage, zero white boxes!)
                                'ytm-video-with-context-renderer, ytm-compact-video-renderer, ytm-rich-item-renderer { background: #101016 !important; border-radius: 14px !important; margin-bottom: 10px !important; padding: 6px !important; overflow: hidden !important; }',
                                'ytm-thumbnail-cover, .video-thumbnail-container-large, .video-thumbnail-img { border-radius: 10px !important; overflow: hidden !important; }',
                                // Force dark theme on watch metadata, action bar, "Next:" playlist bar, and Quality/Speed/Captions bottom sheets
                                'ytm-slim-video-metadata-section-renderer, .slim-video-metadata-header, ytm-slim-video-action-bar-renderer, .slim-video-action-bar-actions, ytm-item-section-renderer, .single-column-watch-next-modern-panels, ytm-playlist-panel-renderer, .playlist-panel-header, .watch-next-playlist-panel, ytm-single-column-watch-next-results-renderer, ytm-watch-next-secondary-results-renderer, #below, #secondary, .playlist-entrypoint, ytm-playlist-entrypoint-renderer, ytm-bottom-sheet-renderer, bottom-sheet-container, .bottom-sheet-container, .bottom-sheet-layout-container, yt-sheet-view-model, .ytSheetViewModelHost, yt-list-view-model, ytm-menu-popup-renderer, ytm-menu-service-item-renderer, ytm-toggle-item-renderer, .menu-content, .menu-item-button, .modern-dialog-content, .engagement-panel-wrapper, ytm-engagement-panel-section-list-renderer, ytm-engagement-panel-title-header-renderer, [role="dialog"], [role="listbox"], [class*="playlist-panel"], [class*="playlist-bar"], [class*="bottom-sheet"] { background: #12121A !important; background-color: #12121A !important; color: #F5F5F7 !important; border-color: rgba(255,255,255,0.08) !important; }',
                                'ytm-bottom-sheet-renderer *, bottom-sheet-container *, .bottom-sheet-layout-container *, ytm-menu-popup-renderer *, [role="dialog"] * { color: #F5F5F7 !important; }',
                                'ytm-bottom-sheet-renderer svg, bottom-sheet-container svg, .bottom-sheet-layout-container svg, [role="dialog"] svg { fill: #F5F5F7 !important; color: #F5F5F7 !important; }',
                                'h1, h2, h3, h4, .media-item-headline, .slim-video-information-title, .playlist-title, .yt-core-attributed-string { color: #F5F5F7 !important; }',
                                '.subhead, .ytm-badge-and-byline-item-byline, .playlist-subtitle { color: #9E9EB3 !important; }',
                                'ytm-chip-cloud-renderer { background: #07070B !important; border-bottom: 1px solid rgba(157,78,221,0.18) !important; }',
                                'yt-chip-cloud-chip-renderer, ytm-chip-cloud-chip-renderer { background: #131120 !important; border-radius: 14px !important; border: 1px solid rgba(157,78,221,0.45) !important; color: #F5F5F7 !important; }',
                                'ytm-chip-cloud-chip-renderer[selected="true"], .chip-container.chip-selected { background: linear-gradient(90deg, #9D4EDD, #BB6BFF) !important; color: #FFF !important; border: 1px solid #BB6BFF !important; }',
                                'a[href*="vnd.youtube"], a[href*="intent:"] { display: none !important; }'
                            ].join('\n');
                            (document.head || document.documentElement).appendChild(st);
                        }
                        if (document.title && /youtube/i.test(document.title)) {
                            document.title = document.title.replace(/\s*[-|•]\s*YouTube/gi, '').trim() || '✰ĖӾØ✰';
                        }
                        if (!window.__exoAudioOnly) {
                            var ao = document.getElementById('__exo_audio_only_style');
                            if (ao && ao.parentNode) ao.parentNode.removeChild(ao);
                        }
                        // Hide any Like / Dislike / Subscribe buttons YouTube re-renders dynamically
                        var btns = document.querySelectorAll('ytm-slim-video-metadata-section-renderer button, ytm-slim-video-action-bar-renderer button, ytm-watch button');
                        for (var i = 0; i < btns.length; i++) {
                            var b = btns[i];
                            var t = ((b.getAttribute('aria-label') || '') + ' ' + (b.textContent || '')).trim().toLowerCase();
                            if (t === 'subscribe' || t === 'subscribed' || t.indexOf('like this video') !== -1 || t.indexOf('dislike this video') !== -1 || t.indexOf('subscribe to') !== -1) {
                                b.style.setProperty('display', 'none', 'important');
                            }
                        }
                        // Universal DOM walker: hide ANY "Comments <count>" / "Comments are turned off" card inside watch page
                        var nodes = document.querySelectorAll('ytm-watch h2, ytm-watch h3, ytm-watch span, ytm-watch div, ytm-watch yt-formatted-string, ytm-watch a, ytm-watch button');
                        for (var c = 0; c < nodes.length; c++) {
                            var n = nodes[c];
                            if (n.style.display === 'none' || n.children.length > 3) continue;
                            var nt = (n.textContent || '').replace(/\s+/g, ' ').trim().toLowerCase();
                            if (nt === 'comments' || /^comments\s+[\d.,]+\s*[kmb]?$/.test(nt) || /^top comments/.test(nt) || nt.indexOf('comments are turned off') !== -1) {
                                var target = n;
                                var cur = n.parentElement;
                                for (var step = 0; step < 7 && cur; step++) {
                                    var tag = (cur.tagName || '').toLowerCase();
                                    if (tag === 'body' || tag === 'ytm-watch' || tag === 'ytm-single-column-watch-next-results-renderer' || tag === 'ytm-app' || cur.id === 'below' || cur.id === 'page-manager') break;
                                    if (cur.querySelector('h1, .slim-video-information-title, video, ytm-video-with-context-renderer, ytm-compact-video-renderer')) break;
                                    if (cur.offsetHeight > 0 && cur.offsetHeight <= 260) {
                                        target = cur;
                                    } else if (cur.offsetHeight > 260) {
                                        break;
                                    }
                                    cur = cur.parentElement;
                                }
                                target.style.setProperty('display', 'none', 'important');
                                target.style.setProperty('visibility', 'hidden', 'important');
                                target.style.setProperty('height', '0', 'important');
                                target.style.setProperty('margin', '0', 'important');
                                target.style.setProperty('padding', '0', 'important');
                                target.style.setProperty('overflow', 'hidden', 'important');
                            }
                        }
                        var metaSpans = document.querySelectorAll('ytm-slim-video-metadata-section-renderer span, .slim-video-metadata-header span');
                        for (var sIdx = 0; sIdx < metaSpans.length; sIdx++) {
                            var sp = metaSpans[sIdx];
                            if (sp.children.length === 0) {
                                var stxt = (sp.textContent || '').trim().toLowerCase();
                                if (/^\d+([.,]\d+)?\s*(k|m|b|lakh|lakhs|cr|crore|crores)?\s*likes?$/.test(stxt)) {
                                    sp.style.setProperty('display', 'none', 'important');
                                }
                            }
                        }
                        // Darken any bright white/light floating bars or bottom sheets (Quality/Speed/Captions, "Next:" bar)
                        var bars = document.querySelectorAll('ytm-playlist-panel-renderer, .playlist-panel-header, .watch-next-playlist-panel, ytm-playlist-entrypoint-renderer, div[class*="playlist"], ytm-engagement-panel-section-list-renderer, ytm-bottom-sheet-renderer, bottom-sheet-container, .bottom-sheet-container, .bottom-sheet-layout-container, yt-sheet-view-model, .ytSheetViewModelHost, ytm-menu-popup-renderer, .menu-content, .modern-dialog-content, [role="dialog"], div[style*="background"]');
                        for (var j = 0; j < bars.length; j++) {
                            var el = bars[j];
                            var cs = window.getComputedStyle(el);
                            var m = cs.backgroundColor && cs.backgroundColor.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\)/);
                            if (m) {
                                var r = parseInt(m[1], 10), g = parseInt(m[2], 10), bl = parseInt(m[3], 10);
                                var a = m[4] !== undefined ? parseFloat(m[4]) : 1;
                                if (a > 0.5 && r > 180 && g > 180 && bl > 180) {
                                    el.style.setProperty('background-color', '#12121A', 'important');
                                    el.style.setProperty('color', '#F5F5F7', 'important');
                                }
                            }
                        }
                    } catch(e) {}
                };
                window.__exoCleanHeader();

                // Video telemetry + safe ad-mute / Skip-button auto-clicker (400ms)
                setInterval(function() {
                    try {
                        if (window.__exoCleanHeader) window.__exoCleanHeader();
                        var v = document.querySelector('video');
                        var mp = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                        var adActive = !!(mp && (mp.classList.contains('ad-showing') || mp.classList.contains('ad-interrupting')));
                        if (window.__exoAdBlockEnabled !== false && adActive) {
                            var skipBtn = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, .ytp-ad-overlay-close-button, #movie_player button[aria-label*="Skip ad" i]');
                            if (skipBtn) skipBtn.click();
                            if (v && !v.muted) {
                                window.__exoWasMutedForAd = true;
                                v.muted = true;
                            }
                        } else if (v && window.__exoWasMutedForAd && !adActive) {
                            window.__exoWasMutedForAd = false;
                            v.muted = false;
                        }
                        if (v) {
                            if ((window.__exoInPip || Date.now() < (window.__exoPipLockUntil || 0)) && !window.__exoUserPaused && v.paused && !v.ended) {
                                v.play().catch(function(){});
                            }
                            var playing = !v.paused && !v.ended && v.readyState > 1;
                            window.ExoBridge.postVideoState(
                                location.href || '',
                                document.title || '',
                                v.currentTime || 0,
                                isFinite(v.duration) ? v.duration : 0,
                                playing,
                                v.videoWidth || 0,
                                v.videoHeight || 0
                            );
                        }
                    } catch(e) {}
                }, 400);
            })();
        """.trimIndent()
    }
}
