package com.exo.stream.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.exo.stream.data.MediaCatalog
import com.exo.stream.data.MediaItemModel
import com.exo.stream.data.WatchHistoryEntry
import com.exo.stream.data.formatTimeMs
import com.exo.stream.ui.components.VideoFeedCard
import com.exo.stream.ui.theme.ExoColors

@Composable
fun HomeScreen(
    searchQuery: String,
    history: List<WatchHistoryEntry>,
    onScrollDirection: (isScrollingDown: Boolean) -> Unit,
    onPlayItem: (MediaItemModel) -> Unit,
    onShareItem: (MediaItemModel) -> Unit,
    onCopyLinkItem: (MediaItemModel) -> Unit,
    onDownloadItem: (MediaItemModel) -> Unit,
    bottomPaddingDp: Int = 16
) {
    var selectedCategory by remember { mutableStateOf("All") }
    val historyMap = remember(history) { history.associateBy { it.id } }

    val filteredItems = remember(selectedCategory, searchQuery) {
        MediaCatalog.featuredItems.filter { item ->
            val catMatch = selectedCategory == "All" || item.category == selectedCategory
            val q = searchQuery.trim()
            val queryMatch = q.isBlank() ||
                item.title.contains(q, ignoreCase = true) ||
                item.channel.contains(q, ignoreCase = true) ||
                item.description.contains(q, ignoreCase = true)
            catMatch && queryMatch
        }
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -10f) onScrollDirection(true)
                else if (available.y > 10f) onScrollDirection(false)
                return Offset.Zero
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ExoColors.Background)
            .nestedScroll(nestedScrollConnection),
        contentPadding = PaddingValues(bottom = bottomPaddingDp.dp)
    ) {
        // Category chips
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(MediaCatalog.categories) { cat ->
                    val selected = cat == selectedCategory
                    val chipShape = RoundedCornerShape(14.dp)
                    Box(
                        modifier = Modifier
                            .clip(chipShape)
                            .background(
                                if (selected) {
                                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                                        listOf(ExoColors.Purple, ExoColors.PurpleGlow)
                                    )
                                } else {
                                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                                        listOf(Color(0xFF131120), Color(0xFF131120))
                                    )
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) ExoColors.PurpleGlow else ExoColors.Purple.copy(alpha = 0.45f),
                                shape = chipShape
                            )
                            .clickable { selectedCategory = cat }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = cat,
                            color = if (selected) Color.White else ExoColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Continue Watching row (when history exists)
        val resumable = history.filter { it.positionMs >= 3_000L }.take(10)
        if (resumable.isNotEmpty() && searchQuery.isBlank()) {
            item {
                Column(modifier = Modifier.padding(top = 6.dp, bottom = 10.dp)) {
                    Text(
                        text = "Continue Watching",
                        color = ExoColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(resumable, key = { it.id }) { entry ->
                            val cardShape = RoundedCornerShape(12.dp)
                            Column(
                                modifier = Modifier
                                    .width(156.dp)
                                    .clip(cardShape)
                                    .background(ExoColors.Surface)
                                    .border(0.8.dp, ExoColors.CardBorder, cardShape)
                                    .clickable { onPlayItem(entry.toMediaItem()) }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(88.dp)
                                        .background(
                                            androidx.compose.ui.graphics.Brush.linearGradient(
                                                listOf(Color(0xFF1F1226), Color(0xFF0A1D29))
                                            )
                                        )
                                ) {
                                    val thumb = entry.thumbnailUrl.ifBlank {
                                        MediaCatalog.extractYouTubeThumbnail(entry.webUrl.ifBlank { entry.streamUrl })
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
                                                .fillMaxWidth(entry.progress.coerceIn(0.05f, 1f))
                                                .height(3.dp)
                                                .background(ExoColors.Accent)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        text = entry.title,
                                        color = ExoColors.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Resume ${formatTimeMs(entry.positionMs)}",
                                        color = ExoColors.Cyan,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Main Online Streaming Feed
        items(filteredItems, key = { it.id }) { item ->
            val savedPos = historyMap[item.id]?.positionMs ?: 0L
            VideoFeedCard(
                item = item,
                savedPositionMs = savedPos,
                onPlayClick = { onPlayItem(item.copy(lastPositionMs = savedPos)) },
                onShareClick = { onShareItem(item) },
                onCopyLinkClick = { onCopyLinkItem(item) },
                onDownloadClick = if (item.isDownloadable) ({ onDownloadItem(item) }) else null,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }

        if (filteredItems.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No matching local catalog items",
                        color = ExoColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Press Enter in the search bar to search online streams or play any pasted MP4 / HLS URL.",
                        color = ExoColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
