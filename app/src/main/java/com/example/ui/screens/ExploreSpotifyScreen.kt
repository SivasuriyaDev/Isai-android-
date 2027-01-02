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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.TamilCatalogData
import com.example.model.Playlist
import com.example.model.SpotifyDirectoryItem
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.FilterChipBar
import com.example.ui.components.SectionHeader
import com.example.ui.theme.IsaiTheme
import java.util.Locale

@Composable
fun ExploreSpotifyScreen(
    viewModel: MainViewModel,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onOpenDirectoryPlaylist: (String) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit
) {
    val colors = IsaiTheme.colors
    var selectedLanguage by remember { mutableStateOf("All") }
    var selectedCategory by remember { mutableStateOf("all") }
    var searchFilter by remember { mutableStateOf("") }

    val customPlaylists by viewModel.customPlaylists.collectAsStateWithLifecycle()
    val exploreLivePlaylists by viewModel.exploreSpotifyLivePlaylists.collectAsStateWithLifecycle()
    val isSearchingExplore by viewModel.isSearchingExplorePlaylists.collectAsStateWithLifecycle()
    val baseDirectory = TamilCatalogData.SPOTIFY_DIRECTORY

    LaunchedEffect(searchFilter) {
        viewModel.searchLiveSpotifyForExplore(searchFilter)
    }

    val importedById = remember(customPlaylists) {
        customPlaylists.filter { it.isSpotifyMatched || it.id.startsWith("sp-imp-") || it.id.startsWith("sp-mix-") }
            .associateBy { it.id }
    }

    val allDirectory = remember(baseDirectory, importedById) {
        val baseSpotifyIds = baseDirectory.map { it.spotifyPlaylistId }.toSet()
        val importedItems = importedById.values
            .filter { pl -> pl.spotifyPlaylistId.isNullOrBlank() || pl.spotifyPlaylistId !in baseSpotifyIds }
            .map { pl ->
                val detectedLang = pl.language?.takeIf { it.isNotBlank() && !it.equals("all", ignoreCase = true) }
                    ?: viewModel.repository.spotifyService.detectPlaylistLanguageFromTracks(pl.name, pl.songs)
                        .takeIf { it != "all" }
                        ?.replaceFirstChar { it.uppercase(Locale.US) }
                    ?: pl.songs.firstOrNull { it.language.isNotBlank() && !it.language.equals("all", ignoreCase = true) }
                        ?.language?.replaceFirstChar { it.uppercase(Locale.US) }
                    ?: "Tamil"
                val detectedCat = pl.category?.takeIf { it.isNotBlank() }
                    ?: viewModel.repository.spotifyService.inferCategoryFromPlaylistName(pl.name)
                SpotifyDirectoryItem(
                    id = pl.id,
                    name = pl.name,
                    description = pl.description,
                    category = detectedCat,
                    accentColor = pl.accentColor,
                    coverUrl = pl.coverUrl ?: TamilCatalogData.COVER_TRENDING,
                    spotifyPlaylistId = pl.spotifyPlaylistId.orEmpty(),
                    searchQuery = pl.name,
                    estimatedTracks = pl.songs.size,
                    official = false,
                    language = detectedLang
                )
            }
        importedItems + baseDirectory
    }

    val languageCounts = remember(allDirectory) {
        allDirectory.groupingBy { it.language }.eachCount()
    }

    val filtered = remember(selectedLanguage, selectedCategory, searchFilter, allDirectory) {
        val q = searchFilter.trim().lowercase(Locale.US)
        allDirectory.filter { item ->
            val langOk = selectedLanguage == "All" || item.language.equals(selectedLanguage, ignoreCase = true)
            val catOk = selectedCategory == "all" || item.category == selectedCategory
            val qOk = q.isEmpty() ||
                item.name.lowercase(Locale.US).contains(q) ||
                item.description.lowercase(Locale.US).contains(q) ||
                item.language.lowercase(Locale.US).contains(q)
            langOk && catOk && qOk
        }
    }

    val chunkedRows = remember(filtered) {
        filtered.chunked(2)
    }

    val liveUnique = remember(exploreLivePlaylists, filtered) {
        val existingSpIds = filtered.mapNotNull { it.spotifyPlaylistId.takeIf { s -> s.isNotBlank() } }.toSet()
        exploreLivePlaylists.filter { pl ->
            pl.spotifyPlaylistId.isNullOrBlank() || pl.spotifyPlaylistId !in existingSpIds
        }
    }
    val liveChunkedRows = remember(liveUnique) {
        liveUnique.chunked(2)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("explore_spotify_screen"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("explore_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                    }
                    Text(
                        text = "Spotify Directory",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.setShowImportSpotifyModal(true) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentPlayPill,
                        contentColor = colors.onAccentPlayPill
                    ),
                    modifier = Modifier.testTag("import_spotify_url_button")
                ) {
                    Icon(Icons.Rounded.AddLink, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Import Spotify Playlist Link", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = searchFilter,
                    onValueChange = { searchFilter = it },
                    placeholder = {
                        Text("Search Spotify playlists or paste link...", color = colors.textMuted)
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textSecondary) },
                    trailingIcon = {
                        if (isSearchingExplore) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.accentPrimary
                            )
                        } else if (searchFilter.isNotEmpty()) {
                            IconButton(
                                onClick = { searchFilter = "" },
                                modifier = Modifier.testTag("explore_clear_filter_btn")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear filter", tint = colors.textSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.inputSurface,
                        unfocusedContainerColor = colors.inputSurface,
                        focusedBorderColor = colors.accentPrimary,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.accentPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("explore_filter_input")
                )
            }
        }

        item {
            val langChips = buildList {
                add("All" to "All (${allDirectory.size})")
                add("Tamil" to "Tamil (${languageCounts["Tamil"] ?: 0})")
                add("Malayalam" to "Malayalam (${languageCounts["Malayalam"] ?: 0})")
                add("Telugu" to "Telugu (${languageCounts["Telugu"] ?: 0})")
                add("Kannada" to "Kannada (${languageCounts["Kannada"] ?: 0})")
                add("English" to "English (${languageCounts["English"] ?: 0})")
                val hindiCount = languageCounts["Hindi"] ?: 0
                if (hindiCount > 0) add("Hindi" to "Hindi ($hindiCount)")
            }
            FilterChipBar(
                items = langChips,
                selectedId = selectedLanguage,
                onSelect = { selectedLanguage = it },
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
            )
        }

        item {
            FilterChipBar(
                items = listOf(
                    "all" to "All Moods",
                    "Trending" to "Trending",
                    "Romance & Chill" to "Romance & Chill",
                    "Party & BGM" to "Party & BGM",
                    "Composers & Singers" to "Composers",
                    "Era" to "Decades"
                ),
                selectedId = selectedCategory,
                onSelect = { selectedCategory = it },
                modifier = Modifier.padding(vertical = 6.dp)
            )
        }

        if (searchFilter.trim().length >= 2 && (isSearchingExplore || liveChunkedRows.isNotEmpty())) {
            item(key = "live_spotify_header") {
                SectionHeader(
                    title = if (isSearchingExplore && liveChunkedRows.isEmpty()) {
                        "Searching Spotify Playlists..."
                    } else {
                        "Live Spotify Results (${liveUnique.size})"
                    },
                    uppercase = true
                )
            }
            items(
                items = liveChunkedRows,
                key = { row -> "live_${row.first().id}" }
            ) { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { pl ->
                        val itemCard = SpotifyDirectoryItem(
                            id = pl.id,
                            name = pl.name,
                            description = pl.description,
                            category = "Spotify",
                            accentColor = pl.accentColor,
                            coverUrl = pl.coverUrl ?: TamilCatalogData.COVER_TRENDING,
                            spotifyPlaylistId = pl.spotifyPlaylistId.orEmpty(),
                            searchQuery = pl.name,
                            estimatedTracks = pl.songs.size,
                            official = true,
                            language = pl.language ?: "Spotify"
                        )
                        ExplorePlaylistCard(
                            item = itemCard,
                            showLanguageBadge = true,
                            onClick = { onOpenPlaylist(pl) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
            if (chunkedRows.isNotEmpty()) {
                item(key = "directory_playlists_header") {
                    Spacer(modifier = Modifier.height(6.dp))
                    SectionHeader(title = "Saved Directory (${filtered.size})", uppercase = true)
                }
            }
        }

        if (chunkedRows.isEmpty() && !isSearchingExplore && liveChunkedRows.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No playlists matched your filters.",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Try clearing the filter text or switching language.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            items(
                items = chunkedRows,
                key = { row -> row.first().id }
            ) { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { item ->
                        ExplorePlaylistCard(
                            item = item,
                            showLanguageBadge = selectedLanguage == "All",
                            onClick = {
                                val importedPl = importedById[item.id]
                                if (importedPl != null) {
                                    onOpenPlaylist(importedPl)
                                } else {
                                    onOpenDirectoryPlaylist(item.id)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ExplorePlaylistCard(
    item: SpotifyDirectoryItem,
    showLanguageBadge: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = IsaiTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.card,
        shadowElevation = if (colors.isDark) 0.dp else 3.dp,
        modifier = modifier
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("explore_item_${item.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            ) {
                CoverArt(
                    url = item.coverUrl,
                    title = item.name,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(10.dp),
                    accentColor = item.accentColor
                )
                if (showLanguageBadge) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.74f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = item.language,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF2BF0D2),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (item.official) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "Official Spotify playlist",
                            tint = Color(0xFF2BF0D2),
                            modifier = Modifier
                                .padding(4.dp)
                                .size(14.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleMedium,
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
}
