package com.steady.focus.feature.study

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyTypeTokens

@Composable
fun AddWhitelistDialog(
    isResolving: Boolean,
    errorMessage: String?,
    onAddChannel: (String) -> Unit,
    onAddPlaylist: (url: String, subject: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) } // 0 = Channel, 1 = Playlist
    var inputText by remember { mutableStateOf("") }
    var subjectText by remember { mutableStateOf("") }

    Dialog(onDismissRequest = { if (!isResolving) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(SteadyColors.SurfaceElevated)
                .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(20.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Add Study Source",
                style = SteadyTypeTokens.ScreenTitle
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SteadyColors.BgPrimary)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Channel", "Playlist").forEachIndexed { index, label ->
                    val selected = selectedTab == index
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) SteadyColors.AccentMint else SteadyColors.BgPrimary)
                            .clickable(enabled = !isResolving) { selectedTab = index }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = SteadyTypeTokens.Caption.copy(
                                color = if (selected) SteadyColors.BgPrimary else SteadyColors.TextMuted
                            )
                        )
                    }
                }
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                enabled = !isResolving,
                singleLine = true,
                label = {
                    Text(
                        text = if (selectedTab == 0) "@handle or Channel URL" else "Playlist URL or ID",
                        style = SteadyTypeTokens.Caption
                    )
                },
                placeholder = {
                    Text(
                        text = if (selectedTab == 0) "@3blue1brown" else "https://youtube.com/playlist?list=...",
                        style = SteadyTypeTokens.Caption
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SteadyColors.AccentMint,
                    unfocusedBorderColor = SteadyColors.BorderHairline,
                    focusedTextColor = SteadyColors.TextPrimary,
                    unfocusedTextColor = SteadyColors.TextPrimary,
                    cursorColor = SteadyColors.AccentMint
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (selectedTab == 1) {
                OutlinedTextField(
                    value = subjectText,
                    onValueChange = { subjectText = it },
                    enabled = !isResolving,
                    singleLine = true,
                    label = {
                        Text(text = "Subject Tag (e.g. Physics, DSA)", style = SteadyTypeTokens.Caption)
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SteadyColors.AccentMint,
                        unfocusedBorderColor = SteadyColors.BorderHairline,
                        focusedTextColor = SteadyColors.TextPrimary,
                        unfocusedTextColor = SteadyColors.TextPrimary,
                        cursorColor = SteadyColors.AccentMint
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = SteadyTypeTokens.Caption.copy(color = SteadyColors.SemanticRoastRed)
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SteadyColors.BgPrimary)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(14.dp))
                        .clickable(enabled = !isResolving, onClick = onDismiss)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "Cancel", style = SteadyTypeTokens.RowTitle)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SteadyColors.AccentMint)
                        .clickable(enabled = !isResolving && inputText.isNotBlank()) {
                            if (selectedTab == 0) {
                                onAddChannel(inputText)
                            } else {
                                onAddPlaylist(inputText, subjectText)
                            }
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isResolving) {
                        CircularProgressIndicator(
                            color = SteadyColors.BgPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = "Resolve & Add",
                            style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.BgPrimary)
                        )
                    }
                }
            }
        }
    }
}
