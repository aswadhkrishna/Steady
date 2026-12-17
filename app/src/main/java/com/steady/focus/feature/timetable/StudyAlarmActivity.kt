package com.steady.focus.feature.timetable

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.steady.focus.MainActivity
import com.steady.focus.core.data.SteadyPreferences
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyDestination
import com.steady.focus.core.design.SteadyTheme
import com.steady.focus.core.design.SteadyTypeTokens
import com.steady.focus.feature.blocker.AppMonitorService
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class StudyAlarmActivity : ComponentActivity() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var activeSlot by mutableStateOf(StudyScheduleSlot(subject = "Study Session"))
    private var isSnooze by mutableStateOf(false)
    private var notificationId: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockscreenFlags()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        hydrateFromIntent(intent)
        startAlarmFeedback()

        setContent {
            SteadyTheme {
                BackHandler(enabled = true) {
                    // Prevent accidental back press from leaving alarm active without choice
                }
                StudyAlarmWakeScreen(
                    slot = activeSlot,
                    isSnooze = isSnooze,
                    onStartFocus = ::handleStartFocus,
                    onSnooze = ::handleSnooze,
                    onSkipToday = ::handleSkipToday
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        stopAlarmFeedback()
        hydrateFromIntent(intent)
        startAlarmFeedback()
    }

    override fun onDestroy() {
        stopAlarmFeedback()
        super.onDestroy()
    }

    private fun configureLockscreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun hydrateFromIntent(intent: Intent?) {
        val diffName = intent?.getStringExtra(StudyAlarmScheduler.EXTRA_DIFFICULTY)
        val difficulty = SubjectDifficulty.entries.firstOrNull { it.name == diffName }
            ?: SubjectDifficulty.HARD
        val hour24 = intent?.getIntExtra(StudyAlarmScheduler.EXTRA_HOUR24, 18) ?: 18
        val minute = intent?.getIntExtra(StudyAlarmScheduler.EXTRA_MINUTE, 30) ?: 30
        val requestCode = intent?.getIntExtra(StudyAlarmScheduler.EXTRA_ALARM_REQUEST_CODE, 1001) ?: 1001

        activeSlot = StudyScheduleSlot(
            id = intent?.getStringExtra(StudyAlarmScheduler.EXTRA_SLOT_ID).orEmpty(),
            alarmRequestCode = requestCode,
            subject = intent?.getStringExtra(StudyAlarmScheduler.EXTRA_SUBJECT)
                ?.takeIf { it.isNotBlank() } ?: "Study Session",
            topicHint = intent?.getStringExtra(StudyAlarmScheduler.EXTRA_TOPIC_HINT).orEmpty(),
            difficulty = difficulty,
            hour24 = hour24,
            minute = minute,
            durationMinutes = intent?.getIntExtra(
                StudyAlarmScheduler.EXTRA_DURATION_MINUTES,
                difficulty.defaultDurationMinutes
            ) ?: difficulty.defaultDurationMinutes,
            autoStrictMode = intent?.getBooleanExtra(StudyAlarmScheduler.EXTRA_AUTO_STRICT_MODE, false) ?: false
        )
        isSnooze = intent?.getBooleanExtra(StudyAlarmScheduler.EXTRA_IS_SNOOZE, false) ?: false
        notificationId = intent?.getIntExtra(StudyAlarmScheduler.EXTRA_NOTIFICATION_ID, requestCode)
            ?: requestCode
    }

    private fun startAlarmFeedback() {
        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        if (alarmUri != null) {
            runCatching {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(this@StudyAlarmActivity, alarmUri)
                    isLooping = true
                    prepare()
                    start()
                }
            }
        }

        runCatching {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                val effect = VibrationEffect.createWaveform(longArrayOf(0L, 450L, 650L), 0)
                vibrator?.vibrate(effect)
            }
        }
    }

    private fun stopAlarmFeedback() {
        runCatching {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        }
        mediaPlayer = null

        runCatching {
            vibrator?.cancel()
        }
        vibrator = null

        if (notificationId != 0) {
            runCatching {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(notificationId)
            }
        }
    }

    private fun handleStartFocus() {
        stopAlarmFeedback()
        val slot = activeSlot
        lifecycleScope.launch {
            val prefs = SteadyPreferences(applicationContext)
            val topic = buildString {
                append(slot.subject)
                if (slot.topicHint.isNotBlank()) {
                    append(" — ")
                    append(slot.topicHint)
                }
            }
            prefs.setCurrentStudyTopic(topic)
            prefs.setSelectedDurationMinutes(slot.durationMinutes)
            if (slot.autoStrictMode) {
                prefs.setStrictMode(true)
            }
            val endTime = System.currentTimeMillis() + slot.durationMinutes * 60_000L
            prefs.startSession(endTime)
            AppMonitorService.start(applicationContext)

            val launchMain = Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, SteadyDestination.Focus.route)
            }
            startActivity(launchMain)
            finish()
        }
    }

    private fun handleSnooze() {
        stopAlarmFeedback()
        StudyAlarmScheduler.scheduleSnooze(applicationContext, activeSlot, 10)
        finish()
    }

    private fun handleSkipToday() {
        stopAlarmFeedback()
        finish()
    }
}

