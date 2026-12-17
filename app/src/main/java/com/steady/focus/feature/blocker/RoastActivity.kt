package com.steady.focus.feature.blocker

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.steady.focus.MainActivity
import com.steady.focus.core.audio.MemeSoundManager
import com.steady.focus.core.data.AppLockMode
import com.steady.focus.core.data.DopamineRules
import com.steady.focus.core.data.MalayalamRoasts
import com.steady.focus.core.data.SoundBucket
import com.steady.focus.core.data.SteadyPreferences
import com.steady.focus.core.data.SteadyState
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyDestination
import com.steady.focus.core.design.SteadyTheme
import com.steady.focus.core.design.SteadyTypeTokens
import com.steady.focus.feature.tutor.data.ByokLlmClient
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class RoastGateReason {
    NORMAL,
    NO_POINTS,
    DAILY_LIMIT_REACHED
}

private enum class PasswordGateStage {
    LOADING,
    QUESTION,
    IMPOSITION
}

private object NoCopyPasteTextToolbar : TextToolbar {
    override val status: TextToolbarStatus = TextToolbarStatus.Hidden
    override fun hide() {}
    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        // Intentionally disabled to prevent copy-paste cheating during 10x imposition.
    }
}

class RoastActivity : ComponentActivity() {

    private lateinit var soundManager: MemeSoundManager
    private lateinit var preferences: SteadyPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenDisplay()

        soundManager = MemeSoundManager(applicationContext)
        preferences = SteadyPreferences(applicationContext)

        val blockedPackage = intent.getStringExtra(EXTRA_BLOCKED_PACKAGE).orEmpty()
        val remainingMillis = intent.getLongExtra(EXTRA_REMAINING_MILLIS, 0L)
        val extraModeName = intent.getStringExtra(EXTRA_LOCK_MODE)
        val extraGateReasonName = intent.getStringExtra(EXTRA_GATE_REASON)
        val appLabel = resolveAppLabel(blockedPackage)

