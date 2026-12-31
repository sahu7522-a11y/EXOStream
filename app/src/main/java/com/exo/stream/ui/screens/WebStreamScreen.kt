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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.exo.stream.ui.components.ZoomableVideoContainer
import com.exo.stream.ui.theme.ExoColors
import com.exo.stream.webview.HybridWebPlayerController
import com.exo.stream.webview.WebPlaybackState

@Composable
fun WebStreamScreen(
    controller: HybridWebPlayerController,
    webState: WebPlaybackState,
    inPipMode: Boolean,
    isCleanLandscape: Boolean = false,
    onEnterPip: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onOpenBlackScreenAudio: () -> Unit,
    onOpenPremiumTools: () -> Unit = {},
    onShare: (title: String, url: String) -> Unit,
    onCopyLink: (url: String) -> Unit
) {
    var showZoomHud by remember { mutableStateOf(false) }
    // Collapsible / hideable control strip — hidden by default for a sleek, clutter-free player!
    var controlsExpanded by remember { mutableStateOf(false) }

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

            // Sleek floating toggle pill in bottom-right corner to show/hide Back/Prev/-10s/+10s/PiP/Premium controls
            if (!inPipMode) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 10.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xCC121218))
                                .border(
                                    0.7.dp,
                                    Color.White.copy(alpha = 0.16f),
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable { controlsExpanded = !controlsExpanded }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (controlsExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                                contentDescription = if (controlsExpanded) "Hide controls" else "Show controls",
                                tint = ExoColors.Cyan,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = if (controlsExpanded) "Hide" else "Tools",
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Collapsible control drawer (slides smoothly in/out on demand!)
                    AnimatedVisibility(
                        visible = controlsExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xE60C0C10))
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
                            WebControlPill(Icons.Default.PictureInPictureAlt, "PiP", ExoColors.Accent, onEnterPip)
                            WebControlPill(Icons.Default.Bedtime, "Audio", ExoColors.Cyan, onOpenBlackScreenAudio)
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
