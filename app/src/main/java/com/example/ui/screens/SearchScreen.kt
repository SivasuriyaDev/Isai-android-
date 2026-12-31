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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.example.ui.components.FilterChipBar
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
    val language: String,
    val color1: Color,
    val color2: Color
)

private val MULTI_LANG_BROWSE_CATEGORIES = listOf(
    BrowseCategory("Anirudh Hits", "Anirudh Ravichander", "tamil", Color(0xFF1DB954), Color(0xFF0A4721)),
    BrowseCategory("A.R. Rahman", "A.R. Rahman Tamil", "tamil", Color(0xFFD97706), Color(0xFF5C2B04)),
    BrowseCategory("Malayalam Hits", "Sushin Shyam Malayalam", "malayalam", Color(0xFF14B8A6), Color(0xFF0A4942)),
    BrowseCategory("Telugu Tollywood", "Devi Sri Prasad Telugu", "telugu", Color(0xFFE11D48), Color(0xFF5F0A22)),
    BrowseCategory("Kannada Sandalwood", "Kannada hits", "kannada", Color(0xFF8B5CF6), Color(0xFF35196E)),
    BrowseCategory("English Top Pop", "The Weeknd Blinding Lights", "english", Color(0xFF0EA5E9), Color(0xFF083959)),
    BrowseCategory("Yuvan Cult", "Yuvan Shankar Raja", "tamil", Color(0xFFF59E0B), Color(0xFF5E3902)),
    BrowseCategory("90s Ilaiyaraaja", "Ilaiyaraaja", "tamil", Color(0xFFEC4899), Color(0xFF591038))
)

private val QUICK_SEARCH_CHIPS = listOf(
    "Anirudh", "A.R. Rahman", "Sushin Shyam", "Devi Sri Prasad", "Yuvan", "Ilaiyaraaja", "Sid Sriram", "Weeknd"
)

@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    bottomContentPadding: Dp,
    onOpenArtist: (String) -> Unit
) {
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchLanguage by viewModel.searchLanguage.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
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
            .background(ObsidianBackground)
            .testTag("search_screen"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color(0xFF163124), ObsidianBackground)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "Search Music",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    placeholder = {
                        Text(
                            text = "Tamil, Malayalam, Telugu, Kannada & English...",
                            color = TextMuted
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = Color(0xFF121212))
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
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = Color(0xFF121212))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            viewModel.updateSearchQuery(query, immediate = true)
                            focusManager.clearFocus()
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = Color.Black,
                        unfocusedTextColor = Color.Black,
                        focusedLeadingIconColor = Color.Black,
                        unfocusedLeadingIconColor = Color.Black,
                        focusedPlaceholderColor = Color(0xFF535353),
                        unfocusedPlaceholderColor = Color(0xFF535353),
                        cursorColor = EmeraldPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_input_field")
                )
            }
        }

        // Language Filter Chips
        item {
            FilterChipBar(
                items = listOf(
                    "all" to "All Languages",
                    "tamil" to "Tamil",
                    "malayalam" to "Malayalam",
                    "telugu" to "Telugu",
                    "kannada" to "Kannada",
                    "english" to "English"
                ),
                selectedId = searchLanguage,
                onSelect = { viewModel.updateSearchLanguage(it) },
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        // Quick Artist & Composer Search Chips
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
                        border = null
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (query.isBlank()) {
            item {
                SectionHeader(title = "Browse Categories")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MULTI_LANG_BROWSE_CATEGORIES.chunked(2).forEach { pair ->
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
                                            viewModel.updateSearchLanguage(cat.language)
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
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF181818),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CoverArt(
                                url = topHit.imageUrl,
                                title = topHit.title,
                                modifier = Modifier.size(68.dp),
                                shape = RoundedCornerShape(6.dp)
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
