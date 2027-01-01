package com.exo.stream.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.exo.stream.ui.theme.ExoColors

/**
 * ✰ĖӾØ✰ Premium Control Hub sheet:
 * - Clean Volume Boost (0% to 200%, zero muffling)
 * - Playback Speed (0.25x to 4.0x)
 * - Sleep Timer (Off, 15m, 30m, 45m, 60m, 90m) with live countdown
 * - Loop / Repeat Mode (Off, Loop 1, Repeat All)
 * - Screen Lock, Black-Screen Audio Mode, Quality/Data Saver, PiP, Share, Copy Link
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumToolsSheet(
    currentVolume: Float = 1.0f,
    onVolumeChange: (Float) -> Unit = {},
    currentSpeed: Float,
    loopMode: Int, // 0 = Off, 1 = Loop One, 2 = Repeat All
    sleepRemainingSeconds: Long,
    onSpeedSelected: (Float) -> Unit,
    onLoopModeToggle: () -> Unit,
    onSleepTimerSelected: (minutes: Int) -> Unit,
    onOpenQualitySheet: () -> Unit,
    onOpenBlackScreenAudio: () -> Unit,
    onLockScreen: () -> Unit,
    onEnterPip: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val speedOptions = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f)
    val timerOptions = listOf(0, 15, 30, 45, 60, 90)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ExoColors.Surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                text = "✰ĖӾØ✰ Premium Controls",
                color = ExoColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(14.dp))

            // Clean 200% Volume Boost
            val isBoosted = currentVolume > 1.02f
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.AutoMirrored.Filled.VolumeUp,
                    null,
                    tint = if (isBoosted) ExoColors.Accent else ExoColors.Cyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isBoosted) "Volume Boost (${(currentVolume * 100).toInt()}% • Clean)" else "Volume (${(currentVolume * 100).toInt()}%)",
                    color = if (isBoosted) ExoColors.Accent else ExoColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Slider(
                value = currentVolume.coerceIn(0f, 2f),
                onValueChange = onVolumeChange,
                valueRange = 0f..2f,
                colors = SliderDefaults.colors(
                    thumbColor = if (isBoosted) ExoColors.Accent else ExoColors.Cyan,
                    activeTrackColor = if (isBoosted) ExoColors.Accent else ExoColors.Cyan,
                    inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { preset ->
                    val active = kotlin.math.abs(currentVolume - preset) < 0.08f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                when {
                                    active && preset > 1f -> ExoColors.Accent
                                    active -> ExoColors.Cyan
                                    else -> ExoColors.SurfaceElevated
                                }
                            )
                            .clickable { onVolumeChange(preset) }
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "${(preset * 100).toInt()}%",
                            color = if (active && preset <= 1f) Color.Black else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            // Playback Speed
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Speed, null, tint = ExoColors.Cyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Playback Speed (${formatSpeed(currentSpeed)})",
                    color = ExoColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                speedOptions.forEach { spd ->
                    val selected = kotlin.math.abs(currentSpeed - spd) < 0.05f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) ExoColors.Cyan else ExoColors.SurfaceElevated)
                            .clickable { onSpeedSelected(spd) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = formatSpeed(spd),
                            color = if (selected) Color.Black else Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Sleep Timer
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Timer, null, tint = ExoColors.Gold, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (sleepRemainingSeconds > 0L) {
                        val m = sleepRemainingSeconds / 60L
                        val s = sleepRemainingSeconds % 60L
                        "Sleep Timer (%d:%02d left)".format(m, s)
                    } else "Sleep Timer (Off)",
                    color = ExoColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                timerOptions.forEach { min ->
                    val selected = (min == 0 && sleepRemainingSeconds <= 0L)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) ExoColors.AccentSoft else ExoColors.SurfaceElevated)
                            .clickable { onSleepTimerSelected(min) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = if (min == 0) "Off" else "${min}m",
                            color = if (selected) ExoColors.Accent else Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = ExoColors.SurfaceBorder)
            Spacer(Modifier.height(14.dp))

            // Quick Premium Tools Grid
            val loopLabel = when (loopMode) {
                1 -> "Loop: One"
                2 -> "Loop: All"
                else -> "Loop: Off"
            }
            val loopIcon = if (loopMode == 1) Icons.Default.RepeatOne else Icons.Default.Repeat

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PremiumToolTile(loopIcon, loopLabel, if (loopMode > 0) ExoColors.Green else Color.White, Modifier.weight(1f)) {
                    onLoopModeToggle()
                }
                PremiumToolTile(Icons.Default.Lock, "Screen Lock", ExoColors.Gold, Modifier.weight(1f)) {
                    onDismiss()
                    onLockScreen()
                }
                PremiumToolTile(Icons.Default.Headphones, "On-the-go", ExoColors.Cyan, Modifier.weight(1f)) {
                    onDismiss()
                    onOpenBlackScreenAudio()
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PremiumToolTile(Icons.Default.Tune, "Quality", Color.White, Modifier.weight(1f)) {
                    onDismiss()
                    onOpenQualitySheet()
                }
                PremiumToolTile(Icons.Default.PictureInPictureAlt, "PiP", ExoColors.Accent, Modifier.weight(1f)) {
                    onDismiss()
                    onEnterPip()
                }
                PremiumToolTile(Icons.Default.Share, "Share", Color.White, Modifier.weight(1f)) {
                    onDismiss()
                    onShare()
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PremiumToolTile(Icons.Default.ContentCopy, "Copy Link", ExoColors.Cyan, Modifier.fillMaxWidth()) {
                    onDismiss()
                    onCopyLink()
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun PremiumToolTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ExoColors.SurfaceElevated)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

private fun formatSpeed(speed: Float): String =
    if (speed == 1.0f) "1×"
    else if (speed % 1f == 0f) "${speed.toInt()}×"
    else "${speed}×"
