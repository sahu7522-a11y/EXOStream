package com.exo.stream.ui.screens

import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.exo.stream.ui.components.BigProgressBar
import com.exo.stream.ui.components.ZoomableVideoContainer
import com.exo.stream.ui.theme.ExoColors
import com.exo.stream.webview.HybridWebPlayerController
import com.exo.stream.webview.WebPlaybackState
import kotlinx.coroutines.delay

@Composable
fun WebStreamScreen(
    controller: HybridWebPlayerController,
    webState: WebPlaybackState,
    inPipMode: Boolean,
    isCleanLandscape: Boolean = false,
    onEnterPip: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onExitLandscape: () -> Unit = {},
    onExitToHome: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onMinimizeToMini: () -> Unit = {},
    onOpenBlackScreenAudio: () -> Unit,
    onOpenPremiumTools: () -> Unit = {},
    onShare: (title: String, url: String) -> Unit,
    onCopyLink: (url: String) -> Unit
) {
    var showZoomHud by remember { mutableStateOf(false) }
    var controlsExpanded by remember { mutableStateOf(false) }
    var landscapeOverlayVisible by remember { mutableStateOf(true) }

    // Auto-show full landscape HUD briefly when rotating into landscape, then tuck into corner pills
    LaunchedEffect(isCleanLandscape, landscapeOverlayVisible, webState.isVideoPlaying, showZoomHud) {
        if (isCleanLandscape && !inPipMode && landscapeOverlayVisible && webState.isVideoPlaying && !showZoomHud) {
            delay(4_500L)
            landscapeOverlayVisible = false
        }
    }
    LaunchedEffect(isCleanLandscape) {
        if (isCleanLandscape) landscapeOverlayVisible = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!inPipMode && !isCleanLandscape && webState.isLoading && webState.progress in 1..99) {
            LinearProgressIndicator(
                progress = { webState.progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = ExoColors.Accent,
                trackColor = ExoColors.SurfaceElevated
            )
        }

        // SAME live WebView stays mounted in normal, rotated cinema AND PiP mode — zero reparenting, zero black screen!
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black)
        ) {
            ZoomableVideoContainer(
                modifier = Modifier.fillMaxSize(),
                enabled = !inPipMode,
                maxScale = 8f,
                resetKey = if (inPipMode) "pip" else webState.currentUrl,
                showZoomHud = showZoomHud && !inPipMode,
                onZoomHudDismiss = { showZoomHud = false }
            ) {
                AndroidView(
                    factory = {
                        controller.webView.apply {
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

            // ─── BRANDED DARK OFFLINE / ERROR SCREEN (Replaces Android's white "Web page not available"!) ───
            if (webState.hasLoadError && !inPipMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF07070A))
                        .padding(horizontal = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            ExoColors.Accent.copy(alpha = 0.22f),
                                            ExoColors.Cyan.copy(alpha = 0.22f)
                                        )
                                    )
                                )
                                .border(1.dp, ExoColors.Cyan.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.WifiOff,
                                contentDescription = "Offline",
                                tint = ExoColors.Cyan,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Text(
                            text = "✰ĖӾØ✰",
                            color = ExoColors.Cyan.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        )
                        Text(
                            text = webState.errorTitle.ifBlank { "Internet connection nahi hai" },
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = webState.errorMessage.ifBlank {
                                "Mobile data ya Wi-Fi ON karke Retry dabao. Tab tak Saved tab se offline videos dekh sakte ho."
                            },
                            color = ExoColors.TextSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 19.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(24.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(ExoColors.Accent, Color(0xFFFF6B35))
                                    )
                                )
                                .clickable { controller.retryLastUrl() }
                                .padding(horizontal = 28.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Refresh, "Retry", tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Retry", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(ExoColors.SurfaceElevated)
                                    .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                                    .clickable(onClick = onOpenDownloads)
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Download, "Saved", tint = ExoColors.Cyan, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Saved Videos", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(ExoColors.SurfaceElevated)
                                    .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                                    .clickable(onClick = onExitToHome)
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Home, "Home", tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Home", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // ─── ROTATED / LANDSCAPE FULLSCREEN HUD (ALWAYS has Home, Exit, Controls & BigProgressBar!) ───
            if (isCleanLandscape && !inPipMode && !webState.hasLoadError) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = landscapeOverlayVisible,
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
                        // Top bar: ← Home | Rotate | Title | Premium | 8× Zoom | Audio | PiP | Hide
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(ExoColors.Accent.copy(alpha = 0.9f))
                                    .clickable(onClick = onExitToHome)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Home, "Home", tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Home", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(6.dp))
                            IconButton(onClick = onExitLandscape, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.ScreenRotation, "Exit Landscape", tint = Color.White, modifier = Modifier.size(20.dp))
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
                            IconButton(onClick = onOpenPremiumTools, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Speed, "Premium", tint = ExoColors.Gold, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { controller.openYouTubePlayerSettings() }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Tune, "Quality / CC", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { showZoomHud = !showZoomHud }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.ZoomIn, "8× Zoom", tint = if (showZoomHud) ExoColors.Cyan else Color.White, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = onOpenBlackScreenAudio, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Headphones, "On-the-go", tint = ExoColors.Cyan, modifier = Modifier.size(19.dp))
                            }
                            IconButton(onClick = onEnterPip, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.PictureInPictureAlt, "PiP", tint = ExoColors.Accent, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { landscapeOverlayVisible = false }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.KeyboardArrowDown, "Hide Controls", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }

                        // Center transport row: Prev | -10s | Play/Pause | +10s | Next
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { controller.skipPrev() }, modifier = Modifier.size(42.dp)) {
                                Icon(Icons.Default.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                            IconButton(onClick = { controller.seekBySeconds(-10) }, modifier = Modifier.size(44.dp)) {
                                Icon(Icons.Default.Replay10, "-10s", tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(ExoColors.Accent.copy(alpha = 0.92f))
                                    .clickable { controller.togglePlayPause() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (webState.isVideoPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    "Play/Pause",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            IconButton(onClick = { controller.seekBySeconds(10) }, modifier = Modifier.size(44.dp)) {
                                Icon(Icons.Default.Forward10, "+10s", tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                            IconButton(onClick = { controller.skipNext() }, modifier = Modifier.size(42.dp)) {
                                Icon(Icons.Default.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }

                        // Bottom working BigProgressBar (live scrubbable time bar!)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BigProgressBar(
                                positionMs = webState.positionMs,
                                bufferedPositionMs = webState.positionMs,
                                durationMs = webState.durationMs,
                                onSeekTo = { controller.seekToMs(it) },
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            IconButton(onClick = onExitLandscape, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.ScreenRotation, "Portrait", tint = ExoColors.Cyan, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                // Always-reachable tiny corner pills when overlay auto-hides (user is NEVER stuck!)
                if (!landscapeOverlayVisible) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 10.dp, top = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0x990A0A0E))
                            .border(0.6.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
                            .clickable(onClick = onExitToHome)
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
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0x990A0A0E))
                            .border(0.6.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
                            .clickable { landscapeOverlayVisible = true }
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Tune, "Show controls", tint = ExoColors.Cyan, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Controls", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // ─── PORTRAIT DEDICATED COLLAPSIBLE BAR (ZERO overlap over "Next:" or video cards!) ───
        if (!inPipMode && !isCleanLandscape) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A0A0F))
            ) {
                // Slim bottom strip (28dp): one-tap Mini + On-the-go + collapsible Tools!
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    if (webState.isWatchPage || webState.isVideoPlaying) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(ExoColors.Accent.copy(alpha = 0.16f))
                                .border(0.6.dp, ExoColors.Accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .clickable(onClick = onMinimizeToMini)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloseFullscreen,
                                contentDescription = "Floating Mini Player",
                                tint = ExoColors.Accent,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "Mini",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(ExoColors.Cyan.copy(alpha = 0.16f))
                                .border(0.6.dp, ExoColors.Cyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .clickable(onClick = onOpenBlackScreenAudio)
                                .padding(horizontal = 9.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Headphones,
                                contentDescription = "On-the-go Audio Only",
                                tint = ExoColors.Cyan,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "On-the-go",
                                color = ExoColors.Cyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(ExoColors.SurfaceElevated)
                            .clickable { controlsExpanded = !controlsExpanded }
                            .padding(horizontal = 9.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (controlsExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                            contentDescription = if (controlsExpanded) "Hide controls" else "Show controls",
                            tint = ExoColors.Cyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = if (controlsExpanded) "Hide" else "Tools",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Expandable full controls drawer (zero overlap!)
                AnimatedVisibility(
                    visible = controlsExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0C0C12))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WebControlPill(Icons.Default.Speed, "Premium", ExoColors.Gold, onOpenPremiumTools)
                            WebControlPill(Icons.AutoMirrored.Filled.ArrowBack, "Back", Color.White) { controller.goBack() }
                            WebControlPill(Icons.Default.SkipPrevious, "Prev", Color.White) { controller.skipPrev() }
                            WebControlPill(Icons.Default.Replay10, "-10s", ExoColors.Cyan) { controller.seekBySeconds(-10) }
                            WebControlPill(
                                if (webState.isVideoPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                if (webState.isVideoPlaying) "Pause" else "Play",
                                ExoColors.Accent
                            ) { controller.togglePlayPause() }
                            WebControlPill(Icons.Default.Forward10, "+10s", ExoColors.Cyan) { controller.seekBySeconds(10) }
                            WebControlPill(Icons.Default.SkipNext, "Next", Color.White) { controller.skipNext() }
                            WebControlPill(Icons.Default.ZoomIn, "8× Zoom", ExoColors.Cyan) { showZoomHud = !showZoomHud }
                            WebControlPill(Icons.Default.Fullscreen, "Full", Color.White, onEnterFullscreen)
                            WebControlPill(Icons.Default.CloseFullscreen, "Mini", ExoColors.Accent, onMinimizeToMini)
                            WebControlPill(Icons.Default.PictureInPictureAlt, "PiP", ExoColors.Accent, onEnterPip)
                            WebControlPill(Icons.Default.Headphones, "On-the-go", ExoColors.Cyan, onOpenBlackScreenAudio)
                            WebControlPill(Icons.Default.Share, "Share", Color.White) {
                                onShare(webState.videoTitle.ifBlank { webState.pageTitle }, webState.currentUrl)
                            }
                            WebControlPill(Icons.Default.ContentCopy, "Copy", Color.White) {
                                onCopyLink(webState.currentUrl)
                            }
                            WebControlPill(
                                Icons.AutoMirrored.Filled.Login,
                                if (webState.isSignedIn) "Account" else "Sign In",
                                if (webState.isSignedIn) ExoColors.Green else ExoColors.Gold
                            ) { controller.openGoogleSignIn() }
                            WebControlPill(Icons.Default.Refresh, "Reload", Color.White) { controller.reload() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebControlPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ExoColors.SurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Text(text = label, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
    }
}
