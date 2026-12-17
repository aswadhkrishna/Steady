package com.steady.focus.feature.study.pyq

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.steady.focus.core.data.NoteSourceType
import com.steady.focus.core.data.PyqAttachment
import com.steady.focus.core.data.PyqPredictionResult
import com.steady.focus.core.data.PyqQuestion
import com.steady.focus.core.data.SavedStudyNote
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyTypeTokens
import com.steady.focus.feature.study.StudyPdfGenerator
import com.steady.focus.feature.tutor.data.AiProvider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val QUICK_SUBJECTS = listOf(
    "Physics",
    "Chemistry",
    "Maths",
    "Biology",
    "CS",
    "English",
    "Commerce"
)

private val EXAM_LEVELS = listOf(
    "Plus Two / HSE",
    "Class 10",
    "Degree / General",
    "NEET / JEE"
)

private val TIER_FILTERS = listOf(
    "All",
    "1-2 Marks",
    "3-4 Marks",
    "6-8 Marks"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PyqSection(
    aiConfigured: Boolean,
    aiProvider: AiProvider,
    subject: String,
    examLevel: String,
    pastedText: String,
    attachments: List<PyqAttachment>,
    isProcessingFiles: Boolean,
    isPredicting: Boolean,
    isSavingPdf: Boolean,
    errorMessage: String?,
    prediction: PyqPredictionResult?,
    savedPyqNote: SavedStudyNote?,
    savedNotes: List<SavedStudyNote>,
    onSubjectChange: (String) -> Unit,
    onExamLevelChange: (String) -> Unit,
    onPastedTextChange: (String) -> Unit,
    onAddFiles: (List<Uri>) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onClearError: () -> Unit,
    onPredict: () -> Unit,
    onSaveAsPdf: () -> Unit,
    onOpenSavedNote: (SavedStudyNote) -> Unit
) {
    val context = LocalContext.current

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddFiles(uris)
        }
    }

    val recentPyqs = remember(savedNotes) {
        savedNotes.filter { it.sourceType == NoteSourceType.PYQ }
    }

    val hasBinaryMedia = remember(attachments) {
        attachments.any { it.isBinaryMedia }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Upload & Config Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(SteadyColors.SurfaceElevated)
                .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PYQ EXAM PREDICTOR",
                        style = SteadyTypeTokens.SectionHeader.copy(color = SteadyColors.AccentMint)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Upload 1–3 previous papers or paste questions to predict high-yield Q&A.",
                        style = SteadyTypeTokens.Caption
                    )
                }
            }

            // Subject Quick Chips + Custom Input
            Text(
                text = "SUBJECT",
                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextMuted)
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(QUICK_SUBJECTS) { chip ->
                    val selected = subject.equals(chip, ignoreCase = true)
                    FilterPill(
                        label = chip,
                        selected = selected,
                        onClick = { onSubjectChange(chip) }
                    )
                }
            }

            OutlinedTextField(
                value = subject,
                onValueChange = onSubjectChange,
                label = { Text("Subject Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = steadyFieldColors()
            )

            // Exam Level Chips
            Text(
                text = "EXAM LEVEL",
                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextMuted)
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EXAM_LEVELS) { level ->
                    val selected = examLevel == level
                    FilterPill(
                        label = level,
                        selected = selected,
                        onClick = { onExamLevelChange(level) }
                    )
                }
            }

            // File Picker Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        filePickerLauncher.launch(PyqAttachmentProcessor.SUPPORTED_MIME_TYPES)
                    },
                    enabled = !isProcessingFiles && !isPredicting &&
                        attachments.size < PyqAttachmentProcessor.MAX_FILES,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (isProcessingFiles) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = SteadyColors.AccentMint,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Processing...", color = SteadyColors.TextPrimary)
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AttachFile,
                            contentDescription = null,
                            tint = SteadyColors.AccentMint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = "Pick PDF / Photos / TXT (${attachments.size}/${PyqAttachmentProcessor.MAX_FILES})",
                            color = SteadyColors.TextPrimary
                        )
                    }
                }
            }

            // Attached file chips
            if (attachments.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    attachments.forEach { att ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(SteadyColors.BgPrimary)
                                .border(
                                    1.dp,
                                    SteadyColors.AccentMint.copy(alpha = 0.35f),
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (att.mimeType == "application/pdf") {
                                    Icons.Outlined.PictureAsPdf
                                } else {
                                    Icons.Outlined.Description
                                },
                                contentDescription = null,
                                tint = SteadyColors.AccentMint,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "${att.displayName} (${PyqAttachmentProcessor.formatFileSize(att.sizeBytes)})",
                                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextPrimary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Remove ${att.displayName}",
                                tint = SteadyColors.TextMuted,
                                modifier = Modifier
                                    .size(15.dp)
                                    .clickable { onRemoveAttachment(att.id) }
                            )
                        }
                    }
                }
            }

            // Groq multimodal notice
            if (aiProvider == AiProvider.GROQ && hasBinaryMedia) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SteadyColors.SemanticRoastRed.copy(alpha = 0.12f))
                        .border(
                            1.dp,
                            SteadyColors.SemanticRoastRed.copy(alpha = 0.45f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(12.dp)
                ) {
                    Text(
                        text = "Groq is currently active. PDF & photo reading requires Gemini (add a free Gemini API key in Vault). Pasted PYQ text and .txt files work on Groq.",
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextPrimary)
                    )
                }
            }

            // Optional Paste PYQ Text
            OutlinedTextField(
                value = pastedText,
                onValueChange = onPastedTextChange,
                label = { Text("Paste PYQ Text (Optional — works on Gemini & Groq)") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = steadyFieldColors()
            )

            if (!aiConfigured) {
                Text(
                    text = "Add your Gemini or Groq API key in Vault to run PYQ predictions.",
                    style = SteadyTypeTokens.Caption.copy(color = SteadyColors.SemanticRoastRed)
                )
            }

            if (errorMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SteadyColors.SemanticRoastRed.copy(alpha = 0.12f))
                        .border(
                            1.dp,
                            SteadyColors.SemanticRoastRed.copy(alpha = 0.4f),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { onClearError() }
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = errorMessage,
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextPrimary),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = "Dismiss",
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.SemanticRoastRed)
                    )
                }
            }

            val canPredict = aiConfigured && !isPredicting && !isProcessingFiles &&
                (attachments.isNotEmpty() || pastedText.isNotBlank()) &&
                !(aiProvider == AiProvider.GROQ && hasBinaryMedia && pastedText.isBlank() && attachments.none { !it.isBinaryMedia })

            Button(
                onClick = onPredict,
                enabled = canPredict,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SteadyColors.AccentMint,
                    contentColor = SteadyColors.BgPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isPredicting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = SteadyColors.BgPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Analyzing Paper Patterns...", fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Predict Upcoming Q&A", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Interactive Prediction Viewer
        if (prediction != null) {
            PredictedPaperCard(
                prediction = prediction,
                isSavingPdf = isSavingPdf,
                savedPyqNote = savedPyqNote,
                onSaveAsPdf = onSaveAsPdf,
                onOpenPdf = { path -> StudyPdfGenerator.openPdf(context, path) },
                onSharePdf = { path, title -> StudyPdfGenerator.sharePdf(context, path, title) }
            )
        }

        // Recent PYQ Predictions (Offline History)
        if (recentPyqs.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "RECENT PYQ PREDICTIONS (${recentPyqs.size})",
                    style = SteadyTypeTokens.SectionHeader.copy(color = SteadyColors.AccentMint)
                )

                recentPyqs.forEachIndexed { idx, note ->
                    if (idx > 0) {
                        HorizontalDivider(color = SteadyColors.BorderHairline)
                    }
                    val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                        .format(Date(note.createdAtMillis))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSavedNote(note) }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = note.title,
                                style = SteadyTypeTokens.RowTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${note.subject} • $dateStr",
                                style = SteadyTypeTokens.Caption
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(SteadyColors.BgPrimary)
                                .border(
                                    1.dp,
                                    SteadyColors.AccentMint.copy(alpha = 0.4f),
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "PDF",
                                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PredictedPaperCard(
    prediction: PyqPredictionResult,
    isSavingPdf: Boolean,
    savedPyqNote: SavedStudyNote?,
    onSaveAsPdf: () -> Unit,
    onOpenPdf: (String) -> Unit,
    onSharePdf: (String, String) -> Unit
) {
    var selectedTier by remember(prediction) { mutableStateOf("All") }
    var expandAll by remember(prediction) { mutableStateOf(false) }
    var expandedIndices by remember(prediction) { mutableStateOf(setOf<Int>()) }

    val filteredQuestions = remember(prediction, selectedTier) {
        if (selectedTier == "All") {
            prediction.predictedQuestions
        } else {
            prediction.predictedQuestions.filter { it.marksTier == selectedTier }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SteadyColors.SurfaceElevated)
            .border(1.dp, SteadyColors.AccentMint.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "PREDICTED EXAM PAPER • ${prediction.subject.uppercase(Locale.US)}",
            style = SteadyTypeTokens.SectionHeader.copy(color = SteadyColors.AccentMint)
        )

        Text(
            text = prediction.examTitle,
            style = SteadyTypeTokens.ScreenTitle
        )

        if (prediction.patternInsight.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SteadyColors.BgPrimary)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = prediction.patternInsight,
                    style = SteadyTypeTokens.Body
                )
            }
        }

        if (prediction.repeatedTopics.isNotEmpty()) {
            Text(
                text = "HIGH-FREQUENCY TOPICS",
                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextMuted)
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                prediction.repeatedTopics.forEach { topic ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(SteadyColors.AccentMint.copy(alpha = 0.14f))
                            .border(
                                1.dp,
                                SteadyColors.AccentMint.copy(alpha = 0.3f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = topic,
                            style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                        )
                    }
                }
            }
        }

        // Save & Export A4 PDF + immediate Open/Share
        if (savedPyqNote == null) {
            Button(
                onClick = onSaveAsPdf,
                enabled = !isSavingPdf,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SteadyColors.AccentMint,
                    contentColor = SteadyColors.BgPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isSavingPdf) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = SteadyColors.BgPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Generating A4 PDF...", fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(
                        imageVector = Icons.Outlined.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Save & Export A4 PDF", fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onOpenPdf(savedPyqNote.pdfFilePath) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SteadyColors.AccentMint,
                        contentColor = SteadyColors.BgPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Open PDF", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { onSharePdf(savedPyqNote.pdfFilePath, savedPyqNote.title) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Share", color = SteadyColors.TextPrimary)
                }
            }
        }

        HorizontalDivider(color = SteadyColors.BorderHairline)

        // Tier filter + Expand/Collapse all
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ACTIVE RECALL Q&A (${filteredQuestions.size})",
                style = SteadyTypeTokens.SectionHeader
            )
            TextButton(
                onClick = {
                    val next = !expandAll
                    expandAll = next
                    expandedIndices = if (next) {
                        prediction.predictedQuestions.indices.toSet()
                    } else {
                        emptySet()
                    }
                }
            ) {
                Text(
                    text = if (expandAll) "Collapse All" else "Expand All",
                    style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                )
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(TIER_FILTERS) { tier ->
                FilterPill(
                    label = tier,
                    selected = selectedTier == tier,
                    onClick = { selectedTier = tier }
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            filteredQuestions.forEachIndexed { idx, q ->
                val globalIndex = prediction.predictedQuestions.indexOf(q).takeIf { it >= 0 } ?: idx
                val isExpanded = globalIndex in expandedIndices
                PyqQuestionRow(
                    index = idx + 1,
                    question = q,
                    expanded = isExpanded,
                    onToggle = {
                        expandedIndices = if (isExpanded) {
                            expandedIndices - globalIndex
                        } else {
                            expandedIndices + globalIndex
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PyqQuestionRow(
    index: Int,
    question: PyqQuestion,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val isHigh = question.probability.equals("HIGH", ignoreCase = true)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SteadyColors.BgPrimary)
            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(14.dp))
            .clickable { onToggle() }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isHigh) SteadyColors.AccentMint.copy(alpha = 0.16f)
                            else SteadyColors.SurfaceElevated
                        )
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = question.probability,
                        style = SteadyTypeTokens.Caption.copy(
                            color = if (isHigh) SteadyColors.AccentMint else SteadyColors.TextMuted
                        )
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(SteadyColors.SurfaceElevated)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = question.marksTier,
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextPrimary)
                    )
                }
            }

            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "Hide Answer" else "Reveal Answer",
                tint = SteadyColors.TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }

        Text(
            text = "Q$index. ${question.question}",
            style = SteadyTypeTokens.RowTitle
        )

        if (!expanded) {
            Text(
                text = "Tap to reveal model answer",
                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HorizontalDivider(color = SteadyColors.BorderHairline)
                if (question.whyLikely.isNotBlank()) {
                    Text(
                        text = "Why Likely: ${question.whyLikely}",
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                    )
                }
                Text(
                    text = question.modelAnswer,
                    style = SteadyTypeTokens.Body
                )
            }
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) SteadyColors.AccentMint else SteadyColors.BgPrimary)
            .border(
                1.dp,
                if (selected) SteadyColors.AccentMint else SteadyColors.BorderHairline,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            style = SteadyTypeTokens.Caption.copy(
                color = if (selected) SteadyColors.BgPrimary else SteadyColors.TextPrimary
            )
        )
    }
}

@Composable
private fun steadyFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = SteadyColors.AccentMint,
    unfocusedBorderColor = SteadyColors.BorderHairline,
    focusedTextColor = SteadyColors.TextPrimary,
    unfocusedTextColor = SteadyColors.TextPrimary,
    focusedLabelColor = SteadyColors.AccentMint,
    unfocusedLabelColor = SteadyColors.TextMuted,
    cursorColor = SteadyColors.AccentMint
)
