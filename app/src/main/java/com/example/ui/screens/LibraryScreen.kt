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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.TamilCatalogData
import com.example.model.PlayingPlaylistContext
import com.example.model.Playlist
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.FilterChipBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.TrackRow
import com.example.ui.theme.IsaiTheme
import java.util.Locale

@Composable
fun LibraryScreen(
    viewModel: MainViewModel,
    bottomContentPadding: Dp,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenLikedPlaylist: () -> Unit,
    onPickLocalAudioFiles: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onExportM3U: (Playlist) -> Unit,
    onSaveAllOfflineLocal: () -> Unit
) {
    val colors = IsaiTheme.colors
    val customPlaylists by viewModel.customPlaylists.collectAsStateWithLifecycle()
    val autoPlaylists by viewModel.autoPlaylists.collectAsStateWithLifecycle()
    val likedSongs by viewModel.likedSongs.collectAsStateWithLifecycle()
    val recentSongs by viewModel.recentSongs.collectAsStateWithLifecycle()
    val offlineMap by viewModel.offlineTracksMap.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeSongDownloads.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val isExportingAll by viewModel.isExportingAllOffline.collectAsStateWithLifecycle()
    val exportStatus by viewModel.offlineExportStatus.collectAsStateWithLifecycle()
    val likedIds = remember(likedSongs) { likedSongs.map { it.id }.toSet() }

    var selectedFilter by remember { mutableStateOf("all") }
    var showClearOfflineConfirm by remember { mutableStateOf(false) }

    val offlineSongs = remember(offlineMap) {
        offlineMap.values.map { it.toSong() }
    }
    val offlinePlaylists = remember(offlineMap, customPlaylists, autoPlaylists) {
        val grouped = offlineMap.values.filter { !it.playlistId.isNullOrBlank() }
            .groupBy { it.playlistId!! }
        grouped.map { (pid, entities) ->
            val knownPl = (customPlaylists + autoPlaylists).firstOrNull { it.id == pid }
            val dirItem = TamilCatalogData.SPOTIFY_DIRECTORY.firstOrNull { it.id == pid }
            val ytDirItem = viewModel.repository.youtubeDirectoryItems.firstOrNull { it.id == pid }
            val songs = entities.map { it.toSong() }
            val sizeBytes = entities.sumOf { it.sizeBytes }
            val mbLabel = String.format(Locale.US, "%.1f MB", sizeBytes / (1024.0 * 1024.0))
            Playlist(
                id = pid,
                name = knownPl?.name ?: dirItem?.name ?: ytDirItem?.name ?: entities.first().album.ifBlank { "Offline Playlist" },
                description = "",
                coverUrl = knownPl?.coverUrl ?: dirItem?.coverUrl ?: ytDirItem?.coverUrl ?: entities.firstOrNull()?.imageUrl,
                accentColor = knownPl?.accentColor ?: dirItem?.accentColor ?: ytDirItem?.accentColor ?: 0xFF1EE3C3L,
                isAuto = knownPl?.isAuto ?: false,
                isSpotifyMatched = dirItem != null || knownPl?.isSpotifyMatched == true,
                isYouTubeMusic = ytDirItem != null || knownPl?.isYouTubeMusic == true,
                spotifyPlaylistId = knownPl?.spotifyPlaylistId ?: dirItem?.spotifyPlaylistId,
                youtubePlaylistId = knownPl?.youtubePlaylistId ?: ytDirItem?.youtubePlaylistId,
                sourceNote = mbLabel,
                songs = songs
            )
        }
    }
    val totalOfflineMb = remember(offlineMap) {
        val bytes = offlineMap.values.sumOf { it.sizeBytes }
        String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("library_screen"),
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
                    text = "Your Library",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.setShowCreatePlaylistModal(true) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentPlayPill,
                            contentColor = colors.onAccentPlayPill
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lib_create_playlist_btn")
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Playlist", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { viewModel.setShowAutoMixModal(true) },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lib_create_automix_btn")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(17.dp), tint = colors.accentPrimary)
                        Spacer(Modifier.width(4.dp))
                        Text("Auto-Mix", color = colors.textPrimary, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onPickLocalAudioFiles,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lib_import_local_btn")
                    ) {
                        Icon(Icons.Rounded.AudioFile, null, modifier = Modifier.size(17.dp), tint = colors.textSecondary)
                        Spacer(Modifier.width(4.dp))
                        Text("MP3", color = colors.textPrimary, maxLines = 1)
                    }
                }
            }
        }

        item {
            FilterChipBar(
                items = listOf(
                    "all" to "All",
                    "custom" to "My Playlists (${customPlaylists.size})",
                    "offline" to "Offline (${offlineSongs.size})",
                    "recent" to "Recent (${recentSongs.size})"
                ),
                selectedId = selectedFilter,
                onSelect = { selectedFilter = it },
                modifier = Modifier.padding(vertical = 6.dp)
            )
        }

        if (selectedFilter == "all" || selectedFilter == "custom") {
            item {
                Surface(
                    onClick = onOpenLikedPlaylist,
                    shape = RoundedCornerShape(14.dp),
                    color = colors.card,
                    shadowElevation = if (colors.isDark) 0.dp else 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                        .testTag("lib_liked_songs_card")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(listOf(colors.accentSecondary, colors.accentPrimary))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Favorite, null, tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Liked Songs", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text(
                                "${likedSongs.size} liked tracks",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            if (customPlaylists.isNotEmpty()) {
                item { SectionHeader(title = "Created & Imported Playlists", uppercase = true) }
                items(customPlaylists, key = { it.id }) { pl ->
                    LibraryPlaylistRow(
                        playlist = pl,
                        onClick = { onOpenPlaylist(pl) },
                        onDelete = { viewModel.deleteCustomPlaylist(pl.id) }
                    )
                }
            }

            if (selectedFilter == "all") {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    SectionHeader(title = "Auto-Curated Tamil Mixes", uppercase = true)
                }
                items(autoPlaylists, key = { it.id }) { pl ->
                    LibraryPlaylistRow(
                        playlist = pl,
                        onClick = { onOpenPlaylist(pl) },
                        onDelete = null
                    )
                }
            }
        }

        if (selectedFilter == "offline") {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.card,
                    shadowElevation = if (colors.isDark) 0.dp else 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.CloudDone, null, tint = colors.accentPrimary, modifier = Modifier.size(24.dp))
                                Column {
                                    Text(
                                        "${offlineSongs.size} Offline Tracks",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        "$totalOfflineMb used",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            if (offlineSongs.isNotEmpty()) {
                                TextButton(
                                    onClick = { showClearOfflineConfirm = true },
                                    enabled = !isExportingAll
                                ) {
                                    Text("Clear All", color = colors.danger)
                                }
                            }
                        }
                        if (offlineSongs.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onSaveAllOfflineLocal,
                                enabled = !isExportingAll,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accentPlayPill,
                                    contentColor = colors.onAccentPlayPill,
                                    disabledContainerColor = colors.accentPlayPill.copy(alpha = 0.5f),
                                    disabledContentColor = colors.onAccentPlayPill.copy(alpha = 0.8f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("offline_save_all_local_btn")
                            ) {
                                if (isExportingAll) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = colors.onAccentPlayPill,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = exportStatus ?: "Saving all playlists...",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.FileDownload,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Save All Playlists to Local",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (offlineSongs.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "No offline downloads yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                }
            } else {
                if (offlinePlaylists.isNotEmpty()) {
                    item { SectionHeader(title = "Offline Playlists (${offlinePlaylists.size})", uppercase = true) }
                    items(offlinePlaylists, key = { "offpl_${it.id}" }) { pl ->
                        OfflinePlaylistRow(
                            playlist = pl,
                            onClick = { onOpenPlaylist(pl) },
                            onSaveLocalFile = { onExportM3U(pl) },
                            onDelete = { viewModel.deleteOfflinePlaylist(pl.id, pl.name) }
                        )
                    }
                }

                if (offlineSongs.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        SectionHeader(title = "Offline Tracks (${offlineSongs.size})", uppercase = true)
                    }
                    items(offlineSongs, key = { "off_${it.id}" }) { song ->
                        TrackRow(
                            song = song,
                            isCurrent = playback.currentSong?.id == song.id,
                            isPlaying = playback.isPlaying && playback.currentSong?.id == song.id,
                            isLiked = likedIds.contains(song.id),
                            isOffline = true,
                            isDownloading = activeDownloads.contains(song.id),
                            showDuration = true,
                            onClick = {
                                viewModel.playSong(song, offlineSongs, PlayingPlaylistContext("offline", "Offline Downloads"))
                            },
                            onToggleLike = { viewModel.toggleLike(song) },
                            onDownloadClick = { viewModel.downloadSong(song) },
                            onAddToPlaylist = { viewModel.setSongForPlaylistModal(song) },
                            onAddToQueue = { viewModel.playback.addToQueue(song) },
                            onOpenArtist = onOpenArtist,
                            onOpenDsp = { viewModel.setShowDspStudio(true) },
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }

        if (selectedFilter == "recent") {
            if (recentSongs.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No recently played tracks yet", color = colors.textMuted)
                    }
                }
            } else {
                items(recentSongs, key = { "rec_${it.id}" }) { song ->
                    val offlineKey = viewModel.repository.offlineManager.buildTrackKey(song)
                    TrackRow(
                        song = song,
                        isCurrent = playback.currentSong?.id == song.id,
                        isPlaying = playback.isPlaying && playback.currentSong?.id == song.id,
                        isLiked = likedIds.contains(song.id),
                        isOffline = offlineMap.containsKey(offlineKey),
                        isDownloading = activeDownloads.contains(song.id),
                        showDuration = true,
                        onClick = {
                            viewModel.playSong(song, recentSongs, PlayingPlaylistContext("recent", "Recently Played"))
                        },
                        onToggleLike = { viewModel.toggleLike(song) },
                        onDownloadClick = { viewModel.downloadSong(song) },
                        onAddToPlaylist = { viewModel.setSongForPlaylistModal(song) },
                        onAddToQueue = { viewModel.playback.addToQueue(song) },
                        onOpenArtist = onOpenArtist,
                        onOpenDsp = { viewModel.setShowDspStudio(true) },
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }

    if (showClearOfflineConfirm) {
        AlertDialog(
            onDismissRequest = { showClearOfflineConfirm = false },
            containerColor = colors.card,
            title = { Text("Clear Offline Downloads?", color = colors.textPrimary) },
            text = { Text("This will delete all $totalOfflineMb of cached offline tracks from this device.", color = colors.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    showClearOfflineConfirm = false
                    viewModel.clearAllOfflineDownloads()
                }) {
                    Text("Delete All", color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearOfflineConfirm = false }) {
                    Text("Cancel", color = colors.textPrimary)
                }
            }
        )
    }
}

@Composable
private fun LibraryPlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val colors = IsaiTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoverArt(
            url = playlist.coverUrl,
            title = playlist.name,
            modifier = Modifier.size(56.dp),
            shape = RoundedCornerShape(10.dp),
            accentColor = playlist.accentColor
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val typeLabel = when {
                playlist.isAuto -> "Smart Auto-Mix"
                playlist.isYouTubeMusic && !playlist.language.isNullOrBlank() -> "${playlist.language} · Global Mix"
                playlist.isYouTubeMusic -> "Global Mix"
                playlist.isSpotifyMatched && !playlist.language.isNullOrBlank() -> "${playlist.language} · Spotify"
                !playlist.language.isNullOrBlank() -> playlist.language
                playlist.isSpotifyMatched -> "Spotify"
                else -> "Playlist"
            }
            Text(
                text = "${playlist.songs.size} tracks · $typeLabel",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete playlist", tint = colors.textMuted)
            }
        }
    }
}

@Composable
private fun OfflinePlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
    onSaveLocalFile: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = IsaiTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
            .testTag("offline_playlist_row_${playlist.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoverArt(
            url = playlist.coverUrl,
            title = playlist.name,
            modifier = Modifier.size(56.dp),
            shape = RoundedCornerShape(10.dp),
            accentColor = playlist.accentColor
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val sizeSuffix = playlist.sourceNote?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
            Text(
                text = "${playlist.songs.size} tracks$sizeSuffix",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onSaveLocalFile,
            modifier = Modifier.testTag("offline_save_file_${playlist.id}")
        ) {
            Icon(
                imageVector = Icons.Rounded.FileDownload,
                contentDescription = "Save playlist file locally",
                tint = colors.accentPrimary
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("offline_delete_pl_${playlist.id}")
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Remove offline playlist",
                tint = colors.textMuted
            )
        }
    }
}
