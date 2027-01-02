package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.audio.PlaybackUiState
import com.example.data.TamilMatching
import com.example.model.Song
import com.example.ui.theme.IsaiTheme
import com.example.ui.theme.MonoFont
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun CoverArt(
    url: String?,
    title: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
    accentColor: Long = 0xFF1EE3C3L,
    isPlayingOverlay: Boolean = false
) {
    val colors = IsaiTheme.colors
    val palette = remember(title, accentColor, colors.elevated) {
        val hueBase = Color(accentColor)
        val alt = when (abs(title.hashCode()) % 4) {
            0 -> Color(0xFF0EA5E9)
            1 -> Color(0xFFF59E0B)
            2 -> Color(0xFFEC4899)
            else -> Color(0xFF8B5CF6)
        }
        listOf(hueBase.copy(alpha = 0.72f), alt.copy(alpha = 0.48f), colors.elevated)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(palette)),
        contentAlignment = Alignment.Center
    ) {
        if (!url.isNullOrBlank()) {
            var showFallback by remember(url) { mutableStateOf(true) }
            if (showFallback) {
                FallbackArtworkInner(palette)
            }
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(url)
                    .crossfade(180)
                    .build(),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                onLoading = { showFallback = true },
                onSuccess = { showFallback = false },
                onError = { showFallback = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            FallbackArtworkInner(palette)
        }

        if (isPlayingOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.48f)),
                contentAlignment = Alignment.Center
            ) {
                EqualizerBars(barColor = colors.equalizerBar)
            }
        }
    }
}

@Composable
private fun FallbackArtworkInner(palette: List<Color>) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(palette)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.75f),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun EqualizerBars(
    modifier: Modifier = Modifier,
    barColor: Color = IsaiTheme.colors.equalizerBar
) {
    val transition = rememberInfiniteTransition(label = "eq")
    val b1 by transition.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "b1"
    )
    val b2 by transition.animateFloat(
        initialValue = 0.9f, targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse), label = "b2"
    )
    val b3 by transition.animateFloat(
        initialValue = 0.4f, targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "b3"
    )

    Row(
        modifier = modifier.height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(b1, b2, b3).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleY = frac
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    uppercase: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = IsaiTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (uppercase) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.1.sp
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (actionLabel != null && onActionClick != null) {
            Surface(
                onClick = onActionClick,
                shape = CircleShape,
                color = Color.Transparent,
                modifier = Modifier.testTag("section_action_${title.lowercase().replace(" ", "_")}")
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.linkColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
fun FilterChipBar(
    items: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = IsaiTheme.colors
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items.size) { index ->
            val (id, label) = items[index]
            val selected = id == selectedId
            FilterChip(
                selected = selected,
                onClick = { onSelect(id) },
                label = {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp)
                    )
                },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = colors.chipContainer,
                    labelColor = colors.textPrimary,
                    selectedContainerColor = colors.chipSelectedContainer,
                    selectedLabelColor = colors.chipSelectedContent
                ),
                border = if (!selected) {
                    FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = false,
                        borderColor = colors.border,
                        borderWidth = 1.dp
                    )
                } else null,
                modifier = Modifier.testTag("chip_${id}")
            )
        }
    }
}

