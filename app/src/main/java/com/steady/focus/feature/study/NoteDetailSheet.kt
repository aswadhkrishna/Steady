package com.steady.focus.feature.study

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.widget.Toast
import com.steady.focus.core.data.SavedStudyNote
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyTypeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteDetailSheet(
    note: SavedStudyNote,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        if (destUri != null) {
            StudyPdfGenerator.copyPdfToUri(context, note.pdfFilePath, destUri)
                .onSuccess {
                    Toast.makeText(context, "Saved PDF to Downloads/Files.", Toast.LENGTH_SHORT).show()
                }
                .onFailure {
                    Toast.makeText(context, "Failed to save PDF.", Toast.LENGTH_SHORT).show()
                }
        }
    }

    val dateStr = SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.getDefault())
        .format(Date(note.createdAtMillis))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SteadyColors.SurfaceElevated,
        contentColor = SteadyColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${note.sourceType.name} • ${note.subject.uppercase(Locale.US)}",
                    style = SteadyTypeTokens.SectionHeader.copy(color = SteadyColors.AccentMint)
                )
                Text(
                    text = dateStr,
                    style = SteadyTypeTokens.Caption
                )
            }

            Text(
                text = note.title,
                style = SteadyTypeTokens.ScreenTitle
            )

            if (note.sourceLabel.isNotBlank()) {
                Text(
                    text = "Source: ${note.sourceLabel}",
                    style = SteadyTypeTokens.Caption
                )
            }

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { StudyPdfGenerator.openPdf(context, note.pdfFilePath) },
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
                    onClick = { StudyPdfGenerator.sharePdf(context, note.pdfFilePath, note.title) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Share", color = SteadyColors.TextPrimary)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        val safeName = note.title.replace(Regex("[^A-Za-z0-9_ -]"), "")
                            .trim()
                            .ifBlank { "steady_note" }
                            .take(40) + ".pdf"
                        saveDocumentLauncher.launch(safeName)
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Save to Downloads", color = SteadyColors.TextPrimary)
                }

                TextButton(
                    onClick = {
                        onDelete(note.id)
                        onDismiss()
                    }
                ) {
                    Text("Delete", color = SteadyColors.SemanticRoastRed)
                }
            }

            // Formatted note content
            val structured = note.structuredNote
            if (structured != null) {
                if (structured.summary.isNotBlank()) {
                    NoteSectionBlock(title = "SUMMARY") {
                        Text(text = structured.summary, style = SteadyTypeTokens.Body)
                    }
                }
                if (structured.keyDefinitions.isNotEmpty()) {
                    NoteSectionBlock(title = "KEY DEFINITIONS") {
                        structured.keyDefinitions.forEach { def ->
                            Text(
                                text = "• ${def.term}: ${def.definition}",
                                style = SteadyTypeTokens.Body
                            )
                        }
                    }
                }
                if (structured.revisionPoints.isNotEmpty()) {
                    NoteSectionBlock(title = "CORE REVISION POINTS") {
                        structured.revisionPoints.forEach { point ->
                            Text(text = "• $point", style = SteadyTypeTokens.Body)
                        }
                    }
                }
                if (structured.formulasOrFacts.isNotEmpty()) {
                    NoteSectionBlock(title = "FORMULAS & FACTS") {
                        structured.formulasOrFacts.forEach { fact ->
                            Text(text = "▸ $fact", style = SteadyTypeTokens.Body)
                        }
                    }
                }
                if (structured.likelyExamQuestions.isNotEmpty()) {
                    NoteSectionBlock(title = "LIKELY EXAM QUESTIONS") {
                        structured.likelyExamQuestions.forEachIndexed { idx, q ->
                            Text(text = "${idx + 1}. $q", style = SteadyTypeTokens.Body)
                        }
                    }
                }
            } else if (note.rawBody.isNotBlank()) {
                NoteSectionBlock(title = "NOTES") {
                    Text(text = note.rawBody, style = SteadyTypeTokens.Body)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun NoteSectionBlock(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SteadyColors.BgPrimary)
            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            style = SteadyTypeTokens.SectionHeader.copy(color = SteadyColors.AccentMint)
        )
        content()
    }
}
