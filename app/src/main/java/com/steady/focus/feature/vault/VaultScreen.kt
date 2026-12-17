package com.steady.focus.feature.vault

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.steady.focus.core.data.AppLockMode
import com.steady.focus.core.data.DopamineRules
import com.steady.focus.core.data.SoundBucket
import com.steady.focus.core.data.SoundClip
import com.steady.focus.core.data.WhitelistedChannel
import com.steady.focus.core.data.WhitelistedPlaylist
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyTypeTokens
import com.steady.focus.feature.blocker.PermissionUtils
import com.steady.focus.feature.study.AddWhitelistDialog
import com.steady.focus.feature.timetable.AddTimetableSlotSheet
import com.steady.focus.feature.timetable.StudyScheduleSlot
import com.steady.focus.feature.timetable.TimetableSheet
import com.steady.focus.feature.tutor.data.AiProvider

@Composable
fun VaultScreen(
    viewModel: VaultViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showAppPicker by remember { mutableStateOf(false) }
    var showAddStudySource by remember { mutableStateOf(false) }
    var showTimetableSheet by remember { mutableStateOf(false) }
    var showAddSlotSheet by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<StudyScheduleSlot?>(null) }
    var pendingBucket by remember { mutableStateOf(SoundBucket.CLEAN) }
    var showApiKey by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshDeviceState()
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAudioClip(uri, pendingBucket)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshDeviceState()
    }

    if (showAppPicker) {
        AppPickerSheet(
            installedApps = state.installedApps,
            blockedPackages = state.blockedPackages,
            isLoading = state.isLoadingApps,
            onTogglePackage = viewModel::toggleBlockedPackage,
            onDismiss = { showAppPicker = false }
        )
    }

    if (showAddStudySource) {
        AddWhitelistDialog(
            isResolving = state.isResolvingStudySource,
            errorMessage = state.statusMessage,
            onAddChannel = { input ->
                viewModel.addWhitelistedChannel(input) { showAddStudySource = false }
            },
            onAddPlaylist = { url, subject ->
                viewModel.addWhitelistedPlaylist(url, subject) { showAddStudySource = false }
            },
            onDismiss = {
                viewModel.clearStatusMessage()
                showAddStudySource = false
            }
        )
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
            Text(
                text = "Vault",
                style = SteadyTypeTokens.ScreenTitle
            )
        }

        if (state.statusMessage != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SteadyColors.SurfaceElevated)
                        .border(1.dp, SteadyColors.AccentMint.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                        .clickable { viewModel.clearStatusMessage() }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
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

        // Section 1: Blocked Apps
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "BLOCKED APPS",
                style = SteadyTypeTokens.SectionHeader
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                    .clickable { showAppPicker = true }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Apps,
                        contentDescription = null,
                        tint = SteadyColors.AccentMint,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "App Blocklist",
                            style = SteadyTypeTokens.RowTitle
                        )
                        Text(
                            text = "${state.blockedPackages.size} apps selected",
                            style = SteadyTypeTokens.Caption
                        )
                    }
                }
                Text(
                    text = "Manage",
                    style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                )
            }
        }

        // Dopamine Economy Toggle + Read-Only Today Ledger (no cheat reset button)
        item {
            val wallet = state.dopamineWallet
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Dopamine Economy (1 pt = 2m • 1h max)",
                            style = SteadyTypeTokens.RowTitle
                        )
                        Text(
                            text = "Earn scroll minutes on blocked apps via Study Tube 5-FAQ quizzes.",
                            style = SteadyTypeTokens.Caption
                        )
                    }
                    Switch(
                        checked = state.dopamineWalletEnabled,
                        onCheckedChange = viewModel::setDopamineWalletEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SteadyColors.BgPrimary,
                            checkedTrackColor = SteadyColors.AccentMint
                        )
                    )
                }

                if (state.dopamineWalletEnabled) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SteadyColors.BgPrimary)
                            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(text = "EARNED", style = SteadyTypeTokens.Caption)
                            Text(
                                text = "${wallet.pointsEarnedToday}/${DopamineRules.MAX_DAILY_POINTS} pts",
                                style = SteadyTypeTokens.MetricMono.copy(color = SteadyColors.AccentMint)
                            )
                        }
                        Column {
                            Text(text = "USED", style = SteadyTypeTokens.Caption)
                            Text(
                                text = "${wallet.usedMinutesToday}/60m",
                                style = SteadyTypeTokens.MetricMono
                            )
                        }
                        Column {
                            Text(text = "REMAINING", style = SteadyTypeTokens.Caption)
                            Text(
                                text = "${wallet.remainingMinutes}m",
                                style = SteadyTypeTokens.MetricMono.copy(color = SteadyColors.AccentMint)
                            )
                        }
                    }
                }
            }
        }

        // Section 2: App Lock & Session Protection
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "APP LOCK & GUARD",
                style = SteadyTypeTokens.SectionHeader
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column {
                    Text(
                        text = "App Lock Mode",
                        style = SteadyTypeTokens.RowTitle
                    )
                    Text(
                        text = if (state.appLockMode == AppLockMode.QUIZ_PASSWORD) {
                            "One-Word Q&A Password · Wrong answer triggers 10x imposition"
                        } else {
                            "Hard Block · Instant Malayalam roast with no unlock"
                        },
                        style = SteadyTypeTokens.Caption
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppLockModeChip(
                        label = "Q&A Password",
                        selected = state.appLockMode == AppLockMode.QUIZ_PASSWORD,
                        onClick = { viewModel.setAppLockMode(AppLockMode.QUIZ_PASSWORD) },
                        modifier = Modifier.weight(1f)
                    )
                    AppLockModeChip(
                        label = "Hard Block",
                        selected = state.appLockMode == AppLockMode.HARD_BLOCK,
                        onClick = { viewModel.setAppLockMode(AppLockMode.HARD_BLOCK) },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (state.appLockMode == AppLockMode.QUIZ_PASSWORD) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Unlock Pass Duration",
                            style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(5, 10, 15).forEach { mins ->
                                val selected = state.unlockGraceMinutes == mins
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (selected) SteadyColors.AccentMint else SteadyColors.BgPrimary
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (selected) SteadyColors.AccentMint else SteadyColors.BorderHairline,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable { viewModel.setUnlockGraceMinutes(mins) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "${mins}m",
                                        style = SteadyTypeTokens.MetricMono.copy(
                                            color = if (selected) SteadyColors.BgPrimary else SteadyColors.TextPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Always Guard Selected Apps",
                        style = SteadyTypeTokens.RowTitle
                    )
                    Text(
                        text = "Keep Q&A Password protection active even outside Focus Sessions",
                        style = SteadyTypeTokens.Caption
                    )
                }
                Switch(
                    checked = state.alwaysGuardApps,
                    onCheckedChange = viewModel::setAlwaysGuardApps,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SteadyColors.BgPrimary,
                        checkedTrackColor = SteadyColors.AccentMint,
                        uncheckedThumbColor = SteadyColors.TextMuted,
                        uncheckedTrackColor = SteadyColors.BgPrimary
                    )
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Strict Mode",
                        style = SteadyTypeTokens.RowTitle
                    )
                    Text(
                        text = "Forces Hard Block during Focus Sessions & requires confirmation to stop early",
                        style = SteadyTypeTokens.Caption
                    )
                }
                Switch(
                    checked = state.strictModeEnabled,
                    onCheckedChange = viewModel::setStrictMode,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SteadyColors.BgPrimary,
                        checkedTrackColor = SteadyColors.SemanticRoastRed,
                        uncheckedThumbColor = SteadyColors.TextMuted,
                        uncheckedTrackColor = SteadyColors.BgPrimary
                    )
                )
            }
        }

        // Section 3: BYOS Sound Pack
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "ROAST SOUND PACK (BYOS)",
                style = SteadyTypeTokens.SectionHeader
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (state.headphonesConnected) Icons.Outlined.Headphones else Icons.Outlined.VolumeOff,
                    contentDescription = null,
                    tint = if (state.headphonesConnected) SteadyColors.AccentMint else SteadyColors.TextMuted,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = if (state.headphonesConnected) "Headphones Connected" else "No Headphones Detected",
                        style = SteadyTypeTokens.RowTitle
                    )
                    Text(
                        text = if (state.headphonesConnected) {
                            "Explicit & Clean roast clips are eligible"
                        } else {
                            "Speaker-safe mode: only Clean clips will play"
                        },
                        style = SteadyTypeTokens.Caption
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ImportBucketButton(
                    label = "Add Clean Clip",
                    accentColor = SteadyColors.AccentMint,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        pendingBucket = SoundBucket.CLEAN
                        audioPickerLauncher.launch(arrayOf("audio/mpeg", "audio/ogg", "audio/wav", "audio/*"))
                    }
                )
                ImportBucketButton(
                    label = "Add Explicit Clip",
                    accentColor = SteadyColors.SemanticRoastRed,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        pendingBucket = SoundBucket.EXPLICIT
                        audioPickerLauncher.launch(arrayOf("audio/mpeg", "audio/ogg", "audio/wav", "audio/*"))
                    }
                )
            }
        }

        if (state.soundClips.isEmpty()) {
            item {
                Text(
                    text = "No custom audio clips imported yet (.mp3, .ogg, .wav). Text roasts still work silently.",
                    style = SteadyTypeTokens.Caption,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        } else {
            items(state.soundClips, key = { it.id }) { clip ->
                SoundClipRow(
                    clip = clip,
                    isPlaying = state.playingClipId == clip.id,
                    onTogglePlay = { viewModel.togglePreviewClip(clip) },
                    onDelete = { viewModel.deleteClip(clip) }
                )
            }
        }

        // Section 4: Study Tube Whitelist
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "STUDY TUBE WHITELIST",
                style = SteadyTypeTokens.SectionHeader
            )
        }

        item {
            ImportBucketButton(
                label = "Add Channel or Playlist",
                accentColor = SteadyColors.AccentMint,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    viewModel.clearStatusMessage()
                    showAddStudySource = true
                }
            )
        }

        if (state.whitelistedChannels.isEmpty() && state.whitelistedPlaylists.isEmpty()) {
            item {
                Text(
                    text = "No Study Tube channels or playlists whitelisted yet.",
                    style = SteadyTypeTokens.Caption,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        } else {
            items(state.whitelistedChannels, key = { "ch_${it.id}" }) { channel ->
                WhitelistChannelRow(
                    channel = channel,
                    onDelete = { viewModel.removeWhitelistedChannel(channel.id) }
                )
            }
            items(state.whitelistedPlaylists, key = { "pl_${it.id}" }) { playlist ->
                WhitelistPlaylistRow(
                    playlist = playlist,
                    onDelete = { viewModel.removeWhitelistedPlaylist(playlist.id) }
                )
            }
        }

        // Section 5: AI Tutor & Quiz (BYOK)
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "AI TUTOR & QUIZ (BYOK)",
                style = SteadyTypeTokens.SectionHeader
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiProvider.entries.forEach { provider ->
                        val selected = state.aiProvider == provider
                        Box(
                            modifier = Modifier
                                .weight(1f)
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
                                .clickable { viewModel.selectAiProvider(provider) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = provider.displayName,
                                style = SteadyTypeTokens.RowTitle.copy(
                                    color = if (selected) SteadyColors.AccentMint else SteadyColors.TextMuted
                                )
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = state.aiApiKeyInput,
                    onValueChange = viewModel::updateAiApiKeyInput,
                    label = {
                        Text(
                            text = "${state.aiProvider.displayName} API Key",
                            style = SteadyTypeTokens.Caption
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showApiKey) "Hide key" else "Show key",
                                tint = SteadyColors.TextMuted
                            )
                        }
                    },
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
                    value = state.aiModelInput,
                    onValueChange = viewModel::updateAiModelInput,
                    label = {
                        Text(
                            text = "Model ID",
                            style = SteadyTypeTokens.Caption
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

                Button(
                    onClick = viewModel::saveAndTestAiKey,
                    enabled = !state.isTestingAiKey,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SteadyColors.AccentMint,
                        contentColor = SteadyColors.BgPrimary
                    )
                ) {
                    if (state.isTestingAiKey) {
                        CircularProgressIndicator(
                            color = SteadyColors.BgPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = "Save & Test Key",
                            style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.BgPrimary)
                        )
                    }
                }

                if (state.aiKeyStatusText != null) {
                    val badgeColor = if (state.aiKeyStatusSuccess) {
                        SteadyColors.AccentMint
                    } else {
                        SteadyColors.SemanticRoastRed
                    }
                    Text(
                        text = state.aiKeyStatusText.orEmpty(),
                        style = SteadyTypeTokens.MetricMono.copy(color = badgeColor)
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Break-Gate Quiz on Session End",
                        style = SteadyTypeTokens.RowTitle
                    )
                    Text(
                        text = "Requires 2/3 score to unlock break when focus ends",
                        style = SteadyTypeTokens.Caption
                    )
                }
                Switch(
                    checked = state.breakGateEnabled,
                    onCheckedChange = viewModel::setBreakGateEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SteadyColors.BgPrimary,
                        checkedTrackColor = SteadyColors.AccentMint,
                        uncheckedThumbColor = SteadyColors.TextMuted,
                        uncheckedTrackColor = SteadyColors.BgPrimary
                    )
                )
            }
        }

        // Study Timetable & Alarms
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "STUDY TIMETABLE & ALARMS",
                style = SteadyTypeTokens.SectionHeader
            )
        }

        item {
            val activeCount = state.timetableSlots.count { it.enabled }
            val nextText = state.nextSchedulePreview?.let {
                "Next: ${it.slot.subject} • ${it.slot.formattedTime()} (${it.countdownLabel})"
            } ?: "No active study alarms scheduled"

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Alarm,
                            contentDescription = null,
                            tint = SteadyColors.AccentMint,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "$activeCount active alarm${if (activeCount == 1) "" else "s"}",
                                style = SteadyTypeTokens.RowTitle
                            )
                            Text(
                                text = nextText,
                                style = SteadyTypeTokens.Caption
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showTimetableSheet = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SteadyColors.AccentMint,
                            contentColor = SteadyColors.BgPrimary
                        )
                    ) {
                        Text(
                            text = "Manage Timetable",
                            style = SteadyTypeTokens.Caption.copy(color = SteadyColors.BgPrimary)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(SteadyColors.BgPrimary)
                            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(14.dp))
                            .clickable(onClick = viewModel::syncTimetableAlarms)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Sync Alarms",
                            style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextPrimary)
                        )
                    }
                }
            }
        }

        // Section 6: Android Permissions & Battery
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "SYSTEM PERMISSIONS",
                style = SteadyTypeTokens.SectionHeader
            )
        }

        item {
            PermissionRow(
                title = "Usage Access",
                subtitle = "Detects when a blocked app opens",
                granted = state.permissions.usageStats,
                onClick = { context.startActivity(PermissionUtils.usageAccessIntent(context)) }
            )
        }

        item {
            PermissionRow(
                title = "Display Over Other Apps",
                subtitle = "Shows the full-screen Malayalam Roast overlay",
                granted = state.permissions.overlay,
                onClick = { context.startActivity(PermissionUtils.overlayPermissionIntent(context)) }
            )
        }

        item {
            PermissionRow(
                title = "Notifications",
                subtitle = "Keeps Focus Guard running reliably",
                granted = state.permissions.notifications,
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.permissions.notifications) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        context.startActivity(PermissionUtils.appNotificationSettingsIntent(context))
                    }
                }
            )
        }

        item {
            PermissionRow(
                title = "Unrestricted Battery",
                subtitle = "Prevents Android from killing the blocker service",
                granted = state.permissions.batteryOptimizationIgnored,
                onClick = { context.startActivity(PermissionUtils.batteryOptimizationIntent(context)) }
            )
        }

        item {
            PermissionRow(
                title = "Exact Study Alarms",
                subtitle = "Wakes your phone at the exact scheduled study time",
                granted = state.permissions.exactAlarm,
                onClick = { context.startActivity(PermissionUtils.exactAlarmPermissionIntent(context)) }
            )
        }
    }
}

