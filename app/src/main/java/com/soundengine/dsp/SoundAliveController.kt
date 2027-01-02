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
        if (audioSessionId == currentSessionId) {
            applyConfig(config)
            return
        }

        release()
        currentSessionId = audioSessionId

        // Notify system audio effect manager only when effects or Samsung SoundAlive are needed
        val valid = config.validated()
        if (valid.useSamsungSoundAliveIfAvailable && isSamsungSoundAliveAvailable()) {
            broadcastAudioSessionControl(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION, audioSessionId)
            tryAttachSemSoundAlive(audioSessionId)
        } else if (valid.eqEnabled || valid.smartVolumeEnabled) {
            broadcastAudioSessionControl(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION, audioSessionId)
        }

        activeBackendName = if (semSoundAliveInstance != null) {
            "Samsung SemSoundAlive + AudioFX"
        } else {
            "Standard Android AudioFX"
        }

        applyConfig(valid)
    }

    private fun ensureEqualizer(): Equalizer? {
        if (equalizer != null || currentSessionId == 0) return equalizer
        return runCatching { Equalizer(0, currentSessionId) }
            .onFailure { Log.w(TAG, "Equalizer init failed: ${it.message}") }
            .getOrNull()
            .also { equalizer = it }
    }

    private fun ensureBassBoost(): BassBoost? {
        if (bassBoost != null || currentSessionId == 0) return bassBoost
        return runCatching { BassBoost(0, currentSessionId) }
            .onFailure { Log.w(TAG, "BassBoost init failed: ${it.message}") }
            .getOrNull()
            .also { bassBoost = it }
    }

    private fun ensureVirtualizer(): Virtualizer? {
        if (virtualizer != null || currentSessionId == 0) return virtualizer
        return runCatching { Virtualizer(0, currentSessionId) }
            .onFailure { Log.w(TAG, "Virtualizer init failed: ${it.message}") }
            .getOrNull()
            .also { virtualizer = it }
    }

    private fun ensureLoudnessEnhancer(): LoudnessEnhancer? {
        if (loudnessEnhancer != null || currentSessionId == 0) return loudnessEnhancer
        return runCatching { LoudnessEnhancer(currentSessionId) }
            .onFailure { Log.w(TAG, "LoudnessEnhancer init failed: ${it.message}") }
            .getOrNull()
            .also { loudnessEnhancer = it }
    }

    /**
     * Applies preset, custom bands, BassBoost, Virtualizer, and Smart Volume settings in real time.
     */
    fun applyConfig(config: SoundEngineConfig) {
        val valid = config.validated()

        // 1. Equalizer (lazy attach/release to avoid idle AudioFlinger slots)
        if (valid.eqEnabled) {
            ensureEqualizer()?.let { eq ->
                runCatching {
                    eq.enabled = true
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
                }.onFailure { Log.w(TAG, "EQ apply error: ${it.message}") }
            }
        } else {
            equalizer?.let { eq ->
                runCatching { eq.enabled = false }
            }
        }

        // 2. BassBoost
        val enableBass = valid.eqEnabled && valid.bassBoostStrength > 0
        if (enableBass) {
            ensureBassBoost()?.let { bb ->
                runCatching {
                    bb.enabled = true
                    if (bb.strengthSupported) {
                        bb.setStrength(valid.bassBoostStrength)
                    }
                }.onFailure { Log.w(TAG, "BassBoost apply error: ${it.message}") }
            }
        } else {
            bassBoost?.let { bb ->
                runCatching {
                    bb.enabled = false
                    bb.release()
                }
                bassBoost = null
            }
        }

        // 3. 3D Virtualizer
        val enableVirt = valid.eqEnabled && valid.virtualizerStrength > 0
        if (enableVirt) {
            ensureVirtualizer()?.let { virt ->
                runCatching {
                    virt.enabled = true
                    if (virt.strengthSupported) {
                        virt.setStrength(valid.virtualizerStrength)
                    }
                }.onFailure { Log.w(TAG, "Virtualizer apply error: ${it.message}") }
            }
        } else {
            virtualizer?.let { virt ->
                runCatching {
                    virt.enabled = false
                    virt.release()
                }
                virtualizer = null
            }
        }

        // 4. Smart Volume (LoudnessEnhancer)
        if (valid.smartVolumeEnabled) {
            ensureLoudnessEnhancer()?.let { le ->
                runCatching {
                    le.enabled = true
                    le.setTargetGain(valid.smartVolumeTargetGainMb)
                }.onFailure { Log.w(TAG, "SmartVolume apply error: ${it.message}") }
            }
        } else {
            loudnessEnhancer?.let { le ->
                runCatching {
                    le.enabled = false
                    le.release()
                }
                loudnessEnhancer = null
            }
        }
    }

    /**
     * Returns equalizer band frequencies and current millibel levels for UI binding.
     */
    fun getBandInfoList(): List<EqBandInfo> {
        val eq = ensureEqualizer() ?: return emptyList()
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
