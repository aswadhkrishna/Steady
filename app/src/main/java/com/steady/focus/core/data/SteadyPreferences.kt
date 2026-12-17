package com.steady.focus.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "steady_prefs")

@Serializable
enum class SoundBucket {
    CLEAN,
    EXPLICIT
}

@Serializable
data class SoundClip(
    val id: String,
    val displayName: String,
    val filePath: String,
    val bucket: SoundBucket,
    val addedAtMillis: Long
)

data class SteadyState(
    val blockedPackages: Set<String> = emptySet(),
    val strictModeEnabled: Boolean = false,
    val sessionEndTimeMillis: Long = 0L,
    val selectedDurationMinutes: Int = 25,
    val soundClips: List<SoundClip> = emptyList(),
    val whitelistedChannels: List<WhitelistedChannel> = emptyList(),
    val whitelistedPlaylists: List<WhitelistedPlaylist> = emptyList()
) {
    val isSessionActive: Boolean
        get() = sessionEndTimeMillis > System.currentTimeMillis()
}

class SteadyPreferences(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val BLOCKED_PACKAGES = stringSetPreferencesKey("blocked_packages")
        val STRICT_MODE = booleanPreferencesKey("strict_mode_enabled")
        val SESSION_END_MILLIS = longPreferencesKey("session_end_millis")
        val SELECTED_DURATION_MIN = intPreferencesKey("selected_duration_minutes")
        val SOUND_CLIPS_JSON = stringPreferencesKey("sound_clips_json")
        val WHITELISTED_CHANNELS_JSON = stringPreferencesKey("whitelisted_channels_json")
        val WHITELISTED_PLAYLISTS_JSON = stringPreferencesKey("whitelisted_playlists_json")
    }

    val stateFlow: Flow<SteadyState> = context.dataStore.data.map { prefs ->
        val clips = decodeList<SoundClip>(prefs[Keys.SOUND_CLIPS_JSON])
        val channels = decodeList<WhitelistedChannel>(prefs[Keys.WHITELISTED_CHANNELS_JSON])
        val playlists = decodeList<WhitelistedPlaylist>(prefs[Keys.WHITELISTED_PLAYLISTS_JSON])

        SteadyState(
            blockedPackages = prefs[Keys.BLOCKED_PACKAGES] ?: emptySet(),
            strictModeEnabled = prefs[Keys.STRICT_MODE] ?: false,
            sessionEndTimeMillis = prefs[Keys.SESSION_END_MILLIS] ?: 0L,
            selectedDurationMinutes = prefs[Keys.SELECTED_DURATION_MIN] ?: 25,
            soundClips = clips,
            whitelistedChannels = channels,
            whitelistedPlaylists = playlists
        )
    }

    suspend fun setBlockedPackages(packages: Set<String>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BLOCKED_PACKAGES] = packages
        }
    }

    suspend fun toggleBlockedPackage(packageName: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.BLOCKED_PACKAGES] ?: emptySet()
            prefs[Keys.BLOCKED_PACKAGES] = if (packageName in current) {
                current - packageName
            } else {
                current + packageName
            }
        }
    }

    suspend fun setStrictMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.STRICT_MODE] = enabled
        }
    }

    suspend fun setSelectedDurationMinutes(minutes: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SELECTED_DURATION_MIN] = minutes
        }
    }

    suspend fun startSession(endTimeMillis: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SESSION_END_MILLIS] = endTimeMillis
        }
    }

    suspend fun stopSession() {
        context.dataStore.edit { prefs ->
            prefs[Keys.SESSION_END_MILLIS] = 0L
        }
    }

    suspend fun addSoundClip(clip: SoundClip) {
        context.dataStore.edit { prefs ->
            val existing = decodeList<SoundClip>(prefs[Keys.SOUND_CLIPS_JSON])
            prefs[Keys.SOUND_CLIPS_JSON] = json.encodeToString(existing + clip)
        }
    }

    suspend fun removeSoundClip(clipId: String) {
        context.dataStore.edit { prefs ->
            val existing = decodeList<SoundClip>(prefs[Keys.SOUND_CLIPS_JSON])
            prefs[Keys.SOUND_CLIPS_JSON] = json.encodeToString(existing.filterNot { it.id == clipId })
        }
    }

    suspend fun addWhitelistedChannel(channel: WhitelistedChannel) {
        context.dataStore.edit { prefs ->
            val existing = decodeList<WhitelistedChannel>(prefs[Keys.WHITELISTED_CHANNELS_JSON])
            val updated = existing.filterNot { it.id == channel.id } + channel
            prefs[Keys.WHITELISTED_CHANNELS_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun removeWhitelistedChannel(channelId: String) {
        context.dataStore.edit { prefs ->
            val existing = decodeList<WhitelistedChannel>(prefs[Keys.WHITELISTED_CHANNELS_JSON])
            prefs[Keys.WHITELISTED_CHANNELS_JSON] = json.encodeToString(existing.filterNot { it.id == channelId })
        }
    }

    suspend fun addWhitelistedPlaylist(playlist: WhitelistedPlaylist) {
        context.dataStore.edit { prefs ->
            val existing = decodeList<WhitelistedPlaylist>(prefs[Keys.WHITELISTED_PLAYLISTS_JSON])
            val updated = existing.filterNot { it.id == playlist.id } + playlist
            prefs[Keys.WHITELISTED_PLAYLISTS_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun removeWhitelistedPlaylist(playlistId: String) {
        context.dataStore.edit { prefs ->
            val existing = decodeList<WhitelistedPlaylist>(prefs[Keys.WHITELISTED_PLAYLISTS_JSON])
            prefs[Keys.WHITELISTED_PLAYLISTS_JSON] = json.encodeToString(existing.filterNot { it.id == playlistId })
        }
    }

    private inline fun <reified T> decodeList(raw: String?): List<T> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<T>>(raw) }
            .getOrDefault(emptyList())
    }
}
