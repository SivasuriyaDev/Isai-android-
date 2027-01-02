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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.Playlist
import com.example.model.PlayingPlaylistContext
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.FilterChipBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.TrackRow
import com.example.ui.theme.IsaiTheme

private data class TopGenreTile(
    val title: String,
    val query: String,
    val language: String,
    val darkColors: List<Color>,
    val lightColors: List<Color>
)

private data class BrowseCategoryTile(
    val title: String,
    val query: String,
    val language: String,
    val opensDirectory: Boolean = false,
    val globalChartId: String? = null
)

private val TOP_GENRE_TILES = listOf(
    TopGenreTile(
        title = "Kollywood Hits",
        query = "Anirudh Ravichander",
        language = "tamil",
        darkColors = listOf(Color(0xFFC026D3), Color(0xFF9333EA)),
        lightColors = listOf(Color(0xFFFB7185), Color(0xFFFCA5A5))
    ),
    TopGenreTile(
        title = "Tamil Melodies",
        query = "Harris Jayaraj",
        language = "tamil",
        darkColors = listOf(Color(0xFF38BDF8), Color(0xFF2563EB)),
        lightColors = listOf(Color(0xFFFBBF24), Color(0xFFF59E0B))
    ),
    TopGenreTile(
        title = "A.R. Rahman",
        query = "A.R. Rahman",
        language = "tamil",
        darkColors = listOf(Color(0xFFF59E0B), Color(0xFFEA580C)),
        lightColors = listOf(Color(0xFFA78BFA), Color(0xFF818CF8))
    ),
    TopGenreTile(
        title = "Global & Indie Hits",
        query = "The Weeknd",
        language = "all",
        darkColors = listOf(Color(0xFF6366F1), Color(0xFF4C1D95)),
        lightColors = listOf(Color(0xFF5EEAD4), Color(0xFF2DD4BF))
    )
)

private val BROWSE_ALL_TILES = listOf(
    BrowseCategoryTile("India Top 50", "", "all", globalChartId = "ytm-india-charts"),
    BrowseCategoryTile("Global Pop Hits", "", "all", globalChartId = "ytm-global-pop"),
    BrowseCategoryTile("New Releases", "2025 hits", "all"),
    BrowseCategoryTile("Hindi & Bollywood", "Arijit Singh hits", "hindi"),
    BrowseCategoryTile("Punjabi & Desi", "Diljit Dosanjh", "punjabi"),
    BrowseCategoryTile("Chill & Ambient", "Melody Rahman", "tamil"),
    BrowseCategoryTile("90s Classics", "Ilaiyaraaja", "tamil"),
    BrowseCategoryTile("Spotify Directory", "", "all", opensDirectory = true)
)

private val QUICK_SEARCH_CHIPS = listOf(
    "Anirudh", "A.R. Rahman", "Arijit Singh", "Sushin Shyam", "Diljit Dosanjh", "Devi Sri Prasad", "The Weeknd", "BTS"
)

private val UNIVERSAL_LANGUAGE_FILTERS = listOf(
    "all" to "All Languages",
    "tamil" to "Tamil",
    "hindi" to "Hindi",
    "malayalam" to "Malayalam",
    "telugu" to "Telugu",
    "kannada" to "Kannada",
    "punjabi" to "Punjabi",
    "bengali" to "Bengali",
    "marathi" to "Marathi",
    "english" to "English"
)

