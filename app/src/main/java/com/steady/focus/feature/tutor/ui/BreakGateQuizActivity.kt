package com.steady.focus.feature.tutor.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.steady.focus.MainActivity
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyDestination
import com.steady.focus.core.design.SteadyTheme

class BreakGateQuizActivity : ComponentActivity() {

    private val viewModel: QuizViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            SteadyTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(Unit) {
                    viewModel.initialize(manualMode = false)
                }

                val canDismissWithBack = state.stage is QuizStage.Fallback ||
                    (state.stage is QuizStage.Summary && state.passed)

                BackHandler(enabled = !canDismissWithBack) {
                    // Guard against accidental back press while Break-Gate Quiz is active.
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(SteadyColors.BgPrimary)
                        .systemBarsPadding()
                ) {
                    QuizContent(
                        state = state,
                        onTopicChange = viewModel::updateTopicInput,
                        onSubmitTopic = viewModel::submitTopicAndGenerate,
                        onSelectOption = viewModel::selectOption,
                        onNextQuestion = viewModel::nextQuestion,
                        onRetryQuiz = viewModel::retryFreshQuiz,
                        onUnlockBreak = {
                            viewModel.stopAudio()
                            finish()
                        },
                        onAddRevisionLock = {
                            viewModel.startFiveMinuteRevisionLock {
                                openMainTab(SteadyDestination.Focus.route)
                            }
                        },
                        onEndSessionAnyway = {
                            viewModel.stopAudio()
                            finish()
                        },
                        onOpenVaultSettings = {
                            viewModel.stopAudio()
                            openMainTab(SteadyDestination.Vault.route)
                        }
                    )
                }
            }
        }
    }

    private fun openMainTab(route: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_TAB, route)
        }
        startActivity(intent)
        finish()
    }

    override fun onDestroy() {
        viewModel.stopAudio()
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var lastLaunchedSessionEndMillis: Long = 0L

        @Synchronized
        fun launchIfNeeded(context: Context, sessionEndMillis: Long) {
            if (sessionEndMillis <= 0L || sessionEndMillis == lastLaunchedSessionEndMillis) return
            lastLaunchedSessionEndMillis = sessionEndMillis

            val intent = Intent(context, BreakGateQuizActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            context.startActivity(intent)
        }
    }
}
