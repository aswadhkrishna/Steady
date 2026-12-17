package com.steady.focus.feature.vault

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.steady.focus.core.audio.MemeSoundManager
import com.steady.focus.core.data.AppLockMode
import com.steady.focus.core.data.DopamineWallet
import com.steady.focus.core.data.SoundBucket
import com.steady.focus.core.data.SoundClip
import com.steady.focus.core.data.SteadyPreferences
import com.steady.focus.core.data.WhitelistedChannel
import com.steady.focus.core.data.WhitelistedPlaylist
import com.steady.focus.feature.blocker.AppMonitorService
import com.steady.focus.feature.blocker.PermissionStatus
import com.steady.focus.feature.blocker.PermissionUtils
import com.steady.focus.feature.study.StudyTubeRepository
import com.steady.focus.feature.timetable.NextSchedulePreview
import com.steady.focus.feature.timetable.StudyAlarmScheduler
import com.steady.focus.feature.timetable.StudyScheduleSlot
import com.steady.focus.feature.timetable.TimetableSortHelper
import com.steady.focus.feature.tutor.data.AiProvider
import com.steady.focus.feature.tutor.data.ByokLlmClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InstalledAppInfo(
    val packageName: String,
    val label: String
)

data class VaultUiState(
    val blockedPackages: Set<String> = emptySet(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = false,
    val strictModeEnabled: Boolean = false,
    val appLockMode: AppLockMode = AppLockMode.QUIZ_PASSWORD,
    val alwaysGuardApps: Boolean = false,
    val unlockGraceMinutes: Int = 10,
    val soundClips: List<SoundClip> = emptyList(),
    val whitelistedChannels: List<WhitelistedChannel> = emptyList(),
    val whitelistedPlaylists: List<WhitelistedPlaylist> = emptyList(),
    val isResolvingStudySource: Boolean = false,
    val headphonesConnected: Boolean = false,
    val playingClipId: String? = null,
    val permissions: PermissionStatus = PermissionStatus(),
    val statusMessage: String? = null,
    val aiProvider: AiProvider = AiProvider.GEMINI,
    val aiApiKeyInput: String = "",
    val aiModelInput: String = AiProvider.GEMINI.defaultModel,
    val breakGateEnabled: Boolean = true,
    val isTestingAiKey: Boolean = false,
    val aiKeyStatusText: String? = null,
    val aiKeyStatusSuccess: Boolean = false,
    val dopamineWalletEnabled: Boolean = true,
    val dopamineWallet: DopamineWallet = DopamineWallet(),
    val timetableSlots: List<StudyScheduleSlot> = emptyList(),
    val nextSchedulePreview: NextSchedulePreview? = null
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val preferences = SteadyPreferences(context)
    private val soundManager = MemeSoundManager(context)

    private val _uiState = MutableStateFlow(
        VaultUiState(
            headphonesConnected = soundManager.areHeadphonesConnected(),
            permissions = PermissionUtils.checkAll(context)
        )
    )
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    private var aiFieldsHydrated = false

    init {
        viewModelScope.launch {
            preferences.stateFlow.collect { state ->
                _uiState.update { current ->
                    val base = current.copy(
                        blockedPackages = state.blockedPackages,
                        strictModeEnabled = state.strictModeEnabled,
                        appLockMode = state.appLockMode,
                        alwaysGuardApps = state.alwaysGuardApps,
                        unlockGraceMinutes = state.unlockGraceMinutes,
                        soundClips = state.soundClips,
                        whitelistedChannels = state.whitelistedChannels,
                        whitelistedPlaylists = state.whitelistedPlaylists,
                        breakGateEnabled = state.breakGateEnabled,
                        dopamineWalletEnabled = state.dopamineWalletEnabled,
                        dopamineWallet = state.dopamineWallet,
                        timetableSlots = state.timetableSlots,
                        nextSchedulePreview = TimetableSortHelper.findNextUpcoming(state.timetableSlots)
                    )
                    if (!aiFieldsHydrated) {
                        aiFieldsHydrated = true
                        base.copy(
                            aiProvider = state.aiProvider,
                            aiApiKeyInput = state.aiApiKey,
                            aiModelInput = state.aiModel
                        )
                    } else {
                        base
                    }
                }
            }
        }
        loadInstalledApps()
    }

    fun refreshDeviceState() {
        _uiState.update {
            it.copy(
                permissions = PermissionUtils.checkAll(context),
                headphonesConnected = soundManager.areHeadphonesConnected(),
                nextSchedulePreview = TimetableSortHelper.findNextUpcoming(it.timetableSlots)
            )
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingApps = true) }
            val apps = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                pm.queryIntentActivities(launcherIntent, 0)
                    .mapNotNull { resolveInfo ->
                        val pkg = resolveInfo.activityInfo?.packageName ?: return@mapNotNull null
                        if (pkg == context.packageName) return@mapNotNull null
                        val label = resolveInfo.loadLabel(pm).toString()
                        InstalledAppInfo(packageName = pkg, label = label)
                    }
                    .distinctBy { it.packageName }
                    .sortedBy { it.label.lowercase() }
            }
            _uiState.update { it.copy(installedApps = apps, isLoadingApps = false) }
        }
    }

    fun toggleBlockedPackage(packageName: String) {
        viewModelScope.launch {
            preferences.toggleBlockedPackage(packageName)
        }
    }

    fun setStrictMode(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setStrictMode(enabled)
        }
    }

    fun setAppLockMode(mode: AppLockMode) {
        viewModelScope.launch {
            preferences.setAppLockMode(mode)
        }
    }

    fun setAlwaysGuardApps(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAlwaysGuardApps(enabled)
            if (enabled) {
                AppMonitorService.start(context)
            } else if (!preferences.stateFlow.first().isSessionActive) {
                AppMonitorService.stop(context)
            }
        }
    }

    fun setUnlockGraceMinutes(minutes: Int) {
        viewModelScope.launch {
            preferences.setUnlockGraceMinutes(minutes)
        }
    }

    fun setDopamineWalletEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setDopamineWalletEnabled(enabled)
        }
    }

    fun importAudioClip(uri: Uri, bucket: SoundBucket) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = soundManager.importClip(uri, bucket)
            result.onSuccess { clip ->
                preferences.addSoundClip(clip)
                _uiState.update {
                    it.copy(statusMessage = "Added ${clip.displayName} to ${bucket.name.lowercase()} pack.")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusMessage = err.message ?: "Failed to import audio clip.")
                }
            }
        }
    }

    fun togglePreviewClip(clip: SoundClip) {
        if (_uiState.value.playingClipId == clip.id) {
            soundManager.stop()
            _uiState.update { it.copy(playingClipId = null) }
            return
        }

        if (clip.bucket == SoundBucket.EXPLICIT && !soundManager.areHeadphonesConnected()) {
            _uiState.update {
                it.copy(statusMessage = "Connect headphones to preview Explicit clips.")
            }
            return
        }

        _uiState.update { it.copy(playingClipId = clip.id) }
        soundManager.playPreview(clip) {
            _uiState.update { state ->
                if (state.playingClipId == clip.id) state.copy(playingClipId = null) else state
            }
        }
    }

    fun deleteClip(clip: SoundClip) {
        if (_uiState.value.playingClipId == clip.id) {
            soundManager.stop()
            _uiState.update { it.copy(playingClipId = null) }
        }
        viewModelScope.launch(Dispatchers.IO) {
            soundManager.deleteClip(clip)
            preferences.removeSoundClip(clip.id)
        }
    }

    fun addWhitelistedChannel(input: String, onSuccess: () -> Unit = {}) {
        if (input.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingStudySource = true, statusMessage = null) }
            StudyTubeRepository.resolveChannel(input)
                .onSuccess { channel ->
                    preferences.addWhitelistedChannel(channel)
                    _uiState.update {
                        it.copy(
                            isResolvingStudySource = false,
                            statusMessage = "Whitelisted channel: ${channel.name}"
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isResolvingStudySource = false,
                            statusMessage = err.message ?: "Failed to resolve channel."
                        )
                    }
                }
        }
    }

    fun removeWhitelistedChannel(channelId: String) {
        viewModelScope.launch {
            preferences.removeWhitelistedChannel(channelId)
        }
    }

    fun addWhitelistedPlaylist(url: String, subject: String, onSuccess: () -> Unit = {}) {
        if (url.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingStudySource = true, statusMessage = null) }
            StudyTubeRepository.resolvePlaylist(url, subject)
                .onSuccess { playlist ->
                    preferences.addWhitelistedPlaylist(playlist)
                    _uiState.update {
                        it.copy(
                            isResolvingStudySource = false,
                            statusMessage = "Whitelisted playlist: ${playlist.title}"
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isResolvingStudySource = false,
                            statusMessage = err.message ?: "Failed to resolve playlist."
                        )
                    }
                }
        }
    }

    fun removeWhitelistedPlaylist(playlistId: String) {
        viewModelScope.launch {
            preferences.removeWhitelistedPlaylist(playlistId)
        }
    }

    fun selectAiProvider(provider: AiProvider) {
        _uiState.update {
            it.copy(
                aiProvider = provider,
                aiModelInput = provider.defaultModel,
                aiKeyStatusText = null
            )
        }
    }

    fun updateAiApiKeyInput(key: String) {
        _uiState.update { it.copy(aiApiKeyInput = key, aiKeyStatusText = null) }
    }

    fun updateAiModelInput(model: String) {
        _uiState.update { it.copy(aiModelInput = model) }
    }

    fun setBreakGateEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setBreakGateEnabled(enabled)
        }
    }

    fun saveAndTestAiKey() {
        val current = _uiState.value
        val provider = current.aiProvider
        val key = current.aiApiKeyInput.trim()
        val model = current.aiModelInput.trim().ifEmpty { provider.defaultModel }

        if (key.isEmpty()) {
            _uiState.update {
                it.copy(
                    aiKeyStatusText = "Enter an API key first",
                    aiKeyStatusSuccess = false
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTestingAiKey = true,
                    aiKeyStatusText = "Testing ${provider.displayName}...",
                    aiKeyStatusSuccess = false
                )
            }
            preferences.setAiConfig(provider, key, model)
            ByokLlmClient.testKey(provider, key, model)
                .onSuccess { latencyMs ->
                    _uiState.update {
                        it.copy(
                            isTestingAiKey = false,
                            aiModelInput = model,
                            aiKeyStatusText = "Connected · ${latencyMs} ms",
                            aiKeyStatusSuccess = true
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isTestingAiKey = false,
                            aiKeyStatusText = err.message ?: "Key validation failed",
                            aiKeyStatusSuccess = false
                        )
                    }
                }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun upsertTimetableSlot(slot: StudyScheduleSlot) {
        viewModelScope.launch {
            val updated = preferences.upsertTimetableSlot(slot)
            StudyAlarmScheduler.syncAll(context, updated)
        }
    }

    fun deleteTimetableSlot(slot: StudyScheduleSlot) {
        viewModelScope.launch {
            StudyAlarmScheduler.cancelSlot(context, slot)
            preferences.deleteTimetableSlot(slot.id)
        }
    }

    fun toggleTimetableSlot(slot: StudyScheduleSlot, enabled: Boolean) {
        viewModelScope.launch {
            val updated = preferences.toggleTimetableSlotEnabled(slot.id, enabled)
            StudyAlarmScheduler.syncAll(context, updated)
        }
    }

    fun addSampleTimetablePlan() {
        viewModelScope.launch {
            val sample = StudyScheduleSlot.sampleEveningPlan()
            preferences.saveTimetableSlots(sample)
            StudyAlarmScheduler.syncAll(context, sample)
            _uiState.update { it.copy(statusMessage = "Added 3 Hard→Easy study alarms.") }
        }
    }

    fun syncTimetableAlarms() {
        viewModelScope.launch {
            val slots = preferences.getTimetableSlots()
            StudyAlarmScheduler.syncAll(context, slots)
            val activeCount = slots.count { it.enabled }
            _uiState.update {
                it.copy(statusMessage = "Synced $activeCount active study alarm${if (activeCount == 1) "" else "s"}.")
            }
        }
    }

    override fun onCleared() {
        soundManager.stop()
        super.onCleared()
    }
}
