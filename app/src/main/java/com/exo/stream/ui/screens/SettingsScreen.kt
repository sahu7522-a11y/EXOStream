package com.exo.stream.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.exo.stream.BuildConfig
import com.exo.stream.data.AppUpdateInfo
import com.exo.stream.data.GoogleAccountProfile
import com.exo.stream.data.VideoQuality
import com.exo.stream.ui.theme.ExoColors

@Composable
fun SettingsScreen(
    account: GoogleAccountProfile?,
    webClientId: String,
    selectedQuality: VideoQuality,
    dataSaverEnabled: Boolean,
    backgroundAudioEnabled: Boolean,
    autoPipEnabled: Boolean,
    adBlockEnabled: Boolean,
    updateRepo: String,
    updateGithubToken: String,
    autoCheckUpdates: Boolean,
    updateInfo: AppUpdateInfo?,
    updateChecking: Boolean,
    updateProgress: Float?,
    updateMessage: String?,
    onGoogleSignInClick: () -> Unit,
    onWebSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onSaveWebClientId: (String) -> Unit,
    onOpenQualitySheet: () -> Unit,
    onDataSaverToggle: (Boolean) -> Unit,
    onBackgroundAudioToggle: (Boolean) -> Unit,
    onAutoPipToggle: (Boolean) -> Unit,
    onAdBlockToggle: (Boolean) -> Unit,
    onAutoCheckUpdatesToggle: (Boolean) -> Unit,
    onSaveUpdateRepo: (String) -> Unit,
    onSaveUpdateToken: (String) -> Unit,
    onCheckForUpdate: (String) -> Unit,
    onInstallUpdate: (AppUpdateInfo) -> Unit,
    onOpenYouTubeMenu: () -> Unit = {},
    onOpenPlayerSettings: () -> Unit = {},
    onOpenYouTubeSubscriptions: () -> Unit = {},
    onOpenYouTubeAccount: () -> Unit = {},
    onClearYouTubeCache: () -> Unit = {}
) {
    var repoField by remember(updateRepo) { mutableStateOf(updateRepo) }
    var tokenField by remember(updateGithubToken) { mutableStateOf(updateGithubToken) }
    var clientIdField by remember(webClientId) { mutableStateOf(webClientId) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ExoColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "✰ĖӾØ✰ Settings",
            color = ExoColors.TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        // Google Account Card
        SettingsCard(title = "Google Sign-In & YouTube Sync") {
            if (account != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.CheckCircle, null, tint = ExoColors.Green, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(account.displayName, color = ExoColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(account.email, color = ExoColors.TextSecondary, fontSize = 11.sp)
                        }
                    }
                    OutlinedButton(onClick = onSignOutClick) {
                        Icon(Icons.AutoMirrored.Filled.Logout, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sign Out", fontSize = 11.sp)
                    }
                }
            } else {
                Text(
                    text = "Sign in to sync your YouTube subscriptions, playlists, and Google account inside ✰ĖӾØ✰.",
                    color = ExoColors.TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onWebSignInClick,
                        colors = ButtonDefaults.buttonColors(containerColor = ExoColors.Accent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AccountCircle, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("YouTube Sign-In", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onGoogleSignInClick,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Google ID", fontSize = 12.sp, color = ExoColors.Cyan)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = clientIdField,
                    onValueChange = {
                        clientIdField = it
                        onSaveWebClientId(it)
                    },
                    label = { Text("Optional OAuth Web Client ID", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ExoColors.Cyan,
                        unfocusedBorderColor = ExoColors.SurfaceBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
            }
        }

        // Playback, PiP & Background Audio Card
        SettingsCard(title = "Playback, PiP & Background Audio") {
            SettingsToggleRow(
                title = "Auto Picture-in-Picture",
                subtitle = "Enter smooth floating PiP automatically on Home press",
                checked = autoPipEnabled,
                onCheckedChange = onAutoPipToggle
            )
            SettingsToggleRow(
                title = "Continuous Background Audio",
                subtitle = "Keep playing when minimized or screen turns off",
                checked = backgroundAudioEnabled,
                onCheckedChange = onBackgroundAudioToggle
            )
            SettingsToggleRow(
                title = "Data Saver Mode",
                subtitle = "Cap bitrate & resolution (saves mobile data)",
                checked = dataSaverEnabled,
                onCheckedChange = onDataSaverToggle
            )
            SettingsToggleRow(
                title = "Web Ad & Tracker Shield",
                subtitle = "Block common ad/analytics domains in WebView",
                checked = adBlockEnabled,
                onCheckedChange = onAdBlockToggle
            )
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = onOpenQualitySheet,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Default Video Quality: ${selectedQuality.label}",
                    color = ExoColors.Cyan,
                    fontSize = 13.sp
                )
            }
        }

        // YouTube 3-Dot Menu Card (moved out of YouTube header for a cleaner player!)
        SettingsCard(title = "YouTube Menu (3-Dot Options)") {
            Text(
                text = "YouTube ke top bar se Search, Open App aur 3-Dot menu hata diye gaye hain. Saare YouTube options ab yahan se access karo:",
                color = ExoColors.TextSecondary,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenYouTubeMenu,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("YouTube Menu", color = ExoColors.Cyan, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onOpenPlayerSettings,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Video Settings", color = ExoColors.Cyan, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenYouTubeSubscriptions,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Subscriptions", color = Color.White, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onOpenYouTubeAccount,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Your Channel", color = Color.White, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = onClearYouTubeCache,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Clear YouTube Cache & Reload", color = ExoColors.Accent, fontSize = 12.sp)
            }
        }

        // In-Place App Update Card
        SettingsCard(title = "In-Place App Update") {
            Text(
                text = "Current version: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE}) • ${BuildConfig.APPLICATION_ID}",
                color = ExoColors.TextSecondary,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(6.dp))
            SettingsToggleRow(
                title = "Auto-check updates on launch",
                subtitle = "Naya update aate hi in-app popup dikhayein (uninstall nahi karna padega)",
                checked = autoCheckUpdates,
                onCheckedChange = onAutoCheckUpdatesToggle
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = repoField,
                onValueChange = {
                    repoField = it
                    onSaveUpdateRepo(it)
                },
                label = { Text("GitHub Repo (owner/repo)", fontSize = 11.sp) },
                placeholder = { Text("sahu7522-a11y/EXOStream", fontSize = 12.sp) },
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
            OutlinedTextField(
                value = tokenField,
                onValueChange = {
                    tokenField = it
                    onSaveUpdateToken(it)
                },
                label = { Text("Optional GitHub Token (Private Repo ke liye)", fontSize = 11.sp) },
                placeholder = { Text("github_pat_... (read-only)", fontSize = 12.sp) },
                singleLine = true,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ExoColors.Cyan,
                    unfocusedBorderColor = ExoColors.SurfaceBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onCheckForUpdate(repoField) },
                enabled = !updateChecking && updateProgress == null,
                colors = ButtonDefaults.buttonColors(containerColor = ExoColors.Cyan),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.SystemUpdate, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (updateChecking) "Checking GitHub Releases…" else "Check for Updates",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }

            if (updateMessage != null) {
                Spacer(Modifier.height(6.dp))
                Text(updateMessage, color = ExoColors.TextSecondary, fontSize = 12.sp)
            }

            if (updateInfo != null && updateInfo.isUpdateAvailable) {
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ExoColors.SurfaceElevated)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "New Version v${updateInfo.latestVersion} Available!",
                        color = ExoColors.Green,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = updateInfo.releaseNotes.take(240),
                        color = ExoColors.TextSecondary,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    if (updateProgress != null) {
                        LinearProgressIndicator(
                            progress = { updateProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = ExoColors.Green
                        )
                        Text(
                            text = "Downloading APK… ${(updateProgress * 100).toInt()}%",
                            color = ExoColors.Cyan,
                            fontSize = 11.sp
                        )
                    } else {
                        Button(
                            onClick = { onInstallUpdate(updateInfo) },
                            colors = ButtonDefaults.buttonColors(containerColor = ExoColors.Green),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Download & Install In-Place", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ExoColors.Surface)
            .padding(14.dp)
    ) {
        Text(
            text = title,
            color = ExoColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = ExoColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = ExoColors.TextSecondary, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = ExoColors.Cyan
            )
        )
    }
}
