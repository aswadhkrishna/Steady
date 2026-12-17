package com.steady.focus.feature.study

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyTypeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddNoteSheet(
    isGenerating: Boolean,
    aiConfigured: Boolean,
    errorMessage: String?,
    onSaveNote: (title: String, subject: String, body: String, aiPolish: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var aiPolish by remember { mutableStateOf(aiConfigured) }

    ModalBottomSheet(
        onDismissRequest = { if (!isGenerating) onDismiss() },
        sheetState = sheetState,
        containerColor = SteadyColors.SurfaceElevated,
        contentColor = SteadyColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "New Study Note + A4 PDF",
                style = SteadyTypeTokens.ScreenTitle
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title", style = SteadyTypeTokens.Caption) },
                placeholder = { Text("e.g., Depreciation Methods", style = SteadyTypeTokens.Caption) },
                singleLine = true,
                enabled = !isGenerating,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SteadyColors.AccentMint,
                    unfocusedBorderColor = SteadyColors.BorderHairline,
                    focusedTextColor = SteadyColors.TextPrimary,
                    unfocusedTextColor = SteadyColors.TextPrimary,
                    cursorColor = SteadyColors.AccentMint
                ),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                label = { Text("Subject Tag", style = SteadyTypeTokens.Caption) },
                placeholder = { Text("e.g., Accountancy, Physics", style = SteadyTypeTokens.Caption) },
                singleLine = true,
                enabled = !isGenerating,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SteadyColors.AccentMint,
                    unfocusedBorderColor = SteadyColors.BorderHairline,
                    focusedTextColor = SteadyColors.TextPrimary,
                    unfocusedTextColor = SteadyColors.TextPrimary,
                    cursorColor = SteadyColors.AccentMint
                ),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("Note Content", style = SteadyTypeTokens.Caption) },
                placeholder = { Text("Paste or type your study notes...", style = SteadyTypeTokens.Caption) },
                minLines = 5,
                maxLines = 10,
                enabled = !isGenerating,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SteadyColors.AccentMint,
                    unfocusedBorderColor = SteadyColors.BorderHairline,
                    focusedTextColor = SteadyColors.TextPrimary,
                    unfocusedTextColor = SteadyColors.TextPrimary,
                    cursorColor = SteadyColors.AccentMint
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SteadyColors.BgPrimary)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI Polish into Exam Notes",
                        style = SteadyTypeTokens.RowTitle
                    )
                    Text(
                        text = if (aiConfigured) {
                            "Structures into summary, definitions, bullet points & exam Qs."
                        } else {
                            "Configure Gemini/Groq API key in Vault to enable AI polish."
                        },
                        style = SteadyTypeTokens.Caption
                    )
                }
                Switch(
                    checked = aiPolish && aiConfigured,
                    onCheckedChange = { if (aiConfigured) aiPolish = it },
                    enabled = aiConfigured && !isGenerating,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SteadyColors.BgPrimary,
                        checkedTrackColor = SteadyColors.AccentMint
                    )
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = SteadyTypeTokens.Caption.copy(color = SteadyColors.SemanticRoastRed)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isGenerating,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel", color = SteadyColors.TextMuted)
                }

                Button(
                    onClick = {
                        onSaveNote(
                            title.trim().ifBlank { "Study Note" },
                            subject.trim().ifBlank { "General" },
                            body.trim(),
                            aiPolish && aiConfigured
                        )
                    },
                    enabled = !isGenerating && (title.isNotBlank() || body.isNotBlank()),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SteadyColors.AccentMint,
                        contentColor = SteadyColors.BgPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            color = SteadyColors.BgPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Drafting...", fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("Save & Make PDF", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
