package com.example.audio

import kotlinx.serialization.Serializable

val EQ_FREQUENCIES_HZ = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
val EQ_BAND_LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

@Serializable
enum class EqBandShape(val nativeId: Int, val label: String) {
    PEAKING(0, "Peak"),
    LOW_SHELF(1, "Low Shelf"),
    HIGH_SHELF(2, "High Shelf")
}

@Serializable
enum class UhqMode(val nativeId: Int, val label: String, val defaultAmount: Float, val summary: String) {
    OFF(0, "Off", 0f, "Bit-exact passthrough"),
    BIT_RESTORE(1, "Bit Restore", 45f, "Smooths AAC/HLS compression edges"),
    BANDWIDTH(2, "Bandwidth+", 52f, "Rebuilds airy high harmonics (7–18 kHz)"),
    HIRES_AIR(3, "Hi-Res Air", 66f, "Studio shimmer & open cymbal sparkle")
}

@Serializable
enum class AdaptTargetMode(val nativeId: Int, val label: String, val summary: String) {
    CLEAR(0, "Clear", "Crisp vocal & airy detail"),
    BALANCED(1, "Balanced", "Natural full-range match"),
    SOFT(2, "Soft", "Warm & fatigue-free highs")
}

@Serializable
enum class AdaptSoundPreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val leftDb: List<Float>,
    val rightDb: List<Float>
) {
    BALANCED(
        "balanced", "Off / Balanced", "Flat reference response",
        List(10) { 0f }, List(10) { 0f }
    ),
    CUSTOM_CALIBRATED(
        "calibrated", "My Ear Test", "Custom L/R hearing calibration",
        List(10) { 0f }, List(10) { 0f }
    ),
    UNDER_30(
        "under_30", "Under 30", "Punchy low-mid energy & clean air",
        listOf(1.0f, 1.0f, 0.5f, -0.5f, 0.5f, 1.0f, 1.0f, 1.5f, 1.5f, 1.0f),
        listOf(1.0f, 1.0f, 0.5f, -0.5f, 0.5f, 1.0f, 1.0f, 1.5f, 1.5f, 1.0f)
    ),
    AGE_30_60(
        "age_30_60", "30–60 Years", "Natural vocal presence & crisp upper mids",
        listOf(0.5f, 0.5f, 0.0f, -0.5f, 0.5f, 1.5f, 2.0f, 2.5f, 2.5f, 2.0f),
        listOf(0.5f, 0.5f, 0.0f, -0.5f, 0.5f, 1.5f, 2.0f, 2.5f, 2.5f, 2.0f)
    ),
    OVER_60(
        "over_60", "Over 60", "Enhanced speech intelligibility & open highs",
        listOf(0.5f, 0.5f, 0.0f, -0.5f, 1.0f, 2.0f, 3.0f, 4.0f, 4.0f, 3.5f),
        listOf(0.5f, 0.5f, 0.0f, -0.5f, 1.0f, 2.0f, 3.0f, 4.0f, 4.0f, 3.5f)
    ),
    WARM_SOFT(
        "warm_soft", "Soft Ears", "Gentle highs to prevent IEM fatigue",
        listOf(1.0f, 1.0f, 0.5f, 0.0f, 0.5f, 0.0f, -0.5f, -1.5f, -2.0f, -2.0f),
        listOf(1.0f, 1.0f, 0.5f, 0.0f, 0.5f, 0.0f, -0.5f, -1.5f, -2.0f, -2.0f)
    ),
    BRIGHT_DETAIL(
        "bright_detail", "Bright Detail", "Airy sparkle & micro-detail for earphones",
        listOf(0.0f, 0.0f, 0.0f, -0.5f, 0.0f, 1.0f, 1.5f, 2.5f, 3.0f, 3.0f),
        listOf(0.0f, 0.0f, 0.0f, -0.5f, 0.0f, 1.0f, 1.5f, 2.5f, 3.0f, 3.0f)
    )
}

