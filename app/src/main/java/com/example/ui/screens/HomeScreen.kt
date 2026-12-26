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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.TamilCatalogData
import com.example.model.ComposerSpotlight
import com.example.model.PlayingPlaylistContext
import com.example.model.Playlist
import com.example.model.SpotifyDirectoryItem
import com.example.model.TamilMood
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.FilterChipBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.TrackRow
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenDirectoryPlaylist: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onNavigateExplore: () -> Unit
) {
    val autoPlaylists by viewModel.autoPlaylists.collectAsState()
    val customPlaylists by viewModel.customPlaylists.collectAsState()
    val featuredSongs by viewModel.featuredSongs.collectAsState()
    val playback by viewModel.playbackState.collectAsState()
    val likedSongs by viewModel.likedSongs.collectAsState()
    val offlineMap by viewModel.offlineTracksMap.collectAsState()
    val activeDownloads by viewModel.activeSongDownloads.collectAsState()
    val isRefreshing by viewModel.isRefreshingFeed.collectAsState()
    val dspState by viewModel.dspState.collectAsState()

    var selectedTab by remember { mutableStateOf("all") }

    val quickPicks = remember(autoPlaylists, customPlaylists) {
        (customPlaylists + autoPlaylists).distinctBy { it.id }.take(6)
    }
    val dailyMixes = remember(autoPlaylists) {
        autoPlaylists.filter { it.isDailyMix || it.id.startsWith("daily-") }
    }
    val composerPlaylists = remember(autoPlaylists) {
        autoPlaylists.filter { !it.isDailyMix }
    }
    val filteredTracks = remember(featuredSongs, selectedTab) {
        when (selectedTab) {
            "melody" -> featuredSongs.filter { it.mood == TamilMood.MELODY || it.mood == TamilMood.ROMANTIC }
            "kuthu" -> featuredSongs.filter { it.mood == TamilMood.KUTHU || it.mood == TamilMood.MASS }
            "retro" -> featuredSongs.filter { (it.year.toIntOrNull() ?: 2024) <= 2012 || it.mood == TamilMood.RETRO }
            else -> featuredSongs
        }.ifEmpty { featuredSongs }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .testTag("home_screen_list"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        // Brand & Quick Actions Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF132E1E), ObsidianBackground)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        val previewPainter = if (LocalInspectionMode.current) {
                            painterResource(id = R.drawable.isai_app_icon_1798315150953)
                        } else {
                            null
                        }
                        AsyncImage(
                            model = R.drawable.isai_app_icon_1798315150953,
                            contentDescription = "Isai logo",
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, EmeraldPrimary.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        )
                        Text(
                            text = "Isai",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // C++ DSP Studio launcher chip
                        Surface(
                            onClick = { viewModel.setShowDspStudio(true) },
                            shape = CircleShape,
                            color = if (!dspState.masterBypass) EmeraldPrimary.copy(alpha = 0.16f) else ObsidianCard,
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (!dspState.masterBypass) EmeraldPrimary.copy(alpha = 0.5f) else ObsidianBorder,
                                    CircleShape
                                )
                                .testTag("home_dsp_studio_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Equalizer,
                                    contentDescription = "Open C++ Audio Studio",
                                    tint = if (!dspState.masterBypass) EmeraldBright else TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "DSP",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (!dspState.masterBypass) EmeraldBright else TextSecondary
                                )
                            }
                        }

                        IconButton(
                            onClick = { viewModel.refreshFeed() },
                            modifier = Modifier.testTag("home_refresh_button")
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = EmeraldPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh playlists",
                                    tint = TextPrimary
                                )
                            }
                        }

                        IconButton(
                            onClick = { viewModel.setShowAutoMixModal(true) },
                            modifier = Modifier.testTag("home_create_automix_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Create Auto-Mix",
                                tint = EmeraldBright
                            )
                        }
                    }
                }
            }
        }

        // Filter Chips
        item {
            FilterChipBar(
                items = listOf(
                    "all" to "All",
                    "melody" to "Melodies",
                    "kuthu" to "Mass & Kuthu",
                    "retro" to "Retro Classics"
                ),
                selectedId = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.padding(vertical = 6.dp)
            )
        }

        // 2-Column Spotify Quick Picks Grid
        if (quickPicks.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPicks.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { pl ->
                                QuickPickTile(
                                    playlist = pl,
                                    isPlayingThis = playback.playingPlaylist?.id == pl.id && playback.isPlaying,
                                    onClick = { onOpenPlaylist(pl) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Popular Music Directors (with guaranteed real artwork!)
        item {
            Spacer(modifier = Modifier.height(10.dp))
            SectionHeader(title = "Popular Music Directors")
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(TamilCatalogData.COMPOSER_SPOTLIGHTS, key = { it.name }) { director ->
                    ComposerCard(
                        composer = director,
                        onClick = { onOpenArtist(director.name) }
                    )
                }
            }
        }

        // Made For You — Daily Mixes
        if (dailyMixes.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(12.dp))
                SectionHeader(
                    title = "Made For You",
                    actionLabel = "Auto-Mix +",
                    onActionClick = { viewModel.setShowAutoMixModal(true) }
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(dailyMixes, key = { it.id }) { pl ->
                        SquarePlaylistCard(
                            playlist = pl,
                            onClick = { onOpenPlaylist(pl) },
                            onQuickPlay = { viewModel.playPlaylist(pl) }
                        )
                    }
                }
            }
        }

        // Composer & Mood Collections
        if (composerPlaylists.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(12.dp))
                SectionHeader(title = "Kollywood Collections")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(composerPlaylists, key = { it.id }) { pl ->
                        SquarePlaylistCard(
                            playlist = pl,
                            onClick = { onOpenPlaylist(pl) },
                            onQuickPlay = { viewModel.playPlaylist(pl) }
                        )
                    }
                }
            }
        }

        // Official Spotify Tamil Directory Preview
        item {
            Spacer(modifier = Modifier.height(12.dp))
            SectionHeader(
                title = "Spotify Tamil Charts",
                actionLabel = "See All",
                onActionClick = onNavigateExplore
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(TamilCatalogData.SPOTIFY_TAMIL_DIRECTORY.take(12), key = { it.id }) { dir ->
                    DirectorySquareCard(
                        item = dir,
                        onClick = { onOpenDirectoryPlaylist(dir.id) }
                    )
                }
            }
        }

        // Regional & Global Spotlights (Malayalam, Telugu, Kannada, English)
        item {
            val regionalSpotlights = remember {
                val regional = com.example.data.SpotifyRegionalDirectory.ITEMS
                listOf("Malayalam", "Telugu", "Kannada", "English").flatMap { lang ->
                    regional.filter { it.language == lang }.take(3)
                }
            }
            if (regionalSpotlights.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                SectionHeader(
                    title = "Malayalam · Telugu · Kannada · English",
                    actionLabel = "Browse",
                    onActionClick = onNavigateExplore
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(regionalSpotlights, key = { it.id }) { dir ->
                        DirectorySquareCard(
                            item = dir,
                            showLanguageLabel = true,
                            onClick = { onOpenDirectoryPlaylist(dir.id) }
                        )
                    }
                }
            }
        }

        // Top Tamil Tracks section
        item {
            Spacer(modifier = Modifier.height(14.dp))
            SectionHeader(title = "Tamil Top Tracks")
        }

        items(filteredTracks.take(16), key = { it.id }) { song ->
            val likedIds = remember(likedSongs) { likedSongs.map { it.id }.toSet() }
            val offlineKey = viewModel.repository.offlineManager.buildTrackKey(song)
            TrackRow(
                song = song,
                isCurrent = playback.currentSong?.id == song.id,
                isPlaying = playback.isPlaying && playback.currentSong?.id == song.id,
                isLiked = likedIds.contains(song.id),
                isOffline = offlineMap.containsKey(offlineKey),
                isDownloading = activeDownloads.contains(song.id),
                onClick = {
                    viewModel.playSong(
                        song,
                        filteredTracks,
                        PlayingPlaylistContext("home-featured", "Tamil Top Tracks")
                    )
                },
                onToggleLike = { viewModel.toggleLike(song) },
                onDownloadClick = { viewModel.downloadSong(song) },
                onAddToPlaylist = { viewModel.setSongForPlaylistModal(song) },
                onAddToQueue = {
                    viewModel.playback.addToQueue(song)
                    viewModel.notify("Added \"${song.title}\" to Up Next")
                },
                onOpenArtist = onOpenArtist,
                onOpenDsp = { viewModel.setShowDspStudio(true) },
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun QuickPickTile(
    playlist: Playlist,
    isPlayingThis: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = ObsidianCard,
        modifier = modifier
            .height(58.dp)
            .border(
                1.dp,
                if (isPlayingThis) EmeraldPrimary.copy(alpha = 0.6f) else ObsidianBorder.copy(alpha = 0.5f),
                RoundedCornerShape(10.dp)
            )
            .testTag("quick_pick_${playlist.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoverArt(
                url = playlist.coverUrl,
                title = playlist.name,
                modifier = Modifier.size(58.dp),
                shape = RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp),
                accentColor = playlist.accentColor,
                isPlayingOverlay = isPlayingThis
            )
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (isPlayingThis) EmeraldBright else TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
        }
    }
}

