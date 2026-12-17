package com.steady.focus.feature.tutor.data

import com.steady.focus.core.data.KeyDefinition
import com.steady.focus.core.data.PyqAttachment
import com.steady.focus.core.data.PyqPredictionResult
import com.steady.focus.core.data.PyqQuestion
import com.steady.focus.core.data.StructuredStudyNote
import com.steady.focus.feature.blocker.OneWordQuestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object ByokLlmClient {

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun testKey(
        provider: AiProvider,
        apiKey: String,
        model: String
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedKey = apiKey.trim()
            require(trimmedKey.isNotEmpty()) { "API key cannot be empty." }
            val resolvedModel = model.trim().ifEmpty { provider.defaultModel }
            val startMs = System.currentTimeMillis()

            val reply = executeCompletion(
                provider = provider,
                apiKey = trimmedKey,
                model = resolvedModel,
                systemPrompt = "Reply with OK.",
                messages = listOf(
                    ChatMessage(
                        id = "ping",
                        role = ChatRole.USER,
                        content = "Ping",
                        timestampMillis = startMs
                    )
                ),
                jsonMode = false,
                temperature = 0.0
            )
            require(reply.isNotBlank()) { "Empty response from ${provider.displayName}." }
            (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        }
    }

    suspend fun chat(
        provider: AiProvider,
        apiKey: String,
        model: String,
        history: List<ChatMessage>,
        userMessage: String,
        studyTopic: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedKey = apiKey.trim()
            require(trimmedKey.isNotEmpty()) { "Configure your ${provider.displayName} API key in Vault first." }
            val resolvedModel = model.trim().ifEmpty { provider.defaultModel }

            val topicContext = if (studyTopic.isNotBlank()) {
                "Current study topic: $studyTopic. "
            } else {
                ""
            }
            val systemPrompt = "${topicContext}You are Steady Tutor, a crisp, focused study assistant. " +
                "Give clear, accurate, concise explanations with zero fluff. Use short paragraphs or bullet points."

            val recentHistory = history.takeLast(12) + ChatMessage(
                id = "current",
                role = ChatRole.USER,
                content = userMessage.trim(),
                timestampMillis = System.currentTimeMillis()
            )

            val reply = executeCompletion(
                provider = provider,
                apiKey = trimmedKey,
                model = resolvedModel,
                systemPrompt = systemPrompt,
                messages = recentHistory,
                jsonMode = false,
                temperature = 0.4
            )
            require(reply.isNotBlank()) { "Model returned an empty response." }
            reply.trim()
        }
    }

    suspend fun generateQuiz(
        provider: AiProvider,
        apiKey: String,
        model: String,
        topic: String
    ): Result<QuizPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedKey = apiKey.trim()
            require(trimmedKey.isNotEmpty()) { "Configure your API key in Vault first." }
            val cleanTopic = topic.trim()
            require(cleanTopic.isNotEmpty()) { "Enter a study topic first." }
            val resolvedModel = model.trim().ifEmpty { provider.defaultModel }

            val systemPrompt = """
                You generate strict JSON multiple-choice quizzes for students.
                Return ONLY a valid JSON object matching this exact schema:
                {
                  "topic": "string",
                  "questions": [
                    {
                      "question": "string",
                      "options": ["option A", "option B", "option C", "option D"],
                      "correctIndex": 0,
                      "explanation": "1-2 sentence explanation of the right answer",
                      "roastLine": "A short, witty Malayalam/Manglish roast line (in Latin script) teasing the student if they get this wrong"
                    }
                  ]
                }
                Rules:
                - Generate exactly 3 crisp, conceptual MCQs on the topic.
                - Each question MUST have 4 distinct options.
                - correctIndex MUST be 0, 1, 2, or 3.
                - roastLine MUST be funny Manglish (e.g., "Entha bro ithu, basics polum ariyille?", "Focus mode on aayittum ee utharam thettiyaalo!").
                - Do NOT include markdown fences or extra text outside the JSON object.
            """.trimIndent()

            val prompt = "Create a 3-question Break-Gate recall quiz on: $cleanTopic"
            val raw = executeCompletion(
                provider = provider,
                apiKey = trimmedKey,
                model = resolvedModel,
                systemPrompt = systemPrompt,
                messages = listOf(
                    ChatMessage(
                        id = "quiz_req",
                        role = ChatRole.USER,
                        content = prompt,
                        timestampMillis = System.currentTimeMillis()
                    )
                ),
                jsonMode = true,
                temperature = 0.3
            )

            parseQuizPayload(raw, cleanTopic, maxQuestions = 3)
        }
    }

    suspend fun generateLectureFaqQuiz(
        provider: AiProvider,
        apiKey: String,
        model: String,
        videoTitle: String,
        channelName: String,
        description: String,
        transcriptText: String,
        studyTopic: String
    ): Result<QuizPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedKey = apiKey.trim()
            require(trimmedKey.isNotEmpty()) { "Configure your ${provider.displayName} API key in Vault first." }
            val cleanTitle = videoTitle.trim().ifBlank { studyTopic.trim().ifBlank { "Study Lecture" } }
            val resolvedModel = model.trim().ifEmpty { provider.defaultModel }

            val contextBuilder = StringBuilder()
            contextBuilder.appendLine("Lecture Title: $cleanTitle")
            if (channelName.isNotBlank()) contextBuilder.appendLine("Channel: ${channelName.trim()}")
            if (studyTopic.isNotBlank()) contextBuilder.appendLine("Student's Study Topic: ${studyTopic.trim()}")
            if (description.isNotBlank()) contextBuilder.appendLine("Description: ${description.trim().take(800)}")
            if (transcriptText.isNotBlank()) contextBuilder.appendLine("Captions/Transcript Excerpt:\n${transcriptText.trim().take(3500)}")

            val systemPrompt = """
                You generate strict JSON 5-question lecture comprehension FAQs for students.
                Return ONLY a valid JSON object matching this exact schema:
                {
                  "topic": "string",
                  "questions": [
                    {
                      "question": "string",
                      "options": ["option A", "option B", "option C", "option D"],
                      "correctIndex": 0,
                      "explanation": "1-2 sentence explanation of the right answer",
                      "roastLine": "A short, witty Malayalam/Manglish roast line (in Latin script) teasing the student if they get this wrong"
                    }
                  ]
                }
                Rules:
                - Generate exactly 5 crisp, lecture-specific conceptual MCQs based on the provided lecture title, description, and captions/transcript.
                - Each question MUST have 4 distinct options.
                - correctIndex MUST be 0, 1, 2, or 3.
                - roastLine MUST be funny Manglish (e.g., "Video kandittum ee basic question thettiyaalo?", "Sleep modeil aayirunno lecture kelkkumbo?").
                - Do NOT include markdown fences or extra text outside the JSON object.
            """.trimIndent()

            val raw = executeCompletion(
                provider = provider,
                apiKey = trimmedKey,
                model = resolvedModel,
                systemPrompt = systemPrompt,
                messages = listOf(
                    ChatMessage(
                        id = "lecture_faq_req",
                        role = ChatRole.USER,
                        content = "Generate 5 lecture FAQ MCQs from this lecture context:\n\n$contextBuilder",
                        timestampMillis = System.currentTimeMillis()
                    )
                ),
                jsonMode = true,
                temperature = 0.3
            )

            parseQuizPayload(raw, cleanTitle, maxQuestions = 5)
        }
    }

    suspend fun generateStructuredStudyNote(
        provider: AiProvider,
        apiKey: String,
        model: String,
        title: String,
        subjectHint: String = "General",
        channelName: String = "",
        description: String = "",
        transcriptText: String = "",
        rawText: String = ""
    ): Result<StructuredStudyNote> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedKey = apiKey.trim()
            require(trimmedKey.isNotEmpty()) { "Configure your ${provider.displayName} API key in Vault first." }
            val resolvedModel = model.trim().ifEmpty { provider.defaultModel }
            val cleanTitle = title.trim().ifBlank { subjectHint.trim().ifBlank { "Study Notes" } }

            val contextBuilder = StringBuilder()
            contextBuilder.appendLine("Title: $cleanTitle")
            if (subjectHint.isNotBlank()) contextBuilder.appendLine("Subject: ${subjectHint.trim()}")
            if (channelName.isNotBlank()) contextBuilder.appendLine("Channel/Source: ${channelName.trim()}")
            if (description.isNotBlank()) contextBuilder.appendLine("Description: ${description.trim().take(800)}")
            if (transcriptText.isNotBlank()) contextBuilder.appendLine("Transcript:\n${transcriptText.trim().take(3500)}")
            if (rawText.isNotBlank()) contextBuilder.appendLine("Raw Notes / Explanation:\n${rawText.trim().take(4000)}")

            val systemPrompt = """
                You are an expert exam-prep note maker. Turn the provided lecture/notes into a crisp, high-yield, ready-to-study revision sheet.
                Return ONLY a valid JSON object matching this exact schema:
                {
                  "title": "string",
                  "subject": "string",
                  "summary": "2-3 sentence high-level overview",
                  "keyDefinitions": [
                    { "term": "string", "definition": "clear 1-2 sentence definition" }
                  ],
                  "revisionPoints": ["bullet point 1", "bullet point 2"],
                  "formulasOrFacts": ["formula, rule, or key fact 1"],
                  "likelyExamQuestions": ["short exam question 1", "short exam question 2"]
                }
                Rules:
                - Include 3-6 keyDefinitions, 5-8 revisionPoints, 2-5 formulasOrFacts, and 3-5 likelyExamQuestions.
                - Keep language crisp, clear, and exam-focused.
                - Do NOT include markdown fences or extra text outside the JSON object.
            """.trimIndent()

            val raw = executeCompletion(
                provider = provider,
                apiKey = trimmedKey,
                model = resolvedModel,
                systemPrompt = systemPrompt,
                messages = listOf(
                    ChatMessage(
                        id = "study_note_req",
                        role = ChatRole.USER,
                        content = "Create structured exam revision notes from:\n\n$contextBuilder",
                        timestampMillis = System.currentTimeMillis()
                    )
                ),
                jsonMode = true,
                temperature = 0.25
            )

            val cleaned = extractJsonObject(raw)
            val parsed = json.decodeFromString<StructuredStudyNote>(cleaned)
            parsed.copy(
                title = parsed.title.trim().ifBlank { cleanTitle },
                subject = parsed.subject.trim().ifBlank { subjectHint.trim().ifBlank { "General" } },
                summary = parsed.summary.trim(),
                keyDefinitions = parsed.keyDefinitions.mapNotNull {
                    val t = it.term.trim()
                    val d = it.definition.trim()
                    if (t.isNotEmpty() && d.isNotEmpty()) KeyDefinition(t, d) else null
                },
                revisionPoints = parsed.revisionPoints.map { it.trim() }.filter { it.isNotEmpty() },
                formulasOrFacts = parsed.formulasOrFacts.map { it.trim() }.filter { it.isNotEmpty() },
                likelyExamQuestions = parsed.likelyExamQuestions.map { it.trim() }.filter { it.isNotEmpty() }
            )
        }
    }

    suspend fun generateOneWordQuestion(
        provider: AiProvider,
        apiKey: String,
        model: String,
        topic: String,
        excludeQuestions: Set<String> = emptySet()
    ): Result<OneWordQuestion> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedKey = apiKey.trim()
            require(trimmedKey.isNotEmpty()) { "Configure your API key in Vault first." }
            val cleanTopic = topic.trim().ifEmpty { "General Science and Study Basics" }
            val resolvedModel = model.trim().ifEmpty { provider.defaultModel }

            val avoidClause = if (excludeQuestions.isNotEmpty()) {
                "\n- Do NOT repeat any of these previously asked questions: ${excludeQuestions.joinToString(" | ")}"
            } else {
                ""
            }

            val systemPrompt = """
                You generate strict JSON one-word recall password questions for students trying to unlock a distracting app.
                Return ONLY a valid JSON object matching this exact schema:
                {
                  "question": "A crisp question whose answer is 1 word (or a short symbol/number)",
                  "answer": "SingleWordAnswer",
                  "acceptedAnswers": ["lowercase or alternate 1-word spelling"],
                  "memorizeLine": "1 concise sentence explaining the concept to memorize",
                  "roastLine": "A short, witty Malayalam/Manglish roast line (in Latin script) teasing the student if they get it wrong"
                }
                Rules:
                - The answer MUST be a single word, formula token, or number (no long sentences).
                - Keep the question clear, conceptual, and directly about the topic.
                - roastLine MUST be funny Manglish (e.g., "Entha bro ithu, basics polum ariyille?").$avoidClause
                - Do NOT include markdown fences or extra text outside the JSON object.
            """.trimIndent()

            val raw = executeCompletion(
                provider = provider,
                apiKey = trimmedKey,
                model = resolvedModel,
                systemPrompt = systemPrompt,
                messages = listOf(
                    ChatMessage(
                        id = "oneword_req",
                        role = ChatRole.USER,
                        content = "Create 1 one-word recall question on: $cleanTopic",
                        timestampMillis = System.currentTimeMillis()
                    )
                ),
                jsonMode = true,
                temperature = 0.45
            )

            parseOneWordQuestion(raw)
        }
    }

    suspend fun predictPyqPaper(
        provider: AiProvider,
        apiKey: String,
        model: String,
        subjectHint: String,
        examLevel: String,
        pastedText: String,
        attachments: List<PyqAttachment>
    ): Result<PyqPredictionResult> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedKey = apiKey.trim()
            require(trimmedKey.isNotEmpty()) { "Configure your ${provider.displayName} API key in Vault first." }
            val resolvedModel = model.trim().ifEmpty { provider.defaultModel }
            val cleanSubject = subjectHint.trim().ifBlank { "General" }
            val cleanLevel = examLevel.trim().ifBlank { "Board / University Exam" }

            val binaryMedia = attachments.filter { it.isBinaryMedia && it.base64Data.isNotBlank() }
            val textFiles = attachments.filter { !it.isBinaryMedia && it.extractedText.isNotBlank() }
            val cleanPasted = pastedText.trim()

            require(binaryMedia.isNotEmpty() || textFiles.isNotEmpty() || cleanPasted.isNotEmpty()) {
                "Attach at least 1 PYQ file (PDF/photo/txt) or paste PYQ text first."
            }

            if (provider == AiProvider.GROQ && binaryMedia.isNotEmpty()) {
                throw IllegalStateException(
                    "PDF and photo reading requires Gemini (add a free Gemini key in Vault). Pasted text and .txt files work on Groq."
                )
            }

            val systemPrompt = """
                You are an expert exam-pattern analyst and academic question predictor.
                Analyze the provided Previous Year Question Paper(s) (PDFs, photos, and/or text) and predict the most likely upcoming exam questions with complete, exam-ready model answers.
                Return ONLY a valid JSON object matching this exact schema:
                {
                  "examTitle": "Crisp predicted paper title (e.g., Physics Plus Two — High-Yield Predicted Paper)",
                  "subject": "Subject name",
                  "patternInsight": "2-3 crisp sentences summarizing recurring themes, chapter weightage, and marks distribution observed in the PYQ(s).",
                  "repeatedTopics": ["Topic 1", "Topic 2", "Topic 3", "Topic 4", "Topic 5"],
                  "predictedQuestions": [
                    {
                      "marksTier": "1-2 Marks",
                      "probability": "HIGH",
                      "question": "Clear exam question",
                      "modelAnswer": "Complete, well-structured, exam-ready answer",
                      "whyLikely": "1-line reason tied directly to the PYQ pattern"
                    }
                  ]
                }
                Rules:
                - Include 5-8 repeatedTopics.
                - Generate 10-14 predictedQuestions distributed across "1-2 Marks", "3-4 Marks", and "6-8 Marks".
                - marksTier MUST be strictly one of: "1-2 Marks", "3-4 Marks", "6-8 Marks".
                - probability MUST be strictly "HIGH" or "MEDIUM".
                - modelAnswer must be complete enough for full marks in the corresponding marksTier.
                - Do NOT include markdown fences or extra text outside the JSON object.
            """.trimIndent()

            val userPrompt = buildString {
                appendLine("Subject: $cleanSubject")
                appendLine("Exam Level: $cleanLevel")
                if (attachments.isNotEmpty()) {
                    appendLine("Attached PYQ files: ${attachments.joinToString(", ") { it.displayName }}")
                }
                textFiles.forEach { file ->
                    appendLine("\n--- ${file.displayName} ---")
                    appendLine(file.extractedText.take(12_000))
                }
                if (cleanPasted.isNotEmpty()) {
                    appendLine("\n--- Pasted PYQ Text ---")
                    appendLine(cleanPasted.take(14_000))
                }
                appendLine("\nAnalyze the PYQ pattern and generate the predicted upcoming Q&A JSON.")
            }

            val pyqClient = client.newBuilder()
                .readTimeout(90, TimeUnit.SECONDS)
                .build()

            val raw = when (provider) {
                AiProvider.GEMINI -> callGeminiMultimodal(
                    httpClient = pyqClient,
                    apiKey = trimmedKey,
                    model = resolvedModel,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    binaryAttachments = binaryMedia,
                    temperature = 0.25
                )

                AiProvider.GROQ -> callGroq(
                    apiKey = trimmedKey,
                    model = resolvedModel,
                    systemPrompt = systemPrompt,
                    messages = listOf(
                        ChatMessage(
                            id = "pyq_req",
                            role = ChatRole.USER,
                            content = userPrompt,
                            timestampMillis = System.currentTimeMillis()
                        )
                    ),
                    jsonMode = true,
                    temperature = 0.25,
                    httpClient = pyqClient
                )
            }

            val cleaned = extractJsonObject(raw)
            val parsed = json.decodeFromString<PyqPredictionResult>(cleaned)
            normalizePyqResult(parsed, cleanSubject, cleanLevel)
        }
    }

    private fun normalizePyqResult(
        parsed: PyqPredictionResult,
        fallbackSubject: String,
        examLevel: String
    ): PyqPredictionResult {
        val validQuestions = parsed.predictedQuestions.mapNotNull { q ->
            val qText = q.question.trim()
            val ansText = q.modelAnswer.trim()
            if (qText.isEmpty() || ansText.isEmpty()) {
                null
            } else {
                PyqQuestion(
                    marksTier = normalizeMarksTier(q.marksTier),
                    probability = if (q.probability.trim().equals("MEDIUM", ignoreCase = true)) "MEDIUM" else "HIGH",
                    question = qText,
                    modelAnswer = ansText,
                    whyLikely = q.whyLikely.trim().ifBlank { "Recurring concept across previous papers." }
                )
            }
        }
        require(validQuestions.isNotEmpty()) {
            "Model did not return any valid predicted questions. Please try again."
        }
        val cleanSubject = parsed.subject.trim().ifBlank { fallbackSubject }
        return PyqPredictionResult(
            examTitle = parsed.examTitle.trim().ifBlank { "$cleanSubject ($examLevel) Predicted Paper" },
            subject = cleanSubject,
            patternInsight = parsed.patternInsight.trim().ifBlank {
                "Recurring conceptual and application questions identified from the uploaded paper(s)."
            },
            repeatedTopics = parsed.repeatedTopics.map { it.trim() }.filter { it.isNotEmpty() }.take(8),
            predictedQuestions = validQuestions.take(14)
        )
    }

    private fun normalizeMarksTier(rawTier: String): String {
        val lower = rawTier.lowercase()
        return when {
            "1" in lower || "2" in lower -> "1-2 Marks"
            "6" in lower || "7" in lower || "8" in lower || "5" in lower || "long" in lower -> "6-8 Marks"
            else -> "3-4 Marks"
        }
    }

    private fun parseOneWordQuestion(raw: String): OneWordQuestion {
        val cleaned = extractJsonObject(raw)
        val parsed = json.decodeFromString<OneWordQuestion>(cleaned)
        require(parsed.question.isNotBlank() && parsed.answer.isNotBlank()) {
            "Invalid one-word question returned by model."
        }
        return parsed.copy(
            question = parsed.question.trim(),
            answer = parsed.answer.trim(),
            acceptedAnswers = parsed.acceptedAnswers.map { it.trim() }.filter { it.isNotEmpty() },
            memorizeLine = parsed.memorizeLine.trim().ifEmpty {
                "Key fact: ${parsed.answer.trim()} is the answer to \"${parsed.question.trim()}\"."
            },
            roastLine = parsed.roastLine.trim().ifEmpty {
                "Entha bro, ithu polum thettiyaalo? Onnukoodi ezhuthi padikk!"
            }
        )
    }

    private fun parseQuizPayload(
        raw: String,
        fallbackTopic: String,
        maxQuestions: Int = 3
    ): QuizPayload {
        val cleaned = extractJsonObject(raw)
        val parsed = json.decodeFromString<QuizPayload>(cleaned)
        require(parsed.questions.isNotEmpty()) { "Quiz returned no questions. Please retry." }

        val normalized = parsed.questions.take(maxQuestions).map { q ->
            val safeOptions = q.options.map { it.trim() }.filter { it.isNotEmpty() }
                .ifEmpty { listOf("Option A", "Option B", "Option C", "Option D") }
            val safeCorrect = q.correctIndex.coerceIn(0, safeOptions.lastIndex)
            q.copy(
                question = q.question.trim(),
                options = safeOptions,
                correctIndex = safeCorrect,
                explanation = q.explanation.trim().ifEmpty { "Review this concept before your break." },
                roastLine = q.roastLine.trim().ifEmpty { "Entha bro, ithu polum thettiyaalo? Onnukoodi nokk!" }
            )
        }

        return QuizPayload(
            topic = parsed.topic.trim().ifEmpty { fallbackTopic },
            questions = normalized
        )
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) {
            trimmed.substring(start, end + 1)
        } else {
            trimmed
        }
    }

    private fun executeCompletion(
        provider: AiProvider,
        apiKey: String,
        model: String,
        systemPrompt: String,
        messages: List<ChatMessage>,
        jsonMode: Boolean,
        temperature: Double
    ): String {
        return when (provider) {
            AiProvider.GEMINI -> callGemini(apiKey, model, systemPrompt, messages, jsonMode, temperature)
            AiProvider.GROQ -> callGroq(apiKey, model, systemPrompt, messages, jsonMode, temperature)
        }
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        systemPrompt: String,
        messages: List<ChatMessage>,
        jsonMode: Boolean,
        temperature: Double
    ): String {
        val encodedModel = URLEncoder.encode(model, "UTF-8")
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$encodedModel:generateContent?key=$encodedKey"

        val payload = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") {
                    add(buildJsonObject { put("text", systemPrompt) })
                }
            }
            putJsonArray("contents") {
                messages.forEach { msg ->
                    add(
                        buildJsonObject {
                            put("role", if (msg.role == ChatRole.USER) "user" else "model")
                            putJsonArray("parts") {
                                add(buildJsonObject { put("text", msg.content) })
                            }
                        }
                    )
                }
            }
            putJsonObject("generationConfig") {
                put("temperature", temperature)
                if (jsonMode) {
                    put("responseMimeType", "application/json")
                }
            }
        }

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException(extractErrorMessage(body, response.code, "Gemini"))
            }
            val root = json.parseToJsonElement(body).jsonObject
            val candidates = root["candidates"]?.jsonArray
                ?: throw IllegalStateException("Gemini returned no candidates.")
            val first = candidates.firstOrNull()?.jsonObject
                ?: throw IllegalStateException("Gemini response was empty.")
            val parts = first["content"]?.jsonObject?.get("parts")?.jsonArray
                ?: throw IllegalStateException("Gemini content missing parts.")
            return parts.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.content }
                .joinToString("\n")
        }
    }

    private fun callGeminiMultimodal(
        httpClient: OkHttpClient,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        binaryAttachments: List<PyqAttachment>,
        temperature: Double
    ): String {
        val encodedModel = URLEncoder.encode(model, "UTF-8")
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$encodedModel:generateContent?key=$encodedKey"

        val payload = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") {
                    add(buildJsonObject { put("text", systemPrompt) })
                }
            }
            putJsonArray("contents") {
                add(
                    buildJsonObject {
                        put("role", "user")
                        putJsonArray("parts") {
                            binaryAttachments.forEach { attachment ->
                                add(
                                    buildJsonObject {
                                        putJsonObject("inline_data") {
                                            put("mime_type", attachment.mimeType)
                                            put("data", attachment.base64Data)
                                        }
                                    }
                                )
                            }
                            add(buildJsonObject { put("text", userPrompt) })
                        }
                    }
                )
            }
            putJsonObject("generationConfig") {
                put("temperature", temperature)
                put("responseMimeType", "application/json")
            }
        }

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException(extractErrorMessage(body, response.code, "Gemini"))
            }
            val root = json.parseToJsonElement(body).jsonObject
            val candidates = root["candidates"]?.jsonArray
                ?: throw IllegalStateException("Gemini returned no candidates.")
            val first = candidates.firstOrNull()?.jsonObject
                ?: throw IllegalStateException("Gemini response was empty.")
            val parts = first["content"]?.jsonObject?.get("parts")?.jsonArray
                ?: throw IllegalStateException("Gemini content missing parts.")
            return parts.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.content }
                .joinToString("\n")
        }
    }

    private fun callGroq(
        apiKey: String,
        model: String,
        systemPrompt: String,
        messages: List<ChatMessage>,
        jsonMode: Boolean,
        temperature: Double,
        httpClient: OkHttpClient = client
    ): String {
        val url = "https://api.groq.com/openai/v1/chat/completions"

        val payload = buildJsonObject {
            put("model", model)
            put("temperature", temperature)
            if (jsonMode) {
                putJsonObject("response_format") {
                    put("type", "json_object")
                }
            }
            putJsonArray("messages") {
                add(
                    buildJsonObject {
                        put("role", "system")
                        put("content", systemPrompt)
                    }
                )
                messages.forEach { msg ->
                    add(
                        buildJsonObject {
                            put("role", if (msg.role == ChatRole.USER) "user" else "assistant")
                            put("content", msg.content)
                        }
                    )
                }
            }
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException(extractErrorMessage(body, response.code, "Groq"))
            }
            val root = json.parseToJsonElement(body).jsonObject
            val choices = root["choices"]?.jsonArray
                ?: throw IllegalStateException("Groq returned no choices.")
            val first = choices.firstOrNull()?.jsonObject
                ?: throw IllegalStateException("Groq response was empty.")
            return first["message"]?.jsonObject?.get("content")?.jsonPrimitive?.content
                ?: throw IllegalStateException("Groq message content missing.")
        }
    }

    private fun extractErrorMessage(body: String, code: Int, providerName: String): String {
        val parsedMsg = runCatching {
            val obj = json.parseToJsonElement(body) as? JsonObject
            val errObj = obj?.get("error") as? JsonObject
            errObj?.get("message")?.jsonPrimitive?.content
        }.getOrNull()
        return if (!parsedMsg.isNullOrBlank()) {
            "$providerName ($code): $parsedMsg"
        } else {
            "$providerName API error (HTTP $code)"
        }
    }
}
