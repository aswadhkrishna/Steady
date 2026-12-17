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
import com.steady.focus.feature.timetable.StudyScheduleSlot
import com.steady.focus.feature.tutor.data.AiProvider
import com.steady.focus.feature.tutor.data.ChatMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "steady_prefs")

@Serializable
enum class SoundBucket {
    CLEAN,
    EXPLICIT
}

@Serializable
enum class AppLockMode {
    QUIZ_PASSWORD,
    HARD_BLOCK
}

object DopamineRules {
    const val SECONDS_PER_POINT = 120          // 1 point = 2 minutes
    const val MAX_DAILY_POINTS = 30            // 30 points max/day
    const val MAX_DAILY_SCROLL_SECONDS = 3600  // 60 minutes (1 hour) hard cap/day
}

@Serializable
data class DopamineWallet(
    val dateKey: String = "",
    val pointsEarnedToday: Int = 0,
    val remainingScrollSeconds: Int = 0,
    val usedScrollSecondsToday: Int = 0,
    val quizzedVideoIdsToday: List<String> = emptyList()
) {
    fun normalizedForToday(today: String = LocalDate.now().toString()): DopamineWallet {
        return if (dateKey == today) this else DopamineWallet(dateKey = today)
    }

    val remainingMinutes: Int
        get() = remainingScrollSeconds / 60

    val usedMinutesToday: Int
        get() = usedScrollSecondsToday / 60

    val isDailyCapReached: Boolean
        get() = usedScrollSecondsToday >= DopamineRules.MAX_DAILY_SCROLL_SECONDS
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
    val whitelistedPlaylists: List<WhitelistedPlaylist> = emptyList(),
    val aiProvider: AiProvider = AiProvider.GEMINI,
    val aiApiKey: String = "",
    val aiModel: String = AiProvider.GEMINI.defaultModel,
    val breakGateEnabled: Boolean = true,
    val currentStudyTopic: String = "",
    val chatHistory: List<ChatMessage> = emptyList(),
    val appLockMode: AppLockMode = AppLockMode.QUIZ_PASSWORD,
    val alwaysGuardApps: Boolean = false,
    val unlockGraceMinutes: Int = 10,
    val temporaryUnlocks: Map<String, Long> = emptyMap(),
    val dopamineWalletEnabled: Boolean = true,
    val dopamineWallet: DopamineWallet = DopamineWallet(dateKey = LocalDate.now().toString()),
    val savedNotes: List<SavedStudyNote> = emptyList(),
    val timetableSlots: List<StudyScheduleSlot> = emptyList()
) {
    val isSessionActive: Boolean
        get() = sessionEndTimeMillis > System.currentTimeMillis()

    val isAiConfigured: Boolean
        get() = aiApiKey.isNotBlank()

    fun isTemporarilyUnlocked(packageName: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        return (temporaryUnlocks[packageName] ?: 0L) > nowMillis
    }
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
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val AI_API_KEY = stringPreferencesKey("ai_api_key")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val BREAK_GATE_ENABLED = booleanPreferencesKey("break_gate_enabled")
        val CURRENT_STUDY_TOPIC = stringPreferencesKey("current_study_topic")
        val CHAT_HISTORY_JSON = stringPreferencesKey("chat_history_json")
        val APP_LOCK_MODE = stringPreferencesKey("app_lock_mode")
        val ALWAYS_GUARD_APPS = booleanPreferencesKey("always_guard_apps")
        val UNLOCK_GRACE_MINUTES = intPreferencesKey("unlock_grace_minutes")
        val TEMPORARY_UNLOCKS_JSON = stringPreferencesKey("temporary_unlocks_json")
        val DOPAMINE_WALLET_ENABLED = booleanPreferencesKey("dopamine_wallet_enabled")
        val DOPAMINE_WALLET_JSON = stringPreferencesKey("dopamine_wallet_json")
        val SAVED_NOTES_JSON = stringPreferencesKey("saved_notes_json")
        val TIMETABLE_SLOTS_JSON = stringPreferencesKey("timetable_slots_json")
    }

    val stateFlow: Flow<SteadyState> = context.dataStore.data.map { prefs ->
        val clips = decodeList<SoundClip>(prefs[Keys.SOUND_CLIPS_JSON])
        val channels = decodeList<WhitelistedChannel>(prefs[Keys.WHITELISTED_CHANNELS_JSON])
        val playlists = decodeList<WhitelistedPlaylist>(prefs[Keys.WHITELISTED_PLAYLISTS_JSON])
        val providerName = prefs[Keys.AI_PROVIDER]
        val provider = AiProvider.entries.firstOrNull { it.name == providerName } ?: AiProvider.GEMINI
        val savedModel = prefs[Keys.AI_MODEL]?.takeIf { it.isNotBlank() } ?: provider.defaultModel
        val chatMessages = decodeList<ChatMessage>(prefs[Keys.CHAT_HISTORY_JSON])
        val lockModeName = prefs[Keys.APP_LOCK_MODE]
        val lockMode = AppLockMode.entries.firstOrNull { it.name == lockModeName } ?: AppLockMode.QUIZ_PASSWORD
        val unlocks = decodeMap(prefs[Keys.TEMPORARY_UNLOCKS_JSON])
        val today = LocalDate.now().toString()
        val wallet = decodeWallet(prefs[Keys.DOPAMINE_WALLET_JSON], today)
        val notes = decodeList<SavedStudyNote>(prefs[Keys.SAVED_NOTES_JSON])
            .sortedByDescending { it.createdAtMillis }
        val timetableSlots = decodeList<StudyScheduleSlot>(prefs[Keys.TIMETABLE_SLOTS_JSON])

        SteadyState(
            blockedPackages = prefs[Keys.BLOCKED_PACKAGES] ?: emptySet(),
            strictModeEnabled = prefs[Keys.STRICT_MODE] ?: false,
            sessionEndTimeMillis = prefs[Keys.SESSION_END_MILLIS] ?: 0L,
            selectedDurationMinutes = prefs[Keys.SELECTED_DURATION_MIN] ?: 25,
            soundClips = clips,
            whitelistedChannels = channels,
            whitelistedPlaylists = playlists,
            aiProvider = provider,
            aiApiKey = prefs[Keys.AI_API_KEY].orEmpty(),
            aiModel = savedModel,
            breakGateEnabled = prefs[Keys.BREAK_GATE_ENABLED] ?: true,
            currentStudyTopic = prefs[Keys.CURRENT_STUDY_TOPIC].orEmpty(),
            chatHistory = chatMessages,
            appLockMode = lockMode,
            alwaysGuardApps = prefs[Keys.ALWAYS_GUARD_APPS] ?: false,
            unlockGraceMinutes = (prefs[Keys.UNLOCK_GRACE_MINUTES] ?: 10).coerceIn(1, 60),
            temporaryUnlocks = unlocks,
            dopamineWalletEnabled = prefs[Keys.DOPAMINE_WALLET_ENABLED] ?: true,
            dopamineWallet = wallet,
            savedNotes = notes,
            timetableSlots = timetableSlots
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

    suspend fun setAiConfig(provider: AiProvider, apiKey: String, model: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AI_PROVIDER] = provider.name
            prefs[Keys.AI_API_KEY] = apiKey.trim()
            prefs[Keys.AI_MODEL] = model.trim().ifEmpty { provider.defaultModel }
            if (Keys.BREAK_GATE_ENABLED !in prefs && apiKey.isNotBlank()) {
                prefs[Keys.BREAK_GATE_ENABLED] = true
            }
        }
    }

    suspend fun setBreakGateEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BREAK_GATE_ENABLED] = enabled
        }
    }

    suspend fun setCurrentStudyTopic(topic: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CURRENT_STUDY_TOPIC] = topic.trim()
        }
    }

    suspend fun appendChatMessages(vararg messages: ChatMessage) {
        if (messages.isEmpty()) return
        context.dataStore.edit { prefs ->
            val existing = decodeList<ChatMessage>(prefs[Keys.CHAT_HISTORY_JSON])
            val updated = (existing + messages).takeLast(60)
            prefs[Keys.CHAT_HISTORY_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun clearChatHistory() {
        context.dataStore.edit { prefs ->
            prefs[Keys.CHAT_HISTORY_JSON] = "[]"
        }
    }

    suspend fun setAppLockMode(mode: AppLockMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.APP_LOCK_MODE] = mode.name
        }
    }

    suspend fun setAlwaysGuardApps(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ALWAYS_GUARD_APPS] = enabled
        }
    }

    suspend fun setUnlockGraceMinutes(minutes: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.UNLOCK_GRACE_MINUTES] = minutes.coerceIn(1, 60)
        }
    }

    suspend fun grantTemporaryUnlock(packageName: String, durationMinutes: Int) {
        val now = System.currentTimeMillis()
        val expiry = now + durationMinutes.coerceAtLeast(1) * 60_000L
        context.dataStore.edit { prefs ->
            val current = decodeMap(prefs[Keys.TEMPORARY_UNLOCKS_JSON])
                .filterValues { it > now }
                .toMutableMap()
            current[packageName] = expiry
            prefs[Keys.TEMPORARY_UNLOCKS_JSON] = json.encodeToString(current)
        }
    }

    suspend fun clearExpiredUnlocks(nowMillis: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            val current = decodeMap(prefs[Keys.TEMPORARY_UNLOCKS_JSON])
            val active = current.filterValues { it > nowMillis }
            if (active.size != current.size) {
                prefs[Keys.TEMPORARY_UNLOCKS_JSON] = json.encodeToString(active)
            }
        }
    }

    suspend fun isTemporarilyUnlocked(packageName: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.dataStore.data.first()
        val map = decodeMap(prefs[Keys.TEMPORARY_UNLOCKS_JSON])
        return (map[packageName] ?: 0L) > nowMillis
    }

    suspend fun revokeTemporaryUnlock(packageName: String) {
        context.dataStore.edit { prefs ->
            val current = decodeMap(prefs[Keys.TEMPORARY_UNLOCKS_JSON]).toMutableMap()
            if (current.remove(packageName) != null) {
                prefs[Keys.TEMPORARY_UNLOCKS_JSON] = json.encodeToString(current)
            }
        }
    }

    suspend fun setDopamineWalletEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DOPAMINE_WALLET_ENABLED] = enabled
        }
    }

    suspend fun markVideoQuizzedToday(videoId: String) {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return
        val today = LocalDate.now().toString()
        context.dataStore.edit { prefs ->
            val current = decodeWallet(prefs[Keys.DOPAMINE_WALLET_JSON], today)
            if (cleanId !in current.quizzedVideoIdsToday) {
                val updated = current.copy(
                    quizzedVideoIdsToday = current.quizzedVideoIdsToday + cleanId
                )
                prefs[Keys.DOPAMINE_WALLET_JSON] = json.encodeToString(updated)
            }
        }
    }

    suspend fun awardStudyPoints(pointsToAdd: Int): DopamineWallet {
        if (pointsToAdd <= 0) {
            return stateFlow.first().dopamineWallet
        }
        val today = LocalDate.now().toString()
        var resultWallet = DopamineWallet(dateKey = today)
        context.dataStore.edit { prefs ->
            val current = decodeWallet(prefs[Keys.DOPAMINE_WALLET_JSON], today)
            val headRoomPoints = (DopamineRules.MAX_DAILY_POINTS - current.pointsEarnedToday).coerceAtLeast(0)
            val actualPointsAdded = pointsToAdd.coerceAtMost(headRoomPoints)
            val maxRemainingAllowed = (DopamineRules.MAX_DAILY_SCROLL_SECONDS - current.usedScrollSecondsToday)
                .coerceAtLeast(0)
            val addedSeconds = actualPointsAdded * DopamineRules.SECONDS_PER_POINT
            val newRemaining = (current.remainingScrollSeconds + addedSeconds)
                .coerceIn(0, maxRemainingAllowed)
            val updated = current.copy(
                dateKey = today,
                pointsEarnedToday = current.pointsEarnedToday + actualPointsAdded,
                remainingScrollSeconds = newRemaining
            )
            prefs[Keys.DOPAMINE_WALLET_JSON] = json.encodeToString(updated)
            resultWallet = updated
        }
        return resultWallet
    }

    suspend fun consumeScrollSeconds(seconds: Int): DopamineWallet {
        val today = LocalDate.now().toString()
        if (seconds <= 0) {
            return decodeWallet(context.dataStore.data.first()[Keys.DOPAMINE_WALLET_JSON], today)
        }
        var resultWallet = DopamineWallet(dateKey = today)
        context.dataStore.edit { prefs ->
            val current = decodeWallet(prefs[Keys.DOPAMINE_WALLET_JSON], today)
            val consumed = seconds.coerceAtMost(current.remainingScrollSeconds).coerceAtLeast(0)
            val newRemaining = (current.remainingScrollSeconds - consumed).coerceAtLeast(0)
            val newUsed = (current.usedScrollSecondsToday + consumed)
                .coerceAtMost(DopamineRules.MAX_DAILY_SCROLL_SECONDS)
            val updated = current.copy(
                dateKey = today,
                remainingScrollSeconds = newRemaining,
                usedScrollSecondsToday = newUsed
            )
            prefs[Keys.DOPAMINE_WALLET_JSON] = json.encodeToString(updated)
            resultWallet = updated
        }
        return resultWallet
    }

    suspend fun saveStudyNote(note: SavedStudyNote) {
        context.dataStore.edit { prefs ->
            val existing = decodeList<SavedStudyNote>(prefs[Keys.SAVED_NOTES_JSON])
            val updated = (listOf(note) + existing.filterNot { it.id == note.id })
                .sortedByDescending { it.createdAtMillis }
            prefs[Keys.SAVED_NOTES_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun deleteStudyNote(noteId: String) {
        context.dataStore.edit { prefs ->
            val existing = decodeList<SavedStudyNote>(prefs[Keys.SAVED_NOTES_JSON])
            prefs[Keys.SAVED_NOTES_JSON] = json.encodeToString(existing.filterNot { it.id == noteId })
        }
    }

    suspend fun getTimetableSlots(): List<StudyScheduleSlot> {
        val prefs = context.dataStore.data.first()
        return decodeList(prefs[Keys.TIMETABLE_SLOTS_JSON])
    }

    suspend fun saveTimetableSlots(slots: List<StudyScheduleSlot>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TIMETABLE_SLOTS_JSON] = json.encodeToString(slots)
        }
    }

    suspend fun upsertTimetableSlot(slot: StudyScheduleSlot): List<StudyScheduleSlot> {
        var result: List<StudyScheduleSlot> = emptyList()
        context.dataStore.edit { prefs ->
            val existing = decodeList<StudyScheduleSlot>(prefs[Keys.TIMETABLE_SLOTS_JSON])
            val index = existing.indexOfFirst { it.id == slot.id }
            val updated = if (index >= 0) {
                existing.toMutableList().apply { this[index] = slot }
            } else {
                existing + slot
            }
            prefs[Keys.TIMETABLE_SLOTS_JSON] = json.encodeToString(updated)
            result = updated
        }
        return result
    }

    suspend fun deleteTimetableSlot(slotId: String): List<StudyScheduleSlot> {
        var result: List<StudyScheduleSlot> = emptyList()
        context.dataStore.edit { prefs ->
            val existing = decodeList<StudyScheduleSlot>(prefs[Keys.TIMETABLE_SLOTS_JSON])
            val updated = existing.filterNot { it.id == slotId }
            prefs[Keys.TIMETABLE_SLOTS_JSON] = json.encodeToString(updated)
            result = updated
        }
        return result
    }

    suspend fun toggleTimetableSlotEnabled(slotId: String, enabled: Boolean): List<StudyScheduleSlot> {
        var result: List<StudyScheduleSlot> = emptyList()
        context.dataStore.edit { prefs ->
            val existing = decodeList<StudyScheduleSlot>(prefs[Keys.TIMETABLE_SLOTS_JSON])
            val updated = existing.map { slot ->
                if (slot.id == slotId) slot.copy(enabled = enabled) else slot
            }
            prefs[Keys.TIMETABLE_SLOTS_JSON] = json.encodeToString(updated)
            result = updated
        }
        return result
    }

    private fun decodeWallet(raw: String?, today: String): DopamineWallet {
        if (raw.isNullOrBlank()) return DopamineWallet(dateKey = today)
        val decoded = runCatching { json.decodeFromString<DopamineWallet>(raw) }
            .getOrDefault(DopamineWallet(dateKey = today))
        return decoded.normalizedForToday(today)
    }

    private fun decodeMap(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, Long>>(raw) }
            .getOrDefault(emptyMap())
    }

    private inline fun <reified T> decodeList(raw: String?): List<T> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<T>>(raw) }
            .getOrDefault(emptyList())
    }
}
