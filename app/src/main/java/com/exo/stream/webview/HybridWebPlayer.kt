package com.exo.stream.webview

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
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
    val pageTitle: String = "YouTube",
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
    val loopEnabled: Boolean = false
)

/**
 * Custom WebView subclass that keeps audio/video playback running when the app is minimized,
 * in PiP, or when the screen is turned off (whenever background audio mode is enabled).
 */
class ExoBackgroundWebView(context: Context) : WebView(context) {
    @Volatile
    var keepPlayingInBackground: Boolean = true

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (keepPlayingInBackground && (visibility == View.GONE || visibility == View.INVISIBLE)) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        if (keepPlayingInBackground && (visibility == View.GONE || visibility == View.INVISIBLE)) {
            super.onVisibilityChanged(changedView, View.VISIBLE)
        } else {
            super.onVisibilityChanged(changedView, visibility)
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
    private val onScrollDelta: (deltaY: Float) -> Unit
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
    private val onGoogleLoginDetected: () -> Unit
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

    private val adDomains = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "ads.youtube.com",
        "analytics.google.com"
    )

    val webView: ExoBackgroundWebView = createConfiguredWebView()

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(): ExoBackgroundWebView {
        return ExoBackgroundWebView(appContext).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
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
                            val cleanTitle = title.replace(" - YouTube", "").trim()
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
                            if (pipCssActive) return@post
                            val delta = scrollY - lastScrollY
                            if (kotlin.math.abs(delta) > 18f) {
                                onScrollDirection(delta > 0f && scrollY > 40f)
                                lastScrollY = scrollY
                            }
                        }
                    }
                ),
                "ExoBridge"
            )

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    val u = url ?: _state.value.currentUrl
                    _state.value = _state.value.copy(
                        currentUrl = u,
                        isLoading = true,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false,
                        isWatchPage = checkIsWatchPage(u)
                    )
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    runCatching { CookieManager.getInstance().flush() }
                    val signedIn = checkAuthCookies()
                    if (signedIn && !_state.value.isSignedIn) {
                        onGoogleLoginDetected()
                    }
                    val u = url ?: _state.value.currentUrl
                    _state.value = _state.value.copy(
                        currentUrl = u,
                        pageTitle = view?.title.orEmpty().replace(" - YouTube", "").ifBlank { "YouTube" },
                        isLoading = false,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false,
                        isSignedIn = signedIn,
                        isWatchPage = checkIsWatchPage(u)
                    )
                    view?.evaluateJavascript(TELEMETRY_JS, null)
                    applyCleanCssIfNeeded()
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    if (adBlockEnabled) {
                        val host = request?.url?.host?.lowercase().orEmpty()
                        if (adDomains.any { host == it || host.endsWith(".$it") }) {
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

    fun loadUrl(url: String, resumePositionMs: Long = 0L) {
        pendingResumeSec = if (resumePositionMs >= 3_000L) resumePositionMs / 1000.0 else 0.0
        userExplicitlyPaused = false
        webView.loadUrl(url)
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

    fun togglePlayPause() {
        webView.evaluateJavascript(
            """
            (function() {
                var v = document.querySelector('video');
                if (v) {
                    if (v.paused) {
                        window.__exoUserPaused = false;
                        v.play();
                    } else {
                        window.__exoUserPaused = true;
                        v.pause();
                    }
                }
            })();
            """.trimIndent(),
            null
        )
        userExplicitlyPaused = !userExplicitlyPaused
    }

    fun ensurePlayingForPip() {
        webView.onResume()
        webView.resumeTimers()
        if (!userExplicitlyPaused) {
            webView.evaluateJavascript(
                "(function(){var v=document.querySelector('video');if(v&&v.paused&&!v.ended){v.play().catch(function(){});}})();",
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
        val clean = volume.coerceIn(0f, 1f)
        _state.value = _state.value.copy(volume = clean)
        webView.evaluateJavascript(
            "(function(){var v=document.querySelector('video');if(v){v.muted=false;v.volume=$clean;}})();",
            null
        )
    }

    fun pause() {
        userExplicitlyPaused = true
        webView.evaluateJavascript(
            "(function(){var v=document.querySelector('video');if(v){window.__exoUserPaused=true;v.pause();}})();",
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
        applyCleanCssIfNeeded()
    }

    fun setCleanCinemaMode(enabled: Boolean) {
        if (cleanCinemaActive == enabled && !pipCssActive) return
        cleanCinemaActive = enabled
        applyCleanCssIfNeeded()
    }

    private fun applyCleanCssIfNeeded() {
        val active = pipCssActive || cleanCinemaActive
        val script = if (active) {
            """
            (function() {
                var id = '__exo_clean_cinema_style';
                var existing = document.getElementById(id);
                if (!existing) {
                    var s = document.createElement('style');
                    s.id = id;
                    s.textContent = [
                        'html, body, ytm-app, #app, #page-manager, ytm-watch, .page-container { background: #000 !important; overflow: hidden !important; margin: 0 !important; padding: 0 !important; transform: none !important; contain: none !important; filter: none !important; perspective: none !important; }',
                        'ytm-mobile-topbar-renderer, header, #header-bar, ytm-pivot-bar-renderer, .mobile-topbar-header, ytm-topbar-logo-renderer, ytm-searchbox, .ytm-pivot-bar-renderer { display: none !important; opacity: 0 !important; pointer-events: none !important; }',
                        'ytm-slim-owner-renderer, ytm-subscribe-button-renderer, .slim-owner-icon-and-title, .slim-owner-profile-icon, .slim-video-information-content, .slim-video-metadata-header, ytm-slim-video-metadata-section-renderer, ytm-slim-video-metadata-header-renderer { display: none !important; opacity: 0 !important; pointer-events: none !important; }',
                        'ytm-slim-video-action-bar-renderer, .slim-video-action-bar-actions, segmented-like-dislike-button-view-model, like-button-view-model, dislike-button-view-model, toggle-button-view-model, ytm-toggle-button-renderer, ytm-slim-video-action-bar-renderer * { display: none !important; opacity: 0 !important; pointer-events: none !important; }',
                        'ytm-comments-entry-point-header-renderer, ytm-comments-entry-point-teaser-renderer, ytm-comment-section-renderer, ytm-engagement-panel-section-list-renderer, #comments, #below, #secondary, #related, ytm-item-section-renderer, ytm-single-column-watch-next-results-renderer, ytm-watch-next-secondary-results-renderer, .watch-below-the-player, ytm-video-description-header-renderer { display: none !important; opacity: 0 !important; pointer-events: none !important; }',
                        '.ytp-watermark, .branding-img, .iv-branding, .ytp-ce-element, .ytp-cards-button, .ytp-cards-teaser, .ytp-endscreen-content, .ytp-pause-overlay, .ytp-chrome-top, .ytp-title, .ytp-title-channel, .ytp-suggested-action, .ytp-fullscreen-grid, .ytm-paid-content-overlay-renderer, .ytm-endscreen-renderer, .ytm-player-endscreen, .player-controls-content, .player-controls-top, .player-controls-middle, .player-controls-bottom, ytm-custom-control, .ytp-bezel { display: none !important; opacity: 0 !important; pointer-events: none !important; }',
                        '.html5-video-player, #movie_player, #player-container-id, .player-container, .html5-video-container, #player { position: fixed !important; inset: 0 !important; top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; z-index: 2147483646 !important; background: #000 !important; transform: none !important; contain: none !important; overflow: visible !important; margin: 0 !important; padding: 0 !important; }',
                        'video { position: fixed !important; inset: 0 !important; top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; object-fit: contain !important; background: #000 !important; z-index: 2147483647 !important; transform: none !important; margin: 0 !important; padding: 0 !important; visibility: visible !important; opacity: 1 !important; }'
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
        webView.reload()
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

                // Permanent clean YouTube top bar: remove duplicate Search icon, 3-dot menu & "Open App" pill
                // (all 3-dot menu actions live cleanly inside ✰ĖӾØ✰ Settings!)
                window.__exoCleanHeader = function() {
                    try {
                        var sid = '__exo_clean_header_style';
                        if (!document.getElementById(sid)) {
                            var st = document.createElement('style');
                            st.id = sid;
                            st.textContent = [
                                ':root, html, body { color-scheme: dark !important; background-color: #0a0a0c !important; }',
                                'ytm-mobile-topbar-renderer { background: #0a0a0c !important; border-bottom: 1px solid rgba(255,255,255,0.06) !important; }',
                                'ytm-mobile-topbar-renderer button[aria-label*="Search" i], ytm-mobile-topbar-renderer a[aria-label*="Search" i], ytm-mobile-topbar-renderer ytm-searchbox, ytm-mobile-topbar-renderer .icon-button[aria-label*="Search" i] { display: none !important; visibility: hidden !important; width: 0 !important; height: 0 !important; padding: 0 !important; margin: 0 !important; }',
                                'ytm-mobile-topbar-renderer ytm-topbar-menu-button-renderer, ytm-mobile-topbar-renderer button[aria-label*="More" i], ytm-mobile-topbar-renderer button[aria-label*="Menu" i], ytm-mobile-topbar-renderer button[aria-label*="Settings" i], ytm-mobile-topbar-renderer button[aria-label*="Action" i] { display: none !important; visibility: hidden !important; width: 0 !important; height: 0 !important; padding: 0 !important; margin: 0 !important; }',
                                'ytm-mobile-topbar-renderer a[href*="vnd.youtube"], ytm-mobile-topbar-renderer a[href*="intent:"], ytm-mobile-topbar-renderer .topbar-menu-button-avatar-button, ytm-mobile-topbar-renderer ytm-button-renderer, ytm-app-upsell-dialog-renderer, ytm-mealbar-promo-renderer { display: none !important; visibility: hidden !important; }'
                            ].join('\n');
                            (document.head || document.documentElement).appendChild(st);
                        }

                        var bar = document.querySelector('ytm-mobile-topbar-renderer, header');
                        if (bar) {
                            var controls = bar.querySelectorAll('button, a, ytm-button-renderer, ytm-topbar-menu-button-renderer');
                            for (var i = 0; i < controls.length; i++) {
                                var el = controls[i];
                                // Always keep the ▶ YouTube brand logo visible
                                if (el.id === 'home-icon' || el.matches('a#logo, ytm-home-logo a, [aria-label="YouTube Home" i]') || el.querySelector('ytm-home-logo, c3-icon[icon="yt-icons:youtube-logo"]')) {
                                    continue;
                                }
                                var label = ((el.getAttribute('aria-label') || '') + ' ' + (el.textContent || '')).trim().toLowerCase();
                                var href = (el.getAttribute('href') || '').toLowerCase();
                                var isOpenApp = label.indexOf('open app') !== -1 || label.indexOf('get app') !== -1 || href.indexOf('vnd.youtube') !== -1 || href.indexOf('intent:') !== -1;
                                var isSearch = label === 'search' || label.indexOf('search youtube') !== -1 || el.matches('ytm-searchbox, .search-icon');
                                var isMoreMenu = label.indexOf('more') !== -1 || label.indexOf('menu') !== -1 || label.indexOf('option') !== -1 || label.indexOf('account') !== -1 || label.indexOf('settings') !== -1 || el.tagName.toLowerCase() === 'ytm-topbar-menu-button-renderer';
                                if (isOpenApp || isSearch || isMoreMenu) {
                                    el.style.setProperty('display', 'none', 'important');
                                }
                            }
                        }
                    } catch(e) {}
                };
                window.__exoCleanHeader();

                // Video telemetry loop (600ms) for Watch History, Resume, Share, exact PiP aspect ratio & play state
                setInterval(function() {
                    try {
                        if (window.__exoCleanHeader) window.__exoCleanHeader();
                        var v = document.querySelector('video');
                        if (v) {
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
                }, 600);
            })();
        """.trimIndent()
    }
}
