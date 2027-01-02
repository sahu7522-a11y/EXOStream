package com.exo.stream.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.exo.stream.ui.theme.ExoColors
import kotlin.math.roundToInt

/**
 * 60–120 FPS GPU-composited Floating In-App Mini-Player (YouTube Premium style):
 *
 * CRITICAL SMOOTHNESS FIX:
 * - The inner WebView ALWAYS stays at a FIXED full-width 16:9 layout size (`baseWidthDp x baseHeightDp`)!
 * - Dragging AND resizing (2-finger pinch OR 1-thumb corner handle) ONLY update GPU `graphicsLayer`
 *   scaleX/scaleY/translationX/translationY — ZERO WebView relayout, ZERO Chromium surface reallocation,
 *   ZERO DOM reflow, and ZERO tiny `<video>` bug when expanding back to fullscreen!
 */
@Composable
fun FloatingMiniPlayer(
    isPlaying: Boolean,
    progress: Float,
    videoWidth: Int,
    videoHeight: Int,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val screenWidthDp = config.screenWidthDp.toFloat()
    val screenHeightDp = config.screenHeightDp.toFloat()
    val screenWidthPx = with(density) { screenWidthDp.dp.toPx() }
    val screenHeightPx = with(density) { screenHeightDp.dp.toPx() }

    val safeAspect = if (videoWidth > 0 && videoHeight > 0) {
        (videoWidth.toFloat() / videoHeight.toFloat()).coerceIn(0.85f, 2.0f)
    } else 16f / 9f

    // Fixed underlying WebView layout box (never resized during drag/pinch!)
    val baseWidthDp = screenWidthDp
    val baseHeightDp = (baseWidthDp / safeAspect).coerceAtMost(screenHeightDp * 0.42f)
    val baseWidthPx = with(density) { baseWidthDp.dp.toPx() }
    val baseHeightPx = with(density) { baseHeightDp.dp.toPx() }

    val minScale = (146f / baseWidthDp).coerceIn(0.32f, 0.55f)
    val maxScale = 0.96f
    val defaultScale = (212f / baseWidthDp).coerceIn(minScale, 0.72f)

    var miniScale by remember { mutableFloatStateOf(defaultScale) }

    val topMarginPx = with(density) { 54.dp.toPx() }
    val bottomMarginPx = with(density) { 74.dp.toPx() }
    val sideMarginPx = with(density) { 10.dp.toPx() }

    var posX by remember {
        mutableFloatStateOf((screenWidthPx - baseWidthPx * defaultScale - sideMarginPx).coerceAtLeast(sideMarginPx))
    }
    var posY by remember {
        mutableFloatStateOf(topMarginPx)
    }

    fun clampPos(scale: Float) {
        val w = baseWidthPx * scale
        val h = baseHeightPx * scale
        val maxX = (screenWidthPx - w - sideMarginPx).coerceAtLeast(sideMarginPx)
        val maxY = (screenHeightPx - h - bottomMarginPx).coerceAtLeast(topMarginPx)
        posX = posX.coerceIn(sideMarginPx, maxX)
        posY = posY.coerceIn(topMarginPx, maxY)
    }

    // Visual bounding size in dp for the crisp border, buttons & gesture overlay (cheap Compose nodes — NOT WebView!)
    val visWidthPx = baseWidthPx * miniScale
    val visHeightPx = baseHeightPx * miniScale
    val visWidthDp = with(density) { visWidthPx.toDp() }
    val visHeightDp = with(density) { visHeightPx.toDp() }
    val cardShape = RoundedCornerShape(4.dp)
    val touchSlopPx = with(density) { 9.dp.toPx() }

    Box(modifier = modifier.fillMaxSize()) {
        // ─── Layer 1: GPU-scaled FIXED-size live WebView (ZERO relayout, ZERO offscreen clip pass!) ───
        Box(
            modifier = Modifier
                .width(baseWidthDp.dp)
                .height(baseHeightDp.dp)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = posX
                    translationY = posY
                    scaleX = miniScale
                    scaleY = miniScale
                }
                .background(Color.Black),
            content = content
        )

        // ─── Layer 2: Lightweight Compose overlay for border, drag, pinch-zoom, tap & controls ───
        Box(
            modifier = Modifier
                .offset { IntOffset(posX.roundToInt(), posY.roundToInt()) }
                .width(visWidthDp)
                .height(visHeightDp)
                .clip(cardShape)
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            ExoColors.Cyan.copy(alpha = 0.55f),
                            ExoColors.PurpleGlow.copy(alpha = 0.55f)
                        )
                    ),
                    shape = cardShape
                )
        ) {
        // Gesture surface (tap to expand, 1-finger drag, 2-finger smooth pinch resize)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(baseWidthPx, baseHeightPx, screenWidthPx, screenHeightPx) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var totalMoved = 0f
                        var multiTouch = false
                        do {
                            val event = awaitPointerEvent()
                            val pointers = event.changes.count { it.pressed }
                            if (pointers >= 2) {
                                multiTouch = true
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (kotlin.math.abs(zoom - 1f) > 0.004f) {
                                    val prevW = baseWidthPx * miniScale
                                    val prevH = baseHeightPx * miniScale
                                    val nextScale = (miniScale * zoom).coerceIn(minScale, maxScale)
                                    val nextW = baseWidthPx * nextScale
                                    val nextH = baseHeightPx * nextScale
                                    miniScale = nextScale
                                    posX -= (nextW - prevW) / 2f
                                    posY -= (nextH - prevH) / 2f
                                }
                                posX += pan.x
                                posY += pan.y
                                totalMoved += pan.getDistance()
                                clampPos(miniScale)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (pointers == 1 && !multiTouch) {
                                val pan = event.calculatePan()
                                val dist = pan.getDistance()
                                if (dist > 0f) {
                                    totalMoved += dist
                                    if (totalMoved > touchSlopPx) {
                                        posX += pan.x
                                        posY += pan.y
                                        clampPos(miniScale)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        if (!multiTouch && totalMoved <= touchSlopPx) {
                            onExpand()
                        }
                    }
                }
        )

        // Top-left Play / Pause pill
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }

        // Top-right Close pill
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close mini player",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }

        // Bottom-right 1-thumb resize handle (pure GPU scale — silky smooth!)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 5.dp, end = 5.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.68f))
                .border(0.7.dp, ExoColors.Cyan.copy(alpha = 0.65f), CircleShape)
                .pointerInput(baseWidthPx, baseHeightPx, screenWidthPx, screenHeightPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val deltaPx = (dragAmount.x + dragAmount.y * safeAspect) * 0.65f
                        val nextScale = ((baseWidthPx * miniScale + deltaPx) / baseWidthPx)
                            .coerceIn(minScale, maxScale)
                        miniScale = nextScale
                        clampPos(miniScale)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.OpenInFull,
                contentDescription = "Resize mini player",
                tint = ExoColors.Cyan,
                modifier = Modifier.size(12.dp)
            )
        }

        // Thin live progress bar along bottom edge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .align(Alignment.BottomCenter)
                .background(Color.White.copy(alpha = 0.2f))
        ) {
            val clamped = progress.coerceIn(0f, 1f)
            if (clamped > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(clamped)
                        .height(3.dp)
                        .background(
                            Brush.horizontalGradient(listOf(ExoColors.Accent, ExoColors.Cyan))
                        )
                )
            }
        }
        }
    }
}
