package com.example.ui.screens

import android.media.AudioManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.example.audio.ADAPT_TEST_BANDS
import com.example.audio.AdaptSoundPreset
import com.example.audio.AdaptSoundTester
import com.example.audio.AdaptTargetMode
import com.example.audio.AudioOutputRoute
import com.example.audio.BassMode
import com.example.audio.CompressorMode
import com.example.audio.DSP_SOUND_PROFILES
import com.example.audio.DetectedAudioOutput
import com.example.audio.DspState
import com.example.audio.DspTelemetry
import com.example.audio.EQ_BAND_LABELS
import com.example.audio.EarSide
import com.example.audio.NativeDspBridge
import com.example.audio.ReverbPreset
import com.example.audio.SpatialMode
import com.example.audio.TubeMode
import com.example.audio.UhqMode
import com.example.audio.applyAdaptSoundPreset
import com.example.audio.applyBassMode
import com.example.audio.applyCompressorMode
import com.example.audio.applyProfile
import com.example.audio.applyReverbPreset
import com.example.audio.applySpatialMode
import com.example.audio.applyTubeMode
import com.example.audio.applyUhqMode
import com.example.ui.MainViewModel
import com.soundengine.config.PlaybackBackend
import com.soundengine.config.SoundAlivePreset
import com.soundengine.config.SoundEngineConfig
import com.soundengine.config.SoundEngineSnapshot
import com.soundengine.dsp.EqBandInfo
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RoseAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletAccent
import com.example.ui.theme.WarmAmber
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioStudioDialog(
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val dspState by viewModel.dspState.collectAsStateWithLifecycle()
    val soundEngineConfig by viewModel.soundEngineConfig.collectAsStateWithLifecycle()
    val soundEngineSnapshot by viewModel.soundEngineSnapshot.collectAsStateWithLifecycle()
    val currentOutput by viewModel.currentAudioOutput.collectAsStateWithLifecycle()
    val autoOutputEnabled by viewModel.autoDspOutputEnabled.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    var telemetry by remember { mutableStateOf(DspTelemetry()) }
    val freqCurve = remember(dspState) { NativeDspBridge.computeFrequencyResponse(64) }
    var selectedSectionTab by remember { mutableIntStateOf(0) }
    var showAdaptWizard by remember { mutableStateOf(false) }

    LaunchedEffect(playback.isPlaying) {
        if (playback.isPlaying) {
            NativeDspBridge.setTelemetryEnabled(true)
            try {
                while (playback.isPlaying) {
                    telemetry = NativeDspBridge.readTelemetry()
                    delay(100L)
                }
            } finally {
                NativeDspBridge.setTelemetryEnabled(false)
            }
        } else {
            NativeDspBridge.setTelemetryEnabled(false)
            telemetry = NativeDspBridge.readTelemetry()
        }
    }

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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBackground)
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("audio_studio_dialog")
        ) {
            // Top Studio Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianSurface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("dsp_close_btn")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Audio Studio", tint = TextPrimary)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Equalizer, null, tint = EmeraldBright, modifier = Modifier.size(18.dp))
                        Text("SoundAlive+ DSP Studio", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { viewModel.updateDsp { DspState() } },
                        modifier = Modifier.testTag("dsp_reset_btn")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset to SoundAlive+ default", tint = TextSecondary)
                    }
                    Switch(
                        checked = !dspState.masterBypass,
                        onCheckedChange = { enabled ->
                            viewModel.updateDsp { it.copy(masterBypass = !enabled) }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = EmeraldPrimary
                        ),
                        modifier = Modifier.testTag("dsp_master_switch")
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Real-time C++ FFT Spectrum + Analytical Frequency Response Graph + Active Engine Badges
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ObsidianCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TelemetryBadge("PEAK", String.format(Locale.US, "%.1f dB", telemetry.peakDb), EmeraldBright)
                                TelemetryBadge("RMS", String.format(Locale.US, "%.1f dB", telemetry.rmsDb), CyanAccent)
                                TelemetryBadge("GR", String.format(Locale.US, "-%.1f dB", telemetry.gainReductionDb), WarmAmber)
                                TelemetryBadge("PHASE", String.format(Locale.US, "%+.2f", telemetry.stereoCorrelation), VioletAccent)
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(144.dp)
                                    .background(ObsidianBackground, RoundedCornerShape(12.dp))
                                    .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                                    .padding(8.dp)
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val w = size.width
                                    val h = size.height
                                    val midY = h * 0.5f

                                    drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, h * 0.2f), Offset(w, h * 0.2f), 1f)
                                    drawLine(Color.White.copy(alpha = 0.16f), Offset(0f, midY), Offset(w, midY), 1.5f)
                                    drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, h * 0.8f), Offset(w, h * 0.8f), 1f)

                                    val bins = telemetry.spectrumBins
                                    if (bins.isNotEmpty()) {
                                        val barSlot = w / bins.size
                                        val barW = (barSlot * 0.65f).coerceAtLeast(3f)
                                        bins.forEachIndexed { idx, mag ->
                                            val bh = (mag * h * 0.9f).coerceIn(2f, h)
                                            val bx = idx * barSlot + (barSlot - barW) * 0.5f
                                            drawRoundRect(
                                                brush = Brush.verticalGradient(
                                                    listOf(EmeraldBright.copy(alpha = 0.85f), EmeraldPrimary.copy(alpha = 0.28f))
                                                ),
                                                topLeft = Offset(bx, h - bh),
                                                size = Size(barW, bh),
                                                cornerRadius = CornerRadius(3f, 3f)
                                            )
                                        }
                                    }

                                    if (freqCurve.size >= 2) {
                                        val path = Path()
                                        freqCurve.forEachIndexed { idx, db ->
                                            val x = (idx.toFloat() / (freqCurve.size - 1)) * w
                                            val normY = ((-db).coerceIn(-15f, 15f) + 15f) / 30f
                                            val y = normY * h
                                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                        }
                                        drawPath(
                                            path = path,
                                            color = CyanAccent,
                                            style = Stroke(width = 3f, cap = StrokeCap.Round)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                EngineStatusPill(
                                    label = soundEngineSnapshot.activePlaybackBackend.uppercase(Locale.US),
                                    active = soundEngineSnapshot.activePlaybackBackend != "None",
                                    color = EmeraldBright
                                )
                                if (soundEngineSnapshot.isCrossfading) {
                                    EngineStatusPill("CROSSFADING", true, CyanAccent)
                                }
                                EngineStatusPill("UHQ", !dspState.masterBypass && dspState.uhqEnabled && dspState.uhqMode != UhqMode.OFF, CyanAccent)
                                EngineStatusPill("ATMOS 3D", !dspState.masterBypass && dspState.spatialEnabled, VioletAccent)
                                EngineStatusPill("MB-DRC", !dspState.masterBypass && dspState.compressorEnabled && dspState.multibandEnabled, WarmAmber)
                                EngineStatusPill("ADAPT", !dspState.masterBypass && dspState.hearingEnabled, EmeraldBright)
                                EngineStatusPill("LOUDNESS", !dspState.masterBypass && dspState.adaptLoudnessEnabled, RoseAccent)
                            }
                        }
                    }
                }

                // Smart Auto Output Optimizer (Speaker / Wired / Bluetooth / USB DAC)
                item {
                    SmartOutputOptimizerCard(
                        detectedOutput = currentOutput,
                        autoEnabled = autoOutputEnabled,
                        activeProfileId = dspState.profileId,
                        onToggleAuto = { viewModel.toggleAutoDspOutput(it) },
                        onApplyNow = { viewModel.applyAutoOptimizationForCurrentOutput() }
                    )
                }

                // 14 Mastering Sound Profiles Carousel
                item {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Mastering Profiles (${DSP_SOUND_PROFILES.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(DSP_SOUND_PROFILES, key = { it.id }) { profile ->
                                val selected = dspState.profileId == profile.id && !dspState.masterBypass
                                Surface(
                                    onClick = { viewModel.updateDsp { it.applyProfile(profile) } },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) EmeraldPrimary.copy(alpha = 0.18f) else ObsidianCard,
                                    modifier = Modifier
                                        .width(196.dp)
                                        .border(
                                            1.dp,
                                            if (selected) EmeraldPrimary else ObsidianBorder,
                                            RoundedCornerShape(14.dp)
                                        )
                                        .testTag("dsp_preset_${profile.id}")
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = profile.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (selected) EmeraldBright else TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = profile.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Rack Tabs
                item {
                    val tabs = listOf(
                        "SoundAlive+",
                        "Engine v2",
                        "10-Band EQ",
                        "Bass & Tube",
                        "3D & Hall",
                        "Dynamics & Ears"
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(tabs.size) { idx ->
                            val selected = selectedSectionTab == idx
                            FilterChip(
                                selected = selected,
                                onClick = { selectedSectionTab = idx },
                                label = { Text(tabs[idx]) },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldPrimary,
                                    selectedLabelColor = Color.Black,
                                    containerColor = ObsidianCard,
                                    labelColor = TextPrimary
                                ),
                                modifier = Modifier.testTag("dsp_tab_$idx")
                            )
                        }
                    }
                }

                // Active Rack Controls
                item {
                    when (selectedSectionTab) {
                        0 -> SoundAliveConsoleRack(
                            dspState = dspState,
                            onUpdate = { viewModel.updateDsp(it) },
                            onStartEarTest = { showAdaptWizard = true }
                        )
                        1 -> SoundEngineDualBackendRack(
                            config = soundEngineConfig,
                            snapshot = soundEngineSnapshot,
                            eqBands = viewModel.getSoundEngineEqBands(),
                            fineVolume = viewModel.getFineVolume(),
                            onUpdateConfig = { viewModel.updateSoundEngineConfig(it) },
                            onFineVolumeChange = { viewModel.setFineVolume(it) },
                            onOpenSystemSoundAlive = { viewModel.openSystemSoundAlive() }
                        )
                        2 -> EqAndFiltersRack(dspState = dspState, onUpdate = { viewModel.updateDsp(it) })
                        3 -> BassAndTubeRack(dspState = dspState, onUpdate = { viewModel.updateDsp(it) })
                        4 -> SpatialAndReverbRack(dspState = dspState, onUpdate = { viewModel.updateDsp(it) })
                        else -> DynamicsAndHearingRack(
                            dspState = dspState,
                            onUpdate = { viewModel.updateDsp(it) },
                            onStartEarTest = { showAdaptWizard = true }
                        )
                    }
                }
            }
        }

        if (showAdaptWizard) {
            val wasPlaying = remember { viewModel.playbackState.value.isPlaying }
            LaunchedEffect(Unit) {
                if (wasPlaying) {
                    viewModel.playback.togglePlayPause()
                }
            }
            AdaptSoundWizardDialog(
                detectedOutput = currentOutput,
                initialTargetMode = dspState.adaptTargetMode,
                initialStrength = dspState.adaptSoundStrength,
                onDismiss = {
                    showAdaptWizard = false
                    if (wasPlaying && !viewModel.playbackState.value.isPlaying) {
                        viewModel.playback.togglePlayPause()
                    }
                },
                onComplete = { result, targetMode, strength ->
                    viewModel.updateDsp {
                        it.copy(
                            hearingEnabled = true,
                            adaptSoundPresetId = AdaptSoundPreset.CUSTOM_CALIBRATED.id,
                            hearingLeftDb = result.leftBandsDb,
                            hearingRightDb = result.rightBandsDb,
                            customLeftDb = result.leftBandsDb,
                            customRightDb = result.rightBandsDb,
                            stereoBalance = result.stereoBalance,
                            customStereoBalance = result.stereoBalance,
                            adaptTargetMode = targetMode,
                            adaptSoundStrength = strength
                        )
                    }
                    viewModel.notify("Samsung Adapt Sound L/R optimized (${result.summary})")
                    showAdaptWizard = false
                    if (wasPlaying && !viewModel.playbackState.value.isPlaying) {
                        viewModel.playback.togglePlayPause()
                    }
                }
            )
        }
    }
}

