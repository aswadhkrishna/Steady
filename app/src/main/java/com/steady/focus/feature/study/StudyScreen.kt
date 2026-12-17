package com.steady.focus.feature.study

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.steady.focus.core.data.DopamineRules
import com.steady.focus.core.data.SavedStudyNote
import com.steady.focus.core.data.StudyVideoItem
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyTypeTokens
import com.steady.focus.feature.study.pyq.PyqSection
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class StudySubTab {
    LECTURES,
    NOTES,
    PYQ
}

@Composable
fun StudyScreen(
    pendingSubTab: String? = null,
    onConsumePendingSubTab: () -> Unit = {},
    viewModel: StudyViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var activeSubTab by remember { mutableStateOf(StudySubTab.LECTURES) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showAddNoteSheet by remember { mutableStateOf(false) }
    var selectedNote by remember { mutableStateOf<SavedStudyNote?>(null) }
    var selectedNoteSubject by remember { mutableStateOf("All") }

    LaunchedEffect(pendingSubTab) {
        if (pendingSubTab == "NOTES") {
            activeSubTab = StudySubTab.NOTES
            onConsumePendingSubTab()
        } else if (pendingSubTab == "LECTURES") {
            activeSubTab = StudySubTab.LECTURES
            onConsumePendingSubTab()
        } else if (pendingSubTab == "PYQ") {
            activeSubTab = StudySubTab.PYQ
            onConsumePendingSubTab()
        }
    }

    if (showAddDialog) {
        AddWhitelistDialog(
            isResolving = state.isResolvingSource,
            errorMessage = state.statusMessage,
            onAddChannel = { input ->
                viewModel.addChannel(input) { showAddDialog = false }
            },
            onAddPlaylist = { url, subject ->
                viewModel.addPlaylist(url, subject) { showAddDialog = false }
            },
            onDismiss = {
                viewModel.clearStatusMessage()
                showAddDialog = false
            }
        )
    }

    if (showAddNoteSheet) {
        AddNoteSheet(
            isGenerating = state.isGeneratingNote,
            aiConfigured = state.aiConfigured,
            errorMessage = state.noteErrorMessage,
            onSaveNote = { title, subject, body, aiPolish ->
                viewModel.createManualNote(title, subject, body, aiPolish) {
                    showAddNoteSheet = false
                }
            },
            onDismiss = {
                viewModel.clearNoteError()
                showAddNoteSheet = false
            }
        )
    }

    val openNote = selectedNote
    if (openNote != null) {
        NoteDetailSheet(
            note = openNote,
            onDelete = viewModel::deleteNote,
            onDismiss = { selectedNote = null }
        )
    }

    val noteSubjects = remember(state.savedNotes) {
        listOf("All") + state.savedNotes.map { it.subject.ifBlank { "General" } }.distinct()
    }

    val filteredNotes = remember(state.savedNotes, selectedNoteSubject) {
        if (selectedNoteSubject == "All") {
            state.savedNotes
        } else {
            state.savedNotes.filter { it.subject.equals(selectedNoteSubject, ignoreCase = true) }
        }
    }

    val filterOptions = remember(state.channels, state.playlists) {
        buildList {
            add("ALL")
            state.channels.forEach { add(it.name) }
            state.playlists.forEach { add(it.subject) }
        }.distinct()
    }

    val filteredVideos = remember(state.videos, state.selectedFilter) {
        if (state.selectedFilter == "ALL") {
            state.videos
        } else {
            state.videos.filter {
                it.sourceLabel.equals(state.selectedFilter, ignoreCase = true) ||
                    it.channelName.equals(state.selectedFilter, ignoreCase = true)
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SteadyColors.BgPrimary)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 16.dp,
            bottom = 112.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Study Tube",
                        style = SteadyTypeTokens.ScreenTitle
                    )
                    if (state.isSessionActive) {
                        FocusTimerPill(remainingSeconds = state.remainingSeconds)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.dopamineWalletEnabled) {
                        val wallet = state.dopamineWallet
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(SteadyColors.SurfaceElevated)
                                .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${wallet.pointsEarnedToday}/${DopamineRules.MAX_DAILY_POINTS} pts • ${wallet.remainingMinutes}m",
                                style = SteadyTypeTokens.MetricMono.copy(color = SteadyColors.AccentMint)
                            )
                        }
                    }

                    IconButton(onClick = { viewModel.refreshFeed() }) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh Feed",
                            tint = SteadyColors.TextMuted
                        )
                    }

                    if (activeSubTab != StudySubTab.PYQ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(SteadyColors.AccentMint.copy(alpha = 0.14f))
                                .border(1.dp, SteadyColors.AccentMint.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                .clickable {
                                    if (activeSubTab == StudySubTab.LECTURES) {
                                        viewModel.clearStatusMessage()
                                        showAddDialog = true
                                    } else {
                                        viewModel.clearNoteError()
                                        showAddNoteSheet = true
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = if (activeSubTab == StudySubTab.LECTURES) "Add Source" else "Add Note",
                                tint = SteadyColors.AccentMint,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (activeSubTab == StudySubTab.LECTURES) "Add" else "Add Note",
                                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                            )
                        }
                    }
                }
            }
        }

        // Segmented toggle: Lectures | Notes | PYQ
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StudySubTab.entries.forEach { tab ->
                    val selected = activeSubTab == tab
                    val label = when (tab) {
                        StudySubTab.LECTURES -> "Lectures"
                        StudySubTab.NOTES -> "Notes (${state.savedNotes.size})"
                        StudySubTab.PYQ -> "PYQ"
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) SteadyColors.AccentMint else SteadyColors.SurfaceElevated)
                            .clickable { activeSubTab = tab }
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
        }

        if (state.statusMessage != null && !showAddDialog) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SteadyColors.SurfaceElevated)
                        .border(1.dp, SteadyColors.AccentMint.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .clickable { viewModel.clearStatusMessage() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.statusMessage.orEmpty(),
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextPrimary),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Dismiss",
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                    )
                }
            }
        }

        if (activeSubTab == StudySubTab.PYQ) {
            item {
                PyqSection(
                    aiConfigured = state.aiConfigured,
                    aiProvider = state.aiProvider,
                    subject = state.pyqSubject,
                    examLevel = state.pyqExamLevel,
                    pastedText = state.pyqPastedText,
                    attachments = state.pyqAttachments,
                    isProcessingFiles = state.isProcessingPyqFiles,
                    isPredicting = state.isPredictingPyq,
                    isSavingPdf = state.isSavingPyqPdf,
                    errorMessage = state.pyqErrorMessage,
                    prediction = state.pyqPrediction,
                    savedPyqNote = state.savedPyqNote,
                    savedNotes = state.savedNotes,
                    onSubjectChange = viewModel::updatePyqSubject,
                    onExamLevelChange = viewModel::updatePyqExamLevel,
                    onPastedTextChange = viewModel::updatePyqPastedText,
                    onAddFiles = viewModel::addPyqFiles,
                    onRemoveAttachment = viewModel::removePyqAttachment,
                    onClearError = viewModel::clearPyqError,
                    onPredict = viewModel::predictPyq,
                    onSaveAsPdf = viewModel::saveCurrentPyqAsPdf,
                    onOpenSavedNote = { selectedNote = it }
                )
            }
        } else if (activeSubTab == StudySubTab.NOTES) {
            if (noteSubjects.size > 1) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(noteSubjects) { subj ->
                            val selected = selectedNoteSubject == subj
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) SteadyColors.AccentMint else SteadyColors.SurfaceElevated)
                                    .border(
                                        1.dp,
                                        if (selected) SteadyColors.AccentMint else SteadyColors.BorderHairline,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { selectedNoteSubject = subj }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = subj,
                                    style = SteadyTypeTokens.Caption.copy(
                                        color = if (selected) SteadyColors.BgPrimary else SteadyColors.TextPrimary
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (filteredNotes.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SteadyColors.SurfaceElevated)
                            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No saved notes yet. Tap \"+ Add Note\" or click \"Make PDF Note\" while watching any Study Tube lecture.",
                            style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(filteredNotes, key = { it.id }) { note ->
                    SavedNoteRow(
                        note = note,
                        onClick = { selectedNote = note }
                    )
                }
            }
        } else {
        if (filterOptions.size > 1) {
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filterOptions) { filter ->
                        val selected = state.selectedFilter == filter
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) SteadyColors.AccentMint else SteadyColors.SurfaceElevated
                                )
                                .border(
                                    1.dp,
                                    if (selected) SteadyColors.AccentMint else SteadyColors.BorderHairline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { viewModel.selectFilter(filter) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = if (filter == "ALL") "All Sources" else filter,
                                style = SteadyTypeTokens.Caption.copy(
                                    color = if (selected) SteadyColors.BgPrimary else SteadyColors.TextPrimary
                                )
                            )
                        }
                    }
                }
            }
        }

        if (state.channels.isEmpty() && state.playlists.isEmpty()) {
            item {
                EmptyStudyState(
                    onAddClick = {
                        viewModel.clearStatusMessage()
                        showAddDialog = true
                    }
                )
            }
        } else if (state.isLoadingFeed && filteredVideos.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = SteadyColors.AccentMint,
                        strokeWidth = 2.5.dp
                    )
                }
            }
        } else if (filteredVideos.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SteadyColors.SurfaceElevated)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No lectures found for this filter. Tap refresh or add another channel.",
                        style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(filteredVideos, key = { it.videoId }) { video ->
                StudyVideoCard(
                    video = video,
                    onClick = {
                        val intent = Intent(context, StudyPlayerActivity::class.java).apply {
                            putExtra(StudyPlayerActivity.EXTRA_VIDEO_URL, video.videoUrl)
                            putExtra(StudyPlayerActivity.EXTRA_VIDEO_TITLE, video.title)
                            putExtra(StudyPlayerActivity.EXTRA_CHANNEL_NAME, video.channelName)
                        }
                        context.startActivity(intent)
                    }
                )
            }
        }
        }
    }
}

