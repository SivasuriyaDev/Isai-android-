package com.soundengine.dsp

import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.util.Log
import com.soundengine.config.SoundAlivePreset
import com.soundengine.config.SoundEngineConfig

/**
 * Metadata for an individual equalizer band to build EQ sliders in UI.
 */
data class EqBandInfo(
    val index: Short,
    val centerFreqHz: Int,
    val minLevelMb: Short,
    val maxLevelMb: Short,
    val currentLevelMb: Short
)

/**
 * Recreation of Samsung Music's SoundAliveCompat + AudioFX pipeline.
 *
 * - On Samsung One UI devices, optionally broadcasts audio session control to
 *   Samsung's system SoundAlive (`com.sec.android.app.soundalive`) and checks
 *   for `android.media.audiofx.SemSoundAlive` availability.
 * - On all Android devices (including Samsung when using in-app DSP), attaches a
 *   complete, low-latency AudioFX chain:
 *   1. Multi-band [Equalizer] (Normal, Pop, Rock, Jazz, Classic, Custom)
 *   2. [BassBoost]
 *   3. [Virtualizer] (3D Soundstage effect)
 *   4. [LoudnessEnhancer] (Smart Volume / gentle loudness normalization)
 */
class SoundAliveController(private val context: Context) {

    companion object {
        private const val TAG = "SoundAliveController"
        private const val SAMSUNG_SOUNDALIVE_PKG = "com.sec.android.app.soundalive"
    }

    private var currentSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var semSoundAliveInstance: Any? = null

    var activeBackendName: String = "Standard Android AudioFX"
        private set

    /**
     * Checks whether Samsung's proprietary SemSoundAlive class exists on this ROM.
     */
    fun isSamsungSoundAliveAvailable(): Boolean {
        return runCatching {
            Class.forName("android.media.audiofx.SemSoundAlive")
            true
        }.getOrDefault(false)
    }

    /**
     * Opens the system Equalizer / Samsung SoundAlive screen if available on the device.
     * Returns true if an activity was launched.
     */
    fun openSystemSoundAliveUi(audioSessionId: Int): Boolean {
        val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    /**
     * Attaches the DSP chain to a new MediaPlayer/ExoPlayer [audioSessionId].
     * Safely releases previous session effects first.
     */
    fun attachToSession(audioSessionId: Int, config: SoundEngineConfig) {
        if (audioSessionId == 0) return
        if (audioSessionId == currentSessionId && equalizer != null) {
            applyConfig(config)
            return
        }

        release()
        currentSessionId = audioSessionId

        // Notify system audio effect manager (required for Samsung Dolby Atmos & SoundAlive integration)
        broadcastAudioSessionControl(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION, audioSessionId)

        // Probe Samsung SemSoundAlive if requested
        if (config.useSamsungSoundAliveIfAvailable && isSamsungSoundAliveAvailable()) {
            tryAttachSemSoundAlive(audioSessionId)
        }

        // Attach standard AudioFX chain (works reliably on every Android device including One UI)
        runCatching {
            equalizer = Equalizer(0, audioSessionId)
        }.onFailure { Log.w(TAG, "Equalizer init failed: ${it.message}") }

        runCatching {
            bassBoost = BassBoost(0, audioSessionId)
        }.onFailure { Log.w(TAG, "BassBoost init failed: ${it.message}") }

        runCatching {
            virtualizer = Virtualizer(0, audioSessionId)
        }.onFailure { Log.w(TAG, "Virtualizer init failed: ${it.message}") }

        runCatching {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId)
        }.onFailure { Log.w(TAG, "LoudnessEnhancer init failed: ${it.message}") }

        activeBackendName = if (semSoundAliveInstance != null) {
            "Samsung SemSoundAlive + AudioFX"
        } else {
            "Standard Android AudioFX"
        }

        applyConfig(config)
    }

