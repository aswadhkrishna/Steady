package com.steady.focus.feature.tutor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.steady.focus.core.audio.MemeSoundManager
import com.steady.focus.core.data.SoundBucket
import com.steady.focus.core.data.SteadyPreferences
import com.steady.focus.feature.blocker.AppMonitorService
import com.steady.focus.feature.tutor.data.ByokLlmClient
import com.steady.focus.feature.tutor.data.QuizQuestion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface QuizStage {
    data object TopicCheckIn : QuizStage
    data object Loading : QuizStage
    data object Questioning : QuizStage
    data object Summary : QuizStage
    data class Fallback(val message: String, val missingKey: Boolean) : QuizStage
}

data class QuizUiState(
    val stage: QuizStage = QuizStage.TopicCheckIn,
    val topicInput: String = "",
    val activeTopic: String = "",
    val questions: List<QuizQuestion> = emptyList(),
    val currentIndex: Int = 0,
    val selectedOptionIndex: Int? = null,
    val correctCount: Int = 0,
    val lastPlayedBucket: SoundBucket? = null,
    val headphonesConnected: Boolean = false,
    val isManualMode: Boolean = false
) {
    val currentQuestion: QuizQuestion?
        get() = questions.getOrNull(currentIndex)

    val passed: Boolean
        get() = correctCount >= 2
}

class QuizViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val preferences = SteadyPreferences(context)
    private val soundManager = MemeSoundManager(context)

    private val _uiState = MutableStateFlow(
        QuizUiState(headphonesConnected = soundManager.areHeadphonesConnected())
    )
    val uiState: StateFlow<QuizUiState> = _uiState.asStateFlow()

    private var initialized = false

    fun initialize(manualMode: Boolean) {
        if (initialized) return
        initialized = true
        viewModelScope.launch {
            val state = preferences.stateFlow.first()
            _uiState.update {
                it.copy(
                    isManualMode = manualMode,
                    topicInput = state.currentStudyTopic,
                    headphonesConnected = soundManager.areHeadphonesConnected()
                )
            }
            if (!state.isAiConfigured) {
                _uiState.update {
                    it.copy(
                        stage = QuizStage.Fallback(
                            message = "No AI API key configured. Add your Gemini or Groq key in Vault to unlock Break-Gate quizzes.",
                            missingKey = true
                        )
                    )
                }
            } else if (state.currentStudyTopic.isNotBlank()) {
                generateQuizForTopic(state.currentStudyTopic)
            } else {
                _uiState.update { it.copy(stage = QuizStage.TopicCheckIn) }
            }
        }
    }

    fun resetForManualLaunch() {
        initialized = false
        initialize(manualMode = true)
    }

    fun updateTopicInput(value: String) {
        _uiState.update { it.copy(topicInput = value) }
    }

    fun submitTopicAndGenerate() {
        val topic = _uiState.value.topicInput.trim()
        if (topic.isEmpty()) return
        viewModelScope.launch {
            preferences.setCurrentStudyTopic(topic)
            generateQuizForTopic(topic)
        }
    }

    fun retryFreshQuiz() {
        val topic = _uiState.value.activeTopic.ifBlank { _uiState.value.topicInput.trim() }
        if (topic.isBlank()) {
            _uiState.update { it.copy(stage = QuizStage.TopicCheckIn) }
            return
        }
        generateQuizForTopic(topic)
    }

    private fun generateQuizForTopic(topic: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    stage = QuizStage.Loading,
                    activeTopic = topic,
                    questions = emptyList(),
                    currentIndex = 0,
                    selectedOptionIndex = null,
                    correctCount = 0,
                    lastPlayedBucket = null
                )
            }

            val state = preferences.stateFlow.first()
            if (!state.isAiConfigured) {
                _uiState.update {
                    it.copy(
                        stage = QuizStage.Fallback(
                            message = "No AI API key configured. Add your Gemini or Groq key in Vault.",
                            missingKey = true
                        )
                    )
                }
                return@launch
            }

            ByokLlmClient.generateQuiz(
                provider = state.aiProvider,
                apiKey = state.aiApiKey,
                model = state.aiModel,
                topic = topic
            ).onSuccess { payload ->
                _uiState.update {
                    it.copy(
                        stage = QuizStage.Questioning,
                        activeTopic = payload.topic.ifBlank { topic },
                        questions = payload.questions
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        stage = QuizStage.Fallback(
                            message = err.message ?: "Offline or AI provider error.",
                            missingKey = false
                        )
                    )
                }
            }
        }
    }

    fun selectOption(optionIndex: Int) {
        val current = _uiState.value
        if (current.stage != QuizStage.Questioning || current.selectedOptionIndex != null) return
        val question = current.currentQuestion ?: return
        val isCorrect = optionIndex == question.correctIndex

        if (isCorrect) {
            _uiState.update {
                it.copy(
                    selectedOptionIndex = optionIndex,
                    correctCount = it.correctCount + 1,
                    lastPlayedBucket = null
                )
            }
        } else {
            viewModelScope.launch {
                val state = preferences.stateFlow.first()
                val headphones = soundManager.areHeadphonesConnected()
                val bucket = soundManager.playRoastSound(state.soundClips)
                _uiState.update {
                    it.copy(
                        selectedOptionIndex = optionIndex,
                        lastPlayedBucket = bucket,
                        headphonesConnected = headphones
                    )
                }
            }
        }
    }

    fun nextQuestion() {
        soundManager.stop()
        val current = _uiState.value
        if (current.currentIndex + 1 < current.questions.size) {
            _uiState.update {
                it.copy(
                    currentIndex = it.currentIndex + 1,
                    selectedOptionIndex = null,
                    lastPlayedBucket = null
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    stage = QuizStage.Summary,
                    lastPlayedBucket = null
                )
            }
        }
    }

    fun startFiveMinuteRevisionLock(onStarted: () -> Unit) {
        soundManager.stop()
        viewModelScope.launch {
            val endMillis = System.currentTimeMillis() + 5 * 60_000L
            preferences.startSession(endMillis)
            AppMonitorService.start(context)
            onStarted()
        }
    }

    fun stopAudio() {
        soundManager.stop()
    }

    override fun onCleared() {
        soundManager.stop()
        super.onCleared()
    }
}