@Composable
private fun SavedNoteRow(
    note: SavedStudyNote,
    onClick: () -> Unit
) {
    val dateStr = remember(note.createdAtMillis) {
        SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(note.createdAtMillis))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SteadyColors.SurfaceElevated)
            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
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
                        .background(SteadyColors.AccentMint.copy(alpha = 0.14f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = note.sourceType.name,
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(SteadyColors.BgPrimary)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = note.subject,
                        style = SteadyTypeTokens.Caption
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateStr,
                    style = SteadyTypeTokens.Caption
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(SteadyColors.BgPrimary)
                        .border(1.dp, SteadyColors.AccentMint.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "PDF",
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                    )
                }
            }
        }

        Text(
            text = note.title,
            style = SteadyTypeTokens.RowTitle,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (note.sourceLabel.isNotBlank()) {
            Text(
                text = note.sourceLabel,
                style = SteadyTypeTokens.Caption
            )
        }
    }
}

@Composable
private fun FocusTimerPill(remainingSeconds: Long) {
    val minutes = remainingSeconds / 60L
    val seconds = remainingSeconds % 60L
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(SteadyColors.SurfaceElevated)
            .border(1.dp, SteadyColors.AccentMint.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(SteadyColors.AccentMint)
        )
        Text(
            text = String.format(Locale.US, "%02d:%02d", minutes, seconds),
            style = SteadyTypeTokens.MetricMono.copy(color = SteadyColors.AccentMint)
        )
    }
}

