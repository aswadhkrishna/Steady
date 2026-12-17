package com.steady.focus.feature.tutor.data

import kotlinx.serialization.Serializable

@Serializable
enum class AiProvider(
    val displayName: String,
    val defaultModel: String
) {
    GEMINI("Gemini", "gemini-2.5-flash"),
    GROQ("Groq", "llama-3.3-70b-versatile")
}

@Serializable
enum class ChatRole {
    USER,
    ASSISTANT
}

@Serializable
data class ChatMessage(
    val id: String,
    val role: ChatRole,
    val content: String,
    val timestampMillis: Long
)

@Serializable
data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val roastLine: String
)

@Serializable
data class QuizPayload(
    val topic: String = "",
    val questions: List<QuizQuestion> = emptyList()
)
