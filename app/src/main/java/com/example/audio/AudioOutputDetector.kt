package com.example.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AudioOutputRoute(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val tuningSummary: String,
    val profileId: String
) {
    SPEAKER(
        id = "speaker",
        displayName = "Phone Speaker",
        shortLabel = "Speaker",
        tuningSummary = "65 Hz rattle guard · harmonic warmth · vocal clarity & loudness lock",
        profileId = "auto_speaker"
    ),
    WIRED_HEADPHONES(
        id = "wired",
        displayName = "Wired Headphones",
        shortLabel = "Wired",
        tuningSummary = "24 Hz deep bass · Class-A warmth · 3D binaural crossfeed stage",
        profileId = "auto_wired"
    ),
    BLUETOOTH(
        id = "bluetooth",
        displayName = "Bluetooth Audio",
        shortLabel = "Bluetooth",
        tuningSummary = "Air-band codec restore · tight punch bass · anti-clip limiter",
        profileId = "auto_bluetooth"
    ),
    USB_DAC(
        id = "usb_dac",
        displayName = "USB Hi-Res DAC",
        shortLabel = "USB DAC",
        tuningSummary = "Low-coloration audiophile stage · minimal compression · pure detail",
        profileId = "auto_usb_dac"
    )
}

data class DetectedAudioOutput(
    val route: AudioOutputRoute = AudioOutputRoute.SPEAKER,
    val deviceName: String? = null
)

class AudioOutputDetector(context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _currentOutput = MutableStateFlow(resolveCurrentOutput())
    val currentOutput: StateFlow<DetectedAudioOutput> = _currentOutput.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }
    }

    init {
        audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
    }

    fun refresh() {
        _currentOutput.value = resolveCurrentOutput()
    }

    fun release() {
        runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
    }

    private fun resolveCurrentOutput(): DetectedAudioOutput {
        val outputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        }.getOrNull().orEmpty()

        val usb = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        if (usb != null) {
            return DetectedAudioOutput(
                route = AudioOutputRoute.USB_DAC,
                deviceName = cleanDeviceName(usb)
            )
        }

        val wired = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
        }
        if (wired != null) {
            return DetectedAudioOutput(
                route = AudioOutputRoute.WIRED_HEADPHONES,
                deviceName = cleanDeviceName(wired)
            )
        }

        val bluetooth = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                    (it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)) ||
                (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                    it.type == AudioDeviceInfo.TYPE_BLE_BROADCAST)
        }
        if (bluetooth != null) {
            return DetectedAudioOutput(
                route = AudioOutputRoute.BLUETOOTH,
                deviceName = cleanDeviceName(bluetooth)
            )
        }

        return DetectedAudioOutput(
            route = AudioOutputRoute.SPEAKER,
            deviceName = "Built-in Speaker"
        )
    }

    private fun cleanDeviceName(info: AudioDeviceInfo): String? {
        val raw = info.productName?.toString()?.trim().orEmpty()
        if (raw.isBlank() || raw.length > 36) return null
        if (raw.equals(android.os.Build.MODEL, ignoreCase = true)) return null
        return raw
    }
}

