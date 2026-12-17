package com.steady.focus.feature.tutor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.steady.focus.core.data.NoteSourceType
import com.steady.focus.core.data.SteadyPreferences
import com.steady.focus.feature.study.StudyNoteCreator
import com.steady.focus.feature.tutor.data.AiProvider
import com.steady.focus.feature.tutor.data.ByokLlmClient
import com.steady.focus.feature.tutor.data.ChatMessage
import com.steady.focus.feature.tutor.data.ChatRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class TutorUiState(
    val messages: List<ChatMessage> = emptyList(),
    val inputText: String = "",
    val isSending: Boolean = false,
    val errorMessage: String? = null,
    val currentStudyTopic: String = "",
    val aiProvider: AiProvider = AiProvider.GEMINI,
    val aiModel: String = AiProvider.GEMINI.defaultModel,
    val isAiConfigured: Boolean = false
)

class TutorViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = SteadyPreferences(application.applicationContext)

    private val _uiState = MutableStateFlow(TutorUiState())
    val uiState: StateFlow<TutorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.stateFlow.collect { state ->
                _uiState.update {
                    it.copy(
                        messages = state.chatHistory,
                        currentStudyTopic = state.currentStudyTopic,
                        aiProvider = state.aiProvider,
                        aiModel = state.aiModel,
                        isAiConfigured = state.isAiConfigured
                    )
                }
            }
        }
    }

    fun updateInput(text: String) {
        _uiState.update { it.copy(inputText = text, errorMessage = null) }
    }

    fun sendQuickPrompt(prompt: String) {
        val topic = _uiState.value.currentStudyTopic
        val composed = if (topic.isNotBlank()) "$prompt ($topic)" else prompt
        sendMessage(composed)
    }

    fun sendCurrentInput() {
        val text = _uiState.value.inputText.trim()
        if (text.isEmpty() || _uiState.value.isSending) return
        _uiState.update { it.copy(inputText = "", errorMessage = null) }
        sendMessage(text)
    }

    private fun sendMessage(text: String) {
        viewModelScope.launch {
            val state = preferences.stateFlow.first()
            if (!state.isAiConfigured) {
                _uiState.update {
                    it.copy(errorMessage = "Configure your Gemini or Groq API key in Vault first.")
                }
                return@launch
            }

            val userMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                role = ChatRole.USER,
                content = text,
                timestampMillis = System.currentTimeMillis()
            )
            preferences.appendChatMessages(userMsg)
            _uiState.update { it.copy(isSending = true, errorMessage = null) }

            ByokLlmClient.chat(
                provider = state.aiProvider,
                apiKey = state.aiApiKey,
                model = state.aiModel,
                history = state.chatHistory,
                userMessage = text,
                studyTopic = state.currentStudyTopic
            ).onSuccess { reply ->
                val assistantMsg = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = ChatRole.ASSISTANT,
                    content = reply,
                    timestampMillis = System.currentTimeMillis()
                )
                preferences.appendChatMessages(assistantMsg)
                _uiState.update { it.copy(isSending = false) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSending = false,
                        errorMessage = err.message ?: "Failed to get response."
                    )
                }
            }
        }
    }

    fun clearChat() {
        viewModelScope.launch {
            preferences.clearChatHistory()
            _uiState.update { it.copy(errorMessage = null) }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun saveMessageAsPdfNote(
        message: ChatMessage,
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val state = preferences.stateFlow.first()
            val firstLine = message.content.lineSequence()
                .firstOrNull { it.isNotBlank() }
                .orEmpty()
                .replace(Regex("^[#*\\-\\s]+"), "")
                .take(48)
                .ifBlank { state.currentStudyTopic.ifBlank { "Tutor Note" } }

            val result = StudyNoteCreator.createAndSaveNote(
                context = getApplication<Application>().applicationContext,
                preferences = preferences,
                state = state,
                title = firstLine,
                subject = state.currentStudyTopic.ifBlank { "Tutor" },
                sourceType = NoteSourceType.MANUAL,
                sourceLabel = "${state.aiProvider.displayName} Tutor",
                rawText = message.content,
                useAiPolish = false
            ).map { it.title }
            onResult(result)
        }
    }
}