@Composable
private fun ImportBucketButton(
    label: String,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(SteadyColors.SurfaceElevated)
            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.size(6.dp))
        Text(
            text = label,
            style = SteadyTypeTokens.Caption.copy(color = accentColor)
        )
    }
}

@Composable
private fun SoundClipRow(
    clip: SoundClip,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onDelete: () -> Unit
) {
    val badgeColor = if (clip.bucket == SoundBucket.EXPLICIT) {
        SteadyColors.SemanticRoastRed
    } else {
        SteadyColors.AccentMint
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SteadyColors.SurfaceElevated)
            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = clip.displayName,
                style = SteadyTypeTokens.RowTitle,
                maxLines = 1
            )
            Text(
                text = clip.bucket.name,
                style = SteadyTypeTokens.Caption.copy(color = badgeColor)
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onTogglePlay) {
                Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    contentDescription = if (isPlaying) "Stop" else "Preview",
                    tint = SteadyColors.TextPrimary
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete",
                    tint = SteadyColors.TextMuted
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SteadyColors.SurfaceElevated)
            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = SteadyTypeTokens.RowTitle
            )
            Text(
                text = subtitle,
                style = SteadyTypeTokens.Caption
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (granted) SteadyColors.AccentMint.copy(alpha = 0.14f)
                    else SteadyColors.SemanticRoastRed.copy(alpha = 0.14f)
                )
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(
                text = if (granted) "Granted" else "Setup",
                style = SteadyTypeTokens.Caption.copy(
                    color = if (granted) SteadyColors.AccentMint else SteadyColors.SemanticRoastRed
                )
            )
        }
    }
}