@Serializable
enum class BassMode(
    val nativeId: Int,
    val label: String,
    val intensity: Float,
    val freqHz: Float,
    val subLevel: Float,
    val harmonics: Float,
    val saturation: Float,
    val blend: Float
) {
    PUNCH(0, "Tight Punch", 54f, 68f, 44f, 38f, 22f, 75f),
    DEEP_SUB(1, "Deep Sub LFE", 76f, 52f, 84f, 46f, 28f, 85f),
    WARM(2, "Analog Warmth", 48f, 88f, 40f, 55f, 36f, 70f),
    CLUB(3, "Kuthu Club", 86f, 64f, 78f, 68f, 48f, 92f),
    CINEMA(4, "IMAX Theater", 72f, 46f, 90f, 34f, 18f, 82f)
}

@Serializable
enum class TubeMode(
    val nativeId: Int,
    val label: String,
    val drive: Float,
    val bias: Float,
    val oddEvenMix: Float,
    val outputDb: Float,
    val blend: Float
) {
    TRIODE(0, "Warm Triode", 32f, 0.14f, 72f, 0.5f, 65f),
    PENTODE(1, "Pentode Punch", 48f, 0.08f, 45f, 0f, 72f),
    CLASS_A(2, "Class-A Hi-Fi", 22f, 0.10f, 80f, 0.5f, 58f),
    VINTAGE(3, "Vintage Tape", 40f, 0.18f, 62f, 0f, 68f),
    OVERDRIVE(4, "Hot Saturation", 68f, 0.22f, 38f, -1.0f, 80f)
}

@Serializable
enum class SpatialMode(
    val nativeId: Int,
    val label: String,
    val width: Float,
    val crossfeed: Float,
    val height: Float,
    val dialog: Float,
    val blend: Float,
    val subSeparation: Float,
    val clarity: Float
) {
    WIDE(0, "SoundAlive+ Music", 68f, 26f, 56f, 62f, 80f, 78f, 76f),
    BINAURAL(1, "3D Binaural IEM", 76f, 54f, 70f, 65f, 86f, 76f, 82f),
    THEATER(2, "Dolby Movie", 84f, 34f, 78f, 76f, 92f, 92f, 84f),
    STUDIO(3, "Nearfield Studio", 38f, 42f, 30f, 55f, 55f, 45f, 62f),
    SPEAKER(4, "Stereo Boost", 78f, 12f, 62f, 72f, 82f, 68f, 78f),
    VOICE(5, "Voice Focus", 48f, 28f, 36f, 86f, 78f, 60f, 82f)
}

@Serializable
enum class ReverbPreset(
    val label: String,
    val roomSize: Float,
    val damping: Float,
    val preDelayMs: Float,
    val mix: Float
) {
    STUDIO("Studio Booth", 28f, 62f, 8f, 14f),
    ROOM("Listening Room", 42f, 54f, 14f, 18f),
    LOUNGE("Jazz Lounge", 54f, 48f, 20f, 22f),
    HALL("Concert Hall", 74f, 40f, 28f, 26f),
    CATHEDRAL("Grand Cathedral", 92f, 32f, 42f, 34f),
    ARENA("Stadium Arena", 86f, 38f, 36f, 30f),
    PLATE("Gold Plate", 60f, 26f, 12f, 24f)
}

@Serializable
enum class CompressorMode(
    val label: String,
    val thresholdDb: Float,
    val ratio: Float,
    val attackMs: Float,
    val releaseMs: Float,
    val kneeDb: Float,
    val makeupDb: Float
) {
    GENTLE("Gentle Glue", -14f, 1.8f, 22f, 160f, 10f, 0.8f),
    VOCAL("Vocal Leveler", -19f, 2.8f, 12f, 140f, 8f, 1.8f),
    MASTER("Mastering Punch", -13f, 2.4f, 16f, 120f, 8f, 1.4f),
    BROADCAST("Loudness Lock", -21f, 3.8f, 8f, 110f, 8f, 2.8f),
    NIGHT("Night Mode DRC", -26f, 5.0f, 6f, 220f, 12f, 4.0f)
}

