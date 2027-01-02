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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.ArrowCircleDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.TamilMatching
import com.example.model.PlayingPlaylistContext
import com.example.model.Playlist
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.TrackRow
import com.example.ui.theme.IsaiTheme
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
    val colors = IsaiTheme.colors
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val likedSongs by viewModel.likedSongs.collectAsStateWithLifecycle()
    val customPlaylists by viewModel.customPlaylists.collectAsStateWithLifecycle()
    val offlineMap by viewModel.offlineTracksMap.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeSongDownloads.collectAsStateWithLifecycle()
    val dlProgress by viewModel.playlistDownloadProgress.collectAsStateWithLifecycle()
    val resolvedArtworkMap by viewModel.resolvedArtworkMap.collectAsStateWithLifecycle()
    val resolvedReadyKeys by viewModel.resolvedReadyKeys.collectAsStateWithLifecycle()
    val likedIds = remember(likedSongs) { likedSongs.map { it.id }.toSet() }

    var showFilter by remember(playlist.id) { mutableStateOf(false) }
    var filterText by remember(playlist.id) { mutableStateOf("") }
    var overflowExpanded by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    LaunchedEffect(playlist.id) {
        listState.scrollToItem(0)
    }

    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 120 }
    }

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
            playlist.id.startsWith("ytm-imp-") ||
            playlist.id.startsWith("ytm-mix-") ||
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("playlist_detail_screen")
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomContentPadding)
        ) {
            item(key = "hero_header") {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        accent.copy(alpha = if (colors.isDark) 0.28f else 0.14f),
                                        colors.background
                                    )
                                )
                            )
                            .statusBarsPadding()
                            .padding(top = 56.dp, start = 16.dp, end = 16.dp)
                    ) {
                        // Split Hero Header: Cover Art Left + Title/Meta/Follow+Download Right
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CoverArt(
                                url = playlist.coverUrl,
                                title = playlist.name,
                                modifier = Modifier
                                    .size(104.dp)
                                    .shadow(if (colors.isDark) 14.dp else 8.dp, RoundedCornerShape(14.dp)),
                                shape = RoundedCornerShape(14.dp),
                                accentColor = playlist.accentColor
                            )

                            Spacer(modifier = Modifier.width(16.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeight = 24.sp
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val curator = when {
                                    playlist.id == "liked-songs" -> "You"
                                    playlist.isSpotifyMatched -> "Spotify"
                                    else -> "Isai"
                                }
                                Text(
                                    text = "Curated by $curator · ${playlist.songs.size} Tracks · ${
                                        TamilMatching.formatTotalPlaylistDuration(playlist.songs)
                                    }",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = colors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (playlist.id != "liked-songs") {
                                        Surface(
                                            onClick = { viewModel.toggleSavePlaylist(playlist) },
                                            shape = CircleShape,
                                            color = if (isSaved) colors.accentPrimary.copy(alpha = 0.16f) else colors.card,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .border(
                                                    1.dp,
                                                    if (isSaved) colors.accentPrimary else colors.border,
                                                    CircleShape
                                                )
                                                .testTag("playlist_save_btn")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (isSaved) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = colors.accentPrimary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                                Text(
                                                    text = if (isSaved) "Following" else "Follow",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = if (isSaved) colors.accentPrimary else colors.textPrimary
                                                )
                                            }
                                        }
                                    }

                                    IconButton(
                                        onClick = { viewModel.downloadPlaylistOffline(playlist) },
                                        modifier = Modifier.testTag("playlist_download_all_btn")
                                    ) {
                                        if (isDownloadingThis) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                strokeWidth = 2.dp,
                                                color = colors.accentPrimary
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (allDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.ArrowCircleDown,
                                                contentDescription = if (allDownloaded) "Playlist saved offline" else "Download playlist offline",
                                                tint = if (allDownloaded) colors.accentPrimary else colors.textSecondary,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // Action Controls Row: [▶ PLAY] [Shuffle] [+] ... [Floating Shuffle FAB on right]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // PLAY Pill Button
                                Surface(
                                    onClick = {
                                        if (isThisPlaylistActive) {
                                            viewModel.playback.togglePlayPause()
                                        } else {
                                            viewModel.playPlaylist(playlist, shuffle = playback.shuffleEnabled)
                                        }
                                    },
                                    shape = CircleShape,
                                    color = colors.accentPlayPill,
                                    shadowElevation = 6.dp,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("playlist_play_all_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isThisPlaylistPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = colors.onAccentPlayPill,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = if (isThisPlaylistPlaying) "PAUSE" else "PLAY",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 0.8.sp
                                            ),
                                            color = colors.onAccentPlayPill
                                        )
                                    }
                                }

                                // Circular Shuffle Button
                                Surface(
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
                                    shape = CircleShape,
                                    color = if (playback.shuffleEnabled) colors.accentPrimary.copy(alpha = 0.16f) else colors.card,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(40.dp)
                                        .border(
                                            1.dp,
                                            if (playback.shuffleEnabled) colors.accentPrimary else colors.border,
                                            CircleShape
                                        )
                                        .testTag("playlist_shuffle_btn")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Shuffle,
                                            contentDescription = "Shuffle playlist",
                                            tint = if (playback.shuffleEnabled) colors.accentPrimary else colors.textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                // Circular + / More Options Button
                                Box {
                                    Surface(
                                        onClick = { overflowExpanded = true },
                                        shape = CircleShape,
                                        color = colors.card,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(40.dp)
                                            .border(1.dp, colors.border, CircleShape)
                                            .testTag("playlist_more_btn")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = "More playlist options",
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    DropdownMenu(
                                        expanded = overflowExpanded,
                                        onDismissRequest = { overflowExpanded = false },
                                        modifier = Modifier.background(colors.card)
                                    ) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (showFilter) "Hide track filter" else "Find in playlist",
                                                    color = colors.textPrimary
                                                )
                                            },
                                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.textSecondary) },
                                            onClick = {
                                                overflowExpanded = false
                                                showFilter = !showFilter
                                                if (!showFilter) filterText = ""
                                            }
                                        )
                                        if (playlist.isSpotifyMatched || playlist.isYouTubeMusic) {
                                            DropdownMenuItem(
                                                text = { Text("Re-sync playlist links", color = colors.textPrimary) },
                                                leadingIcon = { Icon(Icons.Rounded.Refresh, null, tint = colors.accentPrimary) },
                                                onClick = {
                                                    overflowExpanded = false
                                                    viewModel.resyncPlaylist(playlist)
                                                }
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text("Export .m3u Playlist", color = colors.textPrimary) },
                                            leadingIcon = { Icon(Icons.Rounded.FileDownload, null, tint = colors.accentPrimary) },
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
                                                        color = colors.textPrimary
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        if (isSaved) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                                        null,
                                                        tint = if (isSaved) colors.accentPrimary else colors.textSecondary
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
                                                text = { Text("Delete Playlist", color = colors.danger) },
                                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = colors.danger) },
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

                            // Floating Circular Shuffle/Play FAB overlapping divider like Screen 4
                            Surface(
                                onClick = {
                                    if (!playback.shuffleEnabled) {
                                        viewModel.playback.toggleShuffle()
                                    }
                                    viewModel.playPlaylist(playlist, shuffle = true)
                                },
                                shape = CircleShape,
                                color = colors.accentFab,
                                shadowElevation = 10.dp,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("playlist_floating_shuffle_fab")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = "Shuffle play all",
                                        tint = colors.onAccentFab,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        // Offline Download Progress Banner
                        dlProgress?.takeIf { it.playlistId == playlist.id }?.let { prog ->
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.card,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Saving offline (${prog.completed + 1}/${prog.total}): ${prog.currentTitle}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.accentPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { (prog.completed.toFloat() / prog.total.coerceAtLeast(1)).coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp),
                                        color = colors.accentPrimary,
                                        trackColor = colors.border
                                    )
                                }
                            }
                        }

                        // Collapsible Find in Playlist search bar
                        AnimatedVisibility(visible = showFilter || filterText.isNotEmpty()) {
                            Column {
                                Spacer(modifier = Modifier.height(12.dp))
                                TextField(
                                    value = filterText,
                                    onValueChange = { filterText = it },
                                    placeholder = {
                                        Text(
                                            text = "Find in playlist",
                                            color = colors.textSecondary,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textSecondary)
                                    },
                                    trailingIcon = {
                                        if (filterText.isNotEmpty()) {
                                            IconButton(onClick = { filterText = "" }) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Clear filter", tint = colors.textSecondary)
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = colors.inputSurface,
                                        unfocusedContainerColor = colors.inputSurface,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                        focusedTextColor = colors.textPrimary,
                                        unfocusedTextColor = colors.textPrimary,
                                        cursorColor = colors.accentPrimary
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = colors.border)
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }

            if (isLoading && filteredSongs.isEmpty()) {
                item(key = "loading_state") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = colors.accentPrimary,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = if (playlist.isSpotifyMatched) "Loading Spotify playlist tracks..." else "Loading playlist tracks...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            itemsIndexed(filteredSongs, key = { idx, s -> "${s.id}_$idx" }) { idx, song ->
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
                    isLiked = likedIds.contains(song.id),
                    isOffline = offlineMap.containsKey(offlineKey),
                    isDownloading = activeDownloads.contains(song.id),
                    indexNumber = idx + 1,
                    showInlineLike = false,
                    showDuration = true,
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

        // Top Bar: Back + "PLAYLIST" (crossfades to title on scroll)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .zIndex(2f)
                .background(if (isScrolled) colors.surface.copy(alpha = 0.96f) else Color.Transparent)
                .statusBarsPadding()
                .height(56.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 4.dp)
                    .testTag("playlist_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary
                )
            }

            Text(
                text = if (isScrolled) playlist.name else "PLAYLIST",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = if (isScrolled) 16.sp else 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = if (isScrolled) (-0.2).sp else 1.5.sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 56.dp)
            )

            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 16.dp)
                        .size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.accentPrimary
                )
            }
        }
    }
}
