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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ArtistProfile
import com.example.model.PlayingPlaylistContext
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.SectionHeader
import com.example.ui.components.TrackRow
import com.example.ui.theme.IsaiTheme

@Composable
fun ArtistScreen(
    profile: ArtistProfile?,
    isLoading: Boolean,
    viewModel: MainViewModel,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit
) {
    val colors = IsaiTheme.colors
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val likedSongs by viewModel.likedSongs.collectAsStateWithLifecycle()
    val offlineMap by viewModel.offlineTracksMap.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeSongDownloads.collectAsStateWithLifecycle()
    val likedIds = remember(likedSongs) { likedSongs.map { it.id }.toSet() }

    if (profile == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = colors.accentPrimary)
        }
        return
    }

    val artistCtxId = "artist-${profile.name}"
    val isArtistActive = playback.playingPlaylist?.id == artistCtxId && playback.currentSong != null
    val isArtistPlaying = isArtistActive && playback.isPlaying

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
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
                                colors.accentPrimary.copy(alpha = if (colors.isDark) 0.24f else 0.14f),
                                colors.background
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
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                        }
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.accentPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CoverArt(
                            url = profile.coverUrl,
                            title = profile.name,
                            modifier = Modifier
                                .size(176.dp)
                                .shadow(if (colors.isDark) 20.dp else 10.dp, CircleShape),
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
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${profile.tracks.size} songs · ${profile.albums.size} albums",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        Surface(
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
                            },
                            shape = CircleShape,
                            color = if (playback.shuffleEnabled) colors.accentPrimary.copy(alpha = 0.16f) else colors.card,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(42.dp)
                                .border(
                                    1.dp,
                                    if (playback.shuffleEnabled) colors.accentPrimary else colors.border,
                                    CircleShape
                                )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = "Shuffle artist",
                                    tint = if (playback.shuffleEnabled) colors.accentPrimary else colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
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
                            color = colors.accentPlayPill,
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isArtistPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isArtistPlaying) "Pause" else "Play All",
                                    tint = colors.onAccentPlayPill,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (profile.albums.isNotEmpty()) {
            item {
                SectionHeader(title = "Albums & Soundtracks", uppercase = true)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(profile.albums) { album ->
                        Column(modifier = Modifier.width(124.dp)) {
                            CoverArt(
                                url = album.imageUrl,
                                title = album.name,
                                modifier = Modifier
                                    .size(124.dp)
                                    .shadow(if (colors.isDark) 0.dp else 4.dp, RoundedCornerShape(12.dp)),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = album.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${album.year} · ${album.trackCount} tracks",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            SectionHeader(title = "Popular", uppercase = true)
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
                showDuration = true,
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
