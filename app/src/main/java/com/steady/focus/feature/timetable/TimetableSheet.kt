package com.steady.focus.feature.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyTypeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableSheet(
    slots: List<StudyScheduleSlot>,
    nextPreview: NextSchedulePreview?,
    onToggleSlot: (StudyScheduleSlot, Boolean) -> Unit,
    onEditSlot: (StudyScheduleSlot) -> Unit,
    onDeleteSlot: (StudyScheduleSlot) -> Unit,
    onAddNewSlot: () -> Unit,
    onAddSamplePlan: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sortMode by remember { mutableStateOf(TimetableSortMode.HARD_TO_EASY) }
    val sortedSlots = remember(slots, sortMode) {
        TimetableSortHelper.sort(slots, sortMode)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SteadyColors.SurfaceElevated,
        contentColor = SteadyColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Study Timetable",
                        style = SteadyTypeTokens.ScreenTitle
                    )
                    Text(
                        text = "Hardest subjects first, exact wake alarms",
                        style = SteadyTypeTokens.Caption
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(SteadyColors.AccentMint.copy(alpha = 0.14f))
                        .border(
                            1.dp,
                            SteadyColors.AccentMint.copy(alpha = 0.45f),
                            RoundedCornerShape(999.dp)
                        )
                        .clickable(onClick = onAddNewSlot)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        tint = SteadyColors.AccentMint,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Add",
                        style = SteadyTypeTokens.Caption.copy(
                            color = SteadyColors.AccentMint,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }

            // Sort toggle pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SortModeChip(
                    label = "Hard → Easy",
                    selected = sortMode == TimetableSortMode.HARD_TO_EASY,
                    onClick = { sortMode = TimetableSortMode.HARD_TO_EASY },
                    modifier = Modifier.weight(1f)
                )
                SortModeChip(
                    label = "By Time",
                    selected = sortMode == TimetableSortMode.BY_TIME,
                    onClick = { sortMode = TimetableSortMode.BY_TIME },
                    modifier = Modifier.weight(1f)
                )
            }

            if (nextPreview != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SteadyColors.BgPrimary)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Alarm,
                            contentDescription = null,
                            tint = SteadyColors.AccentMint,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "NEXT • ${nextPreview.slot.subject} • ${nextPreview.slot.formattedTime()}",
                            style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = nextPreview.countdownLabel,
                        style = SteadyTypeTokens.MetricMono.copy(color = SteadyColors.AccentMint)
                    )
                }
            }

            if (sortedSlots.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SteadyColors.BgPrimary)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No Study Alarms Yet",
                        style = SteadyTypeTokens.RowTitle
                    )
                    Text(
                        text = "Tackle HARD subjects first while willpower is fresh, then MEDIUM, then EASY.",
                        style = SteadyTypeTokens.Caption
                    )
                    Button(
                        onClick = onAddSamplePlan,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SteadyColors.AccentMint,
                            contentColor = SteadyColors.BgPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = "Add Sample Hard→Easy Evening Plan",
                            style = SteadyTypeTokens.Caption.copy(
                                color = SteadyColors.BgPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    OutlinedButton(
                        onClick = onAddNewSlot,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = "Create Custom Study Block",
                            style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextPrimary)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sortedSlots, key = { it.id }) { slot ->
                        TimetableSlotRow(
                            slot = slot,
                            onToggle = { enabled -> onToggleSlot(slot, enabled) },
                            onEdit = { onEditSlot(slot) },
                            onDelete = { onDeleteSlot(slot) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SortModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) SteadyColors.AccentMint.copy(alpha = 0.14f)
                else SteadyColors.BgPrimary
            )
            .border(
                width = 1.dp,
                color = if (selected) SteadyColors.AccentMint.copy(alpha = 0.5f)
                else SteadyColors.BorderHairline,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = SteadyTypeTokens.Caption.copy(
                color = if (selected) SteadyColors.AccentMint else SteadyColors.TextMuted,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        )
    }
}

@Composable
private fun TimetableSlotRow(
    slot: StudyScheduleSlot,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val difficultyColor = difficultyAccent(slot.difficulty)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SteadyColors.BgPrimary)
            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(14.dp))
            .clickable(onClick = onEdit)
            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(difficultyColor.copy(alpha = 0.15f))
                        .border(1.dp, difficultyColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = slot.difficulty.label,
                        style = SteadyTypeTokens.Caption.copy(
                            color = difficultyColor,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                Text(
                    text = slot.subject,
                    style = SteadyTypeTokens.RowTitle.copy(
                        color = if (slot.enabled) SteadyColors.TextPrimary else SteadyColors.TextMuted
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (slot.autoStrictMode) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = "Auto Strict Mode",
                        tint = SteadyColors.SemanticRoastRed,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            if (slot.topicHint.isNotBlank()) {
                Text(
                    text = slot.topicHint,
                    style = SteadyTypeTokens.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${slot.formattedTime()} • ${slot.durationMinutes}m",
                    style = SteadyTypeTokens.MetricMono.copy(
                        fontFamily = FontFamily.Monospace,
                        color = if (slot.enabled) SteadyColors.AccentMint else SteadyColors.TextMuted
                    )
                )
                Text(
                    text = "• ${slot.formattedDays()}",
                    style = SteadyTypeTokens.Caption
                )
            }
        }

        Switch(
            checked = slot.enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SteadyColors.BgPrimary,
                checkedTrackColor = SteadyColors.AccentMint,
                uncheckedThumbColor = SteadyColors.TextMuted,
                uncheckedTrackColor = SteadyColors.SurfaceElevated
            )
        )

        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "Delete block",
                tint = SteadyColors.TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

fun difficultyAccent(difficulty: SubjectDifficulty): Color = when (difficulty) {
    SubjectDifficulty.HARD -> SteadyColors.SemanticRoastRed
    SubjectDifficulty.MEDIUM -> Color(0xFFF59E0B)
    SubjectDifficulty.EASY -> SteadyColors.AccentMint
}
