package com.example.ui.screens

import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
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
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.TamilMatching
import com.example.model.RepeatMode
import com.example.ui.MainViewModel
import com.example.ui.components.CoverArt
import com.example.ui.components.EqualizerBars
import com.example.ui.components.WaveformSeekBar
import com.example.ui.theme.IsaiTheme
import com.example.ui.theme.MonoFont
import kotlinx.coroutines.flow.StateFlow

@Composable
fun FullScreenPlayerDialog(
    viewModel: MainViewModel,
    onDismiss: () -> Unit,
    onOpenDspStudio: () -> Unit,
    onOpenArtist: (String) -> Unit
) {
    val colors = IsaiTheme.colors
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

    DisposableEffect(Unit) {
        viewModel.playback.setFullPlayerVisible(true)
        onDispose {
            viewModel.playback.setFullPlayerVisible(false)
        }
    }

    val isLiked = likedSongs.any { it.id == song.id }
    val isOffline = offlineMap.containsKey(viewModel.repository.offlineManager.buildTrackKey(song))
    var showQueue by remember { mutableStateOf(false) }
    var showVolumeBar by remember { mutableStateOf(false) }
    var overflowExpanded by remember { mutableStateOf(false) }

    val artScale by animateFloatAsState(
        targetValue = if (playback.isPlaying) 1f else 0.94f,
        animationSpec = tween(240),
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
                        listOf(colors.playerGradientTop, colors.playerGradientBottom)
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
                // Top Bar: < NOW PLAYING ...
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("player_collapse_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Minimize player",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Text(
                        text = if (showQueue) "UP NEXT QUEUE" else "NOW PLAYING",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.6.sp
                        ),
                        color = colors.textPrimary
                    )

                    Box {
                        IconButton(
                            onClick = { overflowExpanded = true },
                            modifier = Modifier.testTag("player_more_btn")
                        ) {
                            Icon(
                                Icons.Rounded.MoreHoriz,
                                contentDescription = "More player options",
                                tint = colors.textPrimary
                            )
                        }
                        DropdownMenu(
                            expanded = overflowExpanded,
                            onDismissRequest = { overflowExpanded = false },
                            modifier = Modifier.background(colors.card)
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (showQueue) "Show Artwork" else "Show Up Next Queue", color = colors.textPrimary) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = colors.accentPrimary) },
                                onClick = {
                                    overflowExpanded = false
                                    showQueue = !showQueue
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("SoundAlive+ DSP Studio", color = colors.textPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.Equalizer, null, tint = colors.accentPrimary) },
                                onClick = {
                                    overflowExpanded = false
                                    onOpenDspStudio()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isOffline) "Remove Offline Download" else "Download Offline", color = colors.textPrimary) },
                                leadingIcon = {
                                    Icon(
                                        if (isOffline) Icons.Rounded.CheckCircle else Icons.Rounded.DownloadForOffline,
                                        null,
                                        tint = if (isOffline) colors.accentPrimary else colors.textSecondary
                                    )
                                },
                                onClick = {
                                    overflowExpanded = false
                                    viewModel.downloadSong(song)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("View Artist (${song.composer})", color = colors.textPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.Person, null, tint = colors.textSecondary) },
                                onClick = {
                                    overflowExpanded = false
                                    onDismiss()
                                    onOpenArtist(song.composer)
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (showQueue) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.card,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .border(1.dp, colors.border, RoundedCornerShape(18.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "Up Next (${playback.queue.size} tracks)",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Spacer(Modifier.height(10.dp))
                            LazyColumn(modifier = Modifier.weight(1f)) {
                                itemsIndexed(playback.queue, key = { idx, q -> "${q.id}_$idx" }) { _, qSong ->
                                    val active = qSong.id == song.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { viewModel.playSong(qSong, playback.queue, playback.playingPlaylist) }
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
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
                                                color = if (active) colors.accentPrimary else colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = qSong.artist,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (active && playback.isPlaying) {
                                            EqualizerBars(barColor = colors.equalizerBar)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Large Artwork Hero with subtle gradient glow rim
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.84f)
                                .aspectRatio(1f)
                                .scale(artScale)
                                .shadow(
                                    elevation = if (colors.isDark) 26.dp else 18.dp,
                                    shape = RoundedCornerShape(22.dp),
                                    ambientColor = colors.artBorderStart,
                                    spotColor = colors.artBorderEnd
                                )
                                .border(
                                    width = if (colors.isDark) 2.dp else 1.dp,
                                    brush = Brush.linearGradient(listOf(colors.artBorderStart, colors.artBorderEnd)),
                                    shape = RoundedCornerShape(22.dp)
                                )
                                .padding(if (colors.isDark) 2.dp else 0.dp)
                        ) {
                            CoverArt(
                                url = song.imageUrl,
                                title = song.title,
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Title, Artist & Playlist / Like Icons matching reference
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { viewModel.setSongForPlaylistModal(song) },
                        modifier = Modifier.testTag("player_add_playlist_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = "Add to playlist",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            .clickable {
                                onDismiss()
                                onOpenArtist(song.composer)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = song.artist,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }

                    IconButton(
                        onClick = { viewModel.toggleLike(song) },
                        modifier = Modifier.testTag("player_like_btn")
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Like track",
                            tint = if (isLiked) colors.heartLiked else colors.textSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Waveform Seek Section
                PlayerWaveformSection(
                    trackSeed = song.id,
                    positionFlow = viewModel.playbackPositionMs,
                    durationMs = playback.durationMs,
                    isPlaying = playback.isPlaying,
                    onSeek = { viewModel.playback.seekTo(it) }
                )

                playback.playbackError?.let { err ->
                    Spacer(Modifier.height(4.dp))
                    Text(err, style = MaterialTheme.typography.bodySmall, color = colors.danger)
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Main Transport Row with Glowing Gradient Play/Pause Circle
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
                            tint = if (playback.shuffleEnabled) colors.accentPrimary else colors.textSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = { viewModel.playback.skipPrevious() },
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("player_prev_btn")
                    ) {
                        Icon(
                            Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Surface(
                        onClick = { viewModel.playback.togglePlayPause() },
                        shape = CircleShape,
                        color = Color.Transparent,
                        shadowElevation = 14.dp,
                        modifier = Modifier
                            .size(66.dp)
                            .background(
                                brush = Brush.linearGradient(listOf(colors.playBtnStart, colors.playBtnEnd)),
                                shape = CircleShape
                            )
                            .testTag("player_play_pause_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (playback.isBuffering || playback.isResolvingStream) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(26.dp),
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { viewModel.playback.skipNext() },
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("player_next_btn")
                    ) {
                        Icon(
                            Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    IconButton(
                        onClick = { viewModel.playback.cycleRepeatMode() },
                        modifier = Modifier.testTag("player_repeat_btn")
                    ) {
                        Icon(
                            imageVector = if (playback.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat mode",
                            tint = if (playback.repeatMode != RepeatMode.OFF) colors.accentPrimary else colors.textSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Expandable Device Media Volume Slider
                AnimatedVisibility(visible = showVolumeBar) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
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
                                tint = if (displayVolumeFraction <= 0.001f) colors.textMuted else colors.textSecondary,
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
                                thumbColor = colors.accentPrimary,
                                activeTrackColor = colors.accentPrimary,
                                inactiveTrackColor = colors.border
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("player_volume_slider")
                        )
                        Text(
                            text = "${(displayVolumeFraction * 100f).toInt().coerceIn(0, 100)}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            modifier = Modifier.width(36.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Bottom Utility Card matching the Lyrics / Audio card in Screen 3
                Surface(
                    onClick = { showQueue = !showQueue },
                    shape = RoundedCornerShape(16.dp),
                    color = colors.card,
                    shadowElevation = if (colors.isDark) 0.dp else 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "PLAYING FROM · ${(playback.playingPlaylist?.name ?: song.album).uppercase()}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.9.sp
                                ),
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Toggle queue",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${song.album} (${song.year})",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = (if (isOffline) "OFFLINE · " else "") +
                                        (song.bitrateLabel ?: "320 kbps AAC") +
                                        if (!dspState.masterBypass) " · DSP Active" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (!dspState.masterBypass) colors.accentPrimary else colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { showVolumeBar = !showVolumeBar },
                                    modifier = Modifier.testTag("player_toggle_volume_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = "Volume control",
                                        tint = if (showVolumeBar) colors.accentPrimary else colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onOpenDspStudio,
                                    modifier = Modifier.testTag("player_studio_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Equalizer,
                                        contentDescription = "Open SoundAlive+ DSP Studio",
                                        tint = if (!dspState.masterBypass) colors.accentPrimary else colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { showQueue = !showQueue },
                                    modifier = Modifier.testTag("player_toggle_queue_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                        contentDescription = "Up Next Queue",
                                        tint = if (showQueue) colors.accentPrimary else colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerWaveformSection(
    trackSeed: String,
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit
) {
    val colors = IsaiTheme.colors
    val positionMs by positionFlow.collectAsStateWithLifecycle()
    val safeDurationMs = durationMs.coerceAtLeast(1000L)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val liveFraction = (positionMs.toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f)
    val displayFraction = if (isScrubbing) scrubFraction else liveFraction
    val displayPosMs = if (isScrubbing) (scrubFraction * safeDurationMs).toLong() else positionMs
    val remainingMs = (safeDurationMs - displayPosMs).coerceAtLeast(0L)

    Column(modifier = Modifier.fillMaxWidth()) {
        WaveformSeekBar(
            trackSeed = trackSeed,
            progress = displayFraction,
            isPlaying = isPlaying,
            onScrubStart = { frac ->
                isScrubbing = true
                scrubFraction = frac
            },
            onScrubChange = { frac ->
                scrubFraction = frac
            },
            onScrubEnd = { frac ->
                onSeek((frac * safeDurationMs).toLong())
                isScrubbing = false
            },
            modifier = Modifier.testTag("player_seek_slider")
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = TamilMatching.formatDurationMs(displayPosMs),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFont,
                    fontSize = 11.5.sp
                ),
                color = colors.textSecondary
            )
            Text(
                text = "-${TamilMatching.formatDurationMs(remainingMs)}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFont,
                    fontSize = 11.5.sp
                ),
                color = colors.textSecondary
            )
        }
    }
}
