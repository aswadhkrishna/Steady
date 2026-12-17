package com.steady.focus.feature.study

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import com.steady.focus.MainActivity
import com.steady.focus.core.data.DopamineRules
import com.steady.focus.core.data.DopamineWallet
import com.steady.focus.core.data.NoteSourceType
import com.steady.focus.core.data.ResolvedStreams
import com.steady.focus.core.data.SavedStudyNote
import com.steady.focus.core.data.SteadyPreferences
import com.steady.focus.core.data.SteadyState
import com.steady.focus.core.data.VideoStreamOption
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyDestination
import com.steady.focus.core.design.SteadyTheme
import com.steady.focus.core.design.SteadyTypeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

class StudyPlayerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        val videoUrl = intent.getStringExtra(EXTRA_VIDEO_URL).orEmpty()
        val videoTitle = intent.getStringExtra(EXTRA_VIDEO_TITLE).orEmpty().ifBlank { "Study Lecture" }
        val channelName = intent.getStringExtra(EXTRA_CHANNEL_NAME).orEmpty()

        setContent {
            SteadyTheme {
                StudyPlayerScreen(
                    videoUrl = videoUrl,
                    initialTitle = videoTitle,
                    initialChannel = channelName,
                    onBack = { finish() },
                    onToggleOrientation = { isLandscape ->
                        requestedOrientation = if (isLandscape) {
                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        }
                    }
                )
            }
        }
    }

    companion object {
        const val EXTRA_VIDEO_URL = "extra_video_url"
        const val EXTRA_VIDEO_TITLE = "extra_video_title"
        const val EXTRA_CHANNEL_NAME = "extra_channel_name"
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun StudyPlayerScreen(
    videoUrl: String,
    initialTitle: String,
    initialChannel: String,
    onBack: () -> Unit,
    onToggleOrientation: (isCurrentlyLandscape: Boolean) -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val preferences = remember { SteadyPreferences(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var sessionEndMillis by remember { mutableLongStateOf(0L) }
    var sessionRemainingSec by remember { mutableLongStateOf(0L) }
    var wallet by remember { mutableStateOf(DopamineWallet()) }
    var studyTopic by remember { mutableStateOf("") }
    var isDraftingPdf by remember { mutableStateOf(false) }
    var generatedNote by remember { mutableStateOf<SavedStudyNote?>(null) }
    var pdfError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        preferences.stateFlow.collect { state ->
            sessionEndMillis = state.sessionEndTimeMillis
            wallet = state.dopamineWallet
            studyTopic = state.currentStudyTopic
        }
    }

    LaunchedEffect(sessionEndMillis) {
        while (isActive) {
            val now = System.currentTimeMillis()
            sessionRemainingSec = if (sessionEndMillis > now) {
                ((sessionEndMillis - now) / 1000L).coerceAtLeast(0L)
            } else {
                0L
            }
            delay(1000L)
        }
    }

    var resolvedStreams by remember { mutableStateOf<ResolvedStreams?>(null) }
    var selectedOption by remember { mutableStateOf<VideoStreamOption?>(null) }
    var isResolving by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var showControls by remember { mutableStateOf(true) }
    var watchedSeconds by remember { mutableIntStateOf(0) }
    var showClaimDialog by remember { mutableStateOf(false) }
    var hasTriggeredAutoQuiz by remember { mutableStateOf(false) }

    val activeVideoId = remember(videoUrl, resolvedStreams) {
        resolvedStreams?.videoId?.takeIf { it.isNotBlank() } ?: extractVideoIdFromUrl(videoUrl)
    }
    val alreadyQuizzedToday = activeVideoId.isNotBlank() && activeVideoId in wallet.quizzedVideoIdsToday

    val okHttpDataSourceFactory = remember {
        OkHttpDataSource.Factory(OkHttpDownloader.defaultClient())
    }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
    }

    fun launchLectureFaq() {
        exoPlayer.pause()
        val streams = resolvedStreams
        val faqIntent = LectureFaqActivity.createIntent(
            context = context,
            videoId = activeVideoId,
            videoTitle = streams?.title ?: initialTitle,
            channelName = streams?.channelName.orEmpty().ifBlank { initialChannel },
            description = streams?.description.orEmpty(),
            transcript = streams?.transcriptText.orEmpty(),
            studyTopic = studyTopic
        )
        context.startActivity(faqIntent)
    }

    fun handleBackAction() {
        if (watchedSeconds >= 20 && !alreadyQuizzedToday && !hasTriggeredAutoQuiz) {
            exoPlayer.pause()
            showClaimDialog = true
        } else {
            onBack()
        }
    }

    BackHandler(enabled = watchedSeconds >= 20 && !alreadyQuizzedToday && !hasTriggeredAutoQuiz) {
        handleBackAction()
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && !alreadyQuizzedToday && !hasTriggeredAutoQuiz) {
                    hasTriggeredAutoQuiz = true
                    launchLectureFaq()
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(isPlaying) {
        while (isActive && isPlaying) {
            delay(1000L)
            if (exoPlayer.isPlaying) {
                watchedSeconds += 1
            }
        }
    }

    LaunchedEffect(exoPlayer) {
        while (isActive) {
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            delay(500L)
        }
    }

    LaunchedEffect(videoUrl) {
        if (videoUrl.isBlank()) {
            isResolving = false
            errorMessage = "Missing video URL."
            return@LaunchedEffect
        }
        isResolving = true
        errorMessage = null
        StudyTubeRepository.resolveStreams(videoUrl)
            .onSuccess { resolved ->
                resolvedStreams = resolved
                val defaultOption = resolved.videoOptions.firstOrNull { it.height <= 720 }
                    ?: resolved.videoOptions.firstOrNull()
                selectedOption = defaultOption
                isResolving = false
            }
            .onFailure { err ->
                isResolving = false
                errorMessage = err.message ?: "Failed to extract stream."
            }
    }

    LaunchedEffect(selectedOption, resolvedStreams) {
        val streams = resolvedStreams ?: return@LaunchedEffect
        val option = selectedOption
        val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)

        val mediaSourceFactory = ProgressiveMediaSource.Factory(okHttpDataSourceFactory)
        if (option != null && option.isVideoOnly && !streams.bestAudioUrl.isNullOrBlank()) {
            val videoSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(option.url))
            val audioSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(streams.bestAudioUrl))
            exoPlayer.setMediaSource(MergingMediaSource(videoSource, audioSource))
        } else {
            val urlToPlay = option?.url ?: streams.fallbackMuxedUrl
            if (urlToPlay.isNullOrBlank()) {
                errorMessage = "No playable stream available."
                return@LaunchedEffect
            }
            exoPlayer.setMediaSource(mediaSourceFactory.createMediaSource(MediaItem.fromUri(urlToPlay)))
        }
        exoPlayer.prepare()
        if (resumePos > 0L) {
            exoPlayer.seekTo(resumePos)
        }
        exoPlayer.setPlaybackSpeed(playbackSpeed)
        exoPlayer.playWhenReady = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SteadyColors.BgPrimary)
            .then(if (!isLandscape) Modifier.statusBarsPadding() else Modifier)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isLandscape) Modifier.fillMaxSize()
                    else Modifier.aspectRatio(16f / 9f)
                )
                .background(SteadyColors.BgPrimary)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { showControls = !showControls }
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        player = exoPlayer
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (isResolving) {
                CircularProgressIndicator(
                    color = SteadyColors.AccentMint,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            if (sessionRemainingSec > 0L) {
                val mins = sessionRemainingSec / 60L
                val secs = sessionRemainingSec % 60L
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(SteadyColors.BgPrimary.copy(alpha = 0.78f))
                        .border(1.dp, SteadyColors.AccentMint.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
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
                        text = String.format(Locale.US, "%02d:%02d", mins, secs),
                        style = SteadyTypeTokens.MetricMono.copy(color = SteadyColors.AccentMint)
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = showControls && !isResolving,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(SteadyColors.BgPrimary.copy(alpha = 0.48f))
                ) {
                    IconButton(
                        onClick = { handleBackAction() },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = SteadyColors.TextPrimary
                        )
                    }

                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Replay10,
                                contentDescription = "Rewind 10s",
                                tint = SteadyColors.TextPrimary,
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(SteadyColors.AccentMint)
                                .clickable {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = SteadyColors.BgPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                val target = exoPlayer.currentPosition + 10_000L
                                val maxDur = exoPlayer.duration.takeIf { it > 0L } ?: target
                                exoPlayer.seekTo(target.coerceAtMost(maxDur))
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Forward10,
                                contentDescription = "Forward 10s",
                                tint = SteadyColors.TextPrimary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Slider(
                            value = if (durationMs > 0L) (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                            onValueChange = { fraction ->
                                if (durationMs > 0L) {
                                    exoPlayer.seekTo((fraction * durationMs).toLong())
                                }
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = SteadyColors.AccentMint,
                                activeTrackColor = SteadyColors.AccentMint,
                                inactiveTrackColor = SteadyColors.TextMuted.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${formatTime(currentPositionMs)} / ${formatTime(durationMs)}",
                                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextPrimary)
                            )

                            IconButton(onClick = { onToggleOrientation(isLandscape) }) {
                                Icon(
                                    imageVector = if (isLandscape) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                                    contentDescription = "Toggle Fullscreen",
                                    tint = SteadyColors.TextPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!isLandscape) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = resolvedStreams?.title ?: initialTitle,
                        style = SteadyTypeTokens.ScreenTitle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val channel = resolvedStreams?.channelName.orEmpty().ifBlank { initialChannel }
                    if (channel.isNotBlank()) {
                        Text(
                            text = channel,
                            style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = SteadyTypeTokens.Body.copy(color = SteadyColors.SemanticRoastRed)
                    )
                }

                // Finish & Earn (5 FAQ) + Make PDF Note
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (alreadyQuizzedToday) SteadyColors.SurfaceElevated
                                    else SteadyColors.AccentMint
                                )
                                .border(
                                    1.dp,
                                    if (alreadyQuizzedToday) SteadyColors.BorderHairline else SteadyColors.AccentMint,
                                    RoundedCornerShape(999.dp)
                                )
                                .clickable(enabled = !alreadyQuizzedToday) {
                                    hasTriggeredAutoQuiz = true
                                    launchLectureFaq()
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bolt,
                                contentDescription = null,
                                tint = if (alreadyQuizzedToday) SteadyColors.TextMuted else SteadyColors.BgPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = when {
                                    alreadyQuizzedToday -> "Already Quizzed"
                                    wallet.pointsEarnedToday >= DopamineRules.MAX_DAILY_POINTS -> "5 FAQ (30/30 Max)"
                                    else -> "Finish & Earn (5 FAQ)"
                                },
                                style = SteadyTypeTokens.Caption.copy(
                                    color = if (alreadyQuizzedToday) SteadyColors.TextMuted else SteadyColors.BgPrimary
                                )
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(SteadyColors.SurfaceElevated)
                                .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(999.dp))
                                .clickable(enabled = !isDraftingPdf && !isResolving) {
                                    isDraftingPdf = true
                                    pdfError = null
                                    scope.launch {
                                        val latestState = preferences.stateFlow.first()
                                        val streams = resolvedStreams
                                        StudyNoteCreator.createAndSaveNote(
                                            context = context,
                                            preferences = preferences,
                                            state = latestState,
                                            title = streams?.title ?: initialTitle,
                                            subject = latestState.currentStudyTopic.ifBlank { "General" },
                                            sourceType = NoteSourceType.YOUTUBE,
                                            sourceLabel = streams?.channelName.orEmpty().ifBlank { initialChannel },
                                            description = streams?.description.orEmpty(),
                                            transcriptText = streams?.transcriptText.orEmpty(),
                                            useAiPolish = latestState.isAiConfigured
                                        ).onSuccess { saved ->
                                            generatedNote = saved
                                            isDraftingPdf = false
                                        }.onFailure { err ->
                                            pdfError = err.message ?: "PDF generation failed."
                                            isDraftingPdf = false
                                        }
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = SteadyColors.AccentMint,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isDraftingPdf) "Drafting..." else "Make PDF Note",
                                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextPrimary)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${wallet.pointsEarnedToday}/${DopamineRules.MAX_DAILY_POINTS} pts • ${watchedSeconds}s watched",
                            style = SteadyTypeTokens.MetricMono.copy(color = SteadyColors.TextMuted)
                        )
                        if (isDraftingPdf) {
                            Text(
                                text = "Drafting revision PDF...",
                                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                            )
                        }
                    }

                    if (!pdfError.isNullOrBlank()) {
                        Text(
                            text = pdfError.orEmpty(),
                            style = SteadyTypeTokens.Caption.copy(color = SteadyColors.SemanticRoastRed)
                        )
                    }

                    val noteReady = generatedNote
                    if (noteReady != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SteadyColors.SurfaceElevated)
                                .border(1.dp, SteadyColors.AccentMint.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "PDF Saved",
                                style = SteadyTypeTokens.Caption.copy(color = SteadyColors.AccentMint)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TextButton(onClick = { StudyPdfGenerator.openPdf(context, noteReady.pdfFilePath) }) {
                                    Text("Open PDF", color = SteadyColors.AccentMint)
                                }
                                TextButton(onClick = {
                                    val navIntent = Intent(context, MainActivity::class.java).apply {
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                        putExtra(MainActivity.EXTRA_OPEN_TAB, SteadyDestination.Study.route)
                                        putExtra(MainActivity.EXTRA_STUDY_SUBTAB, "NOTES")
                                    }
                                    context.startActivity(navIntent)
                                }) {
                                    Text("View in Notes", color = SteadyColors.TextPrimary)
                                }
                            }
                        }
                    }
                }

                // Speed chips
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "PLAYBACK SPEED", style = SteadyTypeTokens.SectionHeader)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { speed ->
                            val selected = playbackSpeed == speed
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) SteadyColors.AccentMint else SteadyColors.SurfaceElevated)
                                    .border(
                                        1.dp,
                                        if (selected) SteadyColors.AccentMint else SteadyColors.BorderHairline,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        playbackSpeed = speed
                                        exoPlayer.setPlaybackSpeed(speed)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "${speed}x",
                                    style = SteadyTypeTokens.Caption.copy(
                                        color = if (selected) SteadyColors.BgPrimary else SteadyColors.TextPrimary
                                    )
                                )
                            }
                        }
                    }
                }

                // Quality chips
                val options = resolvedStreams?.videoOptions.orEmpty()
                if (options.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = "QUALITY", style = SteadyTypeTokens.SectionHeader)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            options.forEach { option ->
                                val selected = selectedOption?.height == option.height
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) SteadyColors.AccentMint else SteadyColors.SurfaceElevated)
                                        .border(
                                            1.dp,
                                            if (selected) SteadyColors.AccentMint else SteadyColors.BorderHairline,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { selectedOption = option }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = option.qualityLabel,
                                        style = SteadyTypeTokens.Caption.copy(
                                            color = if (selected) SteadyColors.BgPrimary else SteadyColors.TextPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showClaimDialog) {
        AlertDialog(
            onDismissRequest = { showClaimDialog = false },
            containerColor = SteadyColors.SurfaceElevated,
            title = {
                Text(
                    text = "Claim Scroll Minutes?",
                    style = SteadyTypeTokens.ScreenTitle
                )
            },
            text = {
                Text(
                    text = "You watched ${watchedSeconds}s of this lecture. Answer 5 quick FAQs to earn up to +5 pts (+10m) for your Dopamine Wallet.",
                    style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClaimDialog = false
                        hasTriggeredAutoQuiz = true
                        launchLectureFaq()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SteadyColors.AccentMint,
                        contentColor = SteadyColors.BgPrimary
                    )
                ) {
                    Text("Take 5-FAQ Quiz")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showClaimDialog = false
                        onBack()
                    }
                ) {
                    Text("Exit Without Points", color = SteadyColors.TextMuted)
                }
            }
        )
    }
}

private fun extractVideoIdFromUrl(url: String): String {
    return runCatching {
        val uri = android.net.Uri.parse(url)
        uri.getQueryParameter("v") ?: uri.lastPathSegment.orEmpty()
    }.getOrDefault("")
}

private fun formatTime(millis: Long): String {
    val totalSec = (millis / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
