package com.steady.focus.feature.blocker

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.steady.focus.MainActivity
import com.steady.focus.core.audio.MemeSoundManager
import com.steady.focus.core.data.MalayalamRoasts
import com.steady.focus.core.data.SoundBucket
import com.steady.focus.core.data.SteadyPreferences
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyTheme
import com.steady.focus.core.design.SteadyTypeTokens
import kotlinx.coroutines.flow.first

class RoastActivity : ComponentActivity() {

    private lateinit var soundManager: MemeSoundManager
    private lateinit var preferences: SteadyPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenDisplay()

        soundManager = MemeSoundManager(applicationContext)
        preferences = SteadyPreferences(applicationContext)

        val blockedPackage = intent.getStringExtra(EXTRA_BLOCKED_PACKAGE).orEmpty()
        val remainingMillis = intent.getLongExtra(EXTRA_REMAINING_MILLIS, 0L)
        val appLabel = resolveAppLabel(blockedPackage)

        setContent {
            SteadyTheme {
                var roastText by remember { mutableStateOf(MalayalamRoasts.random()) }
                var playedBucket by remember { mutableStateOf<SoundBucket?>(null) }
                val headphonesOn = remember { soundManager.areHeadphonesConnected() }

                LaunchedEffect(Unit) {
                    val state = preferences.stateFlow.first()
                    playedBucket = soundManager.playRoastClip(state.soundClips)
                }

                BackHandler(enabled = true) {
                    returnToFocus()
                }

                RoastOverlayScreen(
                    blockedAppName = appLabel,
                    roastText = roastText,
                    remainingMinutes = (remainingMillis / 60_000L).coerceAtLeast(1L),
                    playedBucket = playedBucket,
                    headphonesOn = headphonesOn,
                    onBackToFocus = ::returnToFocus,
                    onGoHome = ::goHome
                )
            }
        }
    }

    private fun configureLockScreenDisplay() {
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
    }

    private fun resolveAppLabel(packageName: String): String {
        if (packageName.isBlank()) return "Distracting App"
        return runCatching {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    private fun returnToFocus() {
        soundManager.stop()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        startActivity(intent)
        finish()
    }

    private fun goHome() {
        soundManager.stop()
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    override fun onDestroy() {
        soundManager.stop()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
        const val EXTRA_REMAINING_MILLIS = "extra_remaining_millis"
    }
}

@Composable
private fun RoastOverlayScreen(
    blockedAppName: String,
    roastText: String,
    remainingMinutes: Long,
    playedBucket: SoundBucket?,
    headphonesOn: Boolean,
    onBackToFocus: () -> Unit,
    onGoHome: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SteadyColors.BgPrimary)
            .systemBarsPadding()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(SteadyColors.SurfaceGlass)
                .border(
                    width = 1.dp,
                    color = SteadyColors.SemanticRoastRed.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(SteadyColors.SemanticRoastRed.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Block,
                    contentDescription = "Blocked",
                    tint = SteadyColors.SemanticRoastRed,
                    modifier = Modifier.size(28.dp)
                )
            }

            Text(
                text = "$blockedAppName IS BLOCKED",
                style = SteadyTypeTokens.SectionHeader.copy(color = SteadyColors.SemanticRoastRed),
                textAlign = TextAlign.Center
            )

            Text(
                text = roastText,
                style = SteadyTypeTokens.ScreenTitle,
                textAlign = TextAlign.Center
            )

            Text(
                text = "$remainingMinutes min remaining in focus session",
                style = SteadyTypeTokens.Caption,
                textAlign = TextAlign.Center
            )

            if (playedBucket != null) {
                val label = when (playedBucket) {
                    SoundBucket.EXPLICIT -> "Explicit audio routed to headphones"
                    SoundBucket.CLEAN -> if (headphonesOn) "Clean roast clip" else "Speaker-safe clean clip"
                }
                androidx.compose.foundation.layout.Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(SteadyColors.SurfaceElevated)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = if (headphonesOn) Icons.Outlined.Headphones else Icons.Outlined.VolumeUp,
                        contentDescription = null,
                        tint = SteadyColors.TextMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = label,
                        style = SteadyTypeTokens.Caption
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = onBackToFocus,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SteadyColors.AccentMint,
                    contentColor = SteadyColors.BgPrimary
                )
            ) {
                Text(
                    text = "Back to Focus",
                    style = SteadyTypeTokens.RowTitle.copy(color = SteadyColors.BgPrimary)
                )
            }

            OutlinedButton(
                onClick = onGoHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = "Exit to Home",
                    style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted)
                )
            }
        }
    }
}
