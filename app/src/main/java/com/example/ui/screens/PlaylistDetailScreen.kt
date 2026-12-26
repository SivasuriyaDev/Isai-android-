package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.TamilMatching
import com.example.model.PlayingPlaylistContext
import com.example.model.Playlist
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.TrackRow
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
fun PlaylistDetailScreen(
    playlist: Playlist,
    isLoading: Boolean,
    viewModel: MainViewModel,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit
) {
    val playback by viewModel.playbackState.collectAsState()
    val likedSongs by viewModel.likedSongs.collectAsState()
    val offlineMap by viewModel.offlineTracksMap.collectAsState()
    val activeDownloads by viewModel.activeSongDownloads.collectAsState()
    val dlProgress by viewModel.playlistDownloadProgress.collectAsState()

    var filterText by remember(playlist.id) { mutableStateOf("") }
    val filteredSongs = remember(playlist.songs, filterText) {
        if (filterText.isBlank()) playlist.songs
        else {
            val q = filterText.trim().lowercase(Locale.US)
            playlist.songs.filter {
                "${it.title} ${it.artist} ${it.album} ${it.composer}".lowercase(Locale.US).contains(q)
            }
        }
    }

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
                            listOf(accent.copy(alpha = 0.42f), ObsidianBackground)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("playlist_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                        }
                        if (isLoading) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = EmeraldBright)
                                Text("Syncing live tracks...", style = MaterialTheme.typography.labelMedium, color = EmeraldBright)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CoverArt(
                            url = playlist.coverUrl,
                            title = playlist.name,
                            modifier = Modifier.size(190.dp),
                            shape = RoundedCornerShape(16.dp),
                            accentColor = playlist.accentColor
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${playlist.songs.size} tracks · ${TamilMatching.formatTotalPlaylistDuration(playlist.songs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Action Buttons Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { viewModel.playPlaylist(playlist, shuffle = false) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color.Black),
                            modifier = Modifier.weight(1f).testTag("playlist_play_all_btn")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { viewModel.playPlaylist(playlist, shuffle = true) },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).testTag("playlist_shuffle_btn")
                        ) {
                            Icon(Icons.Rounded.Shuffle, null, tint = EmeraldBright, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Shuffle", color = TextPrimary)
                        }
                        val allDownloaded = remember(playlist.songs, offlineMap) {
                            playlist.songs.isNotEmpty() && playlist.songs.all { s ->
                                offlineMap.containsKey(viewModel.repository.offlineManager.buildTrackKey(s))
                            }
                        }
                        IconButton(
                            onClick = { viewModel.downloadPlaylistOffline(playlist) },
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (allDownloaded) EmeraldPrimary else ObsidianBorder,
                                    CircleShape
                                )
                                .testTag("playlist_download_all_btn")
                        ) {
                            Icon(
                                imageVector = if (allDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                contentDescription = if (allDownloaded) "Playlist saved offline" else "Download playlist offline",
                                tint = if (allDownloaded) EmeraldPrimary else TextPrimary
                            )
                        }
                    }

                    // Offline Download Progress Banner
                    dlProgress?.takeIf { it.playlistId == playlist.id }?.let { prog ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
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
                                    modifier = Modifier.fillMaxWidth().height(4.dp),
                                    color = EmeraldPrimary,
                                    trackColor = ObsidianBorder
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = filterText,
                        onValueChange = { filterText = it },
                        placeholder = { Text("Filter tracks inside playlist...", color = TextMuted) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = TextSecondary) },
                        trailingIcon = {
                            if (filterText.isNotEmpty()) {
                                IconButton(onClick = { filterText = "" }) {
                                    Icon(Icons.Rounded.Close, "Clear filter", tint = TextSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = ObsidianCard,
                            unfocusedContainerColor = ObsidianCard,
                            focusedBorderColor = EmeraldPrimary,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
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

        itemsIndexed(filteredSongs, key = { idx, s -> "${s.id}_$idx" }) { idx, song ->
            val offlineKey = viewModel.repository.offlineManager.buildTrackKey(song)
            TrackRow(
                song = song,
                isCurrent = playback.currentSong?.id == song.id,
                isPlaying = playback.isPlaying && playback.currentSong?.id == song.id,
                isLiked = likedSongs.any { it.id == song.id },
                isOffline = offlineMap.containsKey(offlineKey),
                isDownloading = activeDownloads.contains(song.id),
                indexNumber = idx + 1,
                onClick = {
                    viewModel.playSong(song, playlist.songs, PlayingPlaylistContext(playlist.id, playlist.name))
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
