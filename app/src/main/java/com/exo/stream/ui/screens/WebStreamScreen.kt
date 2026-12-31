package com.exo.stream.ui.screens

import android.view.ViewGroup
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    onEnterPip: () -> Unit,
    onOpenBlackScreenAudio: () -> Unit,
    onShare: (title: String, url: String) -> Unit,
    onCopyLink: (url: String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ExoColors.Background)
    ) {
        if (webState.isLoading && webState.progress in 1..99) {
            LinearProgressIndicator(
                progress = { webState.progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = ExoColors.Accent,
                trackColor = ExoColors.SurfaceElevated
            )
        }

        // 8x pinch-zoomable WebView stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black)
        ) {
            ZoomableVideoContainer(
                modifier = Modifier.fillMaxSize(),
                enabled = true,
                maxScale = 8f,
                resetKey = webState.currentUrl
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
        }

        // Compact Hybrid Control Bar (Prev, -10s, Play/Pause, +10s, Next, PiP, Audio, Share, Copy, Login)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ExoColors.Surface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WebControlPill(Icons.Default.ArrowBack, "Back", Color.White) { controller.goBack() }
            WebControlPill(Icons.Default.SkipPrevious, "Prev", Color.White) { controller.skipPrev() }
            WebControlPill(Icons.Default.Replay10, "-10s", ExoColors.Cyan) { controller.seekBySeconds(-10) }
            WebControlPill(
                if (webState.isVideoPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                if (webState.isVideoPlaying) "Pause" else "Play",
                ExoColors.Accent
            ) { controller.togglePlayPause() }
            WebControlPill(Icons.Default.Forward10, "+10s", ExoColors.Cyan) { controller.seekBySeconds(10) }
            WebControlPill(Icons.Default.SkipNext, "Next", Color.White) { controller.skipNext() }
            WebControlPill(Icons.Default.PictureInPictureAlt, "PiP", ExoColors.Accent, onEnterPip)
            WebControlPill(Icons.Default.Bedtime, "Audio", ExoColors.Cyan, onOpenBlackScreenAudio)
            WebControlPill(Icons.Default.Share, "Share", Color.White) {
                onShare(webState.videoTitle.ifBlank { webState.pageTitle }, webState.currentUrl)
            }
            WebControlPill(Icons.Default.ContentCopy, "Copy", Color.White) {
                onCopyLink(webState.currentUrl)
            }
            WebControlPill(
                Icons.Default.Login,
                if (webState.isSignedIn) "Account" else "Sign In",
                if (webState.isSignedIn) ExoColors.Green else ExoColors.Gold
            ) { controller.openGoogleSignIn() }
            WebControlPill(Icons.Default.Refresh, "Reload", Color.White) { controller.reload() }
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
            .clip(RoundedCornerShape(16.dp))
            .background(ExoColors.SurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(text = label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}
