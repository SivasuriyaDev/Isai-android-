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
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.example.data.TamilCatalogData
import com.example.model.Playlist
import com.example.model.SpotifyDirectoryItem
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.FilterChipBar
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun ExploreSpotifyScreen(
    viewModel: MainViewModel,
    bottomContentPadding: Dp,
    onOpenDirectoryPlaylist: (String) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit
) {
    var selectedLanguage by remember { mutableStateOf("All") }
    var selectedCategory by remember { mutableStateOf("all") }
    var searchFilter by remember { mutableStateOf("") }

    val customPlaylists by viewModel.customPlaylists.collectAsStateWithLifecycle()
    val baseDirectory = TamilCatalogData.SPOTIFY_DIRECTORY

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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .testTag("explore_spotify_screen"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF154437), Color(0xFF0E261F), ObsidianBackground)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "Spotify Playlist Directory",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.setShowImportSpotifyModal(true) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color.Black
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
                        Text("Filter ${allDirectory.size} playlists by name or mood...", color = TextMuted)
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
                    trailingIcon = {
                        if (searchFilter.isNotEmpty()) {
                            IconButton(
                                onClick = { searchFilter = "" },
                                modifier = Modifier.testTag("explore_clear_filter_btn")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear filter", tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ObsidianCard,
                        unfocusedContainerColor = ObsidianCard,
                        focusedBorderColor = EmeraldPrimary,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = EmeraldPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("explore_filter_input")
                )
            }
        }

        // Language Filter Bar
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

        // Mood / Category Filter Bar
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

        if (chunkedRows.isEmpty()) {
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
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Try clearing the filter text or switching language.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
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
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF181818),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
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
                    shape = RoundedCornerShape(6.dp),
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
                            color = EmeraldBright,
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
                            tint = EmeraldBright,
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
}