@Composable
private fun EngineStatusPill(label: String, active: Boolean, color: Color) {
    Surface(
        shape = CircleShape,
        color = if (active) color.copy(alpha = 0.18f) else ObsidianElevated,
        modifier = Modifier.border(
            1.dp,
            if (active) color.copy(alpha = 0.6f) else ObsidianBorder,
            CircleShape
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (active) color else TextMuted,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SoundAliveConsoleRack(
    dspState: DspState,
    onUpdate: ((DspState) -> DspState) -> Unit,
    onStartEarTest: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Dolby Atmos-style Spatial Preset Selector
        StudioRackCard(
            title = "Dolby Atmos 3D Mode",
            enabled = dspState.spatialEnabled,
            onToggle = { enabled -> onUpdate { it.copy(spatialEnabled = enabled) } }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Icon(Icons.Rounded.SurroundSound, null, tint = VioletAccent, modifier = Modifier.size(16.dp))
                Text(
                    "Frequency-split 3D soundstage with damped height & vocal lock",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SpatialMode.entries) { mode ->
                    FilterChip(
                        selected = dspState.spatialMode == mode && dspState.spatialEnabled,
                        onClick = { onUpdate { it.applySpatialMode(mode) } },
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VioletAccent,
                            selectedLabelColor = Color.White,
                            containerColor = ObsidianElevated,
                            labelColor = TextPrimary
                        )
                    )
                }
            }
        }

        // Samsung Adapt Sound Personalization Card
        AdaptSoundCard(
            dspState = dspState,
            onUpdate = onUpdate,
            onStartEarTest = onStartEarTest
        )

        // Samsung UHQ Upscaler
        StudioRackCard(
            title = "UHQ Bit & Air Upscaler",
            enabled = dspState.uhqEnabled && dspState.uhqMode != UhqMode.OFF,
            onToggle = { enabled ->
                onUpdate {
                    if (enabled && it.uhqMode == UhqMode.OFF) it.applyUhqMode(UhqMode.BANDWIDTH)
                    else it.copy(uhqEnabled = enabled)
                }
            }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Icon(Icons.Rounded.HighQuality, null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                Text(dspState.uhqMode.summary, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(UhqMode.entries) { mode ->
                    FilterChip(
                        selected = dspState.uhqMode == mode,
                        onClick = { onUpdate { it.applyUhqMode(mode) } },
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanAccent,
                            selectedLabelColor = Color.Black,
                            containerColor = ObsidianElevated,
                            labelColor = TextPrimary
                        ),
                        modifier = Modifier.testTag("dsp_uhq_${mode.name.lowercase()}")
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            DspSliderRow("Upscaler Strength", dspState.uhqAmount, 0f..100f, "%") { v ->
                onUpdate { it.copy(uhqAmount = v, uhqEnabled = v > 1f) }
            }
        }

        // SoundAlive Dual-Axis Tone Balance + Adaptive Loudness
        StudioRackCard(
            title = "SoundAlive Tone Balance",
            enabled = dspState.eqEnabled,
            onToggle = { enabled -> onUpdate { it.copy(eqEnabled = enabled) } }
        ) {
            DspSliderRow("Bass  ↔  Treble", dspState.bassTrebleBalance, -100f..100f, "") { v ->
                onUpdate { it.copy(bassTrebleBalance = v) }
            }
            DspSliderRow("Instrument  ↔  Voice", dspState.voiceInstrumentBalance, -100f..100f, "") { v ->
                onUpdate { it.copy(voiceInstrumentBalance = v) }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Adaptive Equal-Loudness", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Text(
                        "Auto-lifts warmth & air at low volume (ISO 226)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = dspState.adaptLoudnessEnabled,
                    onCheckedChange = { e -> onUpdate { it.copy(adaptLoudnessEnabled = e) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = EmeraldPrimary)
                )
            }
            if (dspState.adaptLoudnessEnabled) {
                DspSliderRow("Loudness Contour", dspState.adaptLoudnessAmount, 0f..100f, "%") { v ->
                    onUpdate { it.copy(adaptLoudnessAmount = v) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmartOutputOptimizerCard(
    detectedOutput: DetectedAudioOutput,
    autoEnabled: Boolean,
    activeProfileId: String,
    onToggleAuto: (Boolean) -> Unit,
    onApplyNow: () -> Unit
) {
    val activeRoute = detectedOutput.route
    val routeIcon = when (activeRoute) {
        AudioOutputRoute.SPEAKER -> Icons.Rounded.Speaker
        AudioOutputRoute.WIRED_HEADPHONES -> Icons.Rounded.Headphones
        AudioOutputRoute.BLUETOOTH -> Icons.Rounded.BluetoothAudio
        AudioOutputRoute.USB_DAC -> Icons.Rounded.Usb
    }
    val isOptimizedActive = activeProfileId == activeRoute.profileId

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ObsidianCard,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .border(
                1.dp,
                if (autoEnabled) EmeraldPrimary.copy(alpha = 0.55f) else ObsidianBorder,
                RoundedCornerShape(16.dp)
            )
            .testTag("dsp_auto_output_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(EmeraldPrimary.copy(alpha = 0.16f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = routeIcon,
                            contentDescription = activeRoute.displayName,
                            tint = EmeraldBright,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto Output Optimizer",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = detectedOutput.deviceName
                            ?.takeIf { it.isNotBlank() && !it.equals(activeRoute.displayName, ignoreCase = true) }
                            ?.let { "${activeRoute.displayName} · $it" }
                            ?: activeRoute.displayName
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = autoEnabled,
                    onCheckedChange = onToggleAuto,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = EmeraldPrimary
                    ),
                    modifier = Modifier.testTag("dsp_auto_output_switch")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = activeRoute.tuningSummary,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AudioOutputRoute.entries.forEach { route ->
                    val isCurrent = route == activeRoute
                    Surface(
                        shape = CircleShape,
                        color = if (isCurrent) EmeraldPrimary.copy(alpha = 0.18f) else ObsidianElevated,
                        modifier = Modifier
                            .border(
                                1.dp,
                                if (isCurrent) EmeraldPrimary else ObsidianBorder,
                                CircleShape
                            )
                    ) {
                        Text(
                            text = route.shortLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isCurrent) EmeraldBright else TextMuted,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (!isOptimizedActive) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    onClick = onApplyNow,
                    shape = CircleShape,
                    color = EmeraldPrimary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("dsp_auto_apply_now_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Optimize for ${activeRoute.shortLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.Black,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryBadge(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(value, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun EqAndFiltersRack(
    dspState: DspState,
    onUpdate: ((DspState) -> DspState) -> Unit
) {
    StudioRackCard(
        title = "10-Band Parametric Equalizer & Filters",
        enabled = dspState.eqEnabled,
        onToggle = { enabled -> onUpdate { it.copy(eqEnabled = enabled) } }
    ) {
        DspSliderRow("Input Trim", dspState.inputGainDb, -12f..12f, "dB") { v ->
            onUpdate { it.copy(inputGainDb = v) }
        }
        DspSliderRow("Output Master", dspState.outputGainDb, -12f..12f, "dB") { v ->
            onUpdate { it.copy(outputGainDb = v) }
        }
        Spacer(Modifier.height(6.dp))
        EQ_BAND_LABELS.forEachIndexed { idx, label ->
            val gain = dspState.eqGainsDb.getOrElse(idx) { 0f }
            DspSliderRow("$label Hz", gain, -12f..12f, "dB") { v ->
                onUpdate { cur ->
                    val next = cur.eqGainsDb.toMutableList()
                    while (next.size < 10) next.add(0f)
                    next[idx] = (v * 2f).roundToInt() / 2f
                    cur.copy(eqGainsDb = next, profileId = "custom")
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Subsonic ${dspState.hpfHz.toInt()} Hz High-Pass", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Switch(
                checked = dspState.hpfEnabled,
                onCheckedChange = { e -> onUpdate { it.copy(hpfEnabled = e) } },
                colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = EmeraldPrimary)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Ultrasonic ${dspState.lpfHz.toInt()} Hz Low-Pass", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Switch(
                checked = dspState.lpfEnabled,
                onCheckedChange = { e -> onUpdate { it.copy(lpfEnabled = e) } },
                colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = EmeraldPrimary)
            )
        }
    }
}

@Composable
private fun BassAndTubeRack(
    dspState: DspState,
    onUpdate: ((DspState) -> DspState) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioRackCard(
            title = "MaxxBass Virtual Sub-Bass Engine",
            enabled = dspState.bassEnabled,
            onToggle = { enabled -> onUpdate { it.copy(bassEnabled = enabled) } }
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BassMode.entries) { mode ->
                    FilterChip(
                        selected = dspState.bassMode == mode,
                        onClick = { onUpdate { it.applyBassMode(mode) } },
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = WarmAmber,
                            selectedLabelColor = Color.Black,
                            containerColor = ObsidianElevated,
                            labelColor = TextPrimary
                        )
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            DspSliderRow("Bass Intensity", dspState.bassIntensity, 0f..100f, "%") { v ->
                onUpdate { it.copy(bassIntensity = v) }
            }
            DspSliderRow("Cutoff Freq", dspState.bassFreqHz, 35f..120f, "Hz") { v ->
                onUpdate { it.copy(bassFreqHz = v) }
            }
            DspSliderRow("Sub Harmonic Exciter", dspState.bassHarmonics, 0f..100f, "%") { v ->
                onUpdate { it.copy(bassHarmonics = v) }
            }
        }

        StudioRackCard(
            title = "2x Oversampled Tube Amp Pro",
            enabled = dspState.tubeEnabled,
            onToggle = { enabled -> onUpdate { it.copy(tubeEnabled = enabled) } }
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TubeMode.entries) { mode ->
                    FilterChip(
                        selected = dspState.tubeMode == mode,
                        onClick = { onUpdate { it.applyTubeMode(mode) } },
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RoseAccent,
                            selectedLabelColor = Color.Black,
                            containerColor = ObsidianElevated,
                            labelColor = TextPrimary
                        )
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            DspSliderRow("Tube Drive", dspState.tubeDrive, 0f..100f, "%") { v ->
                onUpdate { it.copy(tubeDrive = v) }
            }
            DspSliderRow("Even/Odd Warmth", dspState.tubeOddEvenMix, 0f..100f, "%") { v ->
                onUpdate { it.copy(tubeOddEvenMix = v) }
            }
            DspSliderRow("Wet / Dry Blend", dspState.tubeBlend, 0f..100f, "%") { v ->
                onUpdate { it.copy(tubeBlend = v) }
            }
        }
    }
}

@Composable
private fun SpatialAndReverbRack(
    dspState: DspState,
    onUpdate: ((DspState) -> DspState) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioRackCard(
            title = "3D Atmos & Theater Stem Separation",
            enabled = dspState.spatialEnabled,
            onToggle = { enabled -> onUpdate { it.copy(spatialEnabled = enabled) } }
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SpatialMode.entries) { mode ->
                    FilterChip(
                        selected = dspState.spatialMode == mode,
                        onClick = { onUpdate { it.applySpatialMode(mode) } },
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanAccent,
                            selectedLabelColor = Color.Black,
                            containerColor = ObsidianElevated,
                            labelColor = TextPrimary
                        )
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            DspSliderRow("Stereo Width", dspState.spatialWidth, 0f..100f, "%") { v ->
                onUpdate { it.copy(spatialWidth = v) }
            }
            DspSliderRow("Haas Height Envelopment", dspState.spatialHeight, 0f..100f, "%") { v ->
                onUpdate { it.copy(spatialHeight = v) }
            }
            DspSliderRow("Vocal Dialog Focus", dspState.spatialDialog, 0f..100f, "%") { v ->
                onUpdate { it.copy(spatialDialog = v) }
            }
            DspSliderRow("Binaural Crossfeed", dspState.spatialCrossfeed, 0f..100f, "%") { v ->
                onUpdate { it.copy(spatialCrossfeed = v) }
            }
            DspSliderRow("Theater <105Hz Sub Separation", dspState.theaterSubSeparation, 0f..100f, "%") { v ->
                onUpdate { it.copy(theaterSubSeparation = v) }
            }
            DspSliderRow("Vocal & Instrument Separation", dspState.instrumentClarity, 0f..100f, "%") { v ->
                onUpdate { it.copy(instrumentClarity = v) }
            }
        }

        StudioRackCard(
            title = "Concert Hall Algorithmic Reverb",
            enabled = dspState.reverbEnabled,
            onToggle = { enabled -> onUpdate { it.copy(reverbEnabled = enabled) } }
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ReverbPreset.entries) { preset ->
                    FilterChip(
                        selected = dspState.reverbPreset == preset,
                        onClick = { onUpdate { it.applyReverbPreset(preset) } },
                        label = { Text(preset.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VioletAccent,
                            selectedLabelColor = Color.White,
                            containerColor = ObsidianElevated,
                            labelColor = TextPrimary
                        )
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            DspSliderRow("Room Size", dspState.reverbRoomSize, 10f..100f, "%") { v ->
                onUpdate { it.copy(reverbRoomSize = v) }
            }
            DspSliderRow("Wet Reverb Mix", dspState.reverbMix, 0f..60f, "%") { v ->
                onUpdate { it.copy(reverbMix = v) }
            }
        }
    }
}

@Composable
private fun DynamicsAndHearingRack(
    dspState: DspState,
    onUpdate: ((DspState) -> DspState) -> Unit,
    onStartEarTest: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 3-Band Multiband Mastering Compressor
        StudioRackCard(
            title = "3-Band Mastering Compressor (LR4)",
            enabled = dspState.compressorEnabled,
            onToggle = { enabled -> onUpdate { it.copy(compressorEnabled = enabled) } }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Phase-aligned Low / Mid / High (prevents bass ducking vocals)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = dspState.multibandEnabled,
                    onCheckedChange = { e -> onUpdate { it.copy(multibandEnabled = e) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = WarmAmber)
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CompressorMode.entries) { mode ->
                    FilterChip(
                        selected = dspState.compressorMode == mode,
                        onClick = { onUpdate { it.applyCompressorMode(mode) } },
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldPrimary,
                            selectedLabelColor = Color.Black,
                            containerColor = ObsidianElevated,
                            labelColor = TextPrimary
                        )
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            DspSliderRow("Threshold", dspState.compThresholdDb, -36f..-4f, "dB") { v ->
                onUpdate { it.copy(compThresholdDb = v) }
            }
            DspSliderRow("Ratio", dspState.compRatio, 1.2f..10f, ":1") { v ->
                onUpdate { it.copy(compRatio = v) }
            }
            DspSliderRow("Makeup Gain", dspState.compMakeupDb, 0f..10f, "dB") { v ->
                onUpdate { it.copy(compMakeupDb = v) }
            }
        }

        AdaptSoundCard(
            dspState = dspState,
            onUpdate = onUpdate,
            onStartEarTest = onStartEarTest
        )

        // True-Peak Lookahead Limiter
        StudioRackCard(
            title = "Lookahead True-Peak Limiter",
            enabled = dspState.limiterEnabled,
            onToggle = { enabled -> onUpdate { it.copy(limiterEnabled = enabled) } }
        ) {
            DspSliderRow("True-Peak Ceiling", dspState.limiterCeilingDb, -3f..-0.1f, "dBTP") { v ->
                onUpdate { it.copy(limiterCeilingDb = v) }
            }
        }
    }
}

private enum class EarEditTarget(val label: String) {
    LEFT("Left (L)"),
    RIGHT("Right (R)"),
    BOTH("L + R Linked")
}

private enum class AdaptWizardPhase {
    INTRO,
    TESTING,
    RESULT
}

@Composable
private fun AdaptAudiogramCanvas(
    leftDb: List<Float>,
    rightDb: List<Float>,
    strength: Float,
    dimmed: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .background(ObsidianBackground, RoundedCornerShape(10.dp))
                .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val zeroY = h * 0.68f
                drawLine(Color.White.copy(alpha = 0.14f), Offset(0f, zeroY), Offset(w, zeroY), 1f)

                val scale = (strength / 100f).coerceIn(0f, 1.5f)
                val alphaMul = if (dimmed) 0.35f else 1f
                fun plotEar(bands: List<Float>, color: Color) {
                    if (bands.size < 2) return
                    val path = Path()
                    bands.forEachIndexed { idx, db ->
                        val x = (idx.toFloat() / (bands.size - 1)) * w
                        val scaledDb = (db * scale).coerceIn(-4f, 9f)
                        val y = (zeroY - (scaledDb / 9f) * (zeroY * 0.86f)).coerceIn(4f, h - 4f)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        drawCircle(
                            color = color.copy(alpha = alphaMul),
                            radius = 3.2f,
                            center = Offset(x, y)
                        )
                    }
                    drawPath(
                        path = path,
                        color = color.copy(alpha = alphaMul),
                        style = Stroke(width = 2.6f, cap = StrokeCap.Round)
                    )
                }
                plotEar(leftDb, CyanAccent)
                plotEar(rightDb, EmeraldBright)
            }
        }
        Spacer(Modifier.height(3.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("31", "125", "500", "2k", "8k", "16k").forEach { lbl ->
                Text(lbl, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
        }
    }
}

@Composable
private fun AdaptSoundCard(
    dspState: DspState,
    onUpdate: ((DspState) -> DspState) -> Unit,
    onStartEarTest: () -> Unit
) {
    var showManualEarTuner by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf(EarEditTarget.LEFT) }

    val hasCustomCurve = remember(dspState.customLeftDb, dspState.customRightDb) {
        dspState.customLeftDb.any { kotlin.math.abs(it) > 0.05f } ||
            dspState.customRightDb.any { kotlin.math.abs(it) > 0.05f }
    }
    val hasActiveCurve = remember(dspState.hearingLeftDb, dspState.hearingRightDb) {
        dspState.hearingLeftDb.any { kotlin.math.abs(it) > 0.05f } ||
            dspState.hearingRightDb.any { kotlin.math.abs(it) > 0.05f }
    }

    StudioRackCard(
        title = "Samsung Adapt Sound (L/R Ear)",
        enabled = dspState.hearingEnabled,
        onToggle = { enabled -> onUpdate { it.copy(hearingEnabled = enabled) } }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Icon(Icons.Rounded.Hearing, null, tint = EmeraldBright, modifier = Modifier.size(16.dp))
            Text(
                text = if (dspState.hearingEnabled) {
                    "Optimizing Left & Right ears individually with center-locked loudness"
                } else {
                    "Tap A/B or run the 60s L/R Ear Test to match your exact hearing"
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        // L/R Dual Audiogram + A/B Compare Pill (remains visible dimmed while comparing Original!)
        if (dspState.hearingEnabled || hasActiveCurve) {
            AdaptAudiogramCanvas(
                leftDb = dspState.hearingLeftDb,
                rightDb = dspState.hearingRightDb,
                strength = dspState.adaptSoundStrength,
                dimmed = !dspState.hearingEnabled
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("● Left Ear", style = MaterialTheme.typography.labelSmall, color = CyanAccent)
                    Text("● Right Ear", style = MaterialTheme.typography.labelSmall, color = EmeraldBright)
                }
                if (hasActiveCurve) {
                    FilterChip(
                        selected = dspState.hearingEnabled,
                        onClick = { onUpdate { it.copy(hearingEnabled = !it.hearingEnabled) } },
                        leadingIcon = {
                            Icon(Icons.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        label = {
                            Text(if (dspState.hearingEnabled) "A/B: Optimized" else "A/B: Original")
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldPrimary.copy(alpha = 0.22f),
                            selectedLabelColor = EmeraldBright,
                            selectedLeadingIconColor = EmeraldBright,
                            containerColor = ObsidianElevated,
                            labelColor = TextSecondary,
                            iconColor = TextSecondary
                        ),
                        modifier = Modifier.testTag("dsp_adapt_ab_btn")
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // Launch Interactive 3-Phase Samsung Ear Test
        Button(
            onClick = onStartEarTest,
            colors = ButtonDefaults.buttonColors(
                containerColor = EmeraldPrimary,
                contentColor = Color.Black
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("dsp_adapt_test_btn")
        ) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (hasCustomCurve || dspState.adaptSoundPresetId == AdaptSoundPreset.CUSTOM_CALIBRATED.id) {
                    "Re-run Samsung L/R Ear Test"
                } else {
                    "Personalize My Ears (60s Ear Test)"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(10.dp))

        Text("Preset & Custom Ear Profiles", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Spacer(Modifier.height(4.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hasCustomCurve || dspState.adaptSoundPresetId == AdaptSoundPreset.CUSTOM_CALIBRATED.id) {
                item {
                    val customSelected = dspState.adaptSoundPresetId == AdaptSoundPreset.CUSTOM_CALIBRATED.id && dspState.hearingEnabled
                    FilterChip(
                        selected = customSelected,
                        onClick = { onUpdate { it.applyAdaptSoundPreset(AdaptSoundPreset.CUSTOM_CALIBRATED) } },
                        label = { Text("My Ear Test") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanAccent,
                            selectedLabelColor = Color.Black,
                            containerColor = ObsidianElevated,
                            labelColor = TextPrimary
                        )
                    )
                }
            }
            items(AdaptSoundPreset.entries.filter { it != AdaptSoundPreset.CUSTOM_CALIBRATED }) { preset ->
                FilterChip(
                    selected = dspState.adaptSoundPresetId == preset.id && dspState.hearingEnabled,
                    onClick = { onUpdate { it.applyAdaptSoundPreset(preset) } },
                    label = { Text(preset.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldPrimary,
                        selectedLabelColor = Color.Black,
                        containerColor = ObsidianElevated,
                        labelColor = TextPrimary
                    )
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("Target Sound Style", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Spacer(Modifier.height(4.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AdaptTargetMode.entries) { mode ->
                FilterChip(
                    selected = dspState.adaptTargetMode == mode,
                    onClick = { onUpdate { it.copy(adaptTargetMode = mode, hearingEnabled = true) } },
                    label = { Text(mode.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyanAccent,
                        selectedLabelColor = Color.Black,
                        containerColor = ObsidianElevated,
                        labelColor = TextPrimary
                    )
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        DspSliderRow("Adapt Boost Strength", dspState.adaptSoundStrength, 0f..150f, "%") { v ->
            onUpdate { it.copy(adaptSoundStrength = v, hearingEnabled = v > 1f || it.hearingEnabled) }
        }
        DspSliderRow("Left  ↔  Right Balance", dspState.stereoBalance, -100f..100f, "") { v ->
            onUpdate { it.copy(stereoBalance = v, customStereoBalance = v) }
        }

        // Manual Per-Ear (L vs R) 10-Band Fine-Tuner
        Spacer(Modifier.height(4.dp))
        OutlinedButton(
            onClick = { showManualEarTuner = !showManualEarTuner },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Rounded.Tune, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (showManualEarTuner) "Hide Manual L / R Ear Bands" else "Fine-Tune Left & Right Ear Bands",
                color = CyanAccent
            )
        }

        if (showManualEarTuner) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = ObsidianBorder)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Select Ear to Tune", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                FilterChip(
                    selected = false,
                    onClick = {
                        val zero = List(10) { 0f }
                        onUpdate {
                            it.copy(
                                hearingLeftDb = zero,
                                hearingRightDb = zero,
                                customLeftDb = zero,
                                customRightDb = zero,
                                stereoBalance = 0f,
                                customStereoBalance = 0f
                            )
                        }
                    },
                    label = { Text("Reset Flat") },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = ObsidianElevated,
                        labelColor = TextSecondary
                    )
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EarEditTarget.entries) { target ->
                    FilterChip(
                        selected = editTarget == target,
                        onClick = { editTarget = target },
                        label = { Text(target.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (target == EarEditTarget.LEFT) CyanAccent else EmeraldPrimary,
                            selectedLabelColor = Color.Black,
                            containerColor = ObsidianElevated,
                            labelColor = TextPrimary
                        )
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            EQ_BAND_LABELS.forEachIndexed { idx, bandLabel ->
                val displayVal = when (editTarget) {
                    EarEditTarget.LEFT -> dspState.hearingLeftDb.getOrElse(idx) { 0f }
                    EarEditTarget.RIGHT -> dspState.hearingRightDb.getOrElse(idx) { 0f }
                    EarEditTarget.BOTH -> 0.5f * (
                        dspState.hearingLeftDb.getOrElse(idx) { 0f } +
                            dspState.hearingRightDb.getOrElse(idx) { 0f }
                        )
                }
                DspSliderRow("$bandLabel Hz (${editTarget.label})", displayVal, -4f..9f, "dB") { raw ->
                    val snapped = (kotlin.math.round(raw * 2f) / 2f).coerceIn(-4f, 9f)
                    onUpdate { st ->
                        val nextL = st.hearingLeftDb.toMutableList()
                        val nextR = st.hearingRightDb.toMutableList()
                        when (editTarget) {
                            EarEditTarget.LEFT -> if (idx < nextL.size) nextL[idx] = snapped
                            EarEditTarget.RIGHT -> if (idx < nextR.size) nextR[idx] = snapped
                            EarEditTarget.BOTH -> {
                                if (idx < nextL.size) nextL[idx] = snapped
                                if (idx < nextR.size) nextR[idx] = snapped
                            }
                        }
                        st.copy(
                            hearingEnabled = true,
                            adaptSoundPresetId = AdaptSoundPreset.CUSTOM_CALIBRATED.id,
                            hearingLeftDb = nextL,
                            hearingRightDb = nextR,
                            customLeftDb = nextL,
                            customRightDb = nextR
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdaptSoundWizardDialog(
    detectedOutput: DetectedAudioOutput,
    initialTargetMode: AdaptTargetMode,
    initialStrength: Float,
    onDismiss: () -> Unit,
    onComplete: (com.example.audio.AdaptCalibrationResult, AdaptTargetMode, Float) -> Unit
) {
    val tester = remember { AdaptSoundTester() }
    val scope = rememberCoroutineScope()
    val totalSteps = ADAPT_TEST_BANDS.size * 2

    var phase by remember { mutableStateOf(AdaptWizardPhase.INTRO) }
    var stepIndex by remember { mutableIntStateOf(0) }
    var currentThresholdDb by remember { mutableFloatStateOf(-30f) }
    var hasSteppedDownConfirm by remember { mutableStateOf(false) }

    val leftResults = remember { mutableStateListOf<Float>() }
    val rightResults = remember { mutableStateListOf<Float>() }

    var computedResult by remember { mutableStateOf<com.example.audio.AdaptCalibrationResult?>(null) }
    var previewOptimized by remember { mutableStateOf(true) }
    var previewActive by remember { mutableStateOf(true) }
    var chosenTargetMode by remember { mutableStateOf(initialTargetMode) }
    var chosenStrength by remember { mutableFloatStateOf(initialStrength) }

    val currentEar = if (stepIndex < ADAPT_TEST_BANDS.size) EarSide.LEFT else EarSide.RIGHT
    val bandIdx = stepIndex % ADAPT_TEST_BANDS.size
    val currentBand = ADAPT_TEST_BANDS[bandIdx]

    DisposableEffect(Unit) {
        onDispose {
            tester.stop()
        }
    }

    LaunchedEffect(phase, stepIndex, currentThresholdDb) {
        if (phase == AdaptWizardPhase.TESTING) {
            tester.startTone(scope, currentBand.freqHz, currentEar, currentThresholdDb)
            tester.updateTone(currentBand.freqHz, currentEar, currentThresholdDb)
        }
    }

    LaunchedEffect(phase, previewActive, previewOptimized, chosenTargetMode, chosenStrength, computedResult) {
        val res = computedResult
        if (phase == AdaptWizardPhase.RESULT && res != null && previewActive) {
            tester.startPreviewSample(
                scope = scope,
                optimized = previewOptimized,
                leftBandsDb = res.leftBandsDb,
                rightBandsDb = res.rightBandsDb,
                stereoBalance = res.stereoBalance,
                targetMode = chosenTargetMode,
                strength = chosenStrength
            )
        } else if (phase == AdaptWizardPhase.RESULT && !previewActive) {
            tester.stopPreview()
        }
    }

    fun recordAndAdvance(recordedDb: Float) {
        if (currentEar == EarSide.LEFT) {
            leftResults.add(recordedDb)
        } else {
            rightResults.add(recordedDb)
        }
        if (stepIndex + 1 >= totalSteps) {
            tester.stop()
            computedResult = AdaptSoundTester.buildCalibrationResult(leftResults.toList(), rightResults.toList())
            phase = AdaptWizardPhase.RESULT
        } else {
            stepIndex++
            currentThresholdDb = -30f
            hasSteppedDownConfirm = false
        }
    }

    Dialog(
        onDismissRequest = {
            tester.stop()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ObsidianCard,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(22.dp))
                .testTag("adapt_sound_wizard")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Hearing, contentDescription = null, tint = EmeraldBright)
                        Text("Samsung Adapt Sound", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    }
                    IconButton(onClick = {
                        tester.stop()
                        onDismiss()
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Ear Test", tint = TextSecondary)
                    }
                }

                when (phase) {
                    AdaptWizardPhase.INTRO -> {
                        val isSpeaker = detectedOutput.route == AudioOutputRoute.SPEAKER
                        val outIcon = when (detectedOutput.route) {
                            AudioOutputRoute.WIRED_HEADPHONES -> Icons.Rounded.Headphones
                            AudioOutputRoute.BLUETOOTH -> Icons.Rounded.BluetoothAudio
                            AudioOutputRoute.USB_DAC -> Icons.Rounded.Usb
                            AudioOutputRoute.SPEAKER -> Icons.Rounded.Speaker
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSpeaker) WarmAmber.copy(alpha = 0.12f) else EmeraldPrimary.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    if (isSpeaker) WarmAmber.copy(alpha = 0.45f) else EmeraldPrimary.copy(alpha = 0.4f),
                                    RoundedCornerShape(14.dp)
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isSpeaker) Icons.Rounded.WarningAmber else outIcon,
                                    contentDescription = null,
                                    tint = if (isSpeaker) WarmAmber else EmeraldBright,
                                    modifier = Modifier.size(26.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = detectedOutput.deviceName ?: detectedOutput.route.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = if (isSpeaker) {
                                            "For true Left/Right ear separation, plug in earphones or connect Bluetooth headphones first."
                                        } else {
                                            "Earphones ready for isolated Left & Right audiometric calibration."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        Text(
                            text = "How Samsung L/R Ear Optimization Works",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "1. Find a quiet spot and keep media volume at a comfortable 45–60%.\n" +
                                "2. We'll play soft pulsed beeps across 8 frequencies (125 Hz – 12 kHz) first in your Left ear, then Right ear.\n" +
                                "3. Tap \"Yes\" when you hear the beep or \"No\" to boost it cleanly until barely audible.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        Button(
                            onClick = {
                                leftResults.clear()
                                rightResults.clear()
                                stepIndex = 0
                                currentThresholdDb = -30f
                                hasSteppedDownConfirm = false
                                phase = AdaptWizardPhase.TESTING
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimary,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Start L/R Ear Calibration", fontWeight = FontWeight.Bold)
                        }
                    }

                    AdaptWizardPhase.TESTING -> {
                        LinearProgressIndicator(
                            progress = { (stepIndex + 1).toFloat() / totalSteps.toFloat() },
                            color = if (currentEar == EarSide.LEFT) CyanAccent else EmeraldBright,
                            trackColor = ObsidianElevated,
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = (if (currentEar == EarSide.LEFT) CyanAccent else EmeraldBright).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = currentEar.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (currentEar == EarSide.LEFT) CyanAccent else EmeraldBright,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                            Text(
                                text = "Tone ${stepIndex + 1} of $totalSteps",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianBackground, RoundedCornerShape(14.dp))
                                .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                                .padding(vertical = 18.dp, horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = null,
                                    tint = if (currentEar == EarSide.LEFT) CyanAccent else EmeraldBright,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = currentBand.label,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (hasSteppedDownConfirm) {
                                        "Verifying softer beep in your ${currentEar.label.lowercase()}... do you still hear it?"
                                    } else {
                                        "Do you hear the pulsing beep in your ${currentEar.label.lowercase()}?"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (hasSteppedDownConfirm) EmeraldBright else TextSecondary
                                )
                            }
                        }

                        DspSliderRow("Manual Fine Level", currentThresholdDb, -42f..-12f, "dB") { v ->
                            currentThresholdDb = v
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (hasSteppedDownConfirm) {
                                        // Couldn't hear softer step -> true threshold was previous +3 dB
                                        recordAndAdvance((currentThresholdDb + 3f).coerceAtMost(-12f))
                                    } else if (currentThresholdDb < -13f) {
                                        currentThresholdDb = (currentThresholdDb + 5f).coerceAtMost(-12f)
                                    } else {
                                        recordAndAdvance(-12f)
                                    }
                                },
                                modifier = Modifier.weight(1f).height(50.dp)
                            ) {
                                Text(
                                    text = if (hasSteppedDownConfirm) {
                                        "No (Lock Prev)"
                                    } else if (currentThresholdDb < -13f) {
                                        "No, Louder"
                                    } else {
                                        "Can't Hear"
                                    },
                                    color = RoseAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                            Button(
                                onClick = {
                                    if (!hasSteppedDownConfirm && currentThresholdDb > -38f) {
                                        // Hughson-Westlake descending confirmation step (-4 dB)
                                        currentThresholdDb = (currentThresholdDb - 4f).coerceAtLeast(-42f)
                                        hasSteppedDownConfirm = true
                                    } else {
                                        recordAndAdvance(currentThresholdDb)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = Color.Black
                                ),
                                modifier = Modifier.weight(1f).height(50.dp)
                            ) {
                                Text(
                                    text = if (hasSteppedDownConfirm) "Yes, Confirm" else "Yes, Hear It",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    AdaptWizardPhase.RESULT -> {
                        val res = computedResult
                        if (res != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmeraldPrimary.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, EmeraldPrimary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldBright)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "L/R Ear Optimization Ready",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                        Text(res.summary, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                }
                            }

                            AdaptAudiogramCanvas(
                                leftDb = res.leftBandsDb,
                                rightDb = res.rightBandsDb,
                                strength = chosenStrength,
                                dimmed = !previewOptimized
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("● Left Ear", style = MaterialTheme.typography.labelSmall, color = CyanAccent)
                                    Text("● Right Ear", style = MaterialTheme.typography.labelSmall, color = EmeraldBright)
                                }
                                FilterChip(
                                    selected = previewActive,
                                    onClick = { previewActive = !previewActive },
                                    label = { Text(if (previewActive) "Mute Sample" else "Play Sample") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ObsidianElevated,
                                        selectedLabelColor = TextPrimary
                                    )
                                )
                            }

                            // A/B Comparison Toggle in Wizard Result
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = !previewOptimized,
                                    onClick = { previewOptimized = false },
                                    label = { Text("Original Sound") },
                                    modifier = Modifier.weight(1f),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = RoseAccent.copy(alpha = 0.25f),
                                        selectedLabelColor = RoseAccent,
                                        containerColor = ObsidianElevated,
                                        labelColor = TextSecondary
                                    )
                                )
                                FilterChip(
                                    selected = previewOptimized,
                                    onClick = { previewOptimized = true },
                                    label = { Text("L/R Optimized") },
                                    modifier = Modifier.weight(1f),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldPrimary,
                                        selectedLabelColor = Color.Black,
                                        containerColor = ObsidianElevated,
                                        labelColor = TextPrimary
                                    )
                                )
                            }

                            Text("Target Sound Style", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(AdaptTargetMode.entries) { mode ->
                                    FilterChip(
                                        selected = chosenTargetMode == mode,
                                        onClick = { chosenTargetMode = mode },
                                        label = { Text(mode.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CyanAccent,
                                            selectedLabelColor = Color.Black,
                                            containerColor = ObsidianElevated,
                                            labelColor = TextPrimary
                                        )
                                    )
                                }
                            }

                            DspSliderRow("Optimization Strength", chosenStrength, 25f..150f, "%") { v ->
                                chosenStrength = v
                            }

                            Button(
                                onClick = {
                                    tester.stop()
                                    onComplete(res, chosenTargetMode, chosenStrength)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = Color.Black
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("Save & Apply L/R Ear Profile", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioRackCard(
    title: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ObsidianCard,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = EmeraldPrimary)
                )
            }
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

@Composable
private fun DspSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text(
                text = if (unit.isEmpty()) String.format(Locale.US, "%+.0f", value) else String.format(Locale.US, "%.1f %s", value, unit),
                style = MaterialTheme.typography.labelSmall,
                color = EmeraldBright
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = TextPrimary,
                activeTrackColor = EmeraldPrimary,
                inactiveTrackColor = ObsidianElevated
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundEngineDualBackendRack(
    config: SoundEngineConfig,
    snapshot: SoundEngineSnapshot,
    eqBands: List<EqBandInfo>,
    fineVolume: Int,
    onUpdateConfig: ((SoundEngineConfig) -> SoundEngineConfig) -> Unit,
    onFineVolumeChange: (Int) -> Unit,
    onOpenSystemSoundAlive: () -> Unit
) {
    var localFineVol by remember(fineVolume) { mutableIntStateOf(fineVolume) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Dual-Backend Routing & Transitions Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ObsidianCard,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                .testTag("sound_engine_backend_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Dual-Backend Sound Engine",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Active: ${snapshot.activePlaybackBackend} · ${snapshot.activeDspBackend}",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldBright,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text("Preferred Backend", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val backendOptions = listOf(
                        PlaybackBackend.AUTO to "Auto (Dual)",
                        PlaybackBackend.MEDIA_PLAYER to "MediaPlayer",
                        PlaybackBackend.EXO_PLAYER to "ExoPlayer"
                    )
                    backendOptions.forEach { (backend, label) ->
                        FilterChip(
                            selected = config.preferredBackend == backend,
                            onClick = { onUpdateConfig { it.copy(preferredBackend = backend) } },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary,
                                selectedLabelColor = Color.Black,
                                containerColor = ObsidianElevated,
                                labelColor = TextPrimary
                            ),
                            modifier = Modifier.testTag("engine_backend_${backend.name.lowercase(Locale.US)}")
                        )
                    }
                }

                DspSliderRow(
                    label = "Equal-Power Crossfade",
                    value = config.crossfadeSeconds.toFloat(),
                    range = 0f..12f,
                    unit = "s"
                ) { v ->
                    onUpdateConfig { it.copy(crossfadeSeconds = v.roundToInt()) }
                }

                DspSliderRow(
                    label = "Playback Speed",
                    value = config.playSpeed,
                    range = 0.5f..2.0f,
                    unit = "x"
                ) { v ->
                    val snapped = ((v * 20f).roundToInt() / 20f).coerceIn(0.5f, 2.0f)
                    onUpdateConfig { it.copy(playSpeed = snapped) }
                }

                DspSliderRow(
                    label = "Fine Volume (0–150 steps)",
                    value = localFineVol.toFloat(),
                    range = 0f..150f,
                    unit = ""
                ) { v ->
                    val stepped = v.roundToInt().coerceIn(0, 150)
                    localFineVol = stepped
                    onFineVolumeChange(stepped)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hardware Gapless Playback", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text("Zero-gap next track pre-buffering", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Switch(
                        checked = config.gaplessEnabled,
                        onCheckedChange = { e -> onUpdateConfig { it.copy(gaplessEnabled = e) } },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = EmeraldPrimary),
                        modifier = Modifier.testTag("engine_gapless_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Skip Silence", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text("Live stream trim + local PCM RMS detector", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Switch(
                        checked = config.skipSilenceEnabled,
                        onCheckedChange = { e -> onUpdateConfig { it.copy(skipSilenceEnabled = e) } },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = EmeraldPrimary),
                        modifier = Modifier.testTag("engine_skip_silence_switch")
                    )
                }

                if (config.skipSilenceEnabled) {
                    DspSliderRow(
                        label = "Silence Threshold",
                        value = config.silenceThresholdDb,
                        range = -70f..-20f,
                        unit = "dB"
                    ) { v ->
                        onUpdateConfig { it.copy(silenceThresholdDb = v.roundToInt().toFloat()) }
                    }
                }
            }
        }

        // SoundAlive AudioFX / Smart Volume Card
        StudioRackCard(
            title = "SoundAlive AudioFX Pipeline",
            enabled = config.eqEnabled,
            onToggle = { enabled -> onUpdateConfig { it.copy(eqEnabled = enabled) } }
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SoundAlivePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = config.preset == preset && config.eqEnabled,
                        onClick = { onUpdateConfig { it.copy(eqEnabled = true, preset = preset) } },
                        label = { Text(preset.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanAccent,
                            selectedLabelColor = Color.Black,
                            containerColor = ObsidianElevated,
                            labelColor = TextPrimary
                        ),
                        modifier = Modifier.testTag("soundalive_preset_${preset.name.lowercase(Locale.US)}")
                    )
                }
            }

            if (eqBands.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                eqBands.forEachIndexed { idx, band ->
                    val currentDb = (config.customBandLevelsMb.getOrNull(idx) ?: band.currentLevelMb) / 100f
                    val minDb = band.minLevelMb / 100f
                    val maxDb = band.maxLevelMb / 100f
                    DspSliderRow(
                        label = if (band.centerFreqHz >= 1000) "${band.centerFreqHz / 1000} kHz" else "${band.centerFreqHz} Hz",
                        value = currentDb,
                        range = minDb..maxDb,
                        unit = "dB"
                    ) { db ->
                        val targetMb = (db * 100f).roundToInt()
                            .coerceIn(band.minLevelMb.toInt(), band.maxLevelMb.toInt())
                            .toShort()
                        onUpdateConfig { cur ->
                            val nextLevels = MutableList(eqBands.size) { bIdx ->
                                cur.customBandLevelsMb.getOrElse(bIdx) { eqBands[bIdx].currentLevelMb }
                            }
                            nextLevels[idx] = targetMb
                            cur.copy(eqEnabled = true, preset = SoundAlivePreset.USER, customBandLevelsMb = nextLevels)
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            DspSliderRow(
                label = "AudioFX BassBoost",
                value = config.bassBoostStrength.toFloat(),
                range = 0f..1000f,
                unit = ""
            ) { v ->
                onUpdateConfig { it.copy(bassBoostStrength = v.roundToInt().toShort()) }
            }

            DspSliderRow(
                label = "AudioFX 3D Virtualizer",
                value = config.virtualizerStrength.toFloat(),
                range = 0f..1000f,
                unit = ""
            ) { v ->
                onUpdateConfig { it.copy(virtualizerStrength = v.roundToInt().toShort()) }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Smart Volume (LoudnessEnhancer)", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Text("Normalizes quieter tracks", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Switch(
                    checked = config.smartVolumeEnabled,
                    onCheckedChange = { e -> onUpdateConfig { it.copy(smartVolumeEnabled = e) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = EmeraldPrimary),
                    modifier = Modifier.testTag("engine_smart_volume_switch")
                )
            }

            if (config.smartVolumeEnabled) {
                DspSliderRow(
                    label = "Target Loudness Gain",
                    value = config.smartVolumeTargetGainMb.toFloat(),
                    range = 0f..1000f,
                    unit = "mB"
                ) { v ->
                    onUpdateConfig { it.copy(smartVolumeTargetGainMb = v.roundToInt()) }
                }
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenSystemSoundAlive,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_system_soundalive_btn")
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open System SoundAlive / Equalizer")
            }
        }
    }
}

