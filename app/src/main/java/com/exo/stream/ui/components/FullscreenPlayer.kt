package com.exo.stream.ui.components

import android.graphics.Rect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.exo.stream.data.MediaItemModel
import com.exo.stream.data.VideoQuality
import com.exo.stream.data.formatTimeMs
import com.exo.stream.playback.PlaybackUiState
import com.exo.stream.ui.theme.ExoColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun FullscreenPlayer(
    playbackState: PlaybackUiState,
    selectedQuality: VideoQuality,
    dataSaverEnabled: Boolean,
    isFullscreenLandscape: Boolean,
    inPipMode: Boolean = false,
    screenLocked: Boolean = false,
    onToggleLock: () -> Unit = {},
    onOpenPremiumTools: () -> Unit = {},
    videoSurface: @Composable () -> Unit,
    onMinimize: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenQualitySheet: () -> Unit,
    onOpenBlackScreenAudio: () -> Unit,
    onPlayPause: () -> Unit,
    onSeekBack10: () -> Unit,
    onSeekForward10: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onShare: (MediaItemModel) -> Unit,
    onCopyLink: (MediaItemModel) -> Unit,
    onDownload: (MediaItemModel) -> Unit,
    onQueueItemClick: (MediaItemModel) -> Unit,
    onVideoBoundsChanged: (Rect) -> Unit
) {
    val item = playbackState.currentItem ?: return
    var controlsVisible by remember { mutableStateOf(true) }
    var showZoomHud by remember { mutableStateOf(false) }
    var unlockPillVisible by remember { mutableStateOf(true) }
    var currentZoom by remember(item.id) { mutableFloatStateOf(1f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    // Auto-hide controls while playing
    LaunchedEffect(controlsVisible, playbackState.isPlaying, showZoomHud) {
        if (controlsVisible && playbackState.isPlaying && !showZoomHud) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    LaunchedEffect(screenLocked, unlockPillVisible) {
        if (screenLocked && unlockPillVisible) {
            delay(3_000L)
            unlockPillVisible = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ExoColors.Background)
            .graphicsLayer {
                translationY = if (inPipMode) 0f else dragOffsetY.coerceAtLeast(0f)
            }
            .pointerInput(currentZoom, isFullscreenLandscape, inPipMode) {
                if (!inPipMode && currentZoom <= 1.05f && !isFullscreenLandscape) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragOffsetY > 140f) {
                                dragOffsetY = 0f
                                onMinimize()
                            } else {
                                dragOffsetY = 0f
                            }
                        },
                        onDragCancel = { dragOffsetY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            if (dragAmount > 0f || dragOffsetY > 0f) {
                                dragOffsetY = (dragOffsetY + dragAmount).coerceAtLeast(0f)
                            }
                        }
                    )
                }
            }
    ) {
        // Video Stage (fills screen in PiP & landscape, clean 16:9 in portrait — zero crop/stretch)
        val stageModifier = if (isFullscreenLandscape || inPipMode) {
            Modifier
                .fillMaxSize()
                .background(Color.Black)
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black)
        }

        Box(
            modifier = stageModifier
                .onGloballyPositioned { coords ->
                    if (!inPipMode) {
                        val b = coords.boundsInWindow()
                        onVideoBoundsChanged(
                            Rect(
                                b.left.roundToInt(),
                                b.top.roundToInt(),
                                b.right.roundToInt(),
                                b.bottom.roundToInt()
                            )
                        )
                    }
                }
                .pointerInput(item.id, inPipMode, screenLocked) {
                    if (!inPipMode) {
                        detectTapGestures(
                            onTap = {
                                if (screenLocked) unlockPillVisible = true
                                else controlsVisible = !controlsVisible
                            },
                            onDoubleTap = { offset ->
                                if (!screenLocked) {
                                    if (offset.x < size.width / 2f) onSeekBack10()
                                    else onSeekForward10()
                                    controlsVisible = true
                                }
                            }
                        )
                    }
                }
        ) {
            ZoomableVideoContainer(
                modifier = Modifier.fillMaxSize(),
                enabled = !inPipMode && !screenLocked,
                maxScale = 8f,
                resetKey = if (inPipMode) "pip" else item.id,
                showZoomHud = showZoomHud && !inPipMode && !screenLocked,
                onZoomHudDismiss = { showZoomHud = false },
                onZoomChanged = { currentZoom = it }
            ) {
                videoSurface()
            }

            if (screenLocked && !inPipMode && unlockPillVisible) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.Black.copy(alpha = 0.82f))
                        .clickable { onToggleLock() }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.LockOpen, "Unlock screen", tint = ExoColors.Gold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tap to Unlock", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (!inPipMode && playbackState.isBuffering && playbackState.errorMessage == null) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp),
                    color = ExoColors.Cyan,
                    strokeWidth = 3.dp
                )
            }

            if (!inPipMode && playbackState.errorMessage != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.85f))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = playbackState.errorMessage,
                        color = ExoColors.Accent,
                        fontSize = 13.sp
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = controlsVisible && !inPipMode && !screenLocked,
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
                                    Color.Black.copy(alpha = 0.68f),
                                    Color.Black.copy(alpha = 0.22f),
                                    Color.Black.copy(alpha = 0.78f)
                                )
                            )
                        )
                ) {
                    // Top overlay bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onMinimize) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Minimize to mini-player",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = item.title,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onOpenPremiumTools) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = "Premium Controls (Speed, Sleep, Loop, Lock)",
                                tint = ExoColors.Gold,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(onClick = { showZoomHud = !showZoomHud }) {
                            Icon(
                                imageVector = Icons.Default.ZoomIn,
                                contentDescription = "8× Zoom",
                                tint = if (showZoomHud || currentZoom > 1.05f) ExoColors.Cyan else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(onClick = onOpenBlackScreenAudio) {
                            Icon(
                                imageVector = Icons.Default.Bedtime,
                                contentDescription = "Black-Screen Audio Mode",
                                tint = ExoColors.Cyan,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(onClick = onOpenQualitySheet) {
                            Icon(
                                imageVector = if (dataSaverEnabled) Icons.Default.DataSaverOn else Icons.Default.Tune,
                                contentDescription = "Quality & Data Saver",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(onClick = onEnterPip) {
                            Icon(
                                imageVector = Icons.Default.PictureInPictureAlt,
                                contentDescription = "Picture-in-Picture",
                                tint = ExoColors.Accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Center transport controls: Prev | -10s | Play/Pause | +10s | Next
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onPrev,
                            enabled = playbackState.hasPrev || playbackState.positionMs > 4_000L,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipPrevious,
                                contentDescription = "Previous",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        IconButton(onClick = onSeekBack10, modifier = Modifier.size(44.dp)) {
                            Icon(
                                imageVector = Icons.Default.Replay10,
                                contentDescription = "Rewind 10 seconds",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(ExoColors.Accent.copy(alpha = 0.92f))
                                .clickable(onClick = onPlayPause),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        IconButton(onClick = onSeekForward10, modifier = Modifier.size(44.dp)) {
                            Icon(
                                imageVector = Icons.Default.Forward10,
                                contentDescription = "Forward 10 seconds",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        IconButton(
                            onClick = onNext,
                            enabled = playbackState.hasNext,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Next",
                                tint = if (playbackState.hasNext) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // Bottom overlay progress bar + fullscreen toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(start = 14.dp, end = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BigProgressBar(
                            positionMs = playbackState.positionMs,
                            bufferedPositionMs = playbackState.bufferedPositionMs,
                            durationMs = playbackState.durationMs,
                            onSeekTo = onSeekTo,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(4.dp))
                        IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = if (isFullscreenLandscape) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                contentDescription = "Toggle Fullscreen",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }

        // Portrait metadata, action chips, and Up Next queue
        if (!isFullscreenLandscape && !inPipMode) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                item {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = item.title,
                            color = ExoColors.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = item.channel,
                                color = ExoColors.TextSecondary,
                                fontSize = 13.sp
                            )
                            Text("•", color = ExoColors.TextMuted)
                            Text(
                                text = if (dataSaverEnabled) "Data Saver (${selectedQuality.label})" else selectedQuality.label,
                                color = ExoColors.Cyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text("•", color = ExoColors.TextMuted)
                            Text(
                                text = "Pinch 8× Zoom",
                                color = ExoColors.TextMuted,
                                fontSize = 11.sp
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        // Scrollable Action Bar — Separate Share, Copy Link, PiP, 8× Zoom, Audio Mode, Quality, Download
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PlayerActionChip(Icons.Default.PictureInPictureAlt, "PiP", ExoColors.Accent, onEnterPip)
                            PlayerActionChip(Icons.Default.Speed, "Premium", ExoColors.Gold, onOpenPremiumTools)
                            PlayerActionChip(Icons.Default.ZoomIn, "8× Zoom", ExoColors.Cyan) { showZoomHud = !showZoomHud }
                            PlayerActionChip(Icons.Default.Share, "Share", Color.White) { onShare(item) }
                            PlayerActionChip(Icons.Default.ContentCopy, "Copy Link", Color.White) { onCopyLink(item) }
                            PlayerActionChip(Icons.Default.Bedtime, "Audio Mode", ExoColors.Cyan, onOpenBlackScreenAudio)
                            PlayerActionChip(Icons.Default.Tune, "Quality", Color.White, onOpenQualitySheet)
                            if (item.isDownloadable) {
                                PlayerActionChip(Icons.Default.Download, "Download", ExoColors.Green) { onDownload(item) }
                            }
                        }

                        if (item.description.isNotBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = item.description,
                                color = ExoColors.TextSecondary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        Text(
                            text = "Up Next Queue",
                            color = ExoColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                items(playbackState.queue, key = { it.id }) { qItem ->
                    val isCurrent = qItem.id == item.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isCurrent) ExoColors.AccentSoft else Color.Transparent)
                            .clickable { onQueueItemClick(qItem) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(116.dp)
                                .height(66.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(ExoColors.SurfaceElevated)
                        ) {
                            if (qItem.thumbnailUrl.isNotBlank()) {
                                AsyncImage(
                                    model = qItem.thumbnailUrl,
                                    contentDescription = qItem.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (qItem.durationMs > 0L) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.Black.copy(alpha = 0.8f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(formatTimeMs(qItem.durationMs), color = Color.White, fontSize = 10.sp)
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = qItem.title,
                                color = if (isCurrent) ExoColors.Accent else ExoColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (isCurrent) "Playing now • ${qItem.channel}" else qItem.channel,
                                color = ExoColors.TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun PlayerActionChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(ExoColors.SurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text = label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}
