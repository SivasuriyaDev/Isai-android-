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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.PlayingPlaylistContext
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.SectionHeader
import com.example.ui.components.TrackRow
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private data class BrowseCategory(
    val title: String,
    val query: String,
    val color1: Color,
    val color2: Color
)

private val TAMIL_BROWSE_CATEGORIES = listOf(
    BrowseCategory("Anirudh Hits", "Anirudh Ravichander", Color(0xFF1DB954), Color(0xFF0A4721)),
    BrowseCategory("A.R. Rahman", "A.R. Rahman Tamil", Color(0xFFD97706), Color(0xFF5C2B04)),
    BrowseCategory("Kuthu & Party", "Tamil kuthu dance", Color(0xFFE11D48), Color(0xFF5F0A22)),
    BrowseCategory("Late Night Melody", "Tamil melody night", Color(0xFF0EA5E9), Color(0xFF083959)),
    BrowseCategory("Yuvan Cult", "Yuvan Shankar Raja", Color(0xFF8B5CF6), Color(0xFF35196E)),
    BrowseCategory("90s Ilaiyaraaja", "Ilaiyaraaja", Color(0xFFEAB308), Color(0xFF5E4202)),
    BrowseCategory("2000s Harris", "Harris Jayaraj", Color(0xFF06B6D4), Color(0xFF064452)),
    BrowseCategory("Latest 2025", "latest tamil 2025", Color(0xFFEC4899), Color(0xFF591038))
)

private val QUICK_SEARCH_CHIPS = listOf(
    "Anirudh", "A.R. Rahman", "Yuvan", "Ilaiyaraaja", "Harris Jayaraj", "Sai Abhyankkar", "Sid Sriram", "Santhosh Narayanan"
)

@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    bottomContentPadding: Dp,
    onOpenArtist: (String) -> Unit
) {
    val query by viewModel.searchQuery.collectAsState()
    val results by viewModel.searchResults.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val playback by viewModel.playbackState.collectAsState()
    val likedSongs by viewModel.likedSongs.collectAsState()
    val offlineMap by viewModel.offlineTracksMap.collectAsState()
    val activeDownloads by viewModel.activeSongDownloads.collectAsState()
    val focusManager = LocalFocusManager.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .testTag("search_screen"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "Search Kollywood",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    placeholder = {
                        Text(
                            text = "Songs, movies, composers or singers...",
                            color = TextMuted
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary)
                    },
                    trailingIcon = {
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = EmeraldPrimary
                            )
                        } else if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.updateSearchQuery("") },
                                modifier = Modifier.testTag("search_clear_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            viewModel.updateSearchQuery(query, immediate = true)
                            focusManager.clearFocus()
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ObsidianCard,
                        unfocusedContainerColor = ObsidianCard,
                        focusedBorderColor = EmeraldPrimary,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = EmeraldPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_input_field")
                )
            }
        }

        // Quick Composer Search Chips
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(QUICK_SEARCH_CHIPS) { chip ->
                    AssistChip(
                        onClick = {
                            viewModel.updateSearchQuery(chip, immediate = true)
                            focusManager.clearFocus()
                        },
                        label = { Text(chip, style = MaterialTheme.typography.labelLarge) },
                        shape = CircleShape,
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = ObsidianCard,
                            labelColor = TextPrimary
                        ),
                        border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = ObsidianBorder)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (query.isBlank()) {
            item {
                SectionHeader(
                    title = "Browse Tamil Categories",
                    subtitle = "Tap any mood or maestro to search live tracks"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TAMIL_BROWSE_CATEGORIES.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { cat ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(86.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Brush.linearGradient(listOf(cat.color1, cat.color2)))
                                        .clickable {
                                            viewModel.updateSearchQuery(cat.query, immediate = true)
                                        }
                                        .padding(14.dp)
                                        .testTag("browse_cat_${cat.title.lowercase().replace(" ", "_")}"),
                                    contentAlignment = Alignment.BottomStart
                                ) {
                                    Text(
                                        text = cat.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val topHit = results.firstOrNull()
            if (topHit != null) {
                item {
                    SectionHeader(
                        title = "Top Result",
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
                        shape = RoundedCornerShape(16.dp),
                        color = ObsidianCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CoverArt(
                                url = topHit.imageUrl,
                                title = topHit.title,
                                modifier = Modifier.size(72.dp),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = topHit.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = topHit.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(shape = CircleShape, color = EmeraldPrimary.copy(alpha = 0.16f)) {
                                        Text(
                                            text = topHit.bitrateLabel ?: "320k Ready",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldBright,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Surface(shape = CircleShape, color = ObsidianBackground) {
                                        Text(
                                            text = topHit.album,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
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
                                color = EmeraldPrimary,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.PlayArrow, "Play top result", tint = Color.Black, modifier = Modifier.size(28.dp))
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    SectionHeader(title = "Songs (${results.size})")
                }
            }

            items(results, key = { it.id }) { song ->
                val likedIds = likedSongs.map { it.id }.toSet()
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
        }
    }
}
