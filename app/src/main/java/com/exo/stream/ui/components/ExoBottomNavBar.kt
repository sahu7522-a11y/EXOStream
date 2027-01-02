package com.exo.stream.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.exo.stream.ui.state.AppTab
import com.exo.stream.ui.theme.ExoColors

private data class NavTabSpec(
    val tab: AppTab,
    val icon: ImageVector,
    val label: String
)

/**
 * Compact, sleek 52dp ✰ĖӾØ✰ dark bottom navigation bar
 * with subtle hairline top divider and neon gradient active indicator pill.
 */
@Composable
fun ExoBottomNavBar(
    activeTab: AppTab,
    onTabSelected: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = remember {
        listOf(
            NavTabSpec(AppTab.HOME, Icons.Default.Home, "Home"),
            NavTabSpec(AppTab.WEB, Icons.Default.PlayCircle, "Stream"),
            NavTabSpec(AppTab.HISTORY, Icons.Default.History, "History"),
            NavTabSpec(AppTab.DOWNLOADS, Icons.Default.Download, "Saved"),
            NavTabSpec(AppTab.SETTINGS, Icons.Default.Settings, "Settings")
        )
    }

    val navPillShape = RoundedCornerShape(26.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(ExoColors.Background)
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(navPillShape)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF100E1B), Color(0xFF0E101A), Color(0xFF120E1D))
                    )
                )
                .border(
                    width = 0.9.dp,
                    brush = Brush.horizontalGradient(
                        listOf(
                            ExoColors.PurpleGlow.copy(alpha = 0.38f),
                            ExoColors.Cyan.copy(alpha = 0.32f),
                            ExoColors.PurpleGlow.copy(alpha = 0.38f)
                        )
                    ),
                    shape = navPillShape
                )
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { spec ->
                val selected = spec.tab == activeTab
                val iconTint by animateColorAsState(
                    targetValue = if (selected) Color.White else ExoColors.TextMuted,
                    label = "navIconTint"
                )
                val labelTint by animateColorAsState(
                    targetValue = if (selected) ExoColors.Cyan else ExoColors.TextMuted,
                    label = "navLabelTint"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onTabSelected(spec.tab) }
                        )
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(24.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) {
                                    Brush.horizontalGradient(
                                        listOf(
                                            ExoColors.Purple.copy(alpha = 0.9f),
                                            ExoColors.Cyan.copy(alpha = 0.65f)
                                        )
                                    )
                                } else {
                                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = spec.icon,
                            contentDescription = spec.label,
                            tint = iconTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = spec.label,
                        color = labelTint,
                        fontSize = 9.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        letterSpacing = 0.1.sp
                    )
                }
            }
        }
    }
}
