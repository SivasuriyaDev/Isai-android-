package com.example.ui.screens

import android.media.AudioManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.example.data.TamilMatching
import com.example.model.RepeatMode
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.EqualizerBars
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun FullScreenPlayerDialog(
    viewModel: MainViewModel,
    onDismiss: () -> Unit,
    onOpenDspStudio: () -> Unit,
    onOpenArtist: (String) -> Unit
) {
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val likedSongs by viewModel.likedSongs.collectAsStateWithLifecycle()
    val offlineMap by viewModel.offlineTracksMap.collectAsStateWithLifecycle()
    val dspState by viewModel.dspState.collectAsStateWithLifecycle()
    val deviceVolume by viewModel.deviceVolume.collectAsStateWithLifecycle()

    val song = playback.currentSong
    if (song == null) {
        onDismiss()
        return
    }

    val isLiked = likedSongs.any { it.id == song.id }
    val isOffline = offlineMap.containsKey(viewModel.repository.offlineManager.buildTrackKey(song))
    var showQueue by remember { mutableStateOf(false) }

    val artScale by animateFloatAsState(
        targetValue = if (playback.isPlaying) 1f else 0.93f,
        animationSpec = tween(260),
        label = "art_scale"
    )

    var isDraggingVolume by remember { mutableStateOf(false) }
    var dragVolumeFraction by remember { mutableFloatStateOf(deviceVolume.fraction) }
    val displayVolumeFraction = if (isDraggingVolume) dragVolumeFraction else deviceVolume.fraction

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.volumeControlStream = AudioManager.STREAM_MUSIC
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF283A2F), Color(0xFF161A17), ObsidianBackground)
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .testTag("full_screen_player")
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("player_collapse_btn")
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Minimize player", tint = TextPrimary, modifier = Modifier.size(30.dp))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "PLAYING FROM",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Text(
                            text = playback.playingPlaylist?.name ?: song.album,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { showQueue = !showQueue },
                        modifier = Modifier.testTag("player_toggle_queue_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Up Next Queue",
                            tint = if (showQueue) EmeraldBright else TextPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (showQueue) {
                    // Up Next Queue View
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ObsidianElevated.copy(alpha = 0.92f),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                            Text(
                                text = "Up Next (${playback.queue.size} tracks)",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Spacer(Modifier.height(10.dp))
                            LazyColumn(modifier = Modifier.weight(1f)) {
                                itemsIndexed(playback.queue, key = { idx, q -> "${q.id}_$idx" }) { _, qSong ->
                                    val active = qSong.id == song.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.playSong(qSong, playback.queue, playback.playingPlaylist) }
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CoverArt(
                                            url = qSong.imageUrl,
                                            title = qSong.title,
                                            modifier = Modifier.size(44.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = qSong.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (active) EmeraldBright else TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = qSong.artist,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (active && playback.isPlaying) {
                                            EqualizerBars()
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Large Artwork Hero
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CoverArt(
                            url = song.imageUrl,
                            title = song.title,
                            modifier = Modifier
                                .fillMaxWidth(0.88f)
                                .aspectRatio(1f)
                                .scale(artScale)
                                .shadow(24.dp, RoundedCornerShape(10.dp)),
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Title, Artist & Like
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = song.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable {
                                onDismiss()
                                onOpenArtist(song.composer)
                            }
                        )
                    }

                    IconButton(
                        onClick = { viewModel.toggleLike(song) },
                        modifier = Modifier.testTag("player_like_btn")
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Like track",
                            tint = if (isLiked) EmeraldPrimary else TextSecondary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Audio Quality + C++ DSP Engine Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ObsidianElevated,
                        modifier = Modifier.border(1.dp, ObsidianBorder, CircleShape)
                    ) {
                        Text(
                            text = when {
                                isOffline -> "OFFLINE ${song.bitrateLabel ?: "AAC"}"
                                else -> song.bitrateLabel ?: "320 kbps AAC"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldBright,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    Surface(
                        onClick = onOpenDspStudio,
                        shape = CircleShape,
                        color = if (!dspState.masterBypass) EmeraldPrimary.copy(alpha = 0.2f) else ObsidianElevated,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("player_open_dsp_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.Equalizer, null, tint = EmeraldBright, modifier = Modifier.size(14.dp))
                            Text(
                                text = if (dspState.masterBypass) "C++ DSP Bypassed" else "C++ DSP Active",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (dspState.masterBypass) TextSecondary else EmeraldBright
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Progress Slider + Timestamps (isolated recomposition scope)
                PlayerSeekSection(
                    positionFlow = viewModel.playbackPositionMs,
                    durationMs = playback.durationMs,
                    onSeek = { viewModel.playback.seekTo(it) }
                )

                playback.playbackError?.let { err ->
                    Spacer(Modifier.height(4.dp))
                    Text(err, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFCA5A5))
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Main Transport Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { viewModel.playback.toggleShuffle() },
                        modifier = Modifier.testTag("player_shuffle_btn")
                    ) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (playback.shuffleEnabled) EmeraldPrimary else TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    IconButton(
                        onClick = { viewModel.playback.skipPrevious() },
                        modifier = Modifier.size(54.dp).testTag("player_prev_btn")
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = TextPrimary, modifier = Modifier.size(38.dp))
                    }

                    Surface(
                        onClick = { viewModel.playback.togglePlayPause() },
                        shape = CircleShape,
                        color = Color.White,
                        shadowElevation = 10.dp,
                        modifier = Modifier.size(66.dp).testTag("player_play_pause_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (playback.isBuffering || playback.isResolvingStream) {
                                CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                            } else {
                                Icon(
                                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                    tint = Color.Black,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { viewModel.playback.skipNext() },
                        modifier = Modifier.size(54.dp).testTag("player_next_btn")
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = TextPrimary, modifier = Modifier.size(38.dp))
                    }

                    IconButton(
                        onClick = { viewModel.playback.cycleRepeatMode() },
                        modifier = Modifier.testTag("player_repeat_btn")
                    ) {
                        Icon(
                            imageVector = if (playback.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat mode",
                            tint = if (playback.repeatMode != RepeatMode.OFF) EmeraldPrimary else TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Synced Device Media Volume Control Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { viewModel.toggleAppVolumeMute() },
                        modifier = Modifier.testTag("player_volume_mute_btn")
                    ) {
                        val volumeIcon = when {
                            displayVolumeFraction <= 0.001f -> Icons.AutoMirrored.Rounded.VolumeOff
                            displayVolumeFraction < 0.45f -> Icons.AutoMirrored.Rounded.VolumeDown
                            else -> Icons.AutoMirrored.Rounded.VolumeUp
                        }
                        Icon(
                            imageVector = volumeIcon,
                            contentDescription = if (displayVolumeFraction <= 0.001f) "Unmute volume" else "Mute volume",
                            tint = if (displayVolumeFraction <= 0.001f) TextMuted else TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Slider(
                        value = displayVolumeFraction,
                        onValueChange = { next ->
                            isDraggingVolume = true
                            dragVolumeFraction = next
                            viewModel.setAppVolumeFraction(next)
                        },
                        onValueChangeFinished = {
                            isDraggingVolume = false
                            viewModel.refreshDeviceVolume()
                        },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = TextPrimary,
                            activeTrackColor = EmeraldPrimary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("player_volume_slider")
                    )
                    Text(
                        text = "${(displayVolumeFraction * 100f).toInt().coerceIn(0, 100)}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.width(36.dp)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Bottom Utility Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewModel.downloadSong(song) }) {
                        Icon(
                            imageVector = if (isOffline) Icons.Rounded.CheckCircle else Icons.Rounded.DownloadForOffline,
                            contentDescription = "Offline download",
                            tint = if (isOffline) EmeraldPrimary else TextSecondary
                        )
                    }
                    Surface(
                        onClick = onOpenDspStudio,
                        shape = CircleShape,
                        color = ObsidianCard,
                        modifier = Modifier
                            .border(1.dp, EmeraldPrimary.copy(alpha = 0.4f), CircleShape)
                            .testTag("player_studio_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Equalizer, null, tint = EmeraldBright, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Open C++ Audio Studio",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.setSongForPlaylistModal(song) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = "Add to playlist",
                            tint = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerSeekSection(
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    onSeek: (Long) -> Unit
) {
    val positionMs by positionFlow.collectAsStateWithLifecycle()
    val safeDurationMs = durationMs.coerceAtLeast(1000L)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val liveFraction = (positionMs.toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f)
    val displayFraction = if (isScrubbing) scrubFraction else liveFraction
    val displayPosMs = if (isScrubbing) (scrubFraction * safeDurationMs).toLong() else positionMs

    Slider(
        value = displayFraction,
        onValueChange = {
            isScrubbing = true
            scrubFraction = it
        },
        onValueChangeFinished = {
            onSeek((scrubFraction * safeDurationMs).toLong())
            isScrubbing = false
        },
        colors = SliderDefaults.colors(
            thumbColor = TextPrimary,
            activeTrackColor = TextPrimary,
            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
        ),
        modifier = Modifier.fillMaxWidth().testTag("player_seek_slider")
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = TamilMatching.formatDurationMs(displayPosMs),
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
        Text(
            text = TamilMatching.formatDurationMs(safeDurationMs),
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}
