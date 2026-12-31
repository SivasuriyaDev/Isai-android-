package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.DspState
import com.example.model.PlayingPlaylistContext
import com.example.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.isaiDataStore by preferencesDataStore(name = "isai_prefs")

@Serializable
data class ResumePlaybackSnapshot(
    val song: Song,
    val queue: List<Song>,
    val positionMs: Long,
    val playingPlaylistId: String? = null,
    val playingPlaylistName: String? = null
)

class DspPreferencesStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    companion object {
        private val KEY_DSP_STATE = stringPreferencesKey("dsp_state_v2")
        private val KEY_AUTO_DSP_OUTPUT = booleanPreferencesKey("auto_dsp_output_v1")
        private val KEY_RESUME_SNAPSHOT = stringPreferencesKey("resume_playback_v2")
        private val KEY_LAST_POSITION_MS = longPreferencesKey("last_position_ms_v2")
    }

    val dspStateFlow: Flow<DspState> = context.isaiDataStore.data.map { prefs ->
        val raw = prefs[KEY_DSP_STATE] ?: return@map DspState()
        runCatching { json.decodeFromString<DspState>(raw) }.getOrDefault(DspState())
    }

    val autoDspOutputFlow: Flow<Boolean> = context.isaiDataStore.data.map { prefs ->
        prefs[KEY_AUTO_DSP_OUTPUT] ?: true
    }

    suspend fun saveDspState(state: DspState) {
        val encoded = json.encodeToString(state)
        context.isaiDataStore.edit { prefs ->
            prefs[KEY_DSP_STATE] = encoded
        }
    }

    suspend fun setAutoDspOutput(enabled: Boolean) {
        context.isaiDataStore.edit { prefs ->
            prefs[KEY_AUTO_DSP_OUTPUT] = enabled
        }
    }

    suspend fun saveResumeSnapshot(
        song: Song,
        queue: List<Song>,
        positionMs: Long,
        playlistContext: PlayingPlaylistContext?
    ) {
        val snapshot = ResumePlaybackSnapshot(
            song = song,
            queue = queue.take(40),
            positionMs = positionMs.coerceAtLeast(0L),
            playingPlaylistId = playlistContext?.id,
            playingPlaylistName = playlistContext?.name
        )
        val encoded = json.encodeToString(snapshot)
        context.isaiDataStore.edit { prefs ->
            prefs[KEY_RESUME_SNAPSHOT] = encoded
            prefs[KEY_LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
        }
    }

    @Volatile
    private var lastSavedPosMs: Long = -1L

    suspend fun saveResumePosition(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        if (lastSavedPosMs >= 0L && kotlin.math.abs(clamped - lastSavedPosMs) < 1000L) {
            return
        }
        lastSavedPosMs = clamped
        context.isaiDataStore.edit { prefs ->
            prefs[KEY_LAST_POSITION_MS] = clamped
        }
    }

    suspend fun loadResumeSnapshot(): ResumePlaybackSnapshot? {
        val prefs = context.isaiDataStore.data.first()
        val raw = prefs[KEY_RESUME_SNAPSHOT] ?: return null
        val parsed = runCatching { json.decodeFromString<ResumePlaybackSnapshot>(raw) }.getOrNull()
            ?: return null
        val latestPos = prefs[KEY_LAST_POSITION_MS] ?: parsed.positionMs
        return parsed.copy(positionMs = latestPos)
    }
}