fun DspState.applyOutputOptimization(route: AudioOutputRoute): DspState {
    return when (route) {
        AudioOutputRoute.SPEAKER -> copy(
            profileId = route.profileId,
            masterBypass = false,
            eqEnabled = true,
            eqGainsDb = listOf(0.0f, 1.5f, 2.5f, 1.0f, 0.5f, 2.0f, 3.0f, 2.5f, 2.0f, 1.5f),
            hpfEnabled = true,
            hpfHz = 65f,
            lpfEnabled = false,
            bassEnabled = true,
            bassMode = BassMode.WARM,
            bassIntensity = 52f,
            bassFreqHz = 95f,
            bassSubLevel = 22f,
            bassHarmonics = 68f,
            bassSaturation = 30f,
            bassBlend = 76f,
            tubeEnabled = true,
            tubeMode = TubeMode.TRIODE,
            tubeDrive = 22f,
            tubeBias = TubeMode.TRIODE.bias,
            tubeOddEvenMix = 74f,
            tubeOutputDb = 0.5f,
            tubeBlend = 60f,
            spatialEnabled = true,
            spatialMode = SpatialMode.SPEAKER,
            spatialWidth = 66f,
            spatialCrossfeed = 10f,
            spatialHeight = 52f,
            spatialDialog = 74f,
            spatialBlend = 74f,
            theaterSubSeparation = 46f,
            instrumentClarity = 80f,
            reverbEnabled = false,
            reverbMix = 0f,
            compressorEnabled = true,
            compressorMode = CompressorMode.BROADCAST,
            compThresholdDb = -21f,
            compRatio = 3.2f,
            compAttackMs = 10f,
            compReleaseMs = 120f,
            compKneeDb = 8f,
            compMakeupDb = 2.5f,
            limiterEnabled = true,
            limiterCeilingDb = -0.8f
        )

        AudioOutputRoute.WIRED_HEADPHONES -> copy(
            profileId = route.profileId,
            masterBypass = false,
            eqEnabled = true,
            eqGainsDb = listOf(2.5f, 3.0f, 1.5f, -1.0f, 0.5f, 1.5f, 2.0f, 2.5f, 3.0f, 2.5f),
            hpfEnabled = true,
            hpfHz = 24f,
            lpfEnabled = false,
            bassEnabled = true,
            bassMode = BassMode.PUNCH,
            bassIntensity = 56f,
            bassFreqHz = 62f,
            bassSubLevel = 54f,
            bassHarmonics = 36f,
            bassSaturation = 20f,
            bassBlend = 78f,
            tubeEnabled = true,
            tubeMode = TubeMode.CLASS_A,
            tubeDrive = 22f,
            tubeBias = TubeMode.CLASS_A.bias,
            tubeOddEvenMix = 80f,
            tubeOutputDb = 0.5f,
            tubeBlend = 58f,
            spatialEnabled = true,
            spatialMode = SpatialMode.BINAURAL,
            spatialWidth = 74f,
            spatialCrossfeed = 48f,
            spatialHeight = 64f,
            spatialDialog = 64f,
            spatialBlend = 84f,
            theaterSubSeparation = 74f,
            instrumentClarity = 84f,
            reverbEnabled = true,
            reverbPreset = ReverbPreset.ROOM,
            reverbRoomSize = 36f,
            reverbDamping = 58f,
            reverbPreDelayMs = 12f,
            reverbMix = 12f,
            compressorEnabled = true,
            compressorMode = CompressorMode.GENTLE,
            compThresholdDb = -18f,
            compRatio = 2.0f,
            compAttackMs = 24f,
            compReleaseMs = 180f,
            compKneeDb = 10f,
            compMakeupDb = 1.5f,
            limiterEnabled = true,
            limiterCeilingDb = -0.5f
        )

        AudioOutputRoute.BLUETOOTH -> copy(
            profileId = route.profileId,
            masterBypass = false,
            eqEnabled = true,
            eqGainsDb = listOf(3.0f, 3.5f, 1.5f, -1.0f, 0.5f, 1.5f, 2.5f, 3.0f, 3.0f, 3.5f),
            hpfEnabled = true,
            hpfHz = 28f,
            lpfEnabled = false,
            bassEnabled = true,
            bassMode = BassMode.PUNCH,
            bassIntensity = 58f,
            bassFreqHz = 64f,
            bassSubLevel = 52f,
            bassHarmonics = 42f,
            bassSaturation = 22f,
            bassBlend = 80f,
            tubeEnabled = true,
            tubeMode = TubeMode.TRIODE,
            tubeDrive = 26f,
            tubeBias = TubeMode.TRIODE.bias,
            tubeOddEvenMix = 72f,
            tubeOutputDb = 0.5f,
            tubeBlend = 64f,
            spatialEnabled = true,
            spatialMode = SpatialMode.WIDE,
            spatialWidth = 68f,
            spatialCrossfeed = 30f,
            spatialHeight = 58f,
            spatialDialog = 66f,
            spatialBlend = 80f,
            theaterSubSeparation = 76f,
            instrumentClarity = 82f,
            reverbEnabled = false,
            reverbMix = 0f,
            compressorEnabled = true,
            compressorMode = CompressorMode.GENTLE,
            compThresholdDb = -17f,
            compRatio = 2.2f,
            compAttackMs = 20f,
            compReleaseMs = 160f,
            compKneeDb = 10f,
            compMakeupDb = 1.5f,
            limiterEnabled = true,
            limiterCeilingDb = -0.6f
        )

        AudioOutputRoute.USB_DAC -> copy(
            profileId = route.profileId,
            masterBypass = false,
            eqEnabled = true,
            eqGainsDb = listOf(1.5f, 1.5f, 0.5f, -0.5f, 0.0f, 1.0f, 1.5f, 2.0f, 2.0f, 1.5f),
            hpfEnabled = true,
            hpfHz = 20f,
            lpfEnabled = false,
            bassEnabled = true,
            bassMode = BassMode.PUNCH,
            bassIntensity = 42f,
            bassFreqHz = 56f,
            bassSubLevel = 46f,
            bassHarmonics = 24f,
            bassSaturation = 12f,
            bassBlend = 68f,
            tubeEnabled = true,
            tubeMode = TubeMode.CLASS_A,
            tubeDrive = 14f,
            tubeBias = TubeMode.CLASS_A.bias,
            tubeOddEvenMix = 82f,
            tubeOutputDb = 0.0f,
            tubeBlend = 46f,
            spatialEnabled = true,
            spatialMode = SpatialMode.BINAURAL,
            spatialWidth = 68f,
            spatialCrossfeed = 38f,
            spatialHeight = 54f,
            spatialDialog = 60f,
            spatialBlend = 72f,
            theaterSubSeparation = 62f,
            instrumentClarity = 86f,
            reverbEnabled = false,
            reverbMix = 0f,
            compressorEnabled = true,
            compressorMode = CompressorMode.GENTLE,
            compThresholdDb = -20f,
            compRatio = 1.5f,
            compAttackMs = 28f,
            compReleaseMs = 200f,
            compKneeDb = 12f,
            compMakeupDb = 0.5f,
            limiterEnabled = true,
            limiterCeilingDb = -0.3f
        )
    }
}