@Serializable
data class DspState(
    val profileId: String = "soundalive_plus",
    val masterBypass: Boolean = false,
    val inputGainDb: Float = 0f,
    val outputGainDb: Float = 0f,
    val stereoBalance: Float = 0f,
    val eqEnabled: Boolean = true,
    val eqGainsDb: List<Float> = listOf(1.5f, 2.0f, 1.0f, -1.0f, 0.0f, 1.0f, 1.5f, 2.0f, 1.5f, 1.0f),
    val eqQ: List<Float> = listOf(0.85f, 1.35f, 1.41f, 1.41f, 1.41f, 1.41f, 1.41f, 1.41f, 1.35f, 0.85f),
    val eqShapes: List<EqBandShape> = listOf(
        EqBandShape.LOW_SHELF, EqBandShape.PEAKING, EqBandShape.PEAKING, EqBandShape.PEAKING, EqBandShape.PEAKING,
        EqBandShape.PEAKING, EqBandShape.PEAKING, EqBandShape.PEAKING, EqBandShape.PEAKING, EqBandShape.HIGH_SHELF
    ),
    val hpfEnabled: Boolean = true,
    val hpfHz: Float = 24f,
    val lpfEnabled: Boolean = false,
    val lpfHz: Float = 18500f,
    // Samsung SoundAlive Dual-Axis Macros
    val bassTrebleBalance: Float = 0f,
    val voiceInstrumentBalance: Float = 0f,
    // Samsung UHQ Upscaler
    val uhqEnabled: Boolean = true,
    val uhqMode: UhqMode = UhqMode.BANDWIDTH,
    val uhqAmount: Float = 44f,
    // Adaptive Equal-Loudness (auto scales bass/air with device volume)
    val adaptLoudnessEnabled: Boolean = true,
    val adaptLoudnessAmount: Float = 50f,
    // MaxxBass Virtual Sub-Bass Engine
    val bassEnabled: Boolean = true,
    val bassMode: BassMode = BassMode.PUNCH,
    val bassIntensity: Float = 48f,
    val bassFreqHz: Float = 64f,
    val bassSubLevel: Float = 42f,
    val bassHarmonics: Float = 34f,
    val bassSaturation: Float = 18f,
    val bassBlend: Float = 72f,
    // Tube Amp Pro
    val tubeEnabled: Boolean = true,
    val tubeMode: TubeMode = TubeMode.TRIODE,
    val tubeDrive: Float = 18f,
    val tubeBias: Float = 0.14f,
    val tubeOddEvenMix: Float = 74f,
    val tubeOutputDb: Float = 0.0f,
    val tubeBlend: Float = 56f,
    // Dolby Atmos-style 3D Spatial Engine
    val spatialEnabled: Boolean = true,
    val spatialMode: SpatialMode = SpatialMode.WIDE,
    val spatialWidth: Float = 70f,
    val spatialCrossfeed: Float = 24f,
    val spatialHeight: Float = 54f,
    val spatialDialog: Float = 64f,
    val spatialBlend: Float = 80f,
    val theaterSubSeparation: Float = 84f,
    val instrumentClarity: Float = 82f,
    // Concert Hall Reverb
    val reverbEnabled: Boolean = false,
    val reverbPreset: ReverbPreset = ReverbPreset.STUDIO,
    val reverbRoomSize: Float = 28f,
    val reverbDamping: Float = 62f,
    val reverbPreDelayMs: Float = 8f,
    val reverbMix: Float = 14f,
    // Adapt Sound L/R Calibration
    val hearingEnabled: Boolean = false,
    val adaptSoundPresetId: String = "balanced",
    val adaptTargetMode: AdaptTargetMode = AdaptTargetMode.CLEAR,
    val adaptSoundStrength: Float = 100f,
    val hearingLeftDb: List<Float> = List(10) { 0f },
    val hearingRightDb: List<Float> = List(10) { 0f },
    val customLeftDb: List<Float> = List(10) { 0f },
    val customRightDb: List<Float> = List(10) { 0f },
    val customStereoBalance: Float = 0f,
    // 3-Band Multiband Mastering Compressor
    val compressorEnabled: Boolean = true,
    val multibandEnabled: Boolean = true,
    val compressorMode: CompressorMode = CompressorMode.GENTLE,
    val compThresholdDb: Float = -14f,
    val compRatio: Float = 1.8f,
    val compAttackMs: Float = 22f,
    val compReleaseMs: Float = 160f,
    val compKneeDb: Float = 10f,
    val compMakeupDb: Float = 0.8f,
    // Lookahead True-Peak Limiter
    val limiterEnabled: Boolean = true,
    val limiterCeilingDb: Float = -0.4f,
    val limiterReleaseMs: Float = 80f
)