@Composable
private fun StudyAlarmWakeScreen(
    slot: StudyScheduleSlot,
    isSnooze: Boolean,
    onStartFocus: () -> Unit,
    onSnooze: () -> Unit,
    onSkipToday: () -> Unit
) {
    val difficultyColor = when (slot.difficulty) {
        SubjectDifficulty.HARD -> SteadyColors.SemanticRoastRed
        SubjectDifficulty.MEDIUM -> Color(0xFFF59E0B)
        SubjectDifficulty.EASY -> SteadyColors.AccentMint
    }
    val wakeRoastLine = when (slot.difficulty) {
        SubjectDifficulty.HARD -> "Samayam aayi mone! Hard subject aadyam theerthu kalayam."
        SubjectDifficulty.MEDIUM -> "Steady aayi irunnal ithu nissaram! Thudangaam."
        SubjectDifficulty.EASY -> "Easy win time! Quick-aayi theerthu points vaangam."
    }
    val currentClock = LocalTime.now().format(DateTimeFormatter.ofPattern("hh:mm a", Locale.US))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SteadyColors.BgPrimary)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Badge Row
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(difficultyColor.copy(alpha = 0.14f))
                    .border(1.dp, difficultyColor.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = slot.difficulty.label,
                    style = SteadyTypeTokens.Caption.copy(
                        color = difficultyColor,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            if (isSnooze) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(SteadyColors.SurfaceElevated)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(999.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "SNOOZED",
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.TextMuted)
                    )
                }
            }

            if (slot.autoStrictMode) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(SteadyColors.SemanticRoastRed.copy(alpha = 0.12f))
                        .border(
                            1.dp,
                            SteadyColors.SemanticRoastRed.copy(alpha = 0.4f),
                            RoundedCornerShape(999.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = SteadyColors.SemanticRoastRed,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "AUTO STRICT",
                        style = SteadyTypeTokens.Caption.copy(color = SteadyColors.SemanticRoastRed)
                    )
                }
            }
        }

        // Center Wake Display
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Alarm,
                contentDescription = null,
                tint = difficultyColor,
                modifier = Modifier.size(36.dp)
            )

            Text(
                text = currentClock,
                style = SteadyTypeTokens.TimerDisplay.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 48.sp,
                    lineHeight = 54.sp
                ),
                textAlign = TextAlign.Center
            )

            Text(
                text = slot.subject,
                style = SteadyTypeTokens.ScreenTitle.copy(
                    fontSize = 28.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Bold
                ),
                textAlign = TextAlign.Center
            )

            if (slot.topicHint.isNotBlank()) {
                Text(
                    text = slot.topicHint,
                    style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted),
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(SteadyColors.SurfaceElevated)
                    .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "${slot.durationMinutes} min session • Scheduled ${slot.formattedTime()}",
                    style = SteadyTypeTokens.MetricMono.copy(color = SteadyColors.TextPrimary)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = wakeRoastLine,
                style = SteadyTypeTokens.Body.copy(color = SteadyColors.AccentMint),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }

        // Bottom CTAs
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Button(
                onClick = onStartFocus,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(999.dp),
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
                    text = "Start ${slot.durationMinutes}m Focus Now",
                    style = SteadyTypeTokens.RowTitle.copy(
                        color = SteadyColors.BgPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            OutlinedButton(
                onClick = onSnooze,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(999.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Snooze,
                    contentDescription = null,
                    tint = SteadyColors.TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = "Snooze 10m",
                    style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.TextPrimary)
                )
            }

            TextButton(onClick = onSkipToday) {
                Text(
                    text = "Skip Today",
                    style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                )
            }
        }
    }
}