        setContent {
            SteadyTheme {
                val scope = rememberCoroutineScope()
                val headphonesOn = remember { soundManager.areHeadphonesConnected() }

                var steadyState by remember { mutableStateOf<SteadyState?>(null) }
                var effectiveLockMode by remember { mutableStateOf(AppLockMode.QUIZ_PASSWORD) }
                var gateReason by remember { mutableStateOf(RoastGateReason.NORMAL) }
                var playedBucket by remember { mutableStateOf<SoundBucket?>(null) }

                // Hard Block roast state
                val hardRoastText = remember { MalayalamRoasts.random() }

                // Quiz Password & Imposition state
                var stage by remember { mutableStateOf(PasswordGateStage.LOADING) }
                var currentQuestion by remember { mutableStateOf<OneWordQuestion?>(null) }
                var askedQuestions by remember { mutableStateOf<Set<String>>(emptySet()) }
                var answerInput by remember { mutableStateOf("") }
                var impositionCount by remember { mutableIntStateOf(0) }
                var impositionInput by remember { mutableStateOf("") }
                var pasteBlockedHint by remember { mutableStateOf(false) }

                suspend fun loadNextQuestion(state: SteadyState, exclude: Set<String>) {
                    stage = PasswordGateStage.LOADING
                    answerInput = ""
                    impositionCount = 0
                    impositionInput = ""
                    pasteBlockedHint = false

                    val generated = if (state.isAiConfigured) {
                        ByokLlmClient.generateOneWordQuestion(
                            provider = state.aiProvider,
                            apiKey = state.aiApiKey,
                            model = state.aiModel,
                            topic = state.currentStudyTopic,
                            excludeQuestions = exclude
                        ).getOrNull()
                    } else {
                        null
                    }

                    val resolved = generated ?: OfflineQuestionBank.nextFallback(
                        topic = state.currentStudyTopic,
                        excludeQuestions = exclude
                    )
                    currentQuestion = resolved
                    askedQuestions = exclude + resolved.question
                    stage = PasswordGateStage.QUESTION
                }

                LaunchedEffect(Unit) {
                    val state = preferences.stateFlow.first()
                    steadyState = state
                    val modeFromIntent = AppLockMode.entries.firstOrNull { it.name == extraModeName }
                    val resolvedMode = when {
                        state.isSessionActive && state.strictModeEnabled -> AppLockMode.HARD_BLOCK
                        modeFromIntent != null -> modeFromIntent
                        else -> state.appLockMode
                    }
                    effectiveLockMode = resolvedMode

                    val resolvedReason = if (resolvedMode == AppLockMode.HARD_BLOCK) {
                        RoastGateReason.NORMAL
                    } else {
                        val fromIntent = RoastGateReason.entries.firstOrNull { it.name == extraGateReasonName }
                        when {
                            fromIntent != null -> fromIntent
                            state.dopamineWalletEnabled -> {
                                val wallet = state.dopamineWallet.normalizedForToday()
                                when {
                                    wallet.usedScrollSecondsToday >= DopamineRules.MAX_DAILY_SCROLL_SECONDS ->
                                        RoastGateReason.DAILY_LIMIT_REACHED
                                    wallet.remainingScrollSeconds <= 0 ->
                                        RoastGateReason.NO_POINTS
                                    else -> RoastGateReason.NORMAL
                                }
                            }
                            else -> RoastGateReason.NORMAL
                        }
                    }
                    gateReason = resolvedReason

                    if (resolvedMode == AppLockMode.HARD_BLOCK ||
                        resolvedReason == RoastGateReason.NO_POINTS ||
                        resolvedReason == RoastGateReason.DAILY_LIMIT_REACHED
                    ) {
                        playedBucket = soundManager.playRoastSound(state.soundClips)
                    } else {
                        loadNextQuestion(state, emptySet())
                    }
                }

                BackHandler(enabled = true) {
                    returnToFocus()
                }

                val state = steadyState
                if (state == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(SteadyColors.BgPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = SteadyColors.AccentMint)
                    }
                } else if (effectiveLockMode == AppLockMode.HARD_BLOCK) {
                    HardBlockOverlayScreen(
                        blockedAppName = appLabel,
                        roastText = hardRoastText,
                        remainingMinutes = if (remainingMillis > 0L) (remainingMillis / 60_000L).coerceAtLeast(1L) else 0L,
                        playedBucket = playedBucket,
                        headphonesOn = headphonesOn,
                        onBackToFocus = ::returnToFocus,
                        onGoHome = ::goHome
                    )
                } else if (gateReason == RoastGateReason.NO_POINTS || gateReason == RoastGateReason.DAILY_LIMIT_REACHED) {
                    WalletGateOverlayScreen(
                        blockedAppName = appLabel,
                        gateReason = gateReason,
                        roastText = hardRoastText,
                        pointsEarnedToday = state.dopamineWallet.pointsEarnedToday,
                        usedMinutesToday = state.dopamineWallet.usedMinutesToday,
                        playedBucket = playedBucket,
                        headphonesOn = headphonesOn,
                        onOpenStudyTube = ::openStudyTab,
                        onBackToFocus = ::returnToFocus,
                        onGoHome = ::goHome
                    )
                } else {
                    QuizPasswordOverlayScreen(
                        blockedAppName = appLabel,
                        studyTopic = state.currentStudyTopic,
                        unlockMinutes = state.unlockGraceMinutes,
                        stage = stage,
                        question = currentQuestion,
                        answerInput = answerInput,
                        impositionCount = impositionCount,
                        impositionInput = impositionInput,
                        pasteBlockedHint = pasteBlockedHint,
                        playedBucket = playedBucket,
                        headphonesOn = headphonesOn,
                        onAnswerChange = { answerInput = it },
                        onSubmitAnswer = {
                            val q = currentQuestion ?: return@QuizPasswordOverlayScreen
                            if (q.isCorrectAnswer(answerInput)) {
                                scope.launch {
                                    if (blockedPackage.isNotBlank()) {
                                        preferences.grantTemporaryUnlock(blockedPackage, state.unlockGraceMinutes)
                                    }
                                    soundManager.stop()
                                    finish()
                                }
                            } else {
                                playedBucket = soundManager.playRoastSound(state.soundClips)
                                impositionCount = 0
                                impositionInput = ""
                                pasteBlockedHint = false
                                stage = PasswordGateStage.IMPOSITION
                            }
                        },
                        onImpositionInputChange = { newText ->
                            val q = currentQuestion ?: return@QuizPasswordOverlayScreen
                            // Anti-cheat: block multi-character paste jumps
                            if (newText.length - impositionInput.length > 1) {
                                pasteBlockedHint = true
                                return@QuizPasswordOverlayScreen
                            }
                            pasteBlockedHint = false
                            impositionInput = newText
                            if (newText.trim().equals(q.answer.trim(), ignoreCase = true)) {
                                val nextCount = impositionCount + 1
                                impositionInput = ""
                                if (nextCount >= IMPOSITION_TARGET) {
                                    impositionCount = IMPOSITION_TARGET
                                    scope.launch {
                                        loadNextQuestion(state, askedQuestions)
                                    }
                                } else {
                                    impositionCount = nextCount
                                }
                            }
                        },
                        onBackToFocus = ::returnToFocus,
                        onGoHome = ::goHome
                    )
                }
            }
        }
    }

    private fun configureLockScreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun resolveAppLabel(packageName: String): String {
        if (packageName.isBlank()) return "Distracting App"
        return runCatching {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    private fun openStudyTab() {
        soundManager.stop()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_TAB, SteadyDestination.Study.route)
        }
        startActivity(intent)
        finish()
    }

    private fun returnToFocus() {
        soundManager.stop()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        startActivity(intent)
        finish()
    }

    private fun goHome() {
        soundManager.stop()
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    override fun onDestroy() {
        soundManager.stop()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
        const val EXTRA_REMAINING_MILLIS = "extra_remaining_millis"
        const val EXTRA_LOCK_MODE = "extra_lock_mode"
        const val EXTRA_GATE_REASON = "extra_gate_reason"
        private const val IMPOSITION_TARGET = 10
    }
}

