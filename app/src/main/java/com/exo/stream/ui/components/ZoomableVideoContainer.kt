package com.exo.stream.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.exo.stream.ui.theme.ExoColors

/**
 * Smooth GPU pinch-to-zoom container supporting 1.0x up to 8.0x fullscreen zoom
 * with clamped panning, quick preset buttons (1x / 2x / 4x / 8x), and live slider HUD.
 * Single-finger taps/scrolls pass straight through when at 1x scale so normal scrolling
 * and player controls always stay responsive.
 */
@Composable
fun ZoomableVideoContainer(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    maxScale: Float = 8f,
    resetKey: Any? = null,
    showZoomHud: Boolean = false,
    onZoomHudDismiss: () -> Unit = {},
    externalScale: Float? = null,
    onZoomChanged: (Float) -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    var scale by remember(resetKey) { mutableFloatStateOf(1f) }
    var offsetX by remember(resetKey) { mutableFloatStateOf(0f) }
    var offsetY by remember(resetKey) { mutableFloatStateOf(0f) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    fun applyScale(target: Float) {
        val clamped = target.coerceIn(1f, maxScale)
        scale = clamped
        if (clamped <= 1.02f) {
            scale = 1f
            offsetX = 0f
            offsetY = 0f
        } else {
            val maxX = (containerSize.width * (clamped - 1f)) / 2f
            val maxY = (containerSize.height * (clamped - 1f)) / 2f
            offsetX = offsetX.coerceIn(-maxX, maxX)
            offsetY = offsetY.coerceIn(-maxY, maxY)
        }
        onZoomChanged(scale)
    }

    LaunchedEffect(externalScale) {
        if (externalScale != null && enabled) {
            applyScale(externalScale)
        }
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { containerSize = it }
            .pointerInput(enabled, maxScale, resetKey) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        if (pointerCount >= 2 || scale > 1.02f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val newScale = (scale * zoomChange).coerceIn(1f, maxScale)
                            val isZooming = pointerCount >= 2 && (kotlin.math.abs(zoomChange - 1f) > 0.005f || panChange != Offset.Zero)
                            val isPanningZoomed = scale > 1.02f && panChange != Offset.Zero
                            if (isZooming || isPanningZoomed) {
                                scale = newScale
                                if (scale <= 1.02f) {
                                    scale = 1f
                                    offsetX = 0f
                                    offsetY = 0f
                                } else {
                                    val maxX = (containerSize.width * (scale - 1f)) / 2f
                                    val maxY = (containerSize.height * (scale - 1f)) / 2f
                                    offsetX = (offsetX + panChange.x).coerceIn(-maxX, maxX)
                                    offsetY = (offsetY + panChange.y).coerceIn(-maxY, maxY)
                                }
                                onZoomChanged(scale)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                },
            content = content
        )

        // Compact floating Zoom reset badge whenever zoomed in
        if (enabled && scale > 1.05f && !showZoomHud) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .clickable { applyScale(1f) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.ZoomOutMap,
                    contentDescription = "Reset zoom",
                    tint = ExoColors.Cyan,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "%.1f×  Reset".format(scale),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Full interactive 1x–8x Zoom HUD panel (triggered by Zoom button in player/fullscreen)
        if (enabled && showZoomHud) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp, start = 16.dp, end = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.86f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ZoomIn,
                        contentDescription = null,
                        tint = ExoColors.Cyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Zoom %.1f× (Max 8×)".format(scale),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(6.dp))
                    listOf(1f, 2f, 4f, 8f).forEach { preset ->
                        val active = kotlin.math.abs(scale - preset) < 0.15f
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) ExoColors.Cyan else ExoColors.SurfaceElevated)
                                .clickable { applyScale(preset) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${preset.toInt()}×",
                                color = if (active) Color.Black else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Done",
                        color = ExoColors.Accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable(onClick = onZoomHudDismiss)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
                Slider(
                    value = scale,
                    onValueChange = { applyScale(it) },
                    valueRange = 1f..maxScale,
                    modifier = Modifier.width(280.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = ExoColors.Cyan,
                        activeTrackColor = ExoColors.Cyan,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                    )
                )
            }
        }
    }
}