@Composable
private fun EmptyStudyState(onAddClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 48.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(SteadyColors.SurfaceElevated)
            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(20.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(SteadyColors.BgPrimary)
                .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.PlayCircle,
                contentDescription = null,
                tint = SteadyColors.AccentMint,
                modifier = Modifier.size(26.dp)
            )
        }

        Text(
            text = "Zero-Distraction Study Tube",
            style = SteadyTypeTokens.RowTitle,
            textAlign = TextAlign.Center
        )
        Text(
            text = "No global search, no Shorts, no recommendations. Whitelist your trusted lecture channels or playlists to begin.",
            style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(SteadyColors.AccentMint)
                .clickable(onClick = onAddClick)
                .padding(horizontal = 20.dp, vertical = 11.dp)
        ) {
            Text(
                text = "+ Add Study Channel or Playlist",
                style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.BgPrimary)
            )
        }
    }
}

@Composable
private fun StudyVideoCard(
    video: StudyVideoItem,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SteadyColors.SurfaceElevated)
            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(SteadyColors.BgPrimary)
        ) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (video.durationSeconds > 0L) {
                val mins = video.durationSeconds / 60L
                val secs = video.durationSeconds % 60L
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(SteadyColors.BgPrimary.copy(alpha = 0.85f))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "%d:%02d", mins, secs),
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextPrimary)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = video.title,
                style = SteadyTypeTokens.RowTitle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = video.channelName,
                    style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (video.sourceLabel.isNotBlank() && video.sourceLabel != video.channelName) {
                    Text(
                        text = video.sourceLabel,
                        style = SteadyTypeTokens.Caption
                    )
                }
            }
        }
    }
}
