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
            eqGainsDb = listOf(0.0f, 1.0f, 2.0f, 0.5f, 0.0f, 1.5f, 2.5f, 2.5f, 2.0f, 1.5f),
            hpfEnabled = true,
            hpfHz = 68f,
            lpfEnabled = false,
            uhqEnabled = true,
            uhqMode = UhqMode.BIT_RESTORE,
            uhqAmount = 42f,
            bassEnabled = true,
            bassMode = BassMode.WARM,
            bassIntensity = 48f,
            bassFreqHz = 92f,
            bassSubLevel = 20f,
            bassHarmonics = 64f,
            bassSaturation = 26f,
            bassBlend = 74f,
            tubeEnabled = true,
            tubeMode = TubeMode.TRIODE,
            tubeDrive = 18f,
            tubeBias = TubeMode.TRIODE.bias,
            tubeOddEvenMix = 74f,
            tubeOutputDb = 0.0f,
            tubeBlend = 54f,
            spatialEnabled = true,
            spatialMode = SpatialMode.SPEAKER,
            spatialWidth = 64f,
            spatialCrossfeed = 10f,
            spatialHeight = 50f,
            spatialDialog = 74f,
            spatialBlend = 74f,
            theaterSubSeparation = 46f,
            instrumentClarity = 76f,
            reverbEnabled = false,
            reverbMix = 0f,
            compressorEnabled = true,
            multibandEnabled = true,
            compressorMode = CompressorMode.BROADCAST,
            compThresholdDb = -18f,
            compRatio = 2.6f,
            compAttackMs = 10f,
            compReleaseMs = 120f,
            compKneeDb = 8f,
            compMakeupDb = 1.8f,
            limiterEnabled = true,
            limiterCeilingDb = -0.6f
        )

        AudioOutputRoute.WIRED_HEADPHONES -> copy(
            profileId = route.profileId,
            masterBypass = false,
            eqEnabled = true,
            eqGainsDb = listOf(1.5f, 2.0f, 1.0f, -1.0f, 0.0f, 1.0f, 1.5f, 2.0f, 2.5f, 2.0f),
            hpfEnabled = true,
            hpfHz = 22f,
            lpfEnabled = false,
            uhqEnabled = true,
            uhqMode = UhqMode.BANDWIDTH,
            uhqAmount = 52f,
            bassEnabled = true,
            bassMode = BassMode.PUNCH,
            bassIntensity = 50f,
            bassFreqHz = 60f,
            bassSubLevel = 48f,
            bassHarmonics = 32f,
            bassSaturation = 16f,
            bassBlend = 74f,
            tubeEnabled = true,
            tubeMode = TubeMode.CLASS_A,
            tubeDrive = 18f,
            tubeBias = TubeMode.CLASS_A.bias,
            tubeOddEvenMix = 80f,
            tubeOutputDb = 0.0f,
            tubeBlend = 52f,
            spatialEnabled = true,
            spatialMode = SpatialMode.BINAURAL,
            spatialWidth = 70f,
            spatialCrossfeed = 44f,
            spatialHeight = 58f,
            spatialDialog = 64f,
            spatialBlend = 80f,
            theaterSubSeparation = 72f,
            instrumentClarity = 76f,
            reverbEnabled = true,
            reverbPreset = ReverbPreset.ROOM,
            reverbRoomSize = 34f,
            reverbDamping = 60f,
            reverbPreDelayMs = 12f,
            reverbMix = 10f,
            compressorEnabled = true,
            multibandEnabled = true,
            compressorMode = CompressorMode.GENTLE,
            compThresholdDb = -14f,
            compRatio = 1.8f,
            compAttackMs = 22f,
            compReleaseMs = 160f,
            compKneeDb = 10f,
            compMakeupDb = 0.8f,
            limiterEnabled = true,
            limiterCeilingDb = -0.4f
        )

        AudioOutputRoute.BLUETOOTH -> copy(
            profileId = route.profileId,
            masterBypass = false,
            eqEnabled = true,
            eqGainsDb = listOf(2.0f, 2.5f, 1.0f, -1.0f, 0.0f, 1.0f, 2.0f, 2.5f, 2.5f, 2.5f),
            hpfEnabled = true,
            hpfHz = 26f,
            lpfEnabled = false,
            uhqEnabled = true,
            uhqMode = UhqMode.HIRES_AIR,
            uhqAmount = 60f,
            bassEnabled = true,
            bassMode = BassMode.PUNCH,
            bassIntensity = 52f,
            bassFreqHz = 62f,
            bassSubLevel = 46f,
            bassHarmonics = 38f,
            bassSaturation = 18f,
            bassBlend = 76f,
            tubeEnabled = true,
            tubeMode = TubeMode.TRIODE,
            tubeDrive = 20f,
            tubeBias = TubeMode.TRIODE.bias,
            tubeOddEvenMix = 74f,
            tubeOutputDb = 0.0f,
            tubeBlend = 56f,
            spatialEnabled = true,
            spatialMode = SpatialMode.WIDE,
            spatialWidth = 66f,
            spatialCrossfeed = 28f,
            spatialHeight = 54f,
            spatialDialog = 64f,
            spatialBlend = 78f,
            theaterSubSeparation = 74f,
            instrumentClarity = 74f,
            reverbEnabled = false,
            reverbMix = 0f,
            compressorEnabled = true,
            multibandEnabled = true,
            compressorMode = CompressorMode.GENTLE,
            compThresholdDb = -14f,
            compRatio = 1.9f,
            compAttackMs = 20f,
            compReleaseMs = 155f,
            compKneeDb = 10f,
            compMakeupDb = 0.8f,
            limiterEnabled = true,
            limiterCeilingDb = -0.5f
        )

        AudioOutputRoute.USB_DAC -> copy(
            profileId = route.profileId,
            masterBypass = false,
            eqEnabled = true,
            eqGainsDb = listOf(1.0f, 1.0f, 0.5f, -0.5f, 0.0f, 0.5f, 1.0f, 1.5f, 1.5f, 1.0f),
            hpfEnabled = true,
            hpfHz = 20f,
            lpfEnabled = false,
            uhqEnabled = true,
            uhqMode = UhqMode.BIT_RESTORE,
            uhqAmount = 28f,
            bassEnabled = true,
            bassMode = BassMode.PUNCH,
            bassIntensity = 38f,
            bassFreqHz = 56f,
            bassSubLevel = 42f,
            bassHarmonics = 20f,
            bassSaturation = 10f,
            bassBlend = 64f,
            tubeEnabled = true,
            tubeMode = TubeMode.CLASS_A,
            tubeDrive = 12f,
            tubeBias = TubeMode.CLASS_A.bias,
            tubeOddEvenMix = 82f,
            tubeOutputDb = 0.0f,
            tubeBlend = 42f,
            spatialEnabled = true,
            spatialMode = SpatialMode.BINAURAL,
            spatialWidth = 64f,
            spatialCrossfeed = 34f,
            spatialHeight = 48f,
            spatialDialog = 60f,
            spatialBlend = 70f,
            theaterSubSeparation = 60f,
            instrumentClarity = 78f,
            reverbEnabled = false,
            reverbMix = 0f,
            compressorEnabled = true,
            multibandEnabled = true,
            compressorMode = CompressorMode.GENTLE,
            compThresholdDb = -16f,
            compRatio = 1.4f,
            compAttackMs = 28f,
            compReleaseMs = 200f,
            compKneeDb = 12f,
            compMakeupDb = 0.4f,
            limiterEnabled = true,
            limiterCeilingDb = -0.3f
        )
    }
}
