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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.data.SpotifyRegionalDirectory
import com.example.data.TamilCatalogData
import com.example.data.YouTubeMusicDirectory
import com.example.model.ComposerSpotlight
import com.example.model.PlayingPlaylistContext
import com.example.model.Playlist
import com.example.model.Song
import com.example.model.SpotifyDirectoryItem
import com.example.model.TamilMood
import com.example.model.YouTubeMusicDirectoryItem
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.FilterChipBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.TrackRow
import com.example.ui.theme.IsaiTheme
import java.util.Calendar

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    bottomContentPadding: Dp,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenDirectoryPlaylist: (String) -> Unit,
    onOpenGlobalChartPlaylist: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onNavigateSearch: () -> Unit,
    onNavigateExplore: () -> Unit,
    onNavigateLibrary: () -> Unit
) {
    val colors = IsaiTheme.colors
    val autoPlaylists by viewModel.autoPlaylists.collectAsStateWithLifecycle()
    val customPlaylists by viewModel.customPlaylists.collectAsStateWithLifecycle()
    val featuredSongs by viewModel.featuredSongs.collectAsStateWithLifecycle()
    val recentSongs by viewModel.recentSongs.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val likedSongs by viewModel.likedSongs.collectAsStateWithLifecycle()
    val offlineMap by viewModel.offlineTracksMap.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeSongDownloads.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshingFeed.collectAsStateWithLifecycle()
    val dspState by viewModel.dspState.collectAsStateWithLifecycle()
    val likedIds = remember(likedSongs) { likedSongs.map { it.id }.toSet() }

    var selectedTab by remember { mutableStateOf("all") }

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    val dailyMixes = remember(autoPlaylists) {
        autoPlaylists.filter { it.isDailyMix || it.id.startsWith("daily-") }
    }
    val composerPlaylists = remember(autoPlaylists) {
        autoPlaylists.filter { !it.isDailyMix }
    }
    val recentlyPlayedPlaylists = remember(autoPlaylists, customPlaylists) {
        (customPlaylists + composerPlaylists).distinctBy { it.id }.take(8)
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
            .background(colors.background)
            .testTag("home_screen_list"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        // Greeting & Quick Actions Header
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        val previewPainter = if (LocalInspectionMode.current) {
                            painterResource(id = R.drawable.isai_restored_icon_1798353245788)
                        } else {
                            null
                        }
                        AsyncImage(
                            model = R.drawable.isai_restored_icon_1798353245788,
                            contentDescription = "Isai profile avatar",
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, colors.accentPrimary.copy(alpha = 0.7f), CircleShape)
                        )
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.toggleDarkLightTheme(colors.isDark) },
                            modifier = Modifier.testTag("home_theme_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (colors.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                contentDescription = if (colors.isDark) "Switch to Light Mode" else "Switch to Dark Mode",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        IconButton(
                            onClick = { viewModel.setShowDspStudio(true) },
                            modifier = Modifier.testTag("home_dsp_studio_button")
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = Icons.Rounded.Equalizer,
                                    contentDescription = "Open SoundAlive+ DSP Studio",
                                    tint = if (!dspState.masterBypass) colors.accentPrimary else colors.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                                if (!dspState.masterBypass) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(colors.accentPrimary)
                                    )
                                }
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
                                    color = colors.accentPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Notifications,
                                    contentDescription = "Refresh daily Tamil mixes",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Search Bar Pill matching reference
                Surface(
                    onClick = onNavigateSearch,
                    shape = RoundedCornerShape(12.dp),
                    color = colors.inputSurface,
                    shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                        .testTag("home_search_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = "Search any song, artist, or language...",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // RECENTLY PLAYED
        item {
            Spacer(modifier = Modifier.height(4.dp))
            SectionHeader(
                title = "Recently Played",
                uppercase = true,
                actionLabel = "See All",
                onActionClick = onNavigateLibrary
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (recentSongs.isNotEmpty()) {
                    items(recentSongs.take(10), key = { "rec_${it.id}" }) { song ->
                        RecentlyPlayedSongCard(
                            song = song,
                            isPlaying = playback.currentSong?.id == song.id && playback.isPlaying,
                            onClick = {
                                viewModel.playSong(
                                    song,
                                    recentSongs,
                                    PlayingPlaylistContext("recent", "Recently Played")
                                )
                            }
                        )
                    }
                } else {
                    items(recentlyPlayedPlaylists, key = { "rp_${it.id}" }) { pl ->
                        RecentlyPlayedPlaylistCard(
                            playlist = pl,
                            onClick = { onOpenPlaylist(pl) }
                        )
                    }
                }
            }
        }

        // MADE FOR YOU
        if (dailyMixes.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(10.dp))
                SectionHeader(
                    title = "Made For You",
                    uppercase = true,
                    actionLabel = "Auto-Mix +",
                    onActionClick = { viewModel.setShowAutoMixModal(true) }
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(dailyMixes, key = { it.id }) { pl ->
                        MadeForYouCard(
                            playlist = pl,
                            onClick = { onOpenPlaylist(pl) },
                            onQuickPlay = { viewModel.playPlaylist(pl) }
                        )
                    }
                }
            }
        }

        // TRENDING SONGS Header + Filter Chips
        item {
            Spacer(modifier = Modifier.height(10.dp))
            SectionHeader(
                title = "Trending Songs",
                uppercase = true,
                actionLabel = "See All",
                onActionClick = onNavigateExplore
            )
            FilterChipBar(
                items = listOf(
                    "all" to "All",
                    "melody" to "Melodies",
                    "kuthu" to "Mass & Kuthu",
                    "retro" to "Retro"
                ),
                selectedId = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
            )
        }

        itemsIndexed(filteredTracks.take(10), key = { idx, s -> "${s.id}_$idx" }) { idx, song ->
            val offlineKey = viewModel.repository.offlineManager.buildTrackKey(song)
            TrackRow(
                song = song,
                isCurrent = playback.currentSong?.id == song.id,
                isPlaying = playback.isPlaying && playback.currentSong?.id == song.id,
                isLiked = likedIds.contains(song.id),
                isOffline = offlineMap.containsKey(offlineKey),
                isDownloading = activeDownloads.contains(song.id),
                indexNumber = idx + 1,
                showInlineLike = false,
                showDuration = true,
                onClick = {
                    viewModel.playSong(
                        song,
                        filteredTracks,
                        PlayingPlaylistContext("home-featured", "Trending Tamil Songs")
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

        // Popular Music Directors
        item {
            Spacer(modifier = Modifier.height(14.dp))
            SectionHeader(title = "Popular Music Directors", uppercase = true)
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

        // Global & Regional Viral Charts
        item {
            Spacer(modifier = Modifier.height(10.dp))
            SectionHeader(
                title = "Global & Viral Charts",
                uppercase = true,
                actionLabel = "Search",
                onActionClick = onNavigateSearch
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(YouTubeMusicDirectory.ITEMS.take(10), key = { it.id }) { chartItem ->
                    GlobalChartSquareCard(
                        item = chartItem,
                        onClick = { onOpenGlobalChartPlaylist(chartItem.id) }
                    )
                }
            }
        }

        // Official Spotify Tamil Charts Preview
        item {
            Spacer(modifier = Modifier.height(10.dp))
            SectionHeader(
                title = "Spotify Tamil Charts",
                uppercase = true,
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

        // Regional & Global Spotlights
        item {
            val regionalSpotlights = remember {
                val regional = SpotifyRegionalDirectory.ITEMS
                listOf("Malayalam", "Telugu", "Kannada", "English").flatMap { lang ->
                    regional.filter { it.language == lang }.take(3)
                }
            }
            if (regionalSpotlights.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                SectionHeader(
                    title = "Malayalam · Telugu · Kannada · English",
                    uppercase = true,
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
    }
}

@Composable
private fun RecentlyPlayedSongCard(
    song: Song,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val colors = IsaiTheme.colors
    Column(
        modifier = Modifier
            .width(108.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("recent_card_${song.id}")
    ) {
        CoverArt(
            url = song.imageUrl,
            title = song.title,
            modifier = Modifier
                .size(108.dp)
                .shadow(if (colors.isDark) 0.dp else 4.dp, RoundedCornerShape(12.dp)),
            shape = RoundedCornerShape(12.dp),
            isPlayingOverlay = isPlaying
        )
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = song.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = if (isPlaying) colors.accentPrimary else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RecentlyPlayedPlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit
) {
    val colors = IsaiTheme.colors
    Column(
        modifier = Modifier
            .width(108.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("quick_pick_${playlist.id}")
    ) {
        CoverArt(
            url = playlist.coverUrl,
            title = playlist.name,
            modifier = Modifier
                .size(108.dp)
                .shadow(if (colors.isDark) 0.dp else 4.dp, RoundedCornerShape(12.dp)),
            shape = RoundedCornerShape(12.dp),
            accentColor = playlist.accentColor
        )
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = playlist.name,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MadeForYouCard(
    playlist: Playlist,
    onClick: () -> Unit,
    onQuickPlay: () -> Unit
) {
    val colors = IsaiTheme.colors
    Box(
        modifier = Modifier
            .size(134.dp)
            .shadow(if (colors.isDark) 4.dp else 6.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("playlist_card_${playlist.id}")
    ) {
        CoverArt(
            url = playlist.coverUrl,
            title = playlist.name,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(14.dp),
            accentColor = playlist.accentColor
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.25f),
                            Color.Black.copy(alpha = 0.82f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, end = 42.dp, bottom = 10.dp)
        ) {
            Text(
                text = playlist.name.substringBefore(" · "),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 16.sp
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            onClick = onQuickPlay,
            shape = CircleShape,
            color = colors.accentPrimary.copy(alpha = 0.92f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play ${playlist.name}",
                    tint = colors.onAccentPlayPill,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun ComposerCard(
    composer: ComposerSpotlight,
    onClick: () -> Unit
) {
    val colors = IsaiTheme.colors
    Column(
        modifier = Modifier
            .width(108.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
            .testTag("composer_card_${composer.name.lowercase().replace(" ", "_")}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CoverArt(
            url = composer.coverUrl,
            title = composer.name,
            modifier = Modifier
                .size(96.dp)
                .shadow(if (colors.isDark) 0.dp else 4.dp, CircleShape),
            shape = CircleShape,
            accentColor = composer.accentColor
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = composer.name,
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = composer.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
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
    val colors = IsaiTheme.colors
    Column(
        modifier = Modifier
            .width(142.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(2.dp)
            .testTag("dir_card_${item.id}")
    ) {
        Box(modifier = Modifier.size(138.dp)) {
            CoverArt(
                url = item.coverUrl,
                title = item.name,
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(if (colors.isDark) 0.dp else 4.dp, RoundedCornerShape(12.dp)),
                shape = RoundedCornerShape(12.dp),
                accentColor = item.accentColor
            )
            if (showLanguageLabel) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = item.language,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF2BF0D2),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = item.name,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${item.estimatedTracks} tracks · ${item.category}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GlobalChartSquareCard(
    item: YouTubeMusicDirectoryItem,
    onClick: () -> Unit
) {
    val colors = IsaiTheme.colors
    Column(
        modifier = Modifier
            .width(142.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(2.dp)
            .testTag("home_chart_card_${item.id}")
    ) {
        Box(modifier = Modifier.size(138.dp)) {
            CoverArt(
                url = item.coverUrl,
                title = item.name,
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(if (colors.isDark) 0.dp else 4.dp, RoundedCornerShape(12.dp)),
                shape = RoundedCornerShape(12.dp),
                accentColor = item.accentColor
            )
            if (item.language.isNotBlank() && !item.language.equals("Multi", ignoreCase = true)) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = item.language,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF2BF0D2),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = item.name,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${item.estimatedTracks} tracks · ${item.language}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
