package com.steady.focus.feature.study

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.steady.focus.MainActivity
import com.steady.focus.core.audio.MemeSoundManager
import com.steady.focus.core.data.DopamineRules
import com.steady.focus.core.data.NoteSourceType
import com.steady.focus.core.data.SavedStudyNote
import com.steady.focus.core.data.SteadyPreferences
import com.steady.focus.core.data.SteadyState
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyDestination
import com.steady.focus.core.design.SteadyTheme
import com.steady.focus.core.design.SteadyTypeTokens
import com.steady.focus.feature.tutor.data.ByokLlmClient
import com.steady.focus.feature.tutor.data.QuizQuestion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private sealed interface LectureFaqStage {
    data object Loading : LectureFaqStage
    data object AlreadyQuizzed : LectureFaqStage
    data object NeedsAiKey : LectureFaqStage
    data class Error(val message: String) : LectureFaqStage
    data class Active(val questions: List<QuizQuestion>) : LectureFaqStage
    data class Summary(val totalQuestions: Int, val correctCount: Int, val pointsEarned: Int) : LectureFaqStage
}

class LectureFaqActivity : ComponentActivity() {

    private lateinit var preferences: SteadyPreferences
    private lateinit var soundManager: MemeSoundManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        preferences = SteadyPreferences(applicationContext)
        soundManager = MemeSoundManager(applicationContext)

        val videoId = intent.getStringExtra(EXTRA_VIDEO_ID).orEmpty()
        val videoTitle = intent.getStringExtra(EXTRA_VIDEO_TITLE).orEmpty().ifBlank { "Study Lecture" }
        val channelName = intent.getStringExtra(EXTRA_CHANNEL_NAME).orEmpty()
        val description = intent.getStringExtra(EXTRA_DESCRIPTION).orEmpty()
        val transcript = intent.getStringExtra(EXTRA_TRANSCRIPT).orEmpty()
        val studyTopic = intent.getStringExtra(EXTRA_STUDY_TOPIC).orEmpty()

