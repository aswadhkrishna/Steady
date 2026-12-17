package com.steady.focus.feature.study

import android.content.Context
import com.steady.focus.core.data.NoteSourceType
import com.steady.focus.core.data.PyqPredictionResult
import com.steady.focus.core.data.SavedStudyNote
import com.steady.focus.core.data.SteadyPreferences
import com.steady.focus.core.data.SteadyState
import com.steady.focus.core.data.StructuredStudyNote
import com.steady.focus.feature.tutor.data.ByokLlmClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

object StudyNoteCreator {

    suspend fun createAndSaveNote(
        context: Context,
        preferences: SteadyPreferences,
        state: SteadyState,
        title: String,
        subject: String,
        sourceType: NoteSourceType,
        sourceLabel: String = "",
        description: String = "",
        transcriptText: String = "",
        rawText: String = "",
        useAiPolish: Boolean = true
    ): Result<SavedStudyNote> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTitle = title.trim().ifBlank { "Study Note" }
            val cleanSubject = subject.trim().ifBlank {
                state.currentStudyTopic.trim().ifBlank { "General" }
            }

            val structured: StructuredStudyNote? = if (useAiPolish && state.isAiConfigured) {
                ByokLlmClient.generateStructuredStudyNote(
                    provider = state.aiProvider,
                    apiKey = state.aiApiKey,
                    model = state.aiModel,
                    title = cleanTitle,
                    subjectHint = cleanSubject,
                    channelName = sourceLabel,
                    description = description,
                    transcriptText = transcriptText,
                    rawText = rawText
                ).getOrNull()
            } else {
                null
            }

            val fallbackBody = buildString {
                if (rawText.isNotBlank()) appendLine(rawText.trim())
                if (description.isNotBlank()) {
                    if (isNotEmpty()) appendLine()
                    appendLine(description.trim())
                }
                if (transcriptText.isNotBlank()) {
                    if (isNotEmpty()) appendLine()
                    appendLine(transcriptText.trim())
                }
            }.trim().ifBlank { cleanTitle }

            val noteId = UUID.randomUUID().toString().take(12)
            val draft = SavedStudyNote(
                id = noteId,
                title = structured?.title?.ifBlank { cleanTitle } ?: cleanTitle,
                subject = structured?.subject?.ifBlank { cleanSubject } ?: cleanSubject,
                sourceType = sourceType,
                sourceLabel = sourceLabel.trim(),
                structuredNote = structured,
                rawBody = if (structured == null) fallbackBody else rawText.trim(),
                createdAtMillis = System.currentTimeMillis()
            )

            val pdfFile = StudyPdfGenerator.generatePdf(context, draft).getOrThrow()
            val finalNote = draft.copy(pdfFilePath = pdfFile.absolutePath)
            preferences.saveStudyNote(finalNote)
            finalNote
        }
    }

    suspend fun savePyqPredictionAsNote(
        context: Context,
        prediction: PyqPredictionResult,
        preferences: SteadyPreferences = SteadyPreferences(context)
    ): SavedStudyNote = withContext(Dispatchers.IO) {
        val noteId = UUID.randomUUID().toString().take(12)
        val cleanTitle = prediction.examTitle.trim().ifBlank { "${prediction.subject} Predicted Paper" }
        val cleanSubject = prediction.subject.trim().ifBlank { "General" }

        val pdfFile = StudyPdfGenerator.generatePyqPredictionPdf(
            context = context,
            noteId = noteId,
            prediction = prediction
        )

        val formattedQuestions = prediction.predictedQuestions.map { q ->
            "[${q.marksTier} • ${q.probability}] ${q.question}\nWhy Likely: ${q.whyLikely}\nAnswer: ${q.modelAnswer}"
        }

        val structured = StructuredStudyNote(
            title = cleanTitle,
            subject = cleanSubject,
            summary = prediction.patternInsight,
            revisionPoints = prediction.repeatedTopics,
            likelyExamQuestions = formattedQuestions
        )

        val savedNote = SavedStudyNote(
            id = noteId,
            title = cleanTitle,
            subject = cleanSubject,
            sourceType = NoteSourceType.PYQ,
            sourceLabel = "PYQ Predictor • ${prediction.predictedQuestions.size} Q&A",
            structuredNote = structured,
            pdfFilePath = pdfFile.absolutePath,
            createdAtMillis = System.currentTimeMillis()
        )
        preferences.saveStudyNote(savedNote)
        savedNote
    }
}