@Composable
private fun WhitelistChannelRow(
    channel: WhitelistedChannel,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SteadyColors.SurfaceElevated)
            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = channel.name,
                style = SteadyTypeTokens.RowTitle,
                maxLines = 1
            )
            Text(
                text = "Channel · ${channel.id}",
                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint),
                maxLines = 1
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "Remove Channel",
                tint = SteadyColors.TextMuted
            )
        }
    }
}

@Composable
private fun WhitelistPlaylistRow(
    playlist: WhitelistedPlaylist,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SteadyColors.SurfaceElevated)
            .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                style = SteadyTypeTokens.RowTitle,
                maxLines = 1
            )
            Text(
                text = "Playlist · ${playlist.subject}",
                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint),
                maxLines = 1
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "Remove Playlist",
                tint = SteadyColors.TextMuted
            )
        }
    }
}

@Composable
private fun AppLockModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) SteadyColors.AccentMint.copy(alpha = 0.16f) else SteadyColors.BgPrimary
            )
            .border(
                width = 1.dp,
                color = if (selected) SteadyColors.AccentMint else SteadyColors.BorderHairline,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = SteadyTypeTokens.Caption.copy(
                color = if (selected) SteadyColors.AccentMint else SteadyColors.TextMuted
            )
        )
    }
}
