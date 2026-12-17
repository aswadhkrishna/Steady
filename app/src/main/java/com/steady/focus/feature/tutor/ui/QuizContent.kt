package com.steady.focus.feature.tutor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.steady.focus.core.data.SoundBucket
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyTypeTokens
import java.util.Locale

private val TOPIC_SUGGESTIONS = listOf(
    "Accountancy - Depreciation",
    "Economics - Supply & Demand",
    "Physics - Laws of Motion",
    "Organic Chemistry",
    "DSA - Trees & Graphs"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuizContent(
    state: QuizUiState,
    onTopicChange: (String) -> Unit,
    onSubmitTopic: () -> Unit,
    onSelectOption: (Int) -> Unit,
    onNextQuestion: () -> Unit,
    onRetryQuiz: () -> Unit,
    onUnlockBreak: () -> Unit,
    onAddRevisionLock: () -> Unit,
    onEndSessionAnyway: () -> Unit,
    onOpenVaultSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        when (val stage = state.stage) {
            is QuizStage.TopicCheckIn -> {
                Text(
                    text = "BREAK-GATE CHECK-IN",
                    style = SteadyTypeTokens.SectionHeader.copy(color = SteadyColors.AccentMint)
                )
                Text(
                    text = "Ippo enthaanu padikkunnath?",
                    style = SteadyTypeTokens.ScreenTitle
                )
                Text(
                    text = "Tell Steady what you studied so it can generate 3 quick recall questions.",
                    style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                )

                OutlinedTextField(
                    value = state.topicInput,
                    onValueChange = onTopicChange,
                    placeholder = {
                        Text(
                            text = "e.g., Accountancy - Depreciation",
                            style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = SteadyColors.TextPrimary,
                        unfocusedTextColor = SteadyColors.TextPrimary,
                        focusedBorderColor = SteadyColors.AccentMint,
                        unfocusedBorderColor = SteadyColors.BorderHairline,
                        focusedContainerColor = SteadyColors.SurfaceElevated,
                        unfocusedContainerColor = SteadyColors.SurfaceElevated,
                        cursorColor = SteadyColors.AccentMint
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TOPIC_SUGGESTIONS.forEach { suggestion ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(SteadyColors.SurfaceElevated)
                                .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(14.dp))
                                .clickable { onTopicChange(suggestion) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = suggestion,
                                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextMuted)
                            )
                        }
                    }
                }

                Button(
                    onClick = onSubmitTopic,
                    enabled = state.topicInput.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SteadyColors.AccentMint,
                        contentColor = SteadyColors.BgPrimary,
                        disabledContainerColor = SteadyColors.SurfaceElevated,
                        disabledContentColor = SteadyColors.TextMuted
                    )
                ) {
                    Text(
                        text = "Generate 3 Questions",
                        style = SteadyTypeTokens.RowTitle.copy(
                            color = if (state.topicInput.isNotBlank()) SteadyColors.BgPrimary else SteadyColors.TextMuted
                        )
                    )
                }
            }

            is QuizStage.Loading -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(
                        color = SteadyColors.AccentMint,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = "Generating 3 questions...",
                        style = SteadyTypeTokens.RowTitle
                    )
                    Text(
                        text = state.activeTopic,
                        style = SteadyTypeTokens.Caption
                    )
                }
            }

            is QuizStage.Questioning -> {
                val question = state.currentQuestion ?: return@Column
                val selected = state.selectedOptionIndex
                val isAnswered = selected != null

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.activeTopic.uppercase(Locale.US),
                        style = SteadyTypeTokens.SectionHeader,
                        maxLines = 1,
                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                    )
                    Text(
                        text = String.format(Locale.US, "%02d / %02d", state.currentIndex + 1, state.questions.size),
                        style = SteadyTypeTokens.MetricMono.copy(color = SteadyColors.AccentMint)
                    )
                }

                Text(
                    text = question.question,
                    style = SteadyTypeTokens.ScreenTitle
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    question.options.forEachIndexed { index, optionText ->
                        val isSelected = selected == index
                        val isCorrectOption = index == question.correctIndex

                        val borderColor = when {
                            !isAnswered -> SteadyColors.BorderHairline
                            isCorrectOption -> SteadyColors.AccentMint
                            isSelected -> SteadyColors.SemanticRoastRed
                            else -> SteadyColors.BorderHairline
                        }
                        val bgColor = when {
                            !isAnswered -> SteadyColors.SurfaceElevated
                            isCorrectOption -> SteadyColors.AccentMint.copy(alpha = 0.12f)
                            isSelected -> SteadyColors.SemanticRoastRed.copy(alpha = 0.14f)
                            else -> SteadyColors.SurfaceElevated
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(bgColor)
                                .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                                .clickable(enabled = !isAnswered) { onSelectOption(index) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = optionText,
                                style = SteadyTypeTokens.Body,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            if (isAnswered && isCorrectOption) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = "Correct",
                                    tint = SteadyColors.AccentMint,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else if (isAnswered && isSelected) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Wrong",
                                    tint = SteadyColors.SemanticRoastRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (isAnswered) {
                    val gotItRight = selected == question.correctIndex
                    if (!gotItRight) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(SteadyColors.SemanticRoastRed.copy(alpha = 0.12f))
                                .border(1.dp, SteadyColors.SemanticRoastRed.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = question.roastLine,
                                style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.SemanticRoastRed)
                            )
                            if (state.lastPlayedBucket != null) {
                                val audioLabel = when (state.lastPlayedBucket) {
                                    SoundBucket.EXPLICIT -> "Explicit roast audio -> headphones"
                                    SoundBucket.CLEAN -> if (state.headphonesConnected) "Clean roast clip" else "Speaker-safe clean clip"
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (state.headphonesConnected) Icons.Outlined.Headphones else Icons.Outlined.VolumeUp,
                                        contentDescription = null,
                                        tint = SteadyColors.TextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(text = audioLabel, style = SteadyTypeTokens.Caption)
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SteadyColors.SurfaceElevated)
                            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Text(
                            text = question.explanation,
                            style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                        )
                    }

                    Button(
                        onClick = onNextQuestion,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SteadyColors.AccentMint,
                            contentColor = SteadyColors.BgPrimary
                        )
                    ) {
                        val isLast = state.currentIndex + 1 >= state.questions.size
                        Text(
                            text = if (isLast) "See Results" else "Next Question",
                            style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.BgPrimary)
                        )
                    }
                }
            }

            is QuizStage.Summary -> {
                val passed = state.passed
                val accent = if (passed) SteadyColors.AccentMint else SteadyColors.SemanticRoastRed

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(SteadyColors.SurfaceElevated)
                        .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (passed) "BREAK UNLOCKED" else "REVISION REQUIRED",
                        style = SteadyTypeTokens.SectionHeader.copy(color = accent)
                    )
                    Text(
                        text = "${state.correctCount}/${state.questions.size}",
                        style = SteadyTypeTokens.TimerDisplay.copy(color = accent)
                    )
                    Text(
                        text = if (passed) {
                            "Solid recall on ${state.activeTopic}. Take a clean 5-minute break."
                        } else {
                            "Ithokke oru paditham aano? Score ${state.correctCount}/3 won't cut it. Lock in for 5 more minutes or prove yourself on a fresh quiz."
                        },
                        style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                    )
                }

                if (passed) {
                    Button(
                        onClick = onUnlockBreak,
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
                            text = if (state.isManualMode) "Done" else "Break Unlocked (5m)",
                            style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.BgPrimary)
                        )
                    }
                } else {
                    Button(
                        onClick = onAddRevisionLock,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SteadyColors.SemanticRoastRed,
                            contentColor = SteadyColors.TextPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Add 5m Revision Lock",
                            style = SteadyTypeTokens.RowTitle
                        )
                    }

                    OutlinedButton(
                        onClick = onRetryQuiz,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            tint = SteadyColors.AccentMint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Retry Fresh Quiz",
                            style = SteadyTypeTokens.Body.copy(color = SteadyColors.AccentMint)
                        )
                    }
                }
            }

            is QuizStage.Fallback -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(SteadyColors.SurfaceElevated)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(24.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = SteadyColors.SemanticRoastRed,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Break-Gate Unavailable",
                        style = SteadyTypeTokens.ScreenTitle
                    )
                    Text(
                        text = stage.message,
                        style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                    )
                }

                Button(
                    onClick = onEndSessionAnyway,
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
                        text = if (state.isManualMode) "Close" else "End Session Anyway",
                        style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.BgPrimary)
                    )
                }

                OutlinedButton(
                    onClick = onOpenVaultSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = "Open Vault AI Settings",
                        style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextPrimary)
                    )
                }
            }
        }
    }
}
