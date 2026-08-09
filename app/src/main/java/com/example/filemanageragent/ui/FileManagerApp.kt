package com.example.filemanageragent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.filemanageragent.AppContainer
import com.example.filemanageragent.navigation.AppDestination
import com.example.filemanageragent.navigation.FileManagerNavHost
import com.example.filemanageragent.ui.feedback.AppSnackbarController
import com.example.filemanageragent.ui.feedback.LocalAppSnackbarController
import kotlinx.coroutines.flow.collectLatest

@Composable
fun FileManagerApp(container: AppContainer) {
    val preferences by container.preferencesStore.state.collectAsStateWithLifecycle()
    val systemDensity = LocalDensity.current
    val appDensity = remember(systemDensity, preferences.fontScale) {
        Density(
            density = systemDensity.density,
            fontScale = systemDensity.fontScale * preferences.fontScale.multiplier,
        )
    }
    val snackbarController = remember { AppSnackbarController() }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarController, snackbarHostState) {
        snackbarController.messages.collectLatest { event ->
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = event.actionLabel,
                withDismissAction = event.actionLabel != null,
                duration = event.duration,
            )
            if (result == SnackbarResult.ActionPerformed) event.onAction?.invoke()
        }
    }

    CompositionLocalProvider(
        LocalDensity provides appDensity,
        LocalAppSnackbarController provides snackbarController,
    ) {
        StartupDirectoryAccess(
            repository = container.fileRepository,
            shizukuAccessManager = container.shizukuAccessManager,
        )
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route
        val showBottomBar = AppDestination.topLevel.any { it.route == currentRoute }
        val inboxSummary by container.fileRepository.observeInboxSummary()
            .collectAsStateWithLifecycle(initialValue = 0 to 0L)

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    BottomNavigationBar(
                        currentRoute = currentRoute,
                        inboxBadgeCount = inboxSummary.first,
                        onNavigate = { destination ->
                            navController.navigate(destination.route) {
                                popUpTo(AppDestination.Home.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
            },
        ) { contentPadding ->
            FileManagerNavHost(
                navController = navController,
                container = container,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(contentPadding),
            )
        }
    }
}
