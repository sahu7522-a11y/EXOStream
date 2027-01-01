package com.exo.stream.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.exo.stream.ui.theme.ExoColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * ✰ĖӾØ✰ "On-the-go" Audio-Only Mode with live reactive audio visualizer,
 * scrubbable progress bar, big easy controls, clean 200% volume boost, and AMOLED dim mode.
 * Responsive non-overlapping Column layout for BOTH portrait AND landscape!
 */
@Composable
fun BlackScreenAudioMode(
    title: String,
    subtitle: String,
    isPlaying: Boolean,
    visualizerLevels: List<Float>,
    volume: Float,
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    onSeekTo: (Long) -> Unit = {},
    onVolumeChange: (Float) -> Unit,
    onPlayPause: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onExit: () -> Unit
) {
    var clockText by remember { mutableStateOf(currentClock()) }
    var controlsDimmed by remember { mutableStateOf(false) }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    LaunchedEffect(Unit) {
        while (true) {
            clockText = currentClock()
            delay(15_000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ExoColors.PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .clickable { controlsDimmed = !controlsDimmed }
            .padding(horizontal = if (isLandscape) 20.dp else 22.dp, vertical = if (isLandscape) 10.dp else 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // ─── Top Bar (never overlaps anything!) ───
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Headphones,
                    contentDescription = null,
                    tint = ExoColors.Cyan.copy(alpha = 0.9f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "ON-THE-GO • AUDIO ONLY",
                    color = ExoColors.Cyan.copy(alpha = 0.9f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = clockText,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(onClick = onExit)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LockOpen,
                        contentDescription = "Return to Video",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Video", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                IconButton(onClick = onExit, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Close, "Close", tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(18.dp))
                }
            }
        }

        // ─── Scroll-safe Middle Area: Visualizer + Title + Controls + Boost ───
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val avgLevel = (visualizerLevels.average().toFloat()).coerceIn(0.05f, 1f)
            val vizHeight = if (isLandscape) 86.dp else 180.dp

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(vizHeight),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val baseRadius = size.minDimension * 0.28f

                    drawCircle(
                        brush = Brush.sweepGradient(
                            listOf(ExoColors.Accent, ExoColors.Cyan, ExoColors.Accent)
                        ),
                        radius = baseRadius + avgLevel * (if (isLandscape) 14.dp.toPx() else 26.dp.toPx()),
                        center = center,
                        alpha = if (isPlaying) 0.42f else 0.14f,
                        style = Stroke(width = 2.dp.toPx())
                    )

                    val count = visualizerLevels.size.coerceAtLeast(1)
                    val barSpacing = size.width / (count + 6f)
                    val barWidth = (barSpacing * 0.58f).coerceAtLeast(3.dp.toPx())
                    val totalWidth = count * barSpacing
                    val startX = (size.width - totalWidth) / 2f + barSpacing / 2f
                    val maxBarHeight = size.height * 0.44f

                    for (i in 0 until count) {
                        val level = visualizerLevels[i].coerceIn(0.05f, 1f)
                        val barH = maxBarHeight * level
                        val x = startX + i * barSpacing - barWidth / 2f
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(ExoColors.Cyan, ExoColors.Accent),
                                startY = center.y - barH,
                                endY = center.y + barH
                            ),
                            topLeft = Offset(x, center.y - barH),
                            size = Size(barWidth, barH * 2f),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(if (isLandscape) 6.dp else 14.dp))
            Text(
                text = title.ifBlank { "Now Playing" },
                color = Color.White.copy(alpha = 0.92f),
                fontSize = if (isLandscape) 15.sp else 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = if (isLandscape) 1 else 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = ExoColors.TextSecondary.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!controlsDimmed) {
                if (durationMs > 0L) {
                    Spacer(Modifier.height(if (isLandscape) 6.dp else 14.dp))
                    BigProgressBar(
                        positionMs = positionMs,
                        bufferedPositionMs = positionMs,
                        durationMs = durationMs,
                        onSeekTo = onSeekTo,
                        modifier = Modifier.fillMaxWidth(if (isLandscape) 0.78f else 1f)
                    )
                }
                Spacer(Modifier.height(if (isLandscape) 8.dp else 18.dp))

                // Transport controls
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 16.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onPrev, modifier = Modifier.size(if (isLandscape) 38.dp else 44.dp)) {
                        Icon(Icons.Default.SkipPrevious, "Previous", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(26.dp))
                    }
                    IconButton(onClick = onSeekBack, modifier = Modifier.size(if (isLandscape) 38.dp else 44.dp)) {
                        Icon(Icons.Default.Replay10, "-10s", tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(26.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(if (isLandscape) 48.dp else 62.dp)
                            .clip(CircleShape)
                            .background(ExoColors.Accent)
                            .clickable(onClick = onPlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(if (isLandscape) 28.dp else 34.dp)
                        )
                    }
                    IconButton(onClick = onSeekForward, modifier = Modifier.size(if (isLandscape) 38.dp else 44.dp)) {
                        Icon(Icons.Default.Forward10, "+10s", tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(26.dp))
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(if (isLandscape) 38.dp else 44.dp)) {
                        Icon(Icons.Default.SkipNext, "Next", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(26.dp))
                    }
                }

                Spacer(Modifier.height(if (isLandscape) 8.dp else 18.dp))

                // Clean Volume + 200% Boost Slider (zero overlap, clean height!)
                val isBoosted = volume > 1.02f
                Row(
                    modifier = Modifier
                        .fillMaxWidth(if (isLandscape) 0.72f else 1f)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Volume Boost",
                        tint = if (isBoosted) ExoColors.Accent else ExoColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Slider(
                        value = volume.coerceIn(0f, 2f),
                        onValueChange = onVolumeChange,
                        valueRange = 0f..2f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = if (isBoosted) ExoColors.Accent else Color.White,
                            activeTrackColor = if (isBoosted) ExoColors.Accent else ExoColors.Cyan,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        )
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isBoosted) "${(volume * 100).toInt()}% BOOST" else "${(volume * 100).toInt()}%",
                        color = if (isBoosted) ExoColors.Accent else ExoColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { preset ->
                        val active = kotlin.math.abs(volume - preset) < 0.08f
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        active && preset > 1f -> ExoColors.Accent
                                        active -> ExoColors.Cyan
                                        else -> Color.White.copy(alpha = 0.1f)
                                    }
                                )
                                .clickable { onVolumeChange(preset) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${(preset * 100).toInt()}%",
                                color = if (active && preset <= 1f) Color.Black else Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun currentClock(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
