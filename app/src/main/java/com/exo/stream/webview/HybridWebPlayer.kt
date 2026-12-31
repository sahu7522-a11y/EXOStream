package com.exo.stream.webview

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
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
    val customFullscreenView: View? = null,
    val isSignedIn: Boolean = false
)

/**
 * Custom WebView subclass that keeps audio/video playback running when the app is minimized
 * or the screen is turned off whenever background audio mode is enabled.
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
}

/**
 * JavaScript bridge invoked periodically from injected telemetry script inside WebView
 * to sync playback status, Watch History resume positions, and auto-hide scroll state.
 */
class ExoJsBridge(
    private val onVideoUpdate: (url: String, title: String, positionSec: Double, durationSec: Double, playing: Boolean) -> Unit,
    private val onScrollDelta: (deltaY: Float) -> Unit
) {
    @JavascriptInterface
    fun postVideoState(url: String, title: String, positionSec: Double, durationSec: Double, playing: Boolean) {
        onVideoUpdate(url, title, positionSec, durationSec, playing)
    }

    @JavascriptInterface
    fun postScroll(deltaY: Float) {
        onScrollDelta(deltaY)
    }
}

/**
 * Controller encapsulating the single reusable Hybrid WebView instance, preserving Google Sign-In
 * cookies, smooth video playback, -10s/+10s seek, Prev/Next, Share/Copy URL, and PiP compatibility.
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
    private var pendingResumeSec: Double = 0.0
    private var lastScrollY: Float = 0f
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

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
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                setSupportZoom(true)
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
                    onVideoUpdate = { url, title, posSec, durSec, playing ->
                        post {
                            val cleanTitle = title.replace(" - YouTube", "").trim()
                            val posMs = (posSec * 1000.0).toLong().coerceAtLeast(0L)
                            val durMs = (durSec * 1000.0).toLong().coerceAtLeast(0L)
                            _state.value = _state.value.copy(
                                currentUrl = url.ifBlank { _state.value.currentUrl },
                                videoTitle = cleanTitle.ifBlank { _state.value.pageTitle },
                                isVideoPlaying = playing,
                                positionMs = posMs,
                                durationMs = durMs
                            )
                            if (durMs > 0L && (url.contains("watch") || posMs >= 3_000L)) {
                                onHistoryTick(url, cleanTitle.ifBlank { "Web Video" }, posMs, durMs)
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
                    _state.value = _state.value.copy(
                        currentUrl = url ?: _state.value.currentUrl,
                        isLoading = true,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false
                    )
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    runCatching { CookieManager.getInstance().flush() }
                    val signedIn = checkAuthCookies()
                    if (signedIn && !_state.value.isSignedIn) {
                        onGoogleLoginDetected()
                    }
                    _state.value = _state.value.copy(
                        currentUrl = url ?: _state.value.currentUrl,
                        pageTitle = view?.title.orEmpty().replace(" - YouTube", "").ifBlank { "YouTube" },
                        isLoading = false,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false,
                        isSignedIn = signedIn
                    )
                    view?.evaluateJavascript(TELEMETRY_JS, null)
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
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    _state.value = _state.value.copy(progress = newProgress)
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
                if (v) { if (v.paused) v.play(); else v.pause(); }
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
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        _state.value = _state.value.copy(customFullscreenView = null)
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

                // Keep video audio alive on visibility changes inside mobile browsers
                try {
                    Object.defineProperty(document, 'hidden', { get: function() { return false; } });
                    Object.defineProperty(document, 'visibilityState', { get: function() { return 'visible'; } });
                    document.addEventListener('visibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
                } catch(e) {}

                // Scroll listener for auto-hiding search bar
                window.addEventListener('scroll', function() {
                    try { window.ExoBridge.postScroll(window.scrollY || 0); } catch(e) {}
                }, { passive: true });

                // Video telemetry loop for Watch History, Resume, Share & PiP state
                setInterval(function() {
                    try {
                        var v = document.querySelector('video');
                        if (v) {
                            var playing = !v.paused && !v.ended && v.readyState > 1;
                            window.ExoBridge.postVideoState(
                                location.href || '',
                                document.title || '',
                                v.currentTime || 0,
                                isFinite(v.duration) ? v.duration : 0,
                                playing
                            );
                        }
                    } catch(e) {}
                }, 1200);
            })();
        """.trimIndent()
    }
}