data class DspSoundProfile(
    val id: String,
    val name: String,
    val subtitle: String,
    val eqGains: List<Float>,
    val bassEnabled: Boolean,
    val bassMode: BassMode,
    val bassIntensity: Float,
    val tubeEnabled: Boolean,
    val tubeMode: TubeMode,
    val tubeDrive: Float,
    val spatialEnabled: Boolean,
    val spatialMode: SpatialMode,
    val spatialWidth: Float,
    val subSeparation: Float,
    val clarity: Float,
    val reverbEnabled: Boolean,
    val reverbPreset: ReverbPreset,
    val reverbMix: Float,
    val compressorEnabled: Boolean,
    val compressorMode: CompressorMode,
    val uhqEnabled: Boolean = true,
    val uhqMode: UhqMode = UhqMode.BANDWIDTH,
    val uhqAmount: Float = 48f,
    val multibandEnabled: Boolean = true
)

val DSP_SOUND_PROFILES = listOf(
    DspSoundProfile(
        id = "soundalive_plus",
        name = "SoundAlive+ Signature",
        subtitle = "Flagship 3-stem clarity: detached <105Hz theater sub, crisp vocals & clean instruments",
        eqGains = listOf(1.5f, 2.0f, 1.0f, -1.0f, 0.0f, 1.0f, 1.5f, 2.0f, 1.5f, 1.0f),
        bassEnabled = true, bassMode = BassMode.PUNCH, bassIntensity = 50f,
        tubeEnabled = true, tubeMode = TubeMode.TRIODE, tubeDrive = 18f,
        spatialEnabled = true, spatialMode = SpatialMode.WIDE, spatialWidth = 70f,
        subSeparation = 84f, clarity = 84f,
        reverbEnabled = false, reverbPreset = ReverbPreset.STUDIO, reverbMix = 14f,
        compressorEnabled = true, compressorMode = CompressorMode.GENTLE,
        uhqEnabled = true, uhqMode = UhqMode.BANDWIDTH, uhqAmount = 44f
    ),
    DspSoundProfile(
        id = "kollywood_theater",
        name = "Kollywood Dolby Theater",
        subtitle = "Dedicated <105Hz LFE subwoofer punch detached cleanly beneath vocals & strings",
        eqGains = listOf(4.5f, 4.0f, 1.5f, -2.0f, 0.5f, 2.0f, 3.0f, 3.0f, 2.5f, 1.5f),
        bassEnabled = true, bassMode = BassMode.CINEMA, bassIntensity = 80f,
        tubeEnabled = true, tubeMode = TubeMode.PENTODE, tubeDrive = 28f,
        spatialEnabled = true, spatialMode = SpatialMode.THEATER, spatialWidth = 84f,
        subSeparation = 96f, clarity = 90f,
        reverbEnabled = true, reverbPreset = ReverbPreset.HALL, reverbMix = 20f,
        compressorEnabled = true, compressorMode = CompressorMode.MASTER,
        uhqEnabled = true, uhqMode = UhqMode.HIRES_AIR, uhqAmount = 48f
    ),
    DspSoundProfile(
        id = "anirudh_kuthu",
        name = "Anirudh Kuthu Bass",
        subtitle = "Hard-hitting 62Hz kick slam, crisp hi-hats & club multiband punch",
        eqGains = listOf(5.0f, 6.0f, 3.0f, -1.5f, 0.0f, 1.5f, 2.5f, 3.0f, 3.0f, 2.0f),
        bassEnabled = true, bassMode = BassMode.CLUB, bassIntensity = 88f,
        tubeEnabled = true, tubeMode = TubeMode.PENTODE, tubeDrive = 40f,
        spatialEnabled = true, spatialMode = SpatialMode.WIDE, spatialWidth = 72f,
        subSeparation = 84f, clarity = 84f,
        reverbEnabled = false, reverbPreset = ReverbPreset.STUDIO, reverbMix = 12f,
        compressorEnabled = true, compressorMode = CompressorMode.MASTER,
        uhqEnabled = true, uhqMode = UhqMode.BANDWIDTH, uhqAmount = 44f
    ),
    DspSoundProfile(
        id = "rahman_spatial",
        name = "A.R. Rahman Spatial Hall",
        subtitle = "Lush layered 3D width, concert hall depth & shimmering vocal air",
        eqGains = listOf(2.0f, 2.5f, 1.0f, -0.5f, 1.0f, 2.0f, 2.5f, 3.0f, 3.0f, 2.0f),
        bassEnabled = true, bassMode = BassMode.DEEP_SUB, bassIntensity = 58f,
        tubeEnabled = true, tubeMode = TubeMode.CLASS_A, tubeDrive = 20f,
        spatialEnabled = true, spatialMode = SpatialMode.BINAURAL, spatialWidth = 78f,
        subSeparation = 80f, clarity = 88f,
        reverbEnabled = true, reverbPreset = ReverbPreset.HALL, reverbMix = 26f,
        compressorEnabled = true, compressorMode = CompressorMode.GENTLE,
        uhqEnabled = true, uhqMode = UhqMode.HIRES_AIR, uhqAmount = 50f
    ),
    DspSoundProfile(
        id = "ilaiyaraaja_analog",
        name = "90s Analog Maestro",
        subtitle = "Warm triode tube tape richness, velvety strings & natural acoustic bass",
        eqGains = listOf(1.5f, 2.5f, 2.0f, 1.0f, 1.5f, 1.5f, 1.0f, 0.5f, 1.5f, 1.0f),
        bassEnabled = true, bassMode = BassMode.WARM, bassIntensity = 48f,
        tubeEnabled = true, tubeMode = TubeMode.VINTAGE, tubeDrive = 42f,
        spatialEnabled = true, spatialMode = SpatialMode.STUDIO, spatialWidth = 46f,
        subSeparation = 54f, clarity = 68f,
        reverbEnabled = true, reverbPreset = ReverbPreset.LOUNGE, reverbMix = 20f,
        compressorEnabled = true, compressorMode = CompressorMode.GENTLE,
        uhqEnabled = true, uhqMode = UhqMode.BIT_RESTORE, uhqAmount = 38f
    ),
    DspSoundProfile(
        id = "tamil_melody_vocal",
        name = "Melody & Vocal Silk",
        subtitle = "Forward 1k–4k vocal presence with silky highs and gentle low warmth",
        eqGains = listOf(0.5f, 1.5f, 1.0f, -0.5f, 1.5f, 3.0f, 3.5f, 2.5f, 2.0f, 1.5f),
        bassEnabled = true, bassMode = BassMode.WARM, bassIntensity = 38f,
        tubeEnabled = true, tubeMode = TubeMode.TRIODE, tubeDrive = 28f,
        spatialEnabled = true, spatialMode = SpatialMode.VOICE, spatialWidth = 56f,
        subSeparation = 60f, clarity = 78f,
        reverbEnabled = true, reverbPreset = ReverbPreset.PLATE, reverbMix = 18f,
        compressorEnabled = true, compressorMode = CompressorMode.VOCAL,
        uhqEnabled = true, uhqMode = UhqMode.BIT_RESTORE, uhqAmount = 42f
    ),
    DspSoundProfile(
        id = "binaural_headphones",
        name = "3D Binaural IEM",
        subtitle = "Out-of-head ITD crossfeed + Haas height tailored for earphones",
        eqGains = listOf(2.0f, 2.5f, 1.0f, -1.0f, 0.5f, 2.0f, 2.5f, 3.0f, 3.5f, 3.0f),
        bassEnabled = true, bassMode = BassMode.PUNCH, bassIntensity = 52f,
        tubeEnabled = true, tubeMode = TubeMode.CLASS_A, tubeDrive = 20f,
        spatialEnabled = true, spatialMode = SpatialMode.BINAURAL, spatialWidth = 78f,
        subSeparation = 74f, clarity = 84f,
        reverbEnabled = true, reverbPreset = ReverbPreset.ROOM, reverbMix = 16f,
        compressorEnabled = true, compressorMode = CompressorMode.GENTLE,
        uhqEnabled = true, uhqMode = UhqMode.BANDWIDTH, uhqAmount = 50f
    ),
    DspSoundProfile(
        id = "deep_sub_woofer",
        name = "Subwoofer X-Bass",
        subtitle = "Maximum 31Hz–62Hz earth-shaking sub-bass with harmonic audibility",
        eqGains = listOf(6.5f, 6.0f, 3.5f, -2.5f, -1.0f, 0.5f, 1.5f, 2.0f, 2.5f, 1.5f),
        bassEnabled = true, bassMode = BassMode.DEEP_SUB, bassIntensity = 92f,
        tubeEnabled = true, tubeMode = TubeMode.PENTODE, tubeDrive = 30f,
        spatialEnabled = true, spatialMode = SpatialMode.WIDE, spatialWidth = 64f,
        subSeparation = 94f, clarity = 72f,
        reverbEnabled = false, reverbPreset = ReverbPreset.ROOM, reverbMix = 14f,
        compressorEnabled = true, compressorMode = CompressorMode.MASTER,
        uhqEnabled = true, uhqMode = UhqMode.BANDWIDTH, uhqAmount = 42f
    ),
    DspSoundProfile(
        id = "pure_tube_warmth",
        name = "Pure Vacuum Tube",
        subtitle = "Rich second-order triode glow that tames harsh digital top-end",
        eqGains = listOf(1.5f, 2.0f, 2.0f, 0.5f, 1.0f, 1.0f, 0.5f, -0.5f, 0.0f, -1.0f),
        bassEnabled = true, bassMode = BassMode.WARM, bassIntensity = 46f,
        tubeEnabled = true, tubeMode = TubeMode.TRIODE, tubeDrive = 56f,
        spatialEnabled = true, spatialMode = SpatialMode.STUDIO, spatialWidth = 54f,
        subSeparation = 50f, clarity = 60f,
        reverbEnabled = true, reverbPreset = ReverbPreset.LOUNGE, reverbMix = 18f,
        compressorEnabled = true, compressorMode = CompressorMode.GENTLE,
        uhqEnabled = false, uhqMode = UhqMode.OFF, uhqAmount = 0f
    ),
    DspSoundProfile(
        id = "live_arena",
        name = "Live Stadium Concert",
        subtitle = "Expansive arena reverb tail, crowd energy highs & big PA low-end",
        eqGains = listOf(4.0f, 4.5f, 2.0f, -1.0f, 0.5f, 2.0f, 3.0f, 3.5f, 4.5f, 3.5f),
        bassEnabled = true, bassMode = BassMode.CLUB, bassIntensity = 74f,
        tubeEnabled = true, tubeMode = TubeMode.PENTODE, tubeDrive = 36f,
        spatialEnabled = true, spatialMode = SpatialMode.THEATER, spatialWidth = 86f,
        subSeparation = 82f, clarity = 80f,
        reverbEnabled = true, reverbPreset = ReverbPreset.ARENA, reverbMix = 30f,
        compressorEnabled = true, compressorMode = CompressorMode.BROADCAST,
        uhqEnabled = true, uhqMode = UhqMode.HIRES_AIR, uhqAmount = 60f
    ),
    DspSoundProfile(
        id = "car_audio_drive",
        name = "Car Highway Drive",
        subtitle = "Road-noise bass compensation + clear mid-highs for driving",
        eqGains = listOf(5.0f, 4.5f, 2.5f, -1.5f, 1.0f, 2.5f, 3.0f, 3.0f, 3.5f, 2.5f),
        bassEnabled = true, bassMode = BassMode.DEEP_SUB, bassIntensity = 78f,
        tubeEnabled = false, tubeMode = TubeMode.CLASS_A, tubeDrive = 18f,
        spatialEnabled = true, spatialMode = SpatialMode.SPEAKER, spatialWidth = 74f,
        subSeparation = 76f, clarity = 78f,
        reverbEnabled = false, reverbPreset = ReverbPreset.STUDIO, reverbMix = 10f,
        compressorEnabled = true, compressorMode = CompressorMode.BROADCAST,
        uhqEnabled = true, uhqMode = UhqMode.BANDWIDTH, uhqAmount = 50f
    ),
    DspSoundProfile(
        id = "late_night_drc",
        name = "Late Night Comfort",
        subtitle = "Multiband DRC keeps quiet melodies clear at low bedtime volume",
        eqGains = listOf(1.5f, 2.0f, 1.0f, 0.0f, 1.0f, 2.0f, 2.0f, 1.0f, 0.5f, -0.5f),
        bassEnabled = true, bassMode = BassMode.WARM, bassIntensity = 42f,
        tubeEnabled = true, tubeMode = TubeMode.CLASS_A, tubeDrive = 24f,
        spatialEnabled = true, spatialMode = SpatialMode.BINAURAL, spatialWidth = 52f,
        subSeparation = 55f, clarity = 68f,
        reverbEnabled = false, reverbPreset = ReverbPreset.ROOM, reverbMix = 12f,
        compressorEnabled = true, compressorMode = CompressorMode.NIGHT,
        uhqEnabled = true, uhqMode = UhqMode.BIT_RESTORE, uhqAmount = 32f
    ),
    DspSoundProfile(
        id = "crystal_acoustic",
        name = "Acoustic Unplugged",
        subtitle = "Sparkling 8k–16k pluck detail, clean bass & intimate wooden room air",
        eqGains = listOf(0.5f, 1.0f, 0.5f, -1.5f, 0.5f, 2.0f, 3.0f, 4.0f, 5.0f, 4.5f),
        bassEnabled = true, bassMode = BassMode.PUNCH, bassIntensity = 32f,
        tubeEnabled = true, tubeMode = TubeMode.CLASS_A, tubeDrive = 20f,
        spatialEnabled = true, spatialMode = SpatialMode.WIDE, spatialWidth = 68f,
        subSeparation = 64f, clarity = 90f,
        reverbEnabled = true, reverbPreset = ReverbPreset.ROOM, reverbMix = 20f,
        compressorEnabled = true, compressorMode = CompressorMode.GENTLE,
        uhqEnabled = true, uhqMode = UhqMode.HIRES_AIR, uhqAmount = 68f
    ),
    DspSoundProfile(
        id = "studio_reference",
        name = "Studio Flat Reference",
        subtitle = "Uncolored mastering monitor accuracy with true-peak -0.5dB limiter",
        eqGains = List(10) { 0f },
        bassEnabled = false, bassMode = BassMode.PUNCH, bassIntensity = 0f,
        tubeEnabled = false, tubeMode = TubeMode.CLASS_A, tubeDrive = 0f,
        spatialEnabled = false, spatialMode = SpatialMode.STUDIO, spatialWidth = 50f,
        subSeparation = 0f, clarity = 0f,
        reverbEnabled = false, reverbPreset = ReverbPreset.STUDIO, reverbMix = 0f,
        compressorEnabled = false, compressorMode = CompressorMode.GENTLE,
        uhqEnabled = false, uhqMode = UhqMode.OFF, uhqAmount = 0f,
        multibandEnabled = false
    )
)

