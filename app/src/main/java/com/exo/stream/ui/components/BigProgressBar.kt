package com.exo.stream.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.exo.stream.data.formatTimeMs
import com.exo.stream.ui.theme.ExoColors

/**
 * Clean big-screen progress/scrub bar with buffered range indicator,
 * tactile drag handle, and live preview timestamp bubble.
 */
@Composable
fun BigProgressBar(
    positionMs: Long,
    bufferedPositionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val playedFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val bufferedFraction = (bufferedPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(playedFraction) }
    var barWidthPx by remember { mutableFloatStateOf(1f) }

    val activeFraction = if (isDragging) dragFraction else playedFraction
    val displayTimeMs = if (isDragging) (dragFraction * safeDuration).toLong() else positionMs

    Column(modifier = modifier.fillMaxWidth()) {
        if (isDragging) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.82f))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = formatTimeMs(displayTimeMs),
                    color = ExoColors.Cyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        val isSeekable = durationMs > 0L
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .onSizeChanged { barWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(safeDuration, isSeekable) {
                    if (!isSeekable) return@pointerInput
                    detectTapGestures { offset ->
                        val f = (offset.x / barWidthPx).coerceIn(0f, 1f)
                        onSeekTo((f * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration, isSeekable) {
                    if (!isSeekable) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            dragFraction = (offset.x / barWidthPx).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            isDragging = false
                            onSeekTo((dragFraction * safeDuration).toLong())
                        },
                        onDragCancel = { isDragging = false },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragFraction = (change.position.x / barWidthPx).coerceIn(0f, 1f)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
            ) {
                val trackHeight = if (isDragging) 9.dp.toPx() else 6.dp.toPx()
                val centerY = size.height / 2f
                val trackTop = centerY - trackHeight / 2f
                val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)

                // Track background
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.22f),
                    topLeft = Offset(0f, trackTop),
                    size = Size(size.width, trackHeight),
                    cornerRadius = radius
                )

                // Buffered progress
                val bufWidth = size.width * bufferedFraction
                if (bufWidth > 0f) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.42f),
                        topLeft = Offset(0f, trackTop),
                        size = Size(bufWidth, trackHeight),
                        cornerRadius = radius
                    )
                }

                // Active played gradient progress
                val playWidth = size.width * activeFraction
                if (playWidth > 0f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(ExoColors.Accent, Color(0xFFFF6B35), ExoColors.Cyan)
                        ),
                        topLeft = Offset(0f, trackTop),
                        size = Size(playWidth, trackHeight),
                        cornerRadius = radius
                    )
                }

                // Glowing thumb handle
                val thumbX = playWidth.coerceIn(0f, size.width)
                val glowRadius = if (isDragging) 14.dp.toPx() else 10.dp.toPx()
                val thumbRadius = if (isDragging) 9.dp.toPx() else 6.5.dp.toPx()
                drawCircle(
                    color = ExoColors.Accent.copy(alpha = 0.35f),
                    radius = glowRadius,
                    center = Offset(thumbX, centerY)
                )
                drawCircle(
                    color = Color.White,
                    radius = thumbRadius,
                    center = Offset(thumbX, centerY)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatTimeMs(displayTimeMs),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = if (durationMs > 0L) formatTimeMs(durationMs) else "LIVE",
                color = ExoColors.TextSecondary,
                fontSize = 12.sp
            )
        }
    }
}