@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    bottomContentPadding: Dp,
    onOpenArtist: (String) -> Unit,
    onOpenSpotifyDirectory: () -> Unit,
    onOpenGlobalChart: (String) -> Unit,
    onOpenSearchPlaylist: (Playlist) -> Unit
) {
    val colors = IsaiTheme.colors
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchLanguage by viewModel.searchLanguage.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
    val playlistResults by viewModel.playlistSearchResults.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val likedSongs by viewModel.likedSongs.collectAsStateWithLifecycle()
    val offlineMap by viewModel.offlineTracksMap.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeSongDownloads.collectAsStateWithLifecycle()
    val likedIds = remember(likedSongs) { likedSongs.map { it.id }.toSet() }
    val focusManager = LocalFocusManager.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("search_screen"),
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
                    text = "Explore",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    placeholder = {
                        Text(
                            text = "Search Spotify playlists or any song...",
                            color = colors.textSecondary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.textSecondary
                        )
                    },
                    trailingIcon = {
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.accentPrimary
                            )
                        } else if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.updateSearchQuery("") },
                                modifier = Modifier.testTag("search_clear_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = colors.textSecondary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            viewModel.updateSearchQuery(query, immediate = true)
                            focusManager.clearFocus()
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.inputSurface,
                        unfocusedContainerColor = colors.inputSurface,
                        focusedBorderColor = colors.accentPrimary,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedLeadingIconColor = colors.textPrimary,
                        unfocusedLeadingIconColor = colors.textSecondary,
                        cursorColor = colors.accentPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_input_field")
                )
            }
        }

        if (query.isBlank()) {
            // TOP GENRES 2x2 Gradient Grid matching reference
            item {
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeader(title = "Top Genres", uppercase = true)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TOP_GENRE_TILES.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { genre ->
                                val gradientColors = if (colors.isDark) genre.darkColors else genre.lightColors
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(84.dp)
                                        .shadow(if (colors.isDark) 4.dp else 6.dp, RoundedCornerShape(14.dp))
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Brush.linearGradient(gradientColors))
                                        .clickable {
                                            viewModel.updateSearchLanguage(genre.language)
                                            viewModel.updateSearchQuery(genre.query, immediate = true)
                                        }
                                        .testTag("browse_cat_${genre.title.lowercase().replace(" ", "_")}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    // Subtle top-right diagonal highlight wave
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.radialGradient(
                                                    colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                                                    radius = 360f
                                                )
                                            )
                                    )
                                    Text(
                                        text = genre.title,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // BROWSE ALL 2-column elevated tiles matching reference
            item {
                Spacer(modifier = Modifier.height(14.dp))
                SectionHeader(title = "Browse All", uppercase = true)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BROWSE_ALL_TILES.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { tile ->
                                Surface(
                                    onClick = {
                                        when {
                                            tile.globalChartId != null -> onOpenGlobalChart(tile.globalChartId)
                                            tile.opensDirectory -> onOpenSpotifyDirectory()
                                            else -> {
                                                viewModel.updateSearchLanguage(tile.language)
                                                viewModel.updateSearchQuery(tile.query, immediate = true)
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.card,
                                    shadowElevation = if (colors.isDark) 0.dp else 3.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                                        .testTag("browse_tile_${tile.title.lowercase().replace(" ", "_")}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 14.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = tile.title,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Quick Artist & Language Chips
            item {
                Spacer(modifier = Modifier.height(12.dp))
                SectionHeader(title = "Artists & Languages", uppercase = true)
                FilterChipBar(
                    items = UNIVERSAL_LANGUAGE_FILTERS,
                    selectedId = searchLanguage,
                    onSelect = { viewModel.updateSearchLanguage(it) },
                    modifier = Modifier.padding(vertical = 6.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(QUICK_SEARCH_CHIPS) { chip ->
                        AssistChip(
                            onClick = {
                                viewModel.updateSearchQuery(chip, immediate = true)
                                focusManager.clearFocus()
                            },
                            label = {
                                Text(
                                    chip,
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp)
                                )
                            },
                            shape = CircleShape,
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = colors.chipContainer,
                                labelColor = colors.textPrimary
                            ),
                            border = AssistChipDefaults.assistChipBorder(
                                enabled = true,
                                borderColor = colors.border
                            )
                        )
                    }
                }
            }
        } else {
            // Multi-language Filter Chips during active universal search
            item {
                FilterChipBar(
                    items = UNIVERSAL_LANGUAGE_FILTERS,
                    selectedId = searchLanguage,
                    onSelect = { viewModel.updateSearchLanguage(it) },
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            if (playlistResults.isNotEmpty()) {
                item(key = "playlist_results_section") {
                    SectionHeader(title = "Spotify Playlists (${playlistResults.size})", uppercase = true)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(playlistResults, key = { it.id }) { pl ->
                            SearchPlaylistCard(
                                playlist = pl,
                                onClick = { onOpenSearchPlaylist(pl) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            val topHit = results.firstOrNull()
            if (topHit != null) {
                item {
                    SectionHeader(
                        title = "Top Result",
                        uppercase = true,
                        actionLabel = "Save Mix",
                        onActionClick = { viewModel.saveSearchAsPlaylist(query, results) }
                    )
                    Surface(
                        onClick = {
                            viewModel.playSong(
                                topHit,
                                results,
                                PlayingPlaylistContext("search-$query", "Search: $query")
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.card,
                        shadowElevation = if (colors.isDark) 0.dp else 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CoverArt(
                                url = topHit.imageUrl,
                                title = topHit.title,
                                modifier = Modifier.size(66.dp),
                                shape = RoundedCornerShape(10.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = topHit.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = topHit.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val (topSourceLabel, topSourceColor) = when {
                                        topHit.spotifyTrackId != null || topHit.sourceType == "spotify-catalog" ->
                                            "Spotify" to Color(0xFF1DB954)
                                        topHit.id.startsWith("js_") || topHit.sourceType == "jiosaavn-aac" ->
                                            "JioSaavn" to Color(0xFF2BF0D2)
                                        topHit.id.startsWith("gn_") || topHit.sourceType == "gaana-catalog" || topHit.sourceType == "gaana-hls" ->
                                            "Gaana" to Color(0xFFF97316)
                                        else ->
                                            (topHit.bitrateLabel ?: "Full Audio") to colors.accentPrimary
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = topSourceColor.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = topSourceLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = topSourceColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Surface(shape = CircleShape, color = colors.inputSurface) {
                                        Text(
                                            text = topHit.album,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                onClick = {
                                    viewModel.playSong(
                                        topHit,
                                        results,
                                        PlayingPlaylistContext("search-$query", "Search: $query")
                                    )
                                },
                                shape = CircleShape,
                                color = colors.accentPlayPill,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        "Play top result",
                                        tint = colors.onAccentPlayPill,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    SectionHeader(title = "Songs (${results.size})", uppercase = true)
                }
            }

            items(results, key = { it.id }) { song ->
                val offlineKey = viewModel.repository.offlineManager.buildTrackKey(song)
                TrackRow(
                    song = song,
                    isCurrent = playback.currentSong?.id == song.id,
                    isPlaying = playback.isPlaying && playback.currentSong?.id == song.id,
                    isLiked = likedIds.contains(song.id),
                    isOffline = offlineMap.containsKey(offlineKey),
                    isDownloading = activeDownloads.contains(song.id),
                    showDuration = true,
                    showSourceBadge = true,
                    onClick = {
                        viewModel.playSong(
                            song,
                            results,
                            PlayingPlaylistContext("search-$query", "Search: $query")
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

            if (!isSearching && results.isEmpty() && playlistResults.isEmpty()) {
                item(key = "search_empty_state") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No songs or playlists found",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Try another song, artist, playlist name, or paste a playlist link.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchPlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit
) {
    val colors = IsaiTheme.colors
    val badgeText = when {
        playlist.isSpotifyMatched -> "Spotify"
        !playlist.language.isNullOrBlank() -> playlist.language
        else -> "Curated"
    }
    val badgeColor = if (playlist.isSpotifyMatched) Color(0xFF1DB954) else Color(0xFF2BF0D2)
    val subtitleText = playlist.sourceNote?.takeIf { it.isNotBlank() }
        ?: if (playlist.songs.isNotEmpty()) "${playlist.songs.size} tracks" else playlist.description

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = colors.card,
        shadowElevation = if (colors.isDark) 0.dp else 3.dp,
        modifier = Modifier
            .width(142.dp)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .testTag("search_playlist_${playlist.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(122.dp)
            ) {
                CoverArt(
                    url = playlist.coverUrl,
                    title = playlist.name,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(10.dp),
                    accentColor = playlist.accentColor
                )
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.76f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

