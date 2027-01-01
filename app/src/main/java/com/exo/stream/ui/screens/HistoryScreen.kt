package com.exo.stream.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.exo.stream.data.MediaItemModel
import com.exo.stream.data.WatchHistoryEntry
import com.exo.stream.data.formatTimeMs
import com.exo.stream.ui.theme.ExoColors

@Composable
fun HistoryScreen(
    history: List<WatchHistoryEntry>,
    onResumeItem: (MediaItemModel) -> Unit,
    onRemoveEntry: (String) -> Unit,
    onClearAll: () -> Unit,
    onShare: (MediaItemModel) -> Unit,
    onCopyLink: (MediaItemModel) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ExoColors.Background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Watch History (${history.size})",
                color = ExoColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            if (history.isNotEmpty()) {
                TextButton(onClick = onClearAll) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        tint = ExoColors.Accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Clear All", color = ExoColors.Accent, fontSize = 12.sp)
                }
            }
        }

        if (history.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = ExoColors.TextMuted,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("No watch history yet", color = ExoColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Videos you stream are saved automatically so you can resume right where you left off.",
                        color = ExoColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(history, key = { it.id }) { entry ->
                    val mediaItem = entry.toMediaItem()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ExoColors.Surface)
                            .clickable { onResumeItem(mediaItem) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(124.dp)
                                .height(72.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    androidx.compose.ui.graphics.Brush.linearGradient(
                                        listOf(Color(0xFF1F1226), Color(0xFF0A1D29))
                                    )
                                )
                        ) {
                            val thumb = entry.thumbnailUrl.ifBlank {
                                com.exo.stream.data.MediaCatalog.extractYouTubeThumbnail(
                                    entry.webUrl.ifBlank { entry.streamUrl }
                                )
                            }
                            if (thumb.isNotBlank()) {
                                AsyncImage(
                                    model = thumb,
                                    contentDescription = entry.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(Color.White.copy(alpha = 0.25f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(entry.progress.coerceIn(0.03f, 1f))
                                        .height(3.dp)
                                        .background(ExoColors.Accent)
                                )
                            }
                        }

                        Spacer(Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                color = ExoColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = if (entry.durationMs > 0L) {
                                    "Resume ${formatTimeMs(entry.positionMs)} / ${formatTimeMs(entry.durationMs)}"
                                } else {
                                    "Watched • ${entry.channel}"
                                },
                                color = ExoColors.Cyan,
                                fontSize = 11.sp
                            )
                            Row {
                                IconButton(onClick = { onShare(mediaItem) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Share, "Share", tint = ExoColors.TextSecondary, modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { onCopyLink(mediaItem) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.ContentCopy, "Copy Link", tint = ExoColors.TextSecondary, modifier = Modifier.size(15.dp))
                                }
                                IconButton(onClick = { onRemoveEntry(entry.id) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Delete, "Remove", tint = ExoColors.Accent, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
