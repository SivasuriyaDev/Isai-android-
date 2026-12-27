package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.ArrowCircleDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TamilMatching
import com.example.model.PlayingPlaylistContext
import com.example.model.Playlist
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.TrackRow
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    isLoading: Boolean,
    viewModel: MainViewModel,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onExportM3U: (Playlist) -> Unit
) {
    val playback by viewModel.playbackState.collectAsState()
    val likedSongs by viewModel.likedSongs.collectAsState()
    val customPlaylists by viewModel.customPlaylists.collectAsState()
    val offlineMap by viewModel.offlineTracksMap.collectAsState()
    val activeDownloads by viewModel.activeSongDownloads.collectAsState()
    val dlProgress by viewModel.playlistDownloadProgress.collectAsState()
    val resolvedArtworkMap by viewModel.resolvedArtworkMap.collectAsState()
    val resolvedReadyKeys by viewModel.resolvedReadyKeys.collectAsState()

    var showFilter by remember(playlist.id) { mutableStateOf(false) }
    var filterText by remember(playlist.id) { mutableStateOf("") }
    var overflowExpanded by remember { mutableStateOf(false) }

    val filteredSongs = remember(playlist.songs, filterText) {
        if (filterText.isBlank()) playlist.songs
        else {
            val q = filterText.trim().lowercase(Locale.US)
            playlist.songs.filter {
                "${it.title} ${it.artist} ${it.album} ${it.composer}".lowercase(Locale.US).contains(q)
            }
        }
    }

    val isSaved = remember(playlist, customPlaylists) {
        viewModel.isPlaylistSaved(playlist, customPlaylists)
    }
    val isDeletable = remember(playlist.id) {
        playlist.id.startsWith("custom-") ||
            playlist.id.startsWith("sp-imp-") ||
            playlist.id.startsWith("auto-custom-") ||
            playlist.id.startsWith("saved-")
    }
    val allDownloaded = remember(playlist.songs, offlineMap) {
        playlist.songs.isNotEmpty() && playlist.songs.all { s ->
            offlineMap.containsKey(viewModel.repository.offlineManager.buildTrackKey(s))
        }
    }
    val isDownloadingThis = dlProgress?.playlistId == playlist.id
    val isThisPlaylistActive = playback.playingPlaylist?.id == playlist.id && playback.currentSong != null
    val isThisPlaylistPlaying = isThisPlaylistActive && playback.isPlaying
    val accent = Color(playlist.accentColor)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .testTag("playlist_detail_screen"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.56f),
                                accent.copy(alpha = 0.24f),
                                ObsidianElevated,
                                ObsidianBackground
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Top bar (Back arrow + subtle live sync badge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("playlist_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = TextPrimary
                            )
                        }
                        if (isLoading) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = EmeraldBright
                                )
                                Text(
                                    text = "Syncing...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Centered Square Album Art matching Spotify mobile hero
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CoverArt(
                            url = playlist.coverUrl,
                            title = playlist.name,
                            modifier = Modifier
                                .size(224.dp)
                                .shadow(22.dp, RoundedCornerShape(8.dp)),
                            shape = RoundedCornerShape(8.dp),
                            accentColor = playlist.accentColor
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Bold Playlist Title
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 28.sp
                        ),
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Row 1: Curator Avatar + Bold Curator Label
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CoverArt(
                            url = playlist.coverUrl,
                            title = playlist.name,
                            modifier = Modifier.size(22.dp),
                            shape = CircleShape,
                            accentColor = playlist.accentColor
                        )
                        Text(
                            text = when {
                                playlist.id == "liked-songs" -> "You"
                                playlist.isSpotifyMatched -> "Spotify"
                                else -> "Isai"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            ),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Row 2: Globe + Track count & total duration
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        val readyCount = remember(playlist.songs, resolvedReadyKeys, offlineMap) {
                            playlist.songs.count { s ->
                                val k = viewModel.repository.offlineManager.buildTrackKey(s)
                                k in resolvedReadyKeys || offlineMap.containsKey(k) || s.streamUrl.isNotBlank()
                            }
                        }
                        val metaLabel = if (playlist.songs.isNotEmpty() && readyCount > 0) {
                            "${playlist.songs.size} songs · ${TamilMatching.formatTotalPlaylistDuration(playlist.songs)} · $readyCount ready"
                        } else {
                            "${playlist.songs.size} songs · ${TamilMatching.formatTotalPlaylistDuration(playlist.songs)}"
                        }
                        Text(
                            text = metaLabel,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Spotify Action Row:
                    // Left: [Mini Art Badge] [+] [Download] [More]
                    // Right: [Shuffle w/ green dot] [Big Green Play/Pause Circle]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            // Mini framed art badge (decorative canvas preview matching Spotify)
                            Box(
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(width = 30.dp, height = 40.dp)
                                    .border(1.5.dp, TextSecondary.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
                                    .padding(2.dp)
                            ) {
                            val firstBadgeArt = remember(playlist.songs, playlist.coverUrl, resolvedArtworkMap, offlineMap) {
                                val first = playlist.songs.firstOrNull()
                                if (first == null) playlist.coverUrl
                                else {
                                    val key = viewModel.repository.offlineManager.buildTrackKey(first)
                                    val candidate = resolvedArtworkMap[key] ?: offlineMap[key]?.imageUrl
                                    TamilMatching.preferTrackArtwork(first.imageUrl, candidate, playlist.coverUrl)
                                        .ifBlank { playlist.coverUrl }
                                }
                            }
                            CoverArt(
                                url = firstBadgeArt,
                                title = playlist.name,
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(4.dp),
                                accentColor = playlist.accentColor
                            )
                            }

                            if (playlist.id != "liked-songs") {
                                IconButton(
                                    onClick = { viewModel.toggleSavePlaylist(playlist) },
                                    modifier = Modifier.testTag("playlist_save_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isSaved) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                        contentDescription = if (isSaved) "Remove from library" else "Add to library",
                                        tint = if (isSaved) EmeraldPrimary else TextSecondary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { viewModel.downloadPlaylistOffline(playlist) },
                                modifier = Modifier.testTag("playlist_download_all_btn")
                            ) {
                                if (isDownloadingThis) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp,
                                        color = EmeraldPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (allDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.ArrowCircleDown,
                                        contentDescription = if (allDownloaded) "Playlist saved offline" else "Download playlist offline",
                                        tint = if (allDownloaded) EmeraldPrimary else TextSecondary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }

                            Box {
                                IconButton(
                                    onClick = { overflowExpanded = true },
                                    modifier = Modifier.testTag("playlist_more_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "More playlist options",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = overflowExpanded,
                                    onDismissRequest = { overflowExpanded = false },
                                    modifier = Modifier.background(ObsidianCard)
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (showFilter) "Hide track filter" else "Find in playlist",
                                                color = TextPrimary
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = TextSecondary) },
                                        onClick = {
                                            overflowExpanded = false
                                            showFilter = !showFilter
                                            if (!showFilter) filterText = ""
                                        }
                                    )
                                    if (playlist.isSpotifyMatched) {
                                        DropdownMenuItem(
                                            text = { Text("Re-sync playlist links", color = TextPrimary) },
                                            leadingIcon = { Icon(Icons.Rounded.Refresh, null, tint = EmeraldPrimary) },
                                            onClick = {
                                                overflowExpanded = false
                                                viewModel.resyncPlaylist(playlist)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Export .m3u Playlist", color = TextPrimary) },
                                        leadingIcon = { Icon(Icons.Rounded.FileDownload, null, tint = EmeraldPrimary) },
                                        onClick = {
                                            overflowExpanded = false
                                            onExportM3U(playlist)
                                        }
                                    )
                                    if (playlist.id != "liked-songs") {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (isSaved) "Remove from Library" else "Save to Library",
                                                    color = TextPrimary
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    if (isSaved) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                                    null,
                                                    tint = if (isSaved) EmeraldPrimary else TextSecondary
                                                )
                                            },
                                            onClick = {
                                                overflowExpanded = false
                                                viewModel.toggleSavePlaylist(playlist)
                                            }
                                        )
                                    }
                                    if (isDeletable) {
                                        DropdownMenuItem(
                                            text = { Text("Delete Playlist", color = CrimsonError) },
                                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = CrimsonError) },
                                            onClick = {
                                                overflowExpanded = false
                                                viewModel.deleteCustomPlaylist(playlist.id)
                                                onBack()
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (isThisPlaylistActive) {
                                        viewModel.playback.toggleShuffle()
                                    } else {
                                        if (!playback.shuffleEnabled) {
                                            viewModel.playback.toggleShuffle()
                                        }
                                        viewModel.playPlaylist(playlist, shuffle = true)
                                    }
                                },
                                modifier = Modifier.testTag("playlist_shuffle_btn")
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = "Shuffle playlist",
                                        tint = if (playback.shuffleEnabled) EmeraldPrimary else TextSecondary,
                                        modifier = Modifier.size(25.dp)
                                    )
                                    if (playback.shuffleEnabled) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(EmeraldPrimary)
                                        )
                                    }
                                }
                            }

                            Surface(
                                onClick = {
                                    if (isThisPlaylistActive) {
                                        viewModel.playback.togglePlayPause()
                                    } else {
                                        viewModel.playPlaylist(playlist, shuffle = playback.shuffleEnabled)
                                    }
                                },
                                shape = CircleShape,
                                color = EmeraldPrimary,
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .size(54.dp)
                                    .testTag("playlist_play_all_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isThisPlaylistPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isThisPlaylistPlaying) "Pause playlist" else "Play playlist",
                                        tint = Color.Black,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Offline Download Progress Banner
                    dlProgress?.takeIf { it.playlistId == playlist.id }?.let { prog ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ObsidianCard,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Saving offline (${prog.completed + 1}/${prog.total}): ${prog.currentTitle}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldBright,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { (prog.completed.toFloat() / prog.total.coerceAtLeast(1)).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp),
                                    color = EmeraldPrimary,
                                    trackColor = ObsidianBorder
                                )
                            }
                        }
                    }

                    // Collapsible Find in Playlist search bar
                    AnimatedVisibility(visible = showFilter || filterText.isNotEmpty()) {
                        Column {
                            Spacer(modifier = Modifier.height(10.dp))
                            TextField(
                                value = filterText,
                                onValueChange = { filterText = it },
                                placeholder = {
                                    Text(
                                        text = "Find in playlist",
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary)
                                },
                                trailingIcon = {
                                    if (filterText.isNotEmpty()) {
                                        IconButton(onClick = { filterText = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear filter", tint = TextSecondary)
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = ObsidianCard,
                                    unfocusedContainerColor = ObsidianCard,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    cursorColor = EmeraldPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        if (isLoading && filteredSongs.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = EmeraldPrimary,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = "Loading Spotify playlist tracks...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        itemsIndexed(filteredSongs, key = { idx, s -> "${s.id}_$idx" }) { _, song ->
            val offlineKey = viewModel.repository.offlineManager.buildTrackKey(song)
            val resolvedArt = resolvedArtworkMap[offlineKey]
                ?.takeIf { it.isNotBlank() && !TamilMatching.isGenericArtwork(it) && it != playlist.coverUrl }
                ?: offlineMap[offlineKey]?.imageUrl
            val isReadyLink = offlineKey in resolvedReadyKeys
            val displaySong = remember(song, resolvedArt, isReadyLink, playlist.coverUrl) {
                val cachedSong = viewModel.repository.applySavedCache(song, playlist.coverUrl)
                val preferred = TamilMatching.preferTrackArtwork(cachedSong.imageUrl, resolvedArt, playlist.coverUrl)
                if (preferred != cachedSong.imageUrl) cachedSong.copy(imageUrl = preferred) else cachedSong
            }
            TrackRow(
                song = displaySong,
                isCurrent = playback.currentSong?.id == song.id,
                isPlaying = playback.isPlaying && playback.currentSong?.id == song.id,
                isLiked = likedSongs.any { it.id == song.id },
                isOffline = offlineMap.containsKey(offlineKey),
                isDownloading = activeDownloads.contains(song.id),
                indexNumber = null,
                showInlineLike = false,
                showDuration = false,
                onClick = {
                    viewModel.playSong(displaySong, playlist.songs, PlayingPlaylistContext(playlist.id, playlist.name))
                },
                onToggleLike = { viewModel.toggleLike(displaySong) },
                onDownloadClick = { viewModel.downloadSong(displaySong) },
                onAddToPlaylist = { viewModel.setSongForPlaylistModal(displaySong) },
                onAddToQueue = {
                    viewModel.playback.addToQueue(displaySong)
                    viewModel.notify("Added \"${displaySong.title}\" to Up Next")
                },
                onOpenArtist = onOpenArtist,
                onOpenDsp = { viewModel.setShowDspStudio(true) }
            )
        }
    }
}
