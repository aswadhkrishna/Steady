package com.steady.focus.core.data

import kotlinx.serialization.Serializable

@Serializable
data class WhitelistedChannel(
    val id: String,
    val name: String,
    val handleOrUrl: String,
    val avatarUrl: String = "",
    val addedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class WhitelistedPlaylist(
    val id: String,
    val title: String,
    val url: String,
    val subject: String = "General",
    val thumbnailUrl: String = "",
    val addedAtMillis: Long = System.currentTimeMillis()
)

data class StudyVideoItem(
    val videoId: String,
    val title: String,
    val channelName: String,
    val channelId: String,
    val thumbnailUrl: String,
    val publishedAtMillis: Long,
    val durationSeconds: Long = -1L,
    val sourceLabel: String = "",
    val videoUrl: String = "https://www.youtube.com/watch?v=$videoId"
)

data class VideoStreamOption(
    val qualityLabel: String,
    val height: Int,
    val url: String,
    val isVideoOnly: Boolean
)

data class ResolvedStreams(
    val videoId: String,
    val title: String,
    val channelName: String,
    val durationSeconds: Long,
    val videoOptions: List<VideoStreamOption>,
    val bestAudioUrl: String?,
    val fallbackMuxedUrl: String?,
    val description: String = "",
    val transcriptText: String = ""
)

@Serializable
enum class NoteSourceType {
    YOUTUBE,
    MANUAL,
    TUTOR,
    PYQ
}

@Serializable
data class KeyDefinition(
    val term: String = "",
    val definition: String = ""
)

@Serializable
data class StructuredStudyNote(
    val title: String = "",
    val subject: String = "General",
    val summary: String = "",
    val keyDefinitions: List<KeyDefinition> = emptyList(),
    val revisionPoints: List<String> = emptyList(),
    val formulasOrFacts: List<String> = emptyList(),
    val likelyExamQuestions: List<String> = emptyList()
)

@Serializable
data class SavedStudyNote(
    val id: String,
    val title: String,
    val subject: String = "General",
    val sourceType: NoteSourceType = NoteSourceType.MANUAL,
    val sourceLabel: String = "",
    val structuredNote: StructuredStudyNote? = null,
    val rawBody: String = "",
    val pdfFilePath: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class PyqAttachment(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val base64Data: String = "",
    val extractedText: String = "",
    val isBinaryMedia: Boolean = true
)

@Serializable
data class PyqQuestion(
    val marksTier: String = "3-4 Marks",
    val probability: String = "HIGH",
    val question: String = "",
    val modelAnswer: String = "",
    val whyLikely: String = ""
)

@Serializable
data class PyqPredictionResult(
    val examTitle: String = "",
    val subject: String = "General",
    val patternInsight: String = "",
    val repeatedTopics: List<String> = emptyList(),
    val predictedQuestions: List<PyqQuestion> = emptyList()
)
