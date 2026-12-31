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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ArtistProfile
import com.example.model.PlayingPlaylistContext
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.SectionHeader
import com.example.ui.components.TrackRow
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianElevated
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
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val likedSongs by viewModel.likedSongs.collectAsStateWithLifecycle()
    val offlineMap by viewModel.offlineTracksMap.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeSongDownloads.collectAsStateWithLifecycle()
    val likedIds = remember(likedSongs) { likedSongs.map { it.id }.toSet() }

    if (profile == null) {
        Box(
            modifier = Modifier.fillMaxSize().background(ObsidianBackground),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = EmeraldPrimary)
        }
        return
    }

    val artistCtxId = "artist-${profile.name}"
    val isArtistActive = playback.playingPlaylist?.id == artistCtxId && playback.currentSong != null
    val isArtistPlaying = isArtistActive && playback.isPlaying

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
                            listOf(
                                Color(0xFF215236),
                                ObsidianElevated,
                                ObsidianBackground
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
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
                            modifier = Modifier
                                .size(184.dp)
                                .shadow(20.dp, CircleShape),
                            shape = CircleShape
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${profile.tracks.size} songs · ${profile.albums.size} albums",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // Spotify Artist Action Row: right-aligned Shuffle + Green Play FAB
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(
                            onClick = {
                                if (profile.tracks.isNotEmpty()) {
                                    if (!playback.shuffleEnabled) {
                                        viewModel.playback.toggleShuffle()
                                    }
                                    val sh = profile.tracks.shuffled()
                                    viewModel.playSong(
                                        sh.first(),
                                        sh,
                                        PlayingPlaylistContext(artistCtxId, profile.name)
                                    )
                                }
                            }
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = "Shuffle artist",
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
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            onClick = {
                                if (isArtistActive) {
                                    viewModel.playback.togglePlayPause()
                                } else if (profile.tracks.isNotEmpty()) {
                                    viewModel.playSong(
                                        profile.tracks.first(),
                                        profile.tracks,
                                        PlayingPlaylistContext(artistCtxId, profile.name)
                                    )
                                }
                            },
                            shape = CircleShape,
                            color = EmeraldPrimary,
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(54.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isArtistPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isArtistPlaying) "Pause" else "Play All",
                                    tint = Color.Black,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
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
                                shape = RoundedCornerShape(8.dp)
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
            SectionHeader(title = "Popular")
        }

        itemsIndexed(profile.tracks, key = { idx, s -> "art_${s.id}_$idx" }) { idx, song ->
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
                showDuration = false,
                onClick = {
                    viewModel.playSong(song, profile.tracks, PlayingPlaylistContext(artistCtxId, profile.name))
                },
                onToggleLike = { viewModel.toggleLike(song) },
                onDownloadClick = { viewModel.downloadSong(song) },
                onAddToPlaylist = { viewModel.setSongForPlaylistModal(song) },
                onAddToQueue = { viewModel.playback.addToQueue(song) },
                onOpenArtist = onOpenArtist,
                onOpenDsp = { viewModel.setShowDspStudio(true) }
            )
        }
    }
}
