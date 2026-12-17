package com.steady.focus.feature.focus

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.steady.focus.core.data.DopamineWallet
import com.steady.focus.core.data.SteadyPreferences
import com.steady.focus.feature.blocker.AppMonitorService
import com.steady.focus.feature.blocker.PermissionStatus
import com.steady.focus.feature.blocker.PermissionUtils
import com.steady.focus.feature.tutor.ui.BreakGateQuizActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class FocusUiState(
    val selectedMinutes: Int = 25,
    val isSessionActive: Boolean = false,
    val remainingSeconds: Long = 25 * 60L,
    val blockedAppCount: Int = 0,
    val strictModeEnabled: Boolean = false,
    val currentStudyTopic: String = "",
    val permissions: PermissionStatus = PermissionStatus(),
    val showStrictConfirmDialog: Boolean = false,
    val dopamineWalletEnabled: Boolean = true,
    val dopamineWallet: DopamineWallet = DopamineWallet()
)

class FocusViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val preferences = SteadyPreferences(context)

    private val _uiState = MutableStateFlow(
        FocusUiState(permissions = PermissionUtils.checkAll(context))
    )
    val uiState: StateFlow<FocusUiState> = _uiState.asStateFlow()

    private var sessionEndMillis: Long = 0L
    private var breakGateEnabled: Boolean = true
    private var aiConfigured: Boolean = false
    private var alwaysGuardApps: Boolean = false

    init {
        viewModelScope.launch {
            preferences.stateFlow.collect { state ->
                sessionEndMillis = state.sessionEndTimeMillis
                breakGateEnabled = state.breakGateEnabled
                aiConfigured = state.isAiConfigured
                alwaysGuardApps = state.alwaysGuardApps
                val now = System.currentTimeMillis()
                val active = sessionEndMillis > now
                val remaining = if (active) {
                    ((sessionEndMillis - now) / 1000L).coerceAtLeast(0L)
                } else {
                    state.selectedDurationMinutes * 60L
                }

                _uiState.update {
                    it.copy(
                        selectedMinutes = state.selectedDurationMinutes,
                        isSessionActive = active,
                        remainingSeconds = remaining,
                        blockedAppCount = state.blockedPackages.size,
                        strictModeEnabled = state.strictModeEnabled,
                        currentStudyTopic = state.currentStudyTopic,
                        dopamineWalletEnabled = state.dopamineWalletEnabled,
                        dopamineWallet = state.dopamineWallet
                    )
                }
            }
        }

        viewModelScope.launch {
            while (isActive) {
                val end = sessionEndMillis
                if (end > 0L) {
                    val now = System.currentTimeMillis()
                    if (now >= end) {
                        preferences.stopSession()
                        if (!alwaysGuardApps) {
                            AppMonitorService.stop(context)
                        }
                        if (breakGateEnabled && aiConfigured) {
                            BreakGateQuizActivity.launchIfNeeded(context, end)
                        }
                    } else {
                        val remaining = ((end - now) / 1000L).coerceAtLeast(0L)
                        _uiState.update {
                            it.copy(isSessionActive = true, remainingSeconds = remaining)
                        }
                    }
                }
                delay(1000L)
            }
        }
    }

    fun refreshPermissions() {
        _uiState.update { it.copy(permissions = PermissionUtils.checkAll(context)) }
    }

    fun selectDuration(minutes: Int) {
        if (_uiState.value.isSessionActive) return
        viewModelScope.launch {
            preferences.setSelectedDurationMinutes(minutes)
        }
    }

    fun updateStudyTopic(topic: String) {
        _uiState.update { it.copy(currentStudyTopic = topic) }
        viewModelScope.launch {
            preferences.setCurrentStudyTopic(topic)
        }
    }

    fun startSession() {
        val durationMin = _uiState.value.selectedMinutes
        val endTime = System.currentTimeMillis() + durationMin * 60_000L
        viewModelScope.launch {
            preferences.startSession(endTime)
            AppMonitorService.start(context)
        }
    }

    fun requestStopSession() {
        if (_uiState.value.strictModeEnabled) {
            _uiState.update { it.copy(showStrictConfirmDialog = true) }
        } else {
            stopSessionNow()
        }
    }

    fun dismissStrictDialog() {
        _uiState.update { it.copy(showStrictConfirmDialog = false) }
    }

    fun confirmStrictStop() {
        _uiState.update { it.copy(showStrictConfirmDialog = false) }
        stopSessionNow()
    }

    private fun stopSessionNow() {
        viewModelScope.launch {
            preferences.stopSession()
            if (!alwaysGuardApps) {
                AppMonitorService.stop(context)
            }
        }
    }
}