@Composable
private fun ComposerCard(
    composer: ComposerSpotlight,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(120.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
            .testTag("composer_card_${composer.name.lowercase().replace(" ", "_")}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CoverArt(
            url = composer.coverUrl,
            title = composer.name,
            modifier = Modifier
                .size(108.dp)
                .border(1.5.dp, Color(composer.accentColor).copy(alpha = 0.45f), CircleShape),
            shape = CircleShape,
            accentColor = composer.accentColor
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = composer.name,
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = composer.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SquarePlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    onQuickPlay: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(154.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(2.dp)
            .testTag("playlist_card_${playlist.id}")
    ) {
        Box(modifier = Modifier.size(150.dp)) {
            CoverArt(
                url = playlist.coverUrl,
                title = playlist.name,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(14.dp),
                accentColor = playlist.accentColor
            )
            if (!playlist.badgeLabel.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = playlist.badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldBright,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Surface(
                onClick = onQuickPlay,
                shape = CircleShape,
                color = EmeraldPrimary,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play ${playlist.name}",
                        tint = Color.Black,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = playlist.name,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${playlist.songs.size} tracks",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DirectorySquareCard(
    item: SpotifyDirectoryItem,
    showLanguageLabel: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(150.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(2.dp)
            .testTag("dir_card_${item.id}")
    ) {
        Box(modifier = Modifier.size(146.dp)) {
            CoverArt(
                url = item.coverUrl,
                title = item.name,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(14.dp),
                accentColor = item.accentColor
            )
            Surface(
                shape = CircleShape,
                color = Color(item.accentColor).copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = if (showLanguageLabel) item.language else item.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = item.name,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${item.estimatedTracks} tracks · ${item.category}",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
