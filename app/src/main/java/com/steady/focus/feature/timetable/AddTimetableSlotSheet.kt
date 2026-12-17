package com.steady.focus.feature.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyTypeTokens
import java.util.Locale

private val SUBJECT_CHIPS = listOf(
    "Accountancy",
    "Economics",
    "Computer App",
    "English",
    "Hindi"
)
private val DURATION_CHIPS = listOf(25, 35, 45, 60, 90)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTimetableSlotSheet(
    initialSlot: StudyScheduleSlot? = null,
    onSave: (StudyScheduleSlot) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val initialHour24 = initialSlot?.hour24 ?: 18
    val initialIsPm = initialHour24 >= 12
    val initialHour12 = when {
        initialHour24 == 0 -> 12
        initialHour24 > 12 -> initialHour24 - 12
        else -> initialHour24
    }

    var subject by remember { mutableStateOf(initialSlot?.subject ?: "") }
    var topicHint by remember { mutableStateOf(initialSlot?.topicHint ?: "") }
    var difficulty by remember { mutableStateOf(initialSlot?.difficulty ?: SubjectDifficulty.HARD) }
    var durationMinutes by remember {
        mutableIntStateOf(initialSlot?.durationMinutes ?: difficulty.defaultDurationMinutes)
    }
    var hour12 by remember { mutableIntStateOf(initialHour12) }
    var minute by remember { mutableIntStateOf(initialSlot?.minute ?: 30) }
    var isPm by remember { mutableStateOf(initialIsPm) }
    var selectedDays by remember { mutableStateOf(initialSlot?.daysOfWeek?.toSet() ?: emptySet()) }
    var autoStrictMode by remember { mutableStateOf(initialSlot?.autoStrictMode ?: false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SteadyColors.SurfaceElevated,
        contentColor = SteadyColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.90f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (initialSlot == null) "Add Study Block" else "Edit Study Block",
                style = SteadyTypeTokens.ScreenTitle
            )

            // Custom OLED Time Stepper
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SteadyColors.BgPrimary)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "ALARM TIME",
                    style = SteadyTypeTokens.SectionHeader
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Hour stepper
                    TimeUnitStepper(
                        valueText = String.format(Locale.US, "%02d", hour12),
                        label = "HOUR",
                        onDecrement = { hour12 = if (hour12 <= 1) 12 else hour12 - 1 },
                        onIncrement = { hour12 = if (hour12 >= 12) 1 else hour12 + 1 }
                    )

                    Text(
                        text = ":",
                        style = SteadyTypeTokens.TimerDisplay.copy(
                            fontSize = 28.sp,
                            lineHeight = 32.sp,
                            color = SteadyColors.TextMuted
                        )
                    )

                    // Minute stepper (5-min increments)
                    TimeUnitStepper(
                        valueText = String.format(Locale.US, "%02d", minute),
                        label = "MIN",
                        onDecrement = { minute = (minute + 55) % 60 },
                        onIncrement = { minute = (minute + 5) % 60 }
                    )

                    // AM / PM toggle
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AmPmPill(
                            label = "AM",
                            selected = !isPm,
                            onClick = { isPm = false }
                        )
                        AmPmPill(
                            label = "PM",
                            selected = isPm,
                            onClick = { isPm = true }
                        )
                    }
                }
            }

            // Subject input + Quick chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "SUBJECT",
                    style = SteadyTypeTokens.SectionHeader
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SUBJECT_CHIPS.forEach { chip ->
                        val selected = subject.equals(chip, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) SteadyColors.AccentMint.copy(alpha = 0.14f)
                                    else SteadyColors.BgPrimary
                                )
                                .border(
                                    1.dp,
                                    if (selected) SteadyColors.AccentMint.copy(alpha = 0.5f)
                                    else SteadyColors.BorderHairline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { subject = chip }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = chip,
                                style = SteadyTypeTokens.Caption.copy(
                                    color = if (selected) SteadyColors.AccentMint else SteadyColors.TextMuted
                                )
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    placeholder = {
                        Text(
                            text = "Subject (e.g. Accountancy)",
                            style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = SteadyColors.TextPrimary,
                        unfocusedTextColor = SteadyColors.TextPrimary,
                        focusedBorderColor = SteadyColors.AccentMint,
                        unfocusedBorderColor = SteadyColors.BorderHairline,
                        focusedContainerColor = SteadyColors.BgPrimary,
                        unfocusedContainerColor = SteadyColors.BgPrimary,
                        cursorColor = SteadyColors.AccentMint
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = topicHint,
                    onValueChange = { topicHint = it },
                    placeholder = {
                        Text(
                            text = "Optional chapter / focus note",
                            style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = SteadyColors.TextPrimary,
                        unfocusedTextColor = SteadyColors.TextPrimary,
                        focusedBorderColor = SteadyColors.AccentMint,
                        unfocusedBorderColor = SteadyColors.BorderHairline,
                        focusedContainerColor = SteadyColors.BgPrimary,
                        unfocusedContainerColor = SteadyColors.BgPrimary,
                        cursorColor = SteadyColors.AccentMint
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Difficulty Segmented Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "DIFFICULTY (SORT PRIORITY)",
                    style = SteadyTypeTokens.SectionHeader
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SubjectDifficulty.entries.forEach { level ->
                        val selected = difficulty == level
                        val accent = difficultyAccent(level)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) accent.copy(alpha = 0.16f)
                                    else SteadyColors.BgPrimary
                                )
                                .border(
                                    1.dp,
                                    if (selected) accent.copy(alpha = 0.6f)
                                    else SteadyColors.BorderHairline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    difficulty = level
                                    if (initialSlot == null) {
                                        durationMinutes = level.defaultDurationMinutes
                                    }
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = level.label,
                                style = SteadyTypeTokens.Caption.copy(
                                    color = if (selected) accent else SteadyColors.TextMuted,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }

            // Duration Chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "SESSION DURATION",
                    style = SteadyTypeTokens.SectionHeader
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DURATION_CHIPS.forEach { mins ->
                        val selected = durationMinutes == mins
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) SteadyColors.AccentMint.copy(alpha = 0.14f)
                                    else SteadyColors.BgPrimary
                                )
                                .border(
                                    1.dp,
                                    if (selected) SteadyColors.AccentMint.copy(alpha = 0.5f)
                                    else SteadyColors.BorderHairline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { durationMinutes = mins }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "${mins}m",
                                style = SteadyTypeTokens.MetricMono.copy(
                                    color = if (selected) SteadyColors.AccentMint else SteadyColors.TextMuted
                                )
                            )
                        }
                    }
                }
            }

            // Days of Week
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "REPEAT DAYS",
                        style = SteadyTypeTokens.SectionHeader
                    )
                    Text(
                        text = if (selectedDays.isEmpty()) "Every day (Daily)" else "${selectedDays.size} days selected",
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TimetableSortHelper.dayLabels().forEach { (dayInt, shortLabel) ->
                        val active = dayInt in selectedDays
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) SteadyColors.AccentMint.copy(alpha = 0.18f)
                                    else SteadyColors.BgPrimary
                                )
                                .border(
                                    1.dp,
                                    if (active) SteadyColors.AccentMint
                                    else SteadyColors.BorderHairline,
                                    CircleShape
                                )
                                .clickable {
                                    selectedDays = if (active) {
                                        selectedDays - dayInt
                                    } else {
                                        selectedDays + dayInt
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = shortLabel,
                                style = SteadyTypeTokens.Caption.copy(
                                    color = if (active) SteadyColors.AccentMint else SteadyColors.TextMuted,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }

            // Auto Strict Mode toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SteadyColors.BgPrimary)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto Strict Mode",
                        style = SteadyTypeTokens.RowTitle
                    )
                    Text(
                        text = "Locks distracting apps in Strict Mode when alarm starts",
                        style = SteadyTypeTokens.Caption
                    )
                }
                Switch(
                    checked = autoStrictMode,
                    onCheckedChange = { autoStrictMode = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SteadyColors.BgPrimary,
                        checkedTrackColor = SteadyColors.AccentMint,
                        uncheckedThumbColor = SteadyColors.TextMuted,
                        uncheckedTrackColor = SteadyColors.SurfaceElevated
                    )
                )
            }

            // Save / Cancel
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "Cancel",
                        style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.TextMuted)
                    )
                }

                Button(
                    onClick = {
                        val cleanSubject = subject.trim()
                        if (cleanSubject.isBlank()) return@Button
                        val hour24 = to24Hour(hour12, isPm)
                        val saved = if (initialSlot != null) {
                            initialSlot.copy(
                                subject = cleanSubject,
                                topicHint = topicHint.trim(),
                                difficulty = difficulty,
                                hour24 = hour24,
                                minute = minute,
                                durationMinutes = durationMinutes,
                                daysOfWeek = selectedDays.sorted(),
                                autoStrictMode = autoStrictMode
                            )
                        } else {
                            StudyScheduleSlot(
                                subject = cleanSubject,
                                topicHint = topicHint.trim(),
                                difficulty = difficulty,
                                hour24 = hour24,
                                minute = minute,
                                durationMinutes = durationMinutes,
                                daysOfWeek = selectedDays.sorted(),
                                enabled = true,
                                autoStrictMode = autoStrictMode
                            )
                        }
                        onSave(saved)
                    },
                    enabled = subject.isNotBlank(),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SteadyColors.AccentMint,
                        contentColor = SteadyColors.BgPrimary
                    )
                ) {
                    Text(
                        text = "Save Study Block",
                        style = SteadyTypeTokens.RowTitle.copy(
                            color = SteadyColors.BgPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeUnitStepper(
    valueText: String,
    label: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = SteadyTypeTokens.Caption
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(10.dp))
                    .clickable(onClick = onDecrement),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Remove,
                    contentDescription = "Decrease $label",
                    tint = SteadyColors.TextPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }

            Text(
                text = valueText,
                style = SteadyTypeTokens.TimerDisplay.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 26.sp,
                    lineHeight = 32.sp
                )
            )

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(10.dp))
                    .clickable(onClick = onIncrement),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = "Increase $label",
                    tint = SteadyColors.TextPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun AmPmPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) SteadyColors.AccentMint.copy(alpha = 0.16f)
                else SteadyColors.SurfaceElevated
            )
            .border(
                1.dp,
                if (selected) SteadyColors.AccentMint.copy(alpha = 0.5f)
                else SteadyColors.BorderHairline,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = SteadyTypeTokens.Caption.copy(
                color = if (selected) SteadyColors.AccentMint else SteadyColors.TextMuted,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

private fun to24Hour(hour12: Int, isPm: Boolean): Int = when {
    isPm && hour12 == 12 -> 12
    isPm -> hour12 + 12
    hour12 == 12 -> 0
    else -> hour12
}
