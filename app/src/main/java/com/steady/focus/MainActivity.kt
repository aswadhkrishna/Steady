package com.steady.focus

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
import androidx.compose.runtime.getValue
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
import com.steady.focus.feature.placeholders.StudyPlaceholderScreen
import com.steady.focus.feature.placeholders.TutorPlaceholderScreen
import com.steady.focus.feature.vault.VaultScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            SteadyTheme {
                SteadyRoot()
            }
        }
    }
}

@Composable
private fun SteadyRoot() {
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
                    onOpenVault = { navigateTo(SteadyDestination.Vault) }
                )
            }
            composable(SteadyDestination.Study.route) {
                StudyPlaceholderScreen()
            }
            composable(SteadyDestination.Tutor.route) {
                TutorPlaceholderScreen()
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
