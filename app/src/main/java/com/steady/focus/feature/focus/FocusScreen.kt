package com.steady.focus.feature.focus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.steady.focus.core.data.DopamineRules
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyTypeTokens
import com.steady.focus.feature.timetable.AddTimetableSlotSheet
import com.steady.focus.feature.timetable.StudyScheduleSlot
import com.steady.focus.feature.timetable.TimetableSheet
import com.steady.focus.feature.timetable.difficultyAccent
import java.util.Locale

private val DURATION_PRESETS = listOf(15, 25, 45, 60)
private val QUICK_STUDY_TOPICS = listOf(
    "Accountancy - Depreciation",
    "Economics - Supply",
    "Physics",
    "DSA"
)

@Composable
fun FocusScreen(
    onOpenVault: () -> Unit,
    onOpenStudy: () -> Unit = {},
    viewModel: FocusViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showTimetableSheet by remember { mutableStateOf(false) }
    var showAddSlotSheet by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<StudyScheduleSlot?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    if (showTimetableSheet) {
        TimetableSheet(
            slots = state.timetableSlots,
            nextPreview = state.nextSchedulePreview,
            onToggleSlot = viewModel::toggleTimetableSlot,
            onEditSlot = { slot ->
                editingSlot = slot
                showAddSlotSheet = true
            },
            onDeleteSlot = viewModel::deleteTimetableSlot,
            onAddNewSlot = {
                editingSlot = null
                showAddSlotSheet = true
            },
            onAddSamplePlan = viewModel::addSampleTimetablePlan,
            onDismiss = { showTimetableSheet = false }
        )
    }

    if (showAddSlotSheet) {
        AddTimetableSlotSheet(
            initialSlot = editingSlot,
            onSave = { slot ->
                viewModel.upsertTimetableSlot(slot)
                showAddSlotSheet = false
                editingSlot = null
            },
            onDismiss = {
                showAddSlotSheet = false
                editingSlot = null
            }
        )
    }

    if (state.showStrictConfirmDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissStrictDialog,
            containerColor = SteadyColors.SurfaceElevated,
            title = {
                Text(
                    text = "Strict Mode Active",
                    style = SteadyTypeTokens.ScreenTitle
                )
            },
            text = {
                Text(
                    text = "Ending this session early will unlock your distracting apps immediately. Are you sure you want to quit?",
                    style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmStrictStop) {
                    Text(
                        text = "End Early",
                        style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.SemanticRoastRed)
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissStrictDialog) {
                    Text(
                        text = "Keep Focusing",
                        style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.AccentMint)
                    )
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SteadyColors.BgPrimary)
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Bar
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Focus",
                    style = SteadyTypeTokens.ScreenTitle
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = "${state.blockedAppCount} blocked",
                        tint = SteadyColors.TextMuted
                    )
                    if (state.strictModeEnabled) {
                        StatusPill(
                            text = "Strict",
                            tint = SteadyColors.SemanticRoastRed
                        )
                    }
                }
            }

            if (!state.permissions.allCoreGranted) {
                PermissionReadinessBanner(
                    usageGranted = state.permissions.usageStats,
                    overlayGranted = state.permissions.overlay,
                    notificationsGranted = state.permissions.notifications,
                    onClick = onOpenVault
                )
            }

            if (state.dopamineWalletEnabled) {
                val wallet = state.dopamineWallet
                val usedFraction = (wallet.usedScrollSecondsToday.toFloat() /
                    DopamineRules.MAX_DAILY_SCROLL_SECONDS.toFloat()).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SteadyColors.SurfaceElevated)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenStudy)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${wallet.pointsEarnedToday}/${DopamineRules.MAX_DAILY_POINTS} pts • ${wallet.remainingMinutes}m left",
                            style = SteadyTypeTokens.MetricMono.copy(color = SteadyColors.AccentMint)
                        )
                        Text(
                            text = "Used: ${wallet.usedMinutesToday}m / 60m",
                            style = SteadyTypeTokens.Caption
                        )
                    }
                    LinearProgressIndicator(
                        progress = { usedFraction },
                        color = SteadyColors.AccentMint,
                        trackColor = SteadyColors.BgPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }

            // Up Next Timetable Strip (flat hairline-bordered)
            val preview = state.nextSchedulePreview
            if (preview != null) {
                val diffColor = difficultyAccent(preview.slot.difficulty)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SteadyColors.SurfaceElevated)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(14.dp))
                        .clickable { showTimetableSheet = true }
                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "NEXT • ${preview.slot.subject} [${preview.slot.difficulty.label}] • ${preview.slot.formattedTime()} • ${preview.slot.durationMinutes}m",
                            style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = preview.countdownLabel,
                            style = SteadyTypeTokens.MetricMono.copy(color = diffColor)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.applyScheduleSlotToFocus(preview.slot) },
                        enabled = !state.isSessionActive
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = "Load into Focus",
                            tint = if (state.isSessionActive) SteadyColors.TextMuted else SteadyColors.AccentMint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SteadyColors.SurfaceElevated)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(14.dp))
                        .clickable { showTimetableSheet = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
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
                            text = if (state.timetableSlots.isEmpty()) {
                                "Set Hard→Easy Study Timetable & Alarms →"
                            } else {
                                "Study Timetable paused • Tap to manage →"
                            },
                            style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Center Timer
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (state.isSessionActive) "SESSION ACTIVE" else "READY TO LOCK IN",
                style = SteadyTypeTokens.SectionHeader.copy(
                    color = if (state.isSessionActive) SteadyColors.AccentMint else SteadyColors.TextMuted
                )
            )

            Text(
                text = formatSeconds(state.remainingSeconds),
                style = SteadyTypeTokens.TimerDisplay
            )

            if (!state.isSessionActive) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DURATION_PRESETS.forEach { minutes ->
                        val selected = state.selectedMinutes == minutes
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (selected) SteadyColors.AccentMint.copy(alpha = 0.14f)
                                    else SteadyColors.SurfaceElevated
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) SteadyColors.AccentMint.copy(alpha = 0.5f)
                                    else SteadyColors.BorderHairline,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable { viewModel.selectDuration(minutes) }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "${minutes}m",
                                style = SteadyTypeTokens.MetricMono.copy(
                                    color = if (selected) SteadyColors.AccentMint else SteadyColors.TextMuted
                                )
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = state.currentStudyTopic,
                        onValueChange = viewModel::updateStudyTopic,
                        placeholder = {
                            Text(
                                text = "What are you studying right now?",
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

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QUICK_STUDY_TOPICS.forEach { topic ->
                            val selected = state.currentStudyTopic == topic
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) SteadyColors.AccentMint.copy(alpha = 0.14f)
                                        else SteadyColors.SurfaceElevated
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) SteadyColors.AccentMint.copy(alpha = 0.45f)
                                        else SteadyColors.BorderHairline,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { viewModel.updateStudyTopic(topic) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = topic,
                                    style = SteadyTypeTokens.Caption.copy(
                                        color = if (selected) SteadyColors.AccentMint else SteadyColors.TextMuted
                                    )
                                )
                            }
                        }
                    }
                }
            } else {
                if (state.currentStudyTopic.isNotBlank()) {
                    StatusPill(
                        text = state.currentStudyTopic,
                        tint = SteadyColors.AccentMint
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = SteadyColors.AccentMint,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (state.blockedAppCount > 0) {
                            "${state.blockedAppCount} distracting apps guarded"
                        } else {
                            "No apps selected in Vault yet"
                        },
                        style = SteadyTypeTokens.Caption
                    )
                }
            }
        }

        // Primary Action
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.isSessionActive) {
                OutlinedButton(
                    onClick = viewModel::requestStopSession,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Stop,
                        contentDescription = null,
                        tint = SteadyColors.SemanticRoastRed,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = "Stop Focus Session",
                        style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.SemanticRoastRed)
                    )
                }
            } else {
                Button(
                    onClick = viewModel::startSession,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SteadyColors.AccentMint,
                        contentColor = SteadyColors.BgPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = "Start ${state.selectedMinutes}m Session",
                        style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.BgPrimary)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPill(
    text: String,
    tint: androidx.compose.ui.graphics.Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(SteadyColors.SurfaceElevated)
            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            style = SteadyTypeTokens.Caption.copy(color = tint)
        )
    }
}

@Composable
private fun PermissionReadinessBanner(
    usageGranted: Boolean,
    overlayGranted: Boolean,
    notificationsGranted: Boolean,
    onClick: () -> Unit
) {
    val missingCount = listOf(usageGranted, overlayGranted, notificationsGranted).count { !it }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SteadyColors.SurfaceElevated)
            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = SteadyColors.SemanticRoastRed,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = "$missingCount permission${if (missingCount > 1) "s" else ""} needed",
                    style = SteadyTypeTokens.RowTitle
                )
                Text(
                    text = "Required for app blocking & roast overlay",
                    style = SteadyTypeTokens.Caption
                )
            }
        }
        Text(
            text = "Setup",
            style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
        )
    }
}

private fun formatSeconds(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val minutes = safe / 60L
    val seconds = safe % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
