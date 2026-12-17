package com.steady.focus.feature.placeholders

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyTypeTokens

@Composable
fun StudyPlaceholderScreen() {
    PhasePlaceholder(
        title = "Study",
        subtitle = "Ad-Free Study Tube — Phase 2",
        description = "Distraction-free lecture player with zero algorithmic feeds or Shorts.",
        icon = Icons.Outlined.PlayCircle
    )
}

@Composable
fun TutorPlaceholderScreen() {
    PhasePlaceholder(
        title = "Tutor",
        subtitle = "BYOK AI Tutor & Break-Gate Quiz — Phase 3",
        description = "Bring your own API key to unlock quick recall quizzes before earning break time.",
        icon = Icons.Outlined.AutoAwesome
    )
}

@Composable
private fun PhasePlaceholder(
    title: String,
    subtitle: String,
    description: String,
    icon: ImageVector
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SteadyColors.BgPrimary)
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 16.dp, bottom = 104.dp)
    ) {
        Text(
            text = title,
            style = SteadyTypeTokens.ScreenTitle
        )

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(SteadyColors.SurfaceElevated)
                        .border(1.dp, SteadyColors.BorderHairline, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = SteadyColors.AccentMint,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Text(
                    text = subtitle,
                    style = SteadyTypeTokens.RowTitle,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = description,
                    style = SteadyTypeTokens.Body.copy(color = SteadyColors.TextMuted),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
