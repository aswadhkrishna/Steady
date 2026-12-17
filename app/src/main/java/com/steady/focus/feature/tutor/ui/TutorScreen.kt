package com.steady.focus.feature.tutor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyTypeTokens
import com.steady.focus.feature.tutor.data.ChatMessage
import com.steady.focus.feature.tutor.data.ChatRole

private val QUICK_PROMPTS = listOf(
    "Explain simply",
    "Give 2 examples",
    "Key formulas",
    "Common exam traps"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TutorScreen(
    onOpenVault: () -> Unit,
    onNavigateToFocus: () -> Unit,
    viewModel: TutorViewModel = viewModel(),
    quizViewModel: QuizViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val quizState by quizViewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    var showQuizSheet by remember { mutableStateOf(false) }
    var copiedMessageId by remember { mutableStateOf<String?>(null) }

    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    if (showQuizSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                quizViewModel.stopAudio()
                showQuizSheet = false
            },
            sheetState = sheetState,
            containerColor = SteadyColors.BgPrimary
        ) {
            QuizContent(
                state = quizState,
                onTopicChange = quizViewModel::updateTopicInput,
                onSubmitTopic = quizViewModel::submitTopicAndGenerate,
                onSelectOption = quizViewModel::selectOption,
                onNextQuestion = quizViewModel::nextQuestion,
                onRetryQuiz = quizViewModel::retryFreshQuiz,
                onUnlockBreak = {
                    quizViewModel.stopAudio()
                    showQuizSheet = false
                },
                onAddRevisionLock = {
                    quizViewModel.startFiveMinuteRevisionLock {
                        showQuizSheet = false
                        onNavigateToFocus()
                    }
                },
                onEndSessionAnyway = {
                    quizViewModel.stopAudio()
                    showQuizSheet = false
                },
                onOpenVaultSettings = {
                    quizViewModel.stopAudio()
                    showQuizSheet = false
                    onOpenVault()
                },
                modifier = Modifier.padding(bottom = 24.dp)
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SteadyColors.BgPrimary)
            .statusBarsPadding()
            .then(if (imeOpen) Modifier.imePadding() else Modifier.padding(bottom = 104.dp))
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Tutor",
                    style = SteadyTypeTokens.ScreenTitle
                )
                Text(
                    text = if (state.isAiConfigured) {
                        "${state.aiProvider.displayName} · ${state.aiModel}"
                    } else {
                        "BYOK key not set"
                    },
                    style = SteadyTypeTokens.Caption.copy(
                        color = if (state.isAiConfigured) SteadyColors.AccentMint else SteadyColors.TextMuted
                    )
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.messages.isNotEmpty()) {
                    IconButton(onClick = viewModel::clearChat) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Clear Chat",
                            tint = SteadyColors.TextMuted
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(SteadyColors.AccentMint.copy(alpha = 0.14f))
                        .border(1.dp, SteadyColors.AccentMint.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .clickable {
                            quizViewModel.resetForManualLaunch()
                            showQuizSheet = true
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Quiz,
                        contentDescription = null,
                        tint = SteadyColors.AccentMint,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Quick Quiz",
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                    )
                }
            }
        }

        // Quick Topic & Prompt Pill Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.currentStudyTopic.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(SteadyColors.AccentMint.copy(alpha = 0.12f))
                        .border(1.dp, SteadyColors.AccentMint.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Topic: ${state.currentStudyTopic}",
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                    )
                }
            }

            QUICK_PROMPTS.forEach { prompt ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(SteadyColors.SurfaceElevated)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(14.dp))
                        .clickable(enabled = !state.isSending) { viewModel.sendQuickPrompt(prompt) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = prompt,
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextMuted)
                    )
                }
            }
        }

        // Messages
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(SteadyColors.SurfaceElevated)
                            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(20.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (state.isAiConfigured) "Ask a study doubt" else "Connect your own AI key",
                            style = SteadyTypeTokens.RowTitle
                        )
                        Text(
                            text = if (state.isAiConfigured) {
                                "Fast, distraction-free explanations using your own ${state.aiProvider.displayName} key."
                            } else {
                                "Add a free Gemini or Groq API key in Vault to unlock Study Chat and Break-Gate Quizzes."
                            },
                            style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                        )
                        if (!state.isAiConfigured) {
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(
                                text = "Open Vault AI Settings ->",
                                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint),
                                modifier = Modifier.clickable(onClick = onOpenVault)
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.messages, key = { it.id }) { msg ->
                        ChatBubble(
                            message = msg,
                            copied = copiedMessageId == msg.id,
                            onCopy = {
                                clipboard.setText(AnnotatedString(msg.content))
                                copiedMessageId = msg.id
                            },
                            onSavePdf = {
                                viewModel.saveMessageAsPdfNote(msg) { res ->
                                    res.onSuccess { title ->
                                        android.widget.Toast.makeText(
                                            context,
                                            "Saved PDF: $title",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }.onFailure {
                                        android.widget.Toast.makeText(
                                            context,
                                            "Failed to save PDF.",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        )
                    }
                    if (state.isSending) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = SteadyColors.AccentMint,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Thinking...",
                                    style = SteadyTypeTokens.Caption
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.errorMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SteadyColors.SemanticRoastRed.copy(alpha = 0.14f))
                    .border(1.dp, SteadyColors.SemanticRoastRed.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .clickable(onClick = viewModel::dismissError)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = state.errorMessage.orEmpty(),
                    style = SteadyTypeTokens.Caption.copy(color = SteadyColors.SemanticRoastRed),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Dismiss",
                    style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextMuted)
                )
            }
        }

        // Input Dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = state.inputText,
                onValueChange = viewModel::updateInput,
                placeholder = {
                    Text(
                        text = "Ask anything about your topic...",
                        style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                    )
                },
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { viewModel.sendCurrentInput() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = SteadyColors.TextPrimary,
                    unfocusedTextColor = SteadyColors.TextPrimary,
                    focusedBorderColor = SteadyColors.AccentMint,
                    unfocusedBorderColor = SteadyColors.BorderHairline,
                    focusedContainerColor = SteadyColors.SurfaceElevated,
                    unfocusedContainerColor = SteadyColors.SurfaceElevated,
                    cursorColor = SteadyColors.AccentMint
                ),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f)
            )

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (state.inputText.isNotBlank() && !state.isSending) {
                            SteadyColors.AccentMint
                        } else {
                            SteadyColors.SurfaceElevated
                        }
                    )
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                    .clickable(enabled = state.inputText.isNotBlank() && !state.isSending) {
                        viewModel.sendCurrentInput()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Send,
                    contentDescription = "Send",
                    tint = if (state.inputText.isNotBlank() && !state.isSending) {
                        SteadyColors.BgPrimary
                    } else {
                        SteadyColors.TextMuted
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    copied: Boolean,
    onCopy: () -> Unit,
    onSavePdf: () -> Unit = {}
) {
    val isUser = message.role == ChatRole.USER
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    if (isUser) SteadyColors.AccentMint.copy(alpha = 0.12f)
                    else SteadyColors.SurfaceElevated
                )
                .border(
                    width = 1.dp,
                    color = if (isUser) SteadyColors.AccentMint.copy(alpha = 0.35f)
                    else SteadyColors.BorderHairline,
                    shape = RoundedCornerShape(18.dp)
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = message.content,
                style = SteadyTypeTokens.Body
            )
            if (!isUser) {
                Row(
                    modifier = Modifier.align(Alignment.End),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onSavePdf)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = "Save PDF",
                            tint = SteadyColors.AccentMint,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Save PDF",
                            style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onCopy)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copy",
                            tint = if (copied) SteadyColors.AccentMint else SteadyColors.TextMuted,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (copied) "Copied" else "Copy",
                            style = SteadyTypeTokens.Caption.copy(
                                color = if (copied) SteadyColors.AccentMint else SteadyColors.TextMuted
                            )
                        )
                    }
                }
            }
        }
    }
}