        setContent {
            SteadyTheme {
                val steadyState by preferences.stateFlow.collectAsStateWithLifecycle(initialValue = SteadyState())
                LectureFaqScreen(
                    preferences = preferences,
                    soundManager = soundManager,
                    steadyState = steadyState,
                    videoId = videoId,
                    videoTitle = videoTitle,
                    channelName = channelName,
                    description = description,
                    transcript = transcript,
                    studyTopic = studyTopic,
                    onOpenVault = {
                        val vaultIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(MainActivity.EXTRA_OPEN_TAB, SteadyDestination.Vault.route)
                        }
                        startActivity(vaultIntent)
                        finish()
                    },
                    onClose = {
                        soundManager.stop()
                        finish()
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        soundManager.stop()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_VIDEO_ID = "extra_video_id"
        const val EXTRA_VIDEO_TITLE = "extra_video_title"
        const val EXTRA_CHANNEL_NAME = "extra_channel_name"
        const val EXTRA_DESCRIPTION = "extra_description"
        const val EXTRA_TRANSCRIPT = "extra_transcript"
        const val EXTRA_STUDY_TOPIC = "extra_study_topic"

        fun createIntent(
            context: Context,
            videoId: String,
            videoTitle: String,
            channelName: String,
            description: String,
            transcript: String,
            studyTopic: String
        ): Intent {
            return Intent(context, LectureFaqActivity::class.java).apply {
                putExtra(EXTRA_VIDEO_ID, videoId)
                putExtra(EXTRA_VIDEO_TITLE, videoTitle)
                putExtra(EXTRA_CHANNEL_NAME, channelName)
                putExtra(EXTRA_DESCRIPTION, description)
                putExtra(EXTRA_TRANSCRIPT, transcript)
                putExtra(EXTRA_STUDY_TOPIC, studyTopic)
            }
        }
    }
}

@Composable
private fun LectureFaqScreen(
    preferences: SteadyPreferences,
    soundManager: MemeSoundManager,
    steadyState: SteadyState,
    videoId: String,
    videoTitle: String,
    channelName: String,
    description: String,
    transcript: String,
    studyTopic: String,
    onOpenVault: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf<LectureFaqStage>(LectureFaqStage.Loading) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var selectedOption by remember { mutableStateOf<Int?>(null) }
    var correctCount by remember { mutableIntStateOf(0) }
    var pointsEarnedThisQuiz by remember { mutableIntStateOf(0) }
    var markedQuizzed by remember { mutableStateOf(false) }
    var isDraftingPdf by remember { mutableStateOf(false) }
    var savedPdfNote by remember { mutableStateOf<SavedStudyNote?>(null) }
    var pdfError by remember { mutableStateOf<String?>(null) }

    suspend fun loadQuiz() {
        stage = LectureFaqStage.Loading
        currentIndex = 0
        selectedOption = null
        correctCount = 0
        pointsEarnedThisQuiz = 0

        val snapshot = preferences.stateFlow.first()
        if (videoId.isNotBlank() && videoId in snapshot.dopamineWallet.quizzedVideoIdsToday) {
            stage = LectureFaqStage.AlreadyQuizzed
            return
        }
        if (!snapshot.isAiConfigured) {
            stage = LectureFaqStage.NeedsAiKey
            return
        }

        val topicHint = snapshot.currentStudyTopic.ifBlank { studyTopic }
        ByokLlmClient.generateLectureFaqQuiz(
            provider = snapshot.aiProvider,
            apiKey = snapshot.aiApiKey,
            model = snapshot.aiModel,
            videoTitle = videoTitle,
            channelName = channelName,
            description = description,
            transcriptText = transcript,
            studyTopic = topicHint
        ).onSuccess { payload ->
            stage = LectureFaqStage.Active(payload.questions)
        }.onFailure { err ->
            stage = LectureFaqStage.Error(err.message ?: "Failed to generate lecture FAQ quiz.")
        }
    }

    LaunchedEffect(Unit) {
        loadQuiz()
    }

    val wallet = steadyState.dopamineWallet

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SteadyColors.BgPrimary)
            .systemBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top header with wallet badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "STUDY TUBE • 5-FAQ EARN",
                    style = SteadyTypeTokens.SectionHeader.copy(color = SteadyColors.AccentMint)
                )
                Text(
                    text = videoTitle,
                    style = SteadyTypeTokens.RowTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(SteadyColors.SurfaceElevated)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "${wallet.pointsEarnedToday}/${DopamineRules.MAX_DAILY_POINTS} pts • ${wallet.remainingMinutes}m",
                        style = SteadyTypeTokens.MetricMono.copy(color = SteadyColors.AccentMint)
                    )
                }

                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close",
                        tint = SteadyColors.TextMuted
                    )
                }
            }
        }

        when (val s = stage) {
            LectureFaqStage.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(color = SteadyColors.AccentMint, strokeWidth = 2.5.dp)
                        Text(
                            text = "Generating 5 lecture-specific FAQs...",
                            style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                        )
                    }
                }
            }

            LectureFaqStage.AlreadyQuizzed -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SteadyColors.SurfaceElevated)
                            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Already Quizzed Today",
                            style = SteadyTypeTokens.ScreenTitle
                        )
                        Text(
                            text = "You already claimed points from this lecture today. Watch a different lecture to earn more scroll minutes.",
                            style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                        )
                        Button(
                            onClick = onClose,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SteadyColors.AccentMint,
                                contentColor = SteadyColors.BgPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Back to Study Tube", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            LectureFaqStage.NeedsAiKey -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SteadyColors.SurfaceElevated)
                            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "AI Key Required",
                            style = SteadyTypeTokens.ScreenTitle
                        )
                        Text(
                            text = "Configure your Gemini or Groq API key in Vault to generate 5-FAQ quizzes from lectures and earn Dopamine Points.",
                            style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                        )
                        Button(
                            onClick = onOpenVault,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SteadyColors.AccentMint,
                                contentColor = SteadyColors.BgPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open Vault Settings", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onClose,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Close", color = SteadyColors.TextMuted)
                        }
                    }
                }
            }

            is LectureFaqStage.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SteadyColors.SurfaceElevated)
                            .border(1.dp, SteadyColors.SemanticRoastRed.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Quiz Generation Failed",
                            style = SteadyTypeTokens.ScreenTitle.copy(color = SteadyColors.SemanticRoastRed)
                        )
                        Text(
                            text = s.message,
                            style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                        )
                        Button(
                            onClick = { scope.launch { loadQuiz() } },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SteadyColors.AccentMint,
                                contentColor = SteadyColors.BgPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Retry", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onClose,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Close", color = SteadyColors.TextMuted)
                        }
                    }
                }
            }

            is LectureFaqStage.Active -> {
                val questions = s.questions
                val q = questions[currentIndex]
                val answered = selectedOption != null
                val isCorrect = selectedOption == q.correctIndex

                LinearProgressIndicator(
                    progress = { (currentIndex + 1).toFloat() / questions.size.toFloat() },
                    color = SteadyColors.AccentMint,
                    trackColor = SteadyColors.SurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "QUESTION ${currentIndex + 1} OF ${questions.size}",
                        style = SteadyTypeTokens.SectionHeader
                    )

                    Text(
                        text = q.question,
                        style = SteadyTypeTokens.ScreenTitle
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    q.options.forEachIndexed { idx, optionText ->
                        val isSelected = selectedOption == idx
                        val isRightOption = idx == q.correctIndex
                        val borderColor = when {
                            !answered -> SteadyColors.BorderHairline
                            isRightOption -> SteadyColors.AccentMint
                            isSelected -> SteadyColors.SemanticRoastRed
                            else -> SteadyColors.BorderHairline
                        }
                        val bgColor = when {
                            !answered -> SteadyColors.SurfaceElevated
                            isRightOption -> SteadyColors.AccentMint.copy(alpha = 0.14f)
                            isSelected -> SteadyColors.SemanticRoastRed.copy(alpha = 0.14f)
                            else -> SteadyColors.SurfaceElevated
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(bgColor)
                                .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                                .clickable(enabled = !answered) {
                                    selectedOption = idx
                                    scope.launch {
                                        if (!markedQuizzed && videoId.isNotBlank()) {
                                            markedQuizzed = true
                                            preferences.markVideoQuizzedToday(videoId)
                                        }
                                        if (idx == q.correctIndex) {
                                            correctCount += 1
                                            val beforePts = steadyState.dopamineWallet.pointsEarnedToday
                                            val updated = preferences.awardStudyPoints(1)
                                            val delta = (updated.pointsEarnedToday - beforePts).coerceAtLeast(0)
                                            pointsEarnedThisQuiz += delta
                                        } else {
                                            soundManager.playRoastSound(steadyState.soundClips)
                                        }
                                    }
                                }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${'A' + idx}.",
                                style = SteadyTypeTokens.MetricMono.copy(
                                    color = if (answered && isRightOption) SteadyColors.AccentMint else SteadyColors.TextMuted
                                )
                            )
                            Text(
                                text = optionText,
                                style = SteadyTypeTokens.Body,
                                modifier = Modifier.weight(1f)
                            )
                            if (answered && isRightOption) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = SteadyColors.AccentMint,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else if (answered && isSelected) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = SteadyColors.SemanticRoastRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (answered) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isCorrect) SteadyColors.AccentMint.copy(alpha = 0.1f)
                                    else SteadyColors.SemanticRoastRed.copy(alpha = 0.1f)
                                )
                                .border(
                                    1.dp,
                                    if (isCorrect) SteadyColors.AccentMint.copy(alpha = 0.4f)
                                    else SteadyColors.SemanticRoastRed.copy(alpha = 0.4f),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isCorrect) {
                                    if (wallet.pointsEarnedToday >= DopamineRules.MAX_DAILY_POINTS && pointsEarnedThisQuiz == 0) {
                                        "Correct! (Daily 30/30 pts cap reached)"
                                    } else {
                                        "+1 Point (+2m Scroll Time)"
                                    }
                                } else {
                                    q.roastLine
                                },
                                style = SteadyTypeTokens.RowTitle.copy(
                                    color = if (isCorrect) SteadyColors.AccentMint else SteadyColors.SemanticRoastRed
                                )
                            )
                            Text(
                                text = q.explanation,
                                style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                            )
                        }
                    }
                }

                if (answered) {
                    Button(
                        onClick = {
                            if (currentIndex < questions.lastIndex) {
                                currentIndex += 1
                                selectedOption = null
                            } else {
                                stage = LectureFaqStage.Summary(
                                    totalQuestions = questions.size,
                                    correctCount = correctCount,
                                    pointsEarned = pointsEarnedThisQuiz
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SteadyColors.AccentMint,
                            contentColor = SteadyColors.BgPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(
                            text = if (currentIndex < questions.lastIndex) "Next Question" else "Finish & View Wallet",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            is LectureFaqStage.Summary -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SteadyColors.SurfaceElevated)
                            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bolt,
                                contentDescription = null,
                                tint = SteadyColors.AccentMint
                            )
                            Text(
                                text = "Lecture Complete",
                                style = SteadyTypeTokens.ScreenTitle
                            )
                        }

                        Text(
                            text = "Score: ${s.correctCount}/${s.totalQuestions} • Earned +${s.pointsEarned} pts (+${s.pointsEarned * 2}m)",
                            style = SteadyTypeTokens.MetricMono.copy(color = SteadyColors.AccentMint)
                        )

                        Text(
                            text = "Today's Wallet: ${wallet.pointsEarnedToday}/${DopamineRules.MAX_DAILY_POINTS} pts • ${wallet.remainingMinutes}m left",
                            style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                        )

                        if (isDraftingPdf) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    color = SteadyColors.AccentMint,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Drafting revision PDF...",
                                    style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                                )
                            }
                        }

                        if (!pdfError.isNullOrBlank()) {
                            Text(
                                text = pdfError.orEmpty(),
                                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.SemanticRoastRed)
                            )
                        }

                        val readyNote = savedPdfNote
                        if (readyNote != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { StudyPdfGenerator.openPdf(context, readyNote.pdfFilePath) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Open PDF", color = SteadyColors.AccentMint)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val navIntent = Intent(context, MainActivity::class.java).apply {
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                            putExtra(MainActivity.EXTRA_OPEN_TAB, SteadyDestination.Study.route)
                                            putExtra(MainActivity.EXTRA_STUDY_SUBTAB, "NOTES")
                                        }
                                        context.startActivity(navIntent)
                                        onClose()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("View in Notes", color = SteadyColors.TextPrimary)
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    isDraftingPdf = true
                                    pdfError = null
                                    scope.launch {
                                        val latest = preferences.stateFlow.first()
                                        StudyNoteCreator.createAndSaveNote(
                                            context = context,
                                            preferences = preferences,
                                            state = latest,
                                            title = videoTitle,
                                            subject = latest.currentStudyTopic.ifBlank { studyTopic.ifBlank { "General" } },
                                            sourceType = NoteSourceType.YOUTUBE,
                                            sourceLabel = channelName,
                                            description = description,
                                            transcriptText = transcript,
                                            useAiPolish = latest.isAiConfigured
                                        ).onSuccess { created ->
                                            savedPdfNote = created
                                            isDraftingPdf = false
                                        }.onFailure { err ->
                                            pdfError = err.message ?: "Failed to generate PDF."
                                            isDraftingPdf = false
                                        }
                                    }
                                },
                                enabled = !isDraftingPdf,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = SteadyColors.AccentMint,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Make PDF Note", color = SteadyColors.TextPrimary)
                            }
                        }

                        Button(
                            onClick = onClose,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SteadyColors.AccentMint,
                                contentColor = SteadyColors.BgPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("Back to Study Tube", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