fun DspState.applyProfile(profile: DspSoundProfile): DspState = copy(
    profileId = profile.id,
    masterBypass = false,
    eqEnabled = true,
    eqGainsDb = profile.eqGains,
    bassTrebleBalance = 0f,
    voiceInstrumentBalance = 0f,
    uhqEnabled = profile.uhqEnabled,
    uhqMode = profile.uhqMode,
    uhqAmount = profile.uhqAmount,
    bassEnabled = profile.bassEnabled,
    bassMode = profile.bassMode,
    bassIntensity = profile.bassIntensity,
    bassFreqHz = profile.bassMode.freqHz,
    bassSubLevel = profile.bassMode.subLevel,
    bassHarmonics = profile.bassMode.harmonics,
    bassSaturation = profile.bassMode.saturation,
    bassBlend = profile.bassMode.blend,
    tubeEnabled = profile.tubeEnabled,
    tubeMode = profile.tubeMode,
    tubeDrive = profile.tubeDrive,
    tubeBias = profile.tubeMode.bias,
    tubeOddEvenMix = profile.tubeMode.oddEvenMix,
    tubeOutputDb = profile.tubeMode.outputDb,
    tubeBlend = profile.tubeMode.blend,
    spatialEnabled = profile.spatialEnabled,
    spatialMode = profile.spatialMode,
    spatialWidth = profile.spatialWidth,
    spatialCrossfeed = profile.spatialMode.crossfeed,
    spatialHeight = profile.spatialMode.height,
    spatialDialog = profile.spatialMode.dialog,
    spatialBlend = profile.spatialMode.blend,
    theaterSubSeparation = profile.subSeparation,
    instrumentClarity = profile.clarity,
    reverbEnabled = profile.reverbEnabled,
    reverbPreset = profile.reverbPreset,
    reverbRoomSize = profile.reverbPreset.roomSize,
    reverbDamping = profile.reverbPreset.damping,
    reverbPreDelayMs = profile.reverbPreset.preDelayMs,
    reverbMix = profile.reverbMix,
    compressorEnabled = profile.compressorEnabled,
    multibandEnabled = profile.multibandEnabled,
    compressorMode = profile.compressorMode,
    compThresholdDb = profile.compressorMode.thresholdDb,
    compRatio = profile.compressorMode.ratio,
    compAttackMs = profile.compressorMode.attackMs,
    compReleaseMs = profile.compressorMode.releaseMs,
    compKneeDb = profile.compressorMode.kneeDb,
    compMakeupDb = profile.compressorMode.makeupDb
)

