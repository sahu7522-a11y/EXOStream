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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.exo.stream.data.DownloadRecord
import com.exo.stream.data.DownloadStatus
import com.exo.stream.data.MediaCatalog
import com.exo.stream.data.MediaItemModel
import com.exo.stream.data.formatBytes
import com.exo.stream.ui.theme.ExoColors

@Composable
fun DownloadsScreen(
    downloads: List<DownloadRecord>,
    onStartCustomDownload: (MediaItemModel) -> Unit,
    onPlayOffline: (DownloadRecord) -> Unit,
    onPause: (String) -> Unit,
    onResume: (DownloadRecord) -> Unit,
    onDelete: (DownloadRecord) -> Unit
) {
    var customUrl by remember { mutableStateOf("") }
    var customTitle by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ExoColors.Background)
            .padding(horizontal = 14.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Offline Downloads",
            color = ExoColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))

        // Direct Media URL Download Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ExoColors.Surface)
                .padding(12.dp)
        ) {
            Text(
                text = "Download Direct Video / Audio URL",
                color = ExoColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = customUrl,
                onValueChange = { customUrl = it },
                placeholder = { Text("https://example.com/video.mp4", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ExoColors.Cyan,
                    unfocusedBorderColor = ExoColors.SurfaceBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    placeholder = { Text("Title (optional)", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ExoColors.Cyan,
                        unfocusedBorderColor = ExoColors.SurfaceBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (customUrl.isNotBlank()) {
                            onStartCustomDownload(MediaCatalog.fromCustomUrl(customUrl, customTitle))
                            customUrl = ""
                            customTitle = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExoColors.Accent)
                ) {
                    Icon(Icons.Default.Download, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save", fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (downloads.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.DownloadDone, null, tint = ExoColors.TextMuted, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("No offline downloads yet", color = ExoColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tap the Download button on any HD stream card or paste a direct MP4/MKV/MP3 link above.",
                        color = ExoColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(downloads, key = { it.id }) { rec ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ExoColors.Surface)
                            .clickable(enabled = rec.status == DownloadStatus.COMPLETED) { onPlayOffline(rec) }
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.title,
                                    color = ExoColors.TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val statusText = when (rec.status) {
                                    DownloadStatus.COMPLETED -> "Offline ready • ${formatBytes(rec.downloadedBytes)}"
                                    DownloadStatus.DOWNLOADING -> {
                                        if (rec.totalBytes > 0L) {
                                            "Downloading ${formatBytes(rec.downloadedBytes)} / ${formatBytes(rec.totalBytes)} (${(rec.progress * 100).toInt()}%)"
                                        } else "Downloading ${formatBytes(rec.downloadedBytes)}…"
                                    }
                                    DownloadStatus.PAUSED -> "Paused • ${formatBytes(rec.downloadedBytes)}"
                                    DownloadStatus.FAILED -> rec.errorMessage ?: "Download failed"
                                    DownloadStatus.QUEUED -> "Queued…"
                                }
                                Text(
                                    text = statusText,
                                    color = when (rec.status) {
                                        DownloadStatus.COMPLETED -> ExoColors.Green
                                        DownloadStatus.FAILED -> ExoColors.Accent
                                        else -> ExoColors.Cyan
                                    },
                                    fontSize = 11.sp
                                )
                            }

                            when (rec.status) {
                                DownloadStatus.COMPLETED -> {
                                    IconButton(onClick = { onPlayOffline(rec) }) {
                                        Icon(Icons.Default.PlayArrow, "Play offline", tint = ExoColors.Green)
                                    }
                                }
                                DownloadStatus.DOWNLOADING -> {
                                    IconButton(onClick = { onPause(rec.id) }) {
                                        Icon(Icons.Default.Pause, "Pause", tint = ExoColors.Cyan)
                                    }
                                }
                                DownloadStatus.PAUSED, DownloadStatus.FAILED -> {
                                    IconButton(onClick = { onResume(rec) }) {
                                        Icon(Icons.Default.Download, "Resume", tint = ExoColors.Cyan)
                                    }
                                }
                                DownloadStatus.QUEUED -> Unit
                            }
                            IconButton(onClick = { onDelete(rec) }) {
                                Icon(Icons.Default.Delete, "Delete", tint = ExoColors.Accent)
                            }
                        }

                        if (rec.status == DownloadStatus.DOWNLOADING) {
                            Spacer(Modifier.height(6.dp))
                            if (rec.totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { rec.progress },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = ExoColors.Cyan,
                                    trackColor = ExoColors.SurfaceElevated
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = ExoColors.Cyan,
                                    trackColor = ExoColors.SurfaceElevated
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