@Composable
private fun QuizPasswordOverlayScreen(
    blockedAppName: String,
    studyTopic: String,
    unlockMinutes: Int,
    stage: PasswordGateStage,
    question: OneWordQuestion?,
    answerInput: String,
    impositionCount: Int,
    impositionInput: String,
    pasteBlockedHint: Boolean,
    playedBucket: SoundBucket?,
    headphonesOn: Boolean,
    onAnswerChange: (String) -> Unit,
    onSubmitAnswer: () -> Unit,
    onImpositionInputChange: (String) -> Unit,
    onBackToFocus: () -> Unit,
    onGoHome: () -> Unit
) {
    val isImposition = stage == PasswordGateStage.IMPOSITION
    val borderColor = if (isImposition) {
        SteadyColors.SemanticRoastRed.copy(alpha = 0.55f)
    } else {
        SteadyColors.AccentMint.copy(alpha = 0.35f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SteadyColors.BgPrimary)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(SteadyColors.SurfaceGlass)
                .border(1.dp, borderColor, RoundedCornerShape(28.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (isImposition) {
                            SteadyColors.SemanticRoastRed.copy(alpha = 0.16f)
                        } else {
                            SteadyColors.AccentMint.copy(alpha = 0.14f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isImposition) Icons.Outlined.EditNote else Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = if (isImposition) SteadyColors.SemanticRoastRed else SteadyColors.AccentMint,
                    modifier = Modifier.size(26.dp)
                )
            }

            Text(
                text = if (isImposition) "10X IMPOSITION LOCK" else "$blockedAppName LOCKED",
                style = SteadyTypeTokens.SectionHeader.copy(
                    color = if (isImposition) SteadyColors.SemanticRoastRed else SteadyColors.AccentMint
                ),
                textAlign = TextAlign.Center
            )

            val topicLabel = studyTopic.trim().ifEmpty { "General Study Basics" }
            Text(
                text = "Topic: $topicLabel",
                style = SteadyTypeTokens.Caption,
                textAlign = TextAlign.Center
            )

            when (stage) {
                PasswordGateStage.LOADING -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    CircularProgressIndicator(color = SteadyColors.AccentMint)
                    Text(
                        text = "Generating One-Word Password question...",
                        style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                PasswordGateStage.QUESTION -> {
                    val q = question ?: return@Column
                    Text(
                        text = q.question,
                        style = SteadyTypeTokens.ScreenTitle,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "Answer in 1 word to unlock for $unlockMinutes min",
                        style = SteadyTypeTokens.Caption,
                        textAlign = TextAlign.Center
                    )

                    OutlinedTextField(
                        value = answerInput,
                        onValueChange = onAnswerChange,
                        singleLine = true,
                        label = { Text("One-word answer") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onSubmitAnswer() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SteadyColors.AccentMint,
                            unfocusedBorderColor = SteadyColors.BorderHairline,
                            focusedTextColor = SteadyColors.TextPrimary,
                            unfocusedTextColor = SteadyColors.TextPrimary,
                            focusedLabelColor = SteadyColors.AccentMint,
                            unfocusedLabelColor = SteadyColors.TextMuted,
                            cursorColor = SteadyColors.AccentMint
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = onSubmitAnswer,
                        enabled = answerInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SteadyColors.AccentMint,
                            contentColor = SteadyColors.BgPrimary
                        )
                    ) {
                        Text(
                            text = "Unlock $blockedAppName",
                            style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.BgPrimary)
                        )
                    }
                }

                PasswordGateStage.IMPOSITION -> {
                    val q = question ?: return@Column
                    Text(
                        text = q.roastLine,
                        style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.SemanticRoastRed),
                        textAlign = TextAlign.Center
                    )

                    if (playedBucket != null) {
                        AudioRoutePill(playedBucket = playedBucket, headphonesOn = headphonesOn)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SteadyColors.SurfaceElevated)
                            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "CORRECT ANSWER: ${q.answer}",
                            style = SteadyTypeTokens.MetricMono.copy(
                                color = SteadyColors.AccentMint,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = q.memorizeLine,
                            style = SteadyTypeTokens.Body
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Write \"${q.answer}\" 10 times",
                            style = SteadyTypeTokens.Caption
                        )
                        Text(
                            text = "$impositionCount / 10",
                            style = SteadyTypeTokens.MetricMono.copy(
                                color = SteadyColors.SemanticRoastRed,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }

                    LinearProgressIndicator(
                        progress = { (impositionCount / 10f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = SteadyColors.SemanticRoastRed,
                        trackColor = SteadyColors.SurfaceElevated
                    )

                    CompositionLocalProvider(LocalTextToolbar provides NoCopyPasteTextToolbar) {
                        OutlinedTextField(
                            value = impositionInput,
                            onValueChange = onImpositionInputChange,
                            singleLine = true,
                            label = { Text("Type \"${q.answer}\" manually") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SteadyColors.SemanticRoastRed,
                                unfocusedBorderColor = SteadyColors.BorderHairline,
                                focusedTextColor = SteadyColors.TextPrimary,
                                unfocusedTextColor = SteadyColors.TextPrimary,
                                focusedLabelColor = SteadyColors.SemanticRoastRed,
                                unfocusedLabelColor = SteadyColors.TextMuted,
                                cursorColor = SteadyColors.SemanticRoastRed
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (pasteBlockedHint) {
                        Text(
                            text = "Paste blocked! Type each character to memorize.",
                            style = SteadyTypeTokens.Caption.copy(color = SteadyColors.SemanticRoastRed),
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Text(
                            text = "Completing 10/10 loads a fresh question to unlock.",
                            style = SteadyTypeTokens.Caption,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onBackToFocus,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "Back to Steady",
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextPrimary)
                    )
                }
                TextButton(
                    onClick = onGoHome,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Text(
                        text = "Exit to Home",
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextMuted)
                    )
                }
            }
        }
    }
}

@Composable
private fun HardBlockOverlayScreen(
    blockedAppName: String,
    roastText: String,
    remainingMinutes: Long,
    playedBucket: SoundBucket?,
    headphonesOn: Boolean,
    onBackToFocus: () -> Unit,
    onGoHome: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SteadyColors.BgPrimary)
            .systemBarsPadding()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(SteadyColors.SurfaceGlass)
                .border(
                    width = 1.dp,
                    color = SteadyColors.SemanticRoastRed.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(SteadyColors.SemanticRoastRed.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Block,
                    contentDescription = "Blocked",
                    tint = SteadyColors.SemanticRoastRed,
                    modifier = Modifier.size(28.dp)
                )
            }

            Text(
                text = "$blockedAppName IS BLOCKED",
                style = SteadyTypeTokens.SectionHeader.copy(color = SteadyColors.SemanticRoastRed),
                textAlign = TextAlign.Center
            )

            Text(
                text = roastText,
                style = SteadyTypeTokens.ScreenTitle,
                textAlign = TextAlign.Center
            )

            if (remainingMinutes > 0L) {
                Text(
                    text = "$remainingMinutes min remaining in focus session",
                    style = SteadyTypeTokens.Caption,
                    textAlign = TextAlign.Center
                )
            }

            if (playedBucket != null) {
                AudioRoutePill(playedBucket = playedBucket, headphonesOn = headphonesOn)
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = onBackToFocus,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SteadyColors.AccentMint,
                    contentColor = SteadyColors.BgPrimary
                )
            ) {
                Text(
                    text = "Back to Focus",
                    style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.BgPrimary)
                )
            }

            OutlinedButton(
                onClick = onGoHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = "Exit to Home",
                    style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                )
            }
        }
    }
}