fun DspState.applyUhqMode(mode: UhqMode): DspState = copy(
    uhqEnabled = mode != UhqMode.OFF,
    uhqMode = mode,
    uhqAmount = if (mode == UhqMode.OFF) 0f else mode.defaultAmount
)

fun DspState.applyAdaptSoundPreset(preset: AdaptSoundPreset): DspState = when (preset) {
    AdaptSoundPreset.CUSTOM_CALIBRATED -> copy(
        hearingEnabled = true,
        adaptSoundPresetId = preset.id,
        hearingLeftDb = customLeftDb,
        hearingRightDb = customRightDb,
        stereoBalance = customStereoBalance
    )
    AdaptSoundPreset.BALANCED -> copy(
        hearingEnabled = false,
        adaptSoundPresetId = preset.id,
        hearingLeftDb = preset.leftDb,
        hearingRightDb = preset.rightDb,
        stereoBalance = 0f
    )
    else -> copy(
        hearingEnabled = true,
        adaptSoundPresetId = preset.id,
        hearingLeftDb = preset.leftDb,
        hearingRightDb = preset.rightDb
    )
}

fun DspState.applyBassMode(mode: BassMode): DspState = copy(
    bassEnabled = true,
    bassMode = mode,
    bassIntensity = mode.intensity,
    bassFreqHz = mode.freqHz,
    bassSubLevel = mode.subLevel,
    bassHarmonics = mode.harmonics,
    bassSaturation = mode.saturation,
    bassBlend = mode.blend
)