    /**
     * Applies preset, custom bands, BassBoost, Virtualizer, and Smart Volume settings in real time.
     */
    fun applyConfig(config: SoundEngineConfig) {
        val valid = config.validated()

        // 1. Equalizer
        equalizer?.let { eq ->
            runCatching {
                eq.enabled = valid.eqEnabled
                if (valid.eqEnabled) {
                    val numBands = eq.numberOfBands.toInt()
                    val range = eq.bandLevelRange
                    val minMb = range[0]
                    val maxMb = range[1]

                    if (valid.preset == SoundAlivePreset.USER && valid.customBandLevelsMb.isNotEmpty()) {
                        for (band in 0 until numBands) {
                            val level = valid.customBandLevelsMb.getOrElse(band) { 0 }
                                .coerceIn(minMb, maxMb)
                            eq.setBandLevel(band.toShort(), level)
                        }
                    } else {
                        val offsets = valid.preset.bandOffsetsDb
                        for (band in 0 until numBands) {
                            val mappedIdx = ((band.toFloat() / numBands) * offsets.size)
                                .toInt()
                                .coerceIn(0, offsets.lastIndex)
                            val targetMb = (offsets[mappedIdx] * 100f).toInt()
                                .coerceIn(minMb.toInt(), maxMb.toInt())
                                .toShort()
                            eq.setBandLevel(band.toShort(), targetMb)
                        }
                    }
                }
            }.onFailure { Log.w(TAG, "EQ apply error: ${it.message}") }
        }

        // 2. BassBoost
        bassBoost?.let { bb ->
            runCatching {
                val enableBass = valid.eqEnabled && valid.bassBoostStrength > 0
                bb.enabled = enableBass
                if (enableBass && bb.strengthSupported) {
                    bb.setStrength(valid.bassBoostStrength)
                }
            }.onFailure { Log.w(TAG, "BassBoost apply error: ${it.message}") }
        }

        // 3. 3D Virtualizer
        virtualizer?.let { virt ->
            runCatching {
                val enableVirt = valid.eqEnabled && valid.virtualizerStrength > 0
                virt.enabled = enableVirt
                if (enableVirt && virt.strengthSupported) {
                    virt.setStrength(valid.virtualizerStrength)
                }
            }.onFailure { Log.w(TAG, "Virtualizer apply error: ${it.message}") }
        }

        // 4. Smart Volume (LoudnessEnhancer)
        loudnessEnhancer?.let { le ->
            runCatching {
                le.enabled = valid.smartVolumeEnabled
                if (valid.smartVolumeEnabled) {
                    le.setTargetGain(valid.smartVolumeTargetGainMb)
                }
            }.onFailure { Log.w(TAG, "SmartVolume apply error: ${it.message}") }
        }
    }

    /**
     * Returns equalizer band frequencies and current millibel levels for UI binding.
     */
    fun getBandInfoList(): List<EqBandInfo> {
        val eq = equalizer ?: return emptyList()
        return runCatching {
            val range = eq.bandLevelRange
            (0 until eq.numberOfBands.toInt()).map { idx ->
                val band = idx.toShort()
                EqBandInfo(
                    index = band,
                    centerFreqHz = eq.getCenterFreq(band) / 1000,
                    minLevelMb = range[0],
                    maxLevelMb = range[1],
                    currentLevelMb = eq.getBandLevel(band)
                )
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Releases all active audio effects and closes the system audio effect session.
     */
    fun release() {
        if (currentSessionId != 0) {
            broadcastAudioSessionControl(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION, currentSessionId)
        }
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        releaseSemSoundAlive()

        equalizer = null
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
        currentSessionId = 0
    }

    private fun tryAttachSemSoundAlive(audioSessionId: Int) {
        runCatching {
            val clazz = Class.forName("android.media.audiofx.SemSoundAlive")
            val ctor = clazz.getConstructor(Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            semSoundAliveInstance = ctor.newInstance(0, audioSessionId)
        }.onFailure {
            semSoundAliveInstance = null
        }
    }

    private fun releaseSemSoundAlive() {
        semSoundAliveInstance?.let { instance ->
            runCatching {
                instance.javaClass.getMethod("release").invoke(instance)
            }
        }
        semSoundAliveInstance = null
    }

    private fun broadcastAudioSessionControl(action: String, sessionId: Int) {
        val intent = Intent(action).apply {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        }
        context.sendBroadcast(intent)
    }
}
