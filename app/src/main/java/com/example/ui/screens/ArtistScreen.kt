package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.ArtistProfile
import com.example.model.PlayingPlaylistContext
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.SectionHeader
import com.example.ui.components.TrackRow
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ArtistScreen(
    profile: ArtistProfile?,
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

    if (profile == null) {
        Box(
            modifier = Modifier.fillMaxSize().background(ObsidianBackground),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = EmeraldPrimary)
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .testTag("artist_screen"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF1A3A27), ObsidianBackground)
                        )
                    )
                    .padding(16.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("artist_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                        }
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = EmeraldBright)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CoverArt(
                            url = profile.coverUrl,
                            title = profile.name,
                            modifier = Modifier.size(164.dp),
                            shape = CircleShape
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "${profile.tracks.size} Tamil tracks · ${profile.albums.size} soundtracks",
                        style = MaterialTheme.typography.bodyMedium,
                        color = EmeraldBright
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (profile.tracks.isNotEmpty()) {
                                    viewModel.playSong(
                                        profile.tracks.first(),
                                        profile.tracks,
                                        PlayingPlaylistContext("artist-${profile.name}", profile.name)
                                    )
                                }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color.Black),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play All", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                if (profile.tracks.isNotEmpty()) {
                                    val sh = profile.tracks.shuffled()
                                    viewModel.playSong(
                                        sh.first(),
                                        sh,
                                        PlayingPlaylistContext("artist-${profile.name}", profile.name)
                                    )
                                }
                            },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Shuffle, null, tint = EmeraldBright, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Shuffle", color = TextPrimary)
                        }
                    }
                }
            }
        }

        if (profile.albums.isNotEmpty()) {
            item {
                SectionHeader(title = "Albums & Soundtracks")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(profile.albums) { album ->
                        Column(modifier = Modifier.width(128.dp)) {
                            CoverArt(
                                url = album.imageUrl,
                                title = album.name,
                                modifier = Modifier.size(128.dp),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = album.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${album.year} · ${album.trackCount} tracks",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            SectionHeader(title = "Popular Tracks")
        }

        itemsIndexed(profile.tracks, key = { idx, s -> "art_${s.id}_$idx" }) { idx, song ->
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
                    viewModel.playSong(song, profile.tracks, PlayingPlaylistContext("artist-${profile.name}", profile.name))
                },
                onToggleLike = { viewModel.toggleLike(song) },
                onDownloadClick = { viewModel.downloadSong(song) },
                onAddToPlaylist = { viewModel.setSongForPlaylistModal(song) },
                onAddToQueue = { viewModel.playback.addToQueue(song) },
                onOpenArtist = onOpenArtist,
                onOpenDsp = { viewModel.setShowDspStudio(true) },
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}