@Composable
private fun AudioRoutePill(
    playedBucket: SoundBucket,
    headphonesOn: Boolean
) {
    val label = when (playedBucket) {
        SoundBucket.EXPLICIT -> "Explicit audio routed to headphones"
        SoundBucket.CLEAN -> if (headphonesOn) "Clean roast clip" else "Speaker-safe clean clip"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(SteadyColors.SurfaceElevated)
            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = if (headphonesOn) Icons.Outlined.Headphones else Icons.Outlined.VolumeUp,
            contentDescription = null,
            tint = SteadyColors.TextMuted,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            style = SteadyTypeTokens.Caption
        )
    }
}

@Composable
private fun WalletGateOverlayScreen(
    blockedAppName: String,
    gateReason: RoastGateReason,
    roastText: String,
    pointsEarnedToday: Int,
    usedMinutesToday: Int,
    playedBucket: SoundBucket?,
    headphonesOn: Boolean,
    onOpenStudyTube: () -> Unit,
    onBackToFocus: () -> Unit,
    onGoHome: () -> Unit
) {
    val isDailyLimit = gateReason == RoastGateReason.DAILY_LIMIT_REACHED
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SteadyColors.BgPrimary)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 32.dp)
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(SteadyColors.SemanticRoastRed.copy(alpha = 0.14f))
                    .border(1.dp, SteadyColors.SemanticRoastRed.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Block,
                    contentDescription = null,
                    tint = SteadyColors.SemanticRoastRed,
                    modifier = Modifier.size(34.dp)
                )
            }

            Text(
                text = if (isDailyLimit) "DAILY 1H LIMIT REACHED" else "0M SCROLL TIME LEFT",
                style = SteadyTypeTokens.SectionHeader.copy(color = SteadyColors.SemanticRoastRed)
            )

            Text(
                text = "$blockedAppName is Locked",
                style = SteadyTypeTokens.ScreenTitle,
                textAlign = TextAlign.Center
            )

            Text(
                text = if (isDailyLimit) {
                    "You used all $usedMinutesToday/60 minutes of scroll time today. Cannot unlock until tomorrow."
                } else {
                    "Your Dopamine Wallet is empty ($pointsEarnedToday/30 pts earned today). Watch a lecture & pass the 5-FAQ quiz in Study Tube to earn 2m per point."
                },
                style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted),
                textAlign = TextAlign.Center
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = roastText,
                    style = SteadyTypeTokens.Body,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (playedBucket != null) {
                AudioRoutePill(playedBucket = playedBucket, headphonesOn = headphonesOn)
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (!isDailyLimit) {
                Button(
                    onClick = onOpenStudyTube,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SteadyColors.AccentMint,
                        contentColor = SteadyColors.BgPrimary
                    )
                ) {
                    Text(
                        text = "Open Study Tube to Earn",
                        style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.BgPrimary)
                    )
                }
            } else {
                Button(
                    onClick = onBackToFocus,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SteadyColors.AccentMint,
                        contentColor = SteadyColors.BgPrimary
                    )
                ) {
                    Text(
                        text = "Back to Steady",
                        style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.BgPrimary)
                    )
                }
            }

            OutlinedButton(
                onClick = onGoHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = "Exit to Home",
                    style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                )
            }
        }
    }
}
