package com.steady.focus

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.steady.focus.core.design.FloatingNavBar
import com.steady.focus.core.design.SteadyColors
import com.steady.focus.core.design.SteadyDestination
import com.steady.focus.core.design.SteadyTheme
import com.steady.focus.feature.focus.FocusScreen
import com.steady.focus.feature.study.StudyScreen
import com.steady.focus.feature.tutor.ui.TutorScreen
import com.steady.focus.feature.vault.VaultScreen

class MainActivity : ComponentActivity() {

    private var pendingTabRoute by mutableStateOf<String?>(null)
    private var pendingStudySubTab by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        pendingTabRoute = intent?.getStringExtra(EXTRA_OPEN_TAB)
        pendingStudySubTab = intent?.getStringExtra(EXTRA_STUDY_SUBTAB)
        setContent {
            SteadyTheme {
                SteadyRoot(
                    pendingTabRoute = pendingTabRoute,
                    pendingStudySubTab = pendingStudySubTab,
                    onConsumePendingTab = { pendingTabRoute = null },
                    onConsumePendingStudySubTab = { pendingStudySubTab = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingTabRoute = intent.getStringExtra(EXTRA_OPEN_TAB)
        pendingStudySubTab = intent.getStringExtra(EXTRA_STUDY_SUBTAB)
    }

    companion object {
        const val EXTRA_OPEN_TAB = "extra_open_tab"
        const val EXTRA_STUDY_SUBTAB = "extra_study_subtab"
    }
}

@Composable
private fun SteadyRoot(
    pendingTabRoute: String? = null,
    pendingStudySubTab: String? = null,
    onConsumePendingTab: () -> Unit = {},
    onConsumePendingStudySubTab: () -> Unit = {}
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    fun navigateTo(destination: SteadyDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(pendingTabRoute) {
        val target = SteadyDestination.entries.firstOrNull { it.route == pendingTabRoute }
        if (target != null) {
            navigateTo(target)
            onConsumePendingTab()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SteadyColors.BgPrimary)
    ) {
        NavHost(
            navController = navController,
            startDestination = SteadyDestination.Focus.route,
            modifier = Modifier.fillMaxSize()
        ) {
            composable(SteadyDestination.Focus.route) {
                FocusScreen(
                    onOpenVault = { navigateTo(SteadyDestination.Vault) },
                    onOpenStudy = { navigateTo(SteadyDestination.Study) }
                )
            }
            composable(SteadyDestination.Study.route) {
                StudyScreen(
                    pendingSubTab = pendingStudySubTab,
                    onConsumePendingSubTab = onConsumePendingStudySubTab
                )
            }
            composable(SteadyDestination.Tutor.route) {
                TutorScreen(
                    onOpenVault = { navigateTo(SteadyDestination.Vault) },
                    onNavigateToFocus = { navigateTo(SteadyDestination.Focus) }
                )
            }
            composable(SteadyDestination.Vault.route) {
                VaultScreen()
            }
        }

        FloatingNavBar(
            currentRoute = currentRoute,
            onNavigate = ::navigateTo,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
