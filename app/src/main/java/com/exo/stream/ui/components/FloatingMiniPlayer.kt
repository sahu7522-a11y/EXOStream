package com.exo.stream.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.exo.stream.ui.theme.ExoColors
import kotlin.math.roundToInt

/**
 * YouTube Premium-style floating in-app mini-player:
 * - Drag anywhere inside screen bounds (1-finger)
 * - Resize smaller or larger smoothly (2-finger pinch OR bottom-right corner drag handle)
 * - Tap video to expand back to full screen
 * - Top-left Play/Pause, top-right Close, bottom progress bar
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
    val screenWidthPx = with(density) { config.screenWidthDp.dp.toPx() }
    val screenHeightPx = with(density) { config.screenHeightDp.dp.toPx() }

    val minWidthPx = with(density) { 148.dp.toPx() }
    val maxWidthPx = (screenWidthPx * 0.90f).coerceAtLeast(with(density) { 260.dp.toPx() })
    val defaultWidthPx = with(density) { 216.dp.toPx() }.coerceIn(minWidthPx, maxWidthPx)

    val safeAspect = if (videoWidth > 0 && videoHeight > 0) {
        (videoWidth.toFloat() / videoHeight.toFloat()).coerceIn(0.65f, 2.0f)
    } else 16f / 9f

    var widthPx by remember { mutableFloatStateOf(defaultWidthPx) }
    val heightPx = (widthPx / safeAspect).coerceIn(
        with(density) { 90.dp.toPx() },
        with(density) { 260.dp.toPx() }
    )

    val topMarginPx = with(density) { 54.dp.toPx() }
    val bottomMarginPx = with(density) { 78.dp.toPx() }
    val sideMarginPx = with(density) { 10.dp.toPx() }

    var offsetX by remember {
        mutableFloatStateOf((screenWidthPx - defaultWidthPx - sideMarginPx).coerceAtLeast(sideMarginPx))
    }
    var offsetY by remember {
        mutableFloatStateOf(topMarginPx)
    }

    fun clampPosition() {
        val maxX = (screenWidthPx - widthPx - sideMarginPx).coerceAtLeast(sideMarginPx)
        val maxY = (screenHeightPx - heightPx - bottomMarginPx).coerceAtLeast(topMarginPx)
        offsetX = offsetX.coerceIn(sideMarginPx, maxX)
        offsetY = offsetY.coerceIn(topMarginPx, maxY)
    }

    val widthDp = with(density) { widthPx.toDp() }
    val heightDp = with(density) { heightPx.toDp() }
    val cornerShape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .width(widthDp)
            .height(heightDp)
            .shadow(14.dp, cornerShape)
            .clip(cornerShape)
            .background(Color.Black)
            .border(1.dp, Color.White.copy(alpha = 0.22f), cornerShape)
    ) {
        // Live video surface underneath (same WebView instance — zero reload!)
        Box(modifier = Modifier.fillMaxSize(), content = content)

        // Single transparent gesture layer above WebView so tap, drag & pinch-resize NEVER conflict!
        val touchSlopPx = with(density) { 10.dp.toPx() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(safeAspect, screenWidthPx, screenHeightPx) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var totalMoved = 0f
                        var multiTouchSeen = false
                        do {
                            val event = awaitPointerEvent()
                            val pointers = event.changes.count { it.pressed }
                            if (pointers >= 2) {
                                multiTouchSeen = true
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (kotlin.math.abs(zoom - 1f) > 0.005f) {
                                    val newW = (widthPx * zoom).coerceIn(minWidthPx, maxWidthPx)
                                    val dw = newW - widthPx
                                    widthPx = newW
                                    offsetX -= dw / 2f
                                }
                                offsetX += pan.x
                                offsetY += pan.y
                                totalMoved += pan.getDistance()
                                clampPosition()
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (pointers == 1 && !multiTouchSeen) {
                                val pan = event.calculatePan()
                                val dist = pan.getDistance()
                                if (dist > 0f) {
                                    totalMoved += dist
                                    if (totalMoved > touchSlopPx) {
                                        offsetX += pan.x
                                        offsetY += pan.y
                                        clampPosition()
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        if (!multiTouchSeen && totalMoved <= touchSlopPx) {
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
                .background(Color.Black.copy(alpha = 0.62f))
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
                .background(Color.Black.copy(alpha = 0.62f))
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

        // Bottom-right one-thumb resize handle (drag left/right/up/down to resize smaller or larger!)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 5.dp, end = 5.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.65f))
                .border(0.6.dp, ExoColors.Cyan.copy(alpha = 0.6f), CircleShape)
                .pointerInput(safeAspect, screenWidthPx, screenHeightPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val delta = (dragAmount.x + dragAmount.y * safeAspect) * 0.7f
                        widthPx = (widthPx + delta).coerceIn(minWidthPx, maxWidthPx)
                        clampPosition()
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
                .background(Color.White.copy(alpha = 0.22f))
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
