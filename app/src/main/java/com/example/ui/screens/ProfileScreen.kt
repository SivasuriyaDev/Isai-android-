package com.example.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.AppThemeMode
import com.example.ui.MainViewModel
import com.example.ui.components.SectionHeader
import com.example.ui.theme.IsaiTheme
import java.util.Locale

@Composable
fun ProfileScreen(
    viewModel: MainViewModel,
    bottomContentPadding: Dp,
    onOpenExploreDirectory: () -> Unit,
    onPickLocalAudioFiles: () -> Unit
) {
    val colors = IsaiTheme.colors
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val dspState by viewModel.dspState.collectAsStateWithLifecycle()
    val currentOutput by viewModel.currentAudioOutput.collectAsStateWithLifecycle()
    val likedSongs by viewModel.likedSongs.collectAsStateWithLifecycle()
    val customPlaylists by viewModel.customPlaylists.collectAsStateWithLifecycle()
    val offlineMap by viewModel.offlineTracksMap.collectAsStateWithLifecycle()

    val offlineMb = remember(offlineMap) {
        val bytes = offlineMap.values.sumOf { it.sizeBytes }
        String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("profile_screen"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "Profile",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(16.dp))

                // User Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.card,
                    shadowElevation = if (colors.isDark) 0.dp else 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val previewPainter = if (LocalInspectionMode.current) {
                            painterResource(id = R.drawable.isai_restored_icon_1798353245788)
                        } else null
                        AsyncImage(
                            model = R.drawable.isai_restored_icon_1798353245788,
                            contentDescription = "Isai listener avatar",
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .border(2.dp, colors.accentPrimary, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Isai Listener",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Universal Multi-Language Hi-Res Audio",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Stats Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        value = "${likedSongs.size}",
                        label = "Liked",
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        value = "${customPlaylists.size}",
                        label = "Playlists",
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        value = "${offlineMap.size}",
                        label = "Offline · $offlineMb",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Theme Mode Switcher (Dark Mode & Premium Light Mode)
        item {
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeader(title = "Appearance", uppercase = true)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ThemeChoiceCard(
                    title = "Dark Mode",
                    icon = Icons.Rounded.DarkMode,
                    selected = themeMode == AppThemeMode.DARK,
                    onClick = { viewModel.setThemeMode(AppThemeMode.DARK) },
                    modifier = Modifier.weight(1f).testTag("theme_dark_btn")
                )
                ThemeChoiceCard(
                    title = "Light Mode",
                    icon = Icons.Rounded.LightMode,
                    selected = themeMode == AppThemeMode.LIGHT,
                    onClick = { viewModel.setThemeMode(AppThemeMode.LIGHT) },
                    modifier = Modifier.weight(1f).testTag("theme_light_btn")
                )
                ThemeChoiceCard(
                    title = "System",
                    icon = Icons.Rounded.PhoneAndroid,
                    selected = themeMode == AppThemeMode.SYSTEM,
                    onClick = { viewModel.setThemeMode(AppThemeMode.SYSTEM) },
                    modifier = Modifier.weight(1f).testTag("theme_system_btn")
                )
            }
        }

        // Audio & DSP Engine Card
        item {
            Spacer(modifier = Modifier.height(10.dp))
            SectionHeader(title = "Audio Engine", uppercase = true)
            Surface(
                onClick = { viewModel.setShowDspStudio(true) },
                shape = RoundedCornerShape(16.dp),
                color = colors.card,
                shadowElevation = if (colors.isDark) 0.dp else 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .border(
                        1.dp,
                        if (!dspState.masterBypass) colors.accentPrimary.copy(alpha = 0.6f) else colors.border,
                        RoundedCornerShape(16.dp)
                    )
                    .testTag("profile_open_dsp_btn")
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accentPrimary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Equalizer,
                            contentDescription = null,
                            tint = colors.accentPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SoundAlive+ C++ DSP Studio",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${currentOutput.route.displayName} · " +
                                if (dspState.masterBypass) "Bypassed" else "Active (${dspState.profileId})",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textMuted
                    )
                }
            }
        }

        // Music & Library Tools
        item {
            Spacer(modifier = Modifier.height(10.dp))
            SectionHeader(title = "Tools & Sync", uppercase = true)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProfileActionRow(
                    icon = Icons.Rounded.Explore,
                    title = "Explore Spotify Directory",
                    subtitle = "Browse curated Tamil, Malayalam, Telugu & English charts",
                    onClick = onOpenExploreDirectory
                )
                ProfileActionRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Smart Tamil Auto-Mix Builder",
                    subtitle = "Generate mixes by composer, mood & era",
                    onClick = { viewModel.setShowAutoMixModal(true) }
                )
                ProfileActionRow(
                    icon = Icons.Rounded.AddLink,
                    title = "Import Spotify Playlist Link",
                    subtitle = "Paste any open.spotify.com playlist URL",
                    onClick = { viewModel.setShowImportSpotifyModal(true) }
                )
                ProfileActionRow(
                    icon = Icons.Rounded.AudioFile,
                    title = "Import Local Audio Files",
                    subtitle = "Add MP3, FLAC, or M4A tracks from device storage",
                    onClick = onPickLocalAudioFiles
                )
                ProfileActionRow(
                    icon = Icons.Rounded.Refresh,
                    title = "Refresh Daily Tamil Mixes",
                    subtitle = "Update daily curated Kollywood playlists",
                    onClick = { viewModel.refreshFeed() }
                )
            }
        }
    }
}

@Composable
private fun StatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = IsaiTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.card,
        shadowElevation = if (colors.isDark) 0.dp else 3.dp,
        modifier = modifier.border(1.dp, colors.border, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = colors.accentPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ThemeChoiceCard(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = IsaiTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.accentPrimary.copy(alpha = 0.14f) else colors.card,
        shadowElevation = if (colors.isDark || selected) 0.dp else 3.dp,
        modifier = modifier
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.accentPrimary else colors.border,
                shape = RoundedCornerShape(14.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) colors.accentPrimary else colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) colors.accentPrimary else colors.textPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ProfileActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = IsaiTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = colors.card,
        shadowElevation = if (colors.isDark) 0.dp else 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textMuted
            )
        }
    }
}
