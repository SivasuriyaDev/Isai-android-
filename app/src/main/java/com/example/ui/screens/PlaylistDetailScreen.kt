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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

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
    val density = LocalDensity.current

    val topBarHeight = 60.dp
    val playBtnSize = 54.dp
    val statusBarHeightPx = WindowInsets.statusBars.getTop(density).toFloat()
    val topBarHeightPx = with(density) { topBarHeight.toPx() }
    val playBtnSizePx = with(density) { playBtnSize.toPx() }
    val stickyPlayTopPx = statusBarHeightPx + topBarHeightPx - (playBtnSizePx / 2f)
    val coverFadeEndPx = with(density) { 260.dp.toPx() }
    val collapseStartPx = with(density) { 220.dp.toPx() }
    val collapseEndPx = with(density) { 305.dp.toPx() }

    var rootWindowY by remember { mutableFloatStateOf(0f) }
    var heroPlaySlotY by remember(playlist.id) { mutableFloatStateOf(-1f) }

    LaunchedEffect(playlist.id) {
        listState.scrollToItem(0)
        heroPlaySlotY = -1f
    }

    val coverCollapse by remember(listState, coverFadeEndPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / coverFadeEndPx).coerceIn(0f, 1f)
        }
    }

    val headerProgress by remember(listState, collapseStartPx, collapseEndPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else {
                val offset = listState.firstVisibleItemScrollOffset.toFloat()
                ((offset - collapseStartPx) / (collapseEndPx - collapseStartPx)).coerceIn(0f, 1f)
            }
        }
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
    val stickyTopColor = remember(accent) {
        lerp(ObsidianBackground, accent, 0.56f)
    }
    val stickyBottomColor = remember(accent) {
        lerp(ObsidianBackground, accent, 0.30f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .onGloballyPositioned { coords ->
                rootWindowY = coords.positionInRoot().y
            }
            .testTag("playlist_detail_screen")
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomContentPadding)
        ) {
            item(key = "hero_header") {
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
                        .padding(horizontal = 16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                    ) {
                        // Reserves exact space for the pinned top bar (Back arrow / collapsed header)
                        Spacer(modifier = Modifier.height(topBarHeight))

                        // Centered Square Album Art with smooth scroll scale & fade
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val scale = 1f - (coverCollapse * 0.3f)
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = (1f - coverCollapse * 1.25f).coerceIn(0f, 1f)
                                    translationY = coverCollapse * 48f
                                },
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
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                lineHeight = 29.sp,
                                letterSpacing = (-0.5).sp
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
                        // Right: [Shuffle w/ green dot] [Placeholder slot for floating Play circle]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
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

                                // Anchor slot measured so the single floating green Play button rides up & pins cleanly
                                Spacer(
                                    modifier = Modifier
                                        .size(playBtnSize)
                                        .onGloballyPositioned { coords ->
                                            heroPlaySlotY = coords.positionInRoot().y - rootWindowY
                                        }
                                )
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

                        Spacer(modifier = Modifier.height(10.dp))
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
                    isLiked = likedIds.contains(song.id),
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

        // Sticky Spotify-style Collapsing Top Header Bar (gradient extends all the way behind status bar)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .zIndex(2f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                stickyTopColor.copy(alpha = headerProgress),
                                stickyBottomColor.copy(alpha = headerProgress)
                            )
                        )
                    )
                    .statusBarsPadding()
                    .height(topBarHeight)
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
                        tint = TextPrimary
                    )
                }

                // Collapsed centered playlist title fading smoothly into the sticky bar
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(start = 56.dp, end = 82.dp)
                        .graphicsLayer {
                            alpha = headerProgress
                            translationY = (1f - headerProgress) * 18f
                        }
                )

                // Subtle loading badge visible only when top bar is still expanded
                if (isLoading) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 16.dp)
                            .graphicsLayer {
                                alpha = (1f - headerProgress * 2.5f).coerceIn(0f, 1f)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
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

            // Soft bottom fade under the sticky header as tracks scroll beneath it
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = headerProgress * 0.45f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        // Single floating Play/Pause button: rides up with the hero controls row, then pins cleanly on the sticky bar edge
        val isHeroComposed = listState.firstVisibleItemIndex == 0
        val playBtnTargetY = if (isHeroComposed && heroPlaySlotY > 0f) {
            heroPlaySlotY.coerceAtLeast(stickyPlayTopPx)
        } else {
            stickyPlayTopPx
        }
        val showFloatingPlay = !isHeroComposed || heroPlaySlotY > 0f || headerProgress > 0.3f

        if (showFloatingPlay) {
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
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 16.dp)
                    .zIndex(4f)
                    .offset { IntOffset(0, playBtnTargetY.roundToInt()) }
                    .size(playBtnSize)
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
}
