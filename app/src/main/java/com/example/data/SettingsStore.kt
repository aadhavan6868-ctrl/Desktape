package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "zinetape_prefs")

class SettingsStore(private val context: Context) {

    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val OFFLINE_ONLY = booleanPreferencesKey("offline_only")
        val CROSSFADE_SEC = intPreferencesKey("crossfade_sec")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val BASS_BOOST = intPreferencesKey("bass_boost")
        val PIPED_INSTANCES = stringPreferencesKey("piped_instances")
        val SPOTIFY_CLIENT_ID = stringPreferencesKey("spotify_client_id")
        val SPOTIFY_ACCESS_TOKEN = stringPreferencesKey("spotify_access_token")
        val DRIVE_CLIENT_ID = stringPreferencesKey("drive_client_id")
        val DRIVE_FOLDER_NAME = stringPreferencesKey("drive_folder_name")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val ACTIVE_QUEUE = intPreferencesKey("active_queue")
        val LAST_TRACK_ID = stringPreferencesKey("last_track_id")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val VISUAL_MODE = stringPreferencesKey("visual_mode")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val bandsRaw = prefs[Keys.EQ_BANDS]
        val bands = bandsRaw?.split(",")?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == 5 } ?: listOf(0f, 0f, 0f, 0f, 0f)
        val instances = prefs[Keys.PIPED_INSTANCES]
            ?.lines()?.map { it.trim() }?.filter { it.startsWith("http") }
            ?.takeIf { it.isNotEmpty() } ?: DEFAULT_PIPED_INSTANCES

        AppSettings(
            darkMode = prefs[Keys.DARK_MODE] ?: false,
            offlineOnly = prefs[Keys.OFFLINE_ONLY] ?: false,
            crossfadeSeconds = prefs[Keys.CROSSFADE_SEC] ?: 3,
            playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f,
            eqPreset = runCatching { EqPreset.valueOf(prefs[Keys.EQ_PRESET] ?: "FLAT") }.getOrDefault(EqPreset.FLAT),
            eqBandsDb = bands,
            bassBoost = prefs[Keys.BASS_BOOST] ?: 0,
            pipedInstances = instances,
            spotifyClientId = prefs[Keys.SPOTIFY_CLIENT_ID] ?: "",
            spotifyAccessToken = prefs[Keys.SPOTIFY_ACCESS_TOKEN] ?: "",
            driveClientId = prefs[Keys.DRIVE_CLIENT_ID] ?: "",
            driveFolderName = (prefs[Keys.DRIVE_FOLDER_NAME] ?: "My Music").ifBlank { "My Music" },
            geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: "",
            activeQueueIndex = prefs[Keys.ACTIVE_QUEUE] ?: 0,
            lastTrackId = prefs[Keys.LAST_TRACK_ID],
            lastPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
            visualMode = runCatching { PlayerVisualMode.valueOf(prefs[Keys.VISUAL_MODE] ?: "ART") }.getOrDefault(PlayerVisualMode.ART)
        )
    }

    suspend fun setDarkMode(enabled: Boolean) = context.dataStore.edit { it[Keys.DARK_MODE] = enabled }
    suspend fun setOfflineOnly(enabled: Boolean) = context.dataStore.edit { it[Keys.OFFLINE_ONLY] = enabled }
    suspend fun setCrossfade(seconds: Int) = context.dataStore.edit { it[Keys.CROSSFADE_SEC] = seconds.coerceIn(0, 10) }
    suspend fun setPlaybackSpeed(speed: Float) = context.dataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f) }

    suspend fun setEq(preset: EqPreset, bandsDb: List<Float>, bassBoost: Int) {
        context.dataStore.edit {
            it[Keys.EQ_PRESET] = preset.name
            it[Keys.EQ_BANDS] = bandsDb.joinToString(",")
            it[Keys.BASS_BOOST] = bassBoost.coerceIn(0, 1000)
        }
    }

    suspend fun setPipedInstances(instances: List<String>) {
        context.dataStore.edit { it[Keys.PIPED_INSTANCES] = instances.joinToString("\n") }
    }

    suspend fun setSpotifyClientId(clientId: String) {
        context.dataStore.edit { it[Keys.SPOTIFY_CLIENT_ID] = clientId.trim() }
    }

    suspend fun setSpotifyAccessToken(token: String) {
        context.dataStore.edit { it[Keys.SPOTIFY_ACCESS_TOKEN] = token.trim() }
    }

    suspend fun setDriveConfig(clientId: String, folderName: String) {
        context.dataStore.edit {
            it[Keys.DRIVE_CLIENT_ID] = clientId.trim()
            it[Keys.DRIVE_FOLDER_NAME] = folderName.trim().ifBlank { "My Music" }
        }
    }

    suspend fun setGeminiApiKey(key: String) {
        context.dataStore.edit { it[Keys.GEMINI_API_KEY] = key.trim() }
    }

    suspend fun setActiveQueue(index: Int) {
        context.dataStore.edit { it[Keys.ACTIVE_QUEUE] = index.coerceIn(0, 2) }
    }

    suspend fun savePlaybackResume(trackId: String, positionMs: Long) {
        context.dataStore.edit {
            it[Keys.LAST_TRACK_ID] = trackId
            it[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
        }
    }

    suspend fun setVisualMode(mode: PlayerVisualMode) {
        context.dataStore.edit { it[Keys.VISUAL_MODE] = mode.name }
    }

    suspend fun restoreFromBackup(settings: AppSettings) {
        context.dataStore.edit {
            it[Keys.DARK_MODE] = settings.darkMode
            it[Keys.OFFLINE_ONLY] = settings.offlineOnly
            it[Keys.CROSSFADE_SEC] = settings.crossfadeSeconds
            it[Keys.PLAYBACK_SPEED] = settings.playbackSpeed
            it[Keys.EQ_PRESET] = settings.eqPreset.name
            it[Keys.EQ_BANDS] = settings.eqBandsDb.joinToString(",")
            it[Keys.BASS_BOOST] = settings.bassBoost
            it[Keys.PIPED_INSTANCES] = settings.pipedInstances.joinToString("\n")
            it[Keys.SPOTIFY_CLIENT_ID] = settings.spotifyClientId
            it[Keys.ACTIVE_QUEUE] = settings.activeQueueIndex
            it[Keys.VISUAL_MODE] = settings.visualMode.name
        }
    }
}