@Composable
fun TrackRow(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    isOffline: Boolean,
    isDownloading: Boolean,
    indexNumber: Int? = null,
    showInlineLike: Boolean = false,
    showDuration: Boolean = true,
    showSourceBadge: Boolean = false,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onDownloadClick: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onAddToQueue: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenDsp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = IsaiTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isCurrent) colors.accentPrimary.copy(alpha = if (colors.isDark) 0.10f else 0.08f)
                else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag("track_row_${song.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (indexNumber != null) {
            Box(
                modifier = Modifier.width(26.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isCurrent && isPlaying) {
                    EqualizerBars(barColor = colors.equalizerBar)
                } else {
                    Text(
                        text = "$indexNumber",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = MonoFont,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (isCurrent) colors.accentPrimary else colors.textMuted
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
        }

        CoverArt(
            url = song.imageUrl,
            title = song.title,
            modifier = Modifier.size(46.dp),
            shape = RoundedCornerShape(8.dp),
            isPlayingOverlay = isCurrent && isPlaying && indexNumber == null
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = (-0.15).sp
                ),
                color = if (isCurrent) colors.accentPrimary else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (isOffline) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Downloaded offline",
                        tint = colors.accentPrimary,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (showSourceBadge) {
                    val (sourceLabel, sourceTint) = when {
                        song.spotifyTrackId != null || song.sourceType == "spotify-catalog" ->
                            "Spotify" to Color(0xFF1DB954)
                        song.id.startsWith("js_") || song.sourceType == "jiosaavn-aac" ->
                            "JioSaavn" to Color(0xFF2BF0D2)
                        song.id.startsWith("gn_") || song.sourceType == "gaana-catalog" || song.sourceType == "gaana-hls" ->
                            "Gaana" to Color(0xFFF97316)
                        else ->
                            "Full Audio" to colors.accentPrimary
                    }
                    Surface(
                        shape = CircleShape,
                        color = sourceTint.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = sourceLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = sourceTint,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }

        if (showDuration && song.durationSec > 0) {
            Text(
                text = TamilMatching.formatDuration(song.durationSec),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFont,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = colors.textMuted,
                modifier = Modifier.padding(start = 8.dp, end = 2.dp)
            )
        }

        if (showInlineLike) {
            IconButton(
                onClick = onToggleLike,
                modifier = Modifier.testTag("like_track_${song.id}")
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isLiked) "Remove from liked songs" else "Like song",
                    tint = if (isLiked) colors.heartLiked else colors.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (isDownloading) {
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colors.accentPrimary
                )
            }
        } else {
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("more_track_${song.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "More options for ${song.title}",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(colors.card)
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (isLiked) "Remove from Liked Songs" else "Add to Liked Songs",
                                color = colors.textPrimary
                            )
                        },
                        leadingIcon = {
                            Icon(
                                if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                null,
                                tint = if (isLiked) colors.heartLiked else colors.textSecondary
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleLike()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Add to Playlist", color = colors.textPrimary) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = colors.accentPrimary) },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isOffline) "Remove Offline Download" else "Download for Offline", color = colors.textPrimary) },
                        leadingIcon = {
                            Icon(
                                if (isOffline) Icons.Rounded.CheckCircle else Icons.Rounded.DownloadForOffline,
                                null,
                                tint = if (isOffline) colors.accentPrimary else colors.textSecondary
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDownloadClick()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Add to Up Next Queue", color = colors.textPrimary) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = colors.textSecondary) },
                        onClick = {
                            menuExpanded = false
                            onAddToQueue()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("View Artist (${song.composer})", color = colors.textPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Person, null, tint = colors.textSecondary) },
                        onClick = {
                            menuExpanded = false
                            onOpenArtist(song.composer)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Audio Studio", color = colors.accentPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.GraphicEq, null, tint = colors.accentPrimary) },
                        onClick = {
                            menuExpanded = false
                            onOpenDsp()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun MiniPlayerBar(
    playback: PlaybackUiState,
    positionFlow: StateFlow<Long>,
    dspActive: Boolean,
    onExpand: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpenDsp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = IsaiTheme.colors
    val song = playback.currentSong ?: return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .border(1.dp, colors.miniPlayerBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onExpand)
            .testTag("mini_player_bar"),
        shape = RoundedCornerShape(14.dp),
        color = colors.miniPlayerBg,
        tonalElevation = 0.dp,
        shadowElevation = if (colors.isDark) 10.dp else 6.dp
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val showDspShortcut = maxWidth >= 380.dp
            Column(modifier = Modifier.fillMaxWidth()) {
                MiniPlayerProgressBar(
                    positionFlow = positionFlow,
                    durationMs = playback.durationMs
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CoverArt(
                        url = song.imageUrl,
                        title = song.title,
                        modifier = Modifier.size(40.dp),
                        shape = RoundedCornerShape(8.dp)
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                playback.isResolvingStream -> "Loading stream..."
                                playback.playbackError != null -> playback.playbackError
                                else -> song.artist
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                            color = if (playback.playbackError != null) colors.danger else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (showDspShortcut) {
                        IconButton(
                            onClick = onOpenDsp,
                            modifier = Modifier.testTag("mini_player_dsp_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Equalizer,
                                contentDescription = "SoundAlive+ Audio Studio",
                                tint = if (dspActive) colors.accentPrimary else colors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier.testTag("mini_player_play_pause")
                    ) {
                        if (playback.isBuffering || playback.isResolvingStream) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.textPrimary
                            )
                        } else {
                            Icon(
                                imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onNext,
                        modifier = Modifier.testTag("mini_player_next")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = "Next track",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerProgressBar(
    positionFlow: StateFlow<Long>,
    durationMs: Long
) {
    val colors = IsaiTheme.colors
    val positionMs by positionFlow.collectAsStateWithLifecycle()
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
            .fillMaxWidth()
            .height(2.5.dp),
        color = colors.accentPrimary,
        trackColor = colors.border.copy(alpha = 0.45f)
    )
}

@Composable
fun WaveformSeekBar(
    trackSeed: String,
    progress: Float,
    isPlaying: Boolean,
    onScrubStart: (Float) -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = IsaiTheme.colors
    val barCount = 46

    val amplitudes = remember(trackSeed) {
        val baseHash = abs(trackSeed.hashCode())
        List(barCount) { idx ->
            val t = idx / barCount.toFloat()
            val wave1 = abs(sin((idx * 0.42 + (baseHash % 19) * 0.31)))
            val wave2 = abs(sin((idx * 0.87 + (baseHash % 37) * 0.17)))
            val envelope = 0.35f + 0.65f * sin(t * Math.PI).toFloat()
            (0.18f + 0.82f * ((wave1 * 0.6 + wave2 * 0.4).toFloat() * envelope)).coerceIn(0.15f, 1f)
        }
    }

    val pulse = if (isPlaying) {
        val pulseTransition = rememberInfiniteTransition(label = "wave_pulse")
        pulseTransition.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
            label = "pulse"
        ).value
    } else {
        1f
    }

    var latestFraction by remember { mutableFloatStateOf(progress) }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onScrubStart(frac)
                    onScrubEnd(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        latestFraction = frac
                        onScrubStart(frac)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        latestFraction = frac
                        onScrubChange(frac)
                    },
                    onDragEnd = {
                        onScrubEnd(latestFraction)
                    },
                    onDragCancel = {
                        onScrubEnd(latestFraction)
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        val centerY = h * 0.5f
        val slot = w / barCount
        val barWidth = (slot * 0.56f).coerceIn(2.dp.toPx(), 4.5.dp.toPx())
        val clampedProgress = progress.coerceIn(0f, 1f)
        val thumbX = clampedProgress * w

        val playedBrush = Brush.horizontalGradient(
            colors = listOf(colors.waveformPlayedStart, colors.waveformPlayedEnd),
            startX = 0f,
            endX = thumbX.coerceAtLeast(1f)
        )

        amplitudes.forEachIndexed { idx, amp ->
            val bx = idx * slot + (slot - barWidth) * 0.5f
            val barCenter = bx + barWidth * 0.5f
            val isPlayed = barCenter <= thumbX
            val nearPlayhead = isPlaying && abs(barCenter - thumbX) < slot * 2.5f
            val dynamicAmp = if (nearPlayhead) (amp * pulse).coerceIn(0.18f, 1f) else amp
            val barH = (h * 0.84f * dynamicAmp).coerceAtLeast(5.dp.toPx())

            drawRoundRect(
                brush = if (isPlayed) playedBrush else Brush.verticalGradient(
                    listOf(colors.waveformUnplayed, colors.waveformUnplayed)
                ),
                topLeft = Offset(bx, centerY - barH * 0.5f),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
            )
        }

        // Subtle horizontal baseline through unplayed portion
        drawLine(
            color = colors.waveformUnplayed.copy(alpha = 0.55f),
            start = Offset(thumbX, centerY),
            end = Offset(w, centerY),
            strokeWidth = 1.5.dp.toPx()
        )

        // Glowing circular thumb dot
        drawCircle(
            color = colors.waveformThumb.copy(alpha = 0.28f),
            radius = 10.dp.toPx(),
            center = Offset(thumbX, centerY)
        )
        drawCircle(
            color = colors.waveformThumb,
            radius = 5.5.dp.toPx(),
            center = Offset(thumbX, centerY)
        )
        drawCircle(
            color = Color.White,
            radius = 2.dp.toPx(),
            center = Offset(thumbX, centerY)
        )
    }
}