fun DspState.applyTubeMode(mode: TubeMode): DspState = copy(
    tubeEnabled = true,
    tubeMode = mode,
    tubeDrive = mode.drive,
    tubeBias = mode.bias,
    tubeOddEvenMix = mode.oddEvenMix,
    tubeOutputDb = mode.outputDb,
    tubeBlend = mode.blend
)

fun DspState.applySpatialMode(mode: SpatialMode): DspState = copy(
    spatialEnabled = true,
    spatialMode = mode,
    spatialWidth = mode.width,
    spatialCrossfeed = mode.crossfeed,
    spatialHeight = mode.height,
    spatialDialog = mode.dialog,
    spatialBlend = mode.blend,
    theaterSubSeparation = mode.subSeparation,
    instrumentClarity = mode.clarity
)

fun DspState.applyReverbPreset(preset: ReverbPreset): DspState = copy(
    reverbEnabled = true,
    reverbPreset = preset,
    reverbRoomSize = preset.roomSize,
    reverbDamping = preset.damping,
    reverbPreDelayMs = preset.preDelayMs,
    reverbMix = preset.mix
)

fun DspState.applyCompressorMode(mode: CompressorMode): DspState = copy(
    compressorEnabled = true,
    compressorMode = mode,
    compThresholdDb = mode.thresholdDb,
    compRatio = mode.ratio,
    compAttackMs = mode.attackMs,
    compReleaseMs = mode.releaseMs,
    compKneeDb = mode.kneeDb,
    compMakeupDb = mode.makeupDb
)

data class DspTelemetry(
    val peakDb: Float = -90f,
    val rmsDb: Float = -90f,
    val gainReductionDb: Float = 0f,
    val stereoCorrelation: Float = 1f,
    val spectrumBins: List<Float> = List(32) { 0f }
)
