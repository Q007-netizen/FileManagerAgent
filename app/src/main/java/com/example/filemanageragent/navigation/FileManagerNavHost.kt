package com.example.filemanageragent.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.example.filemanageragent.ui.feature.agent.AgentScreen
import com.example.filemanageragent.ui.feature.home.HomeRoute
import com.example.filemanageragent.ui.feature.inbox.InboxScreen
import com.example.filemanageragent.ui.feature.profile.ProfileScreen
import com.example.filemanageragent.ui.feature.timeline.TimelineRoute
import com.example.filemanageragent.ui.feature.trash.TrashScreen
import com.example.filemanageragent.AppContainer
import com.example.filemanageragent.ui.feature.files.FileCollectionMode
import com.example.filemanageragent.ui.feature.files.FileCollectionScreen
import com.example.filemanageragent.ui.feature.files.FileDetailScreen
import com.example.filemanageragent.ui.feature.files.FolderLocationScreen
import com.example.filemanageragent.ui.feature.auth.LoginScreen
import com.example.filemanageragent.ui.feature.settings.ApiKeyScreen
import com.example.filemanageragent.ui.feature.cleanup.CleanupScreen
import com.example.filemanageragent.ui.feature.zip.ZipPreviewScreen
import com.example.filemanageragent.ui.feature.preview.FilePreviewScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun FileManagerNavHost(
    navController: NavHostController,
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    val apiKeyConfigured by container.apiKeyStore.hasKeyFlow.collectAsStateWithLifecycle()
    val appPreferences by container.preferencesStore.state.collectAsStateWithLifecycle()
    NavHost(
        navController = navController,
        startDestination = AppDestination.Home.route,
        modifier = modifier,
    ) {
        composable(AppDestination.Home.route) {
            HomeRoute(
                repository = container.fileRepository,
                preferencesStore = container.preferencesStore,
                onOpenAgent = { navController.navigate(DetailRoutes.Agent) },
                onOpenInbox = { navController.navigate(AppDestination.Inbox.route) },
                onOpenTrash = { navController.navigate(AppDestination.Trash.route) },
                onOpenRecent = { navController.navigate(DetailRoutes.Recent) },
                onOpenFavorites = { navController.navigate(DetailRoutes.Favorites) },
                onOpenSuggestions = { navController.navigate(DetailRoutes.Suggestions) },
                onOpenProfile = {
                    navController.navigate(AppDestination.Profile.route) {
                        popUpTo(AppDestination.Home.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onOpenFile = { navController.navigate(DetailRoutes.fileDetail(it)) },
                onOpenCategory = { navController.navigate(DetailRoutes.fileCategory(it)) },
                onOpenCustomCategory = { navController.navigate(DetailRoutes.customFileCategory(it)) },
            )
        }
        composable(AppDestination.Timeline.route) {
            TimelineRoute(
                repository = container.fileRepository,
                onOpenDetails = { navController.navigate(DetailRoutes.fileDetail(it)) },
                onPreviewFile = { navController.navigate(DetailRoutes.filePreview(it)) },
                onPreviewZip = { navController.navigate(DetailRoutes.zipPreview(it)) },
                onLocateFile = { navController.navigate(DetailRoutes.folderLocation(it)) },
            )
        }
        composable(AppDestination.Inbox.route) {
            InboxScreen(
                repository = container.fileRepository,
                onOpenDetails = { navController.navigate(DetailRoutes.fileDetail(it)) },
                onPreviewFile = { navController.navigate(DetailRoutes.filePreview(it)) },
                onPreviewZip = { navController.navigate(DetailRoutes.zipPreview(it)) },
            )
        }
        composable(AppDestination.Trash.route) {
            TrashScreen(
                repository = container.fileRepository,
                preferencesStore = container.preferencesStore,
            )
        }
        composable(AppDestination.Profile.route) {
            ProfileScreen(
                repository = container.fileRepository,
                preferencesStore = container.preferencesStore,
                shizukuAccessManager = container.shizukuAccessManager,
                authRepository = container.authRepository,
                cloudIndexSyncRepository = container.cloudIndexSyncRepository,
                apiKeyConfigured = apiKeyConfigured,
                onLogin = { navController.navigate(DetailRoutes.Login) },
                onApiKey = { navController.navigate(DetailRoutes.ApiKey) },
                onOpenTrash = { navController.navigate(AppDestination.Trash.route) },
                onOpenSuggestions = { navController.navigate(AppDestination.Inbox.route) },
            )
        }
        composable(
            route = DetailRoutes.AgentPattern,
            arguments = listOf(
                navArgument("fileId") {
                    type = NavType.LongType
                    defaultValue = -1L
                },
            ),
        ) { entry ->
            val initialAttachmentFileId = entry.arguments
                ?.getLong("fileId")
                ?.takeIf { it >= 0L }
            AgentScreen(
                fileRepository = container.fileRepository,
                authRepository = container.authRepository,
                conversationRepository = container.conversationRepository,
                attachmentRepository = container.attachmentRepository,
                agentRepository = container.agentRepository,
                agentMessageFileRepository = container.agentMessageFileRepository,
                apiKeyStore = container.apiKeyStore,
                preferencesStore = container.preferencesStore,
                cloudIndexSyncRepository = container.cloudIndexSyncRepository,
                agentPlanExecutionRepository = container.agentPlanExecutionRepository,
                initialAttachmentFileId = initialAttachmentFileId,
                onBack = navController::navigateUp,
                onOpenApiKey = { navController.navigate(DetailRoutes.ApiKey) },
                onOpenDetails = { navController.navigate(DetailRoutes.fileDetail(it)) },
                onPreviewFile = { navController.navigate(DetailRoutes.filePreview(it)) },
                onPreviewZip = { navController.navigate(DetailRoutes.zipPreview(it)) },
            )
        }
        DetailRoutes.fileCategoryPages.forEach { categoryPage ->
            composable(categoryPage.route) {
                FileCollectionScreen(
                    title = categoryPage.title,
                    mode = FileCollectionMode.ALL,
                    repository = container.fileRepository,
                    preferencesStore = container.preferencesStore,
                    onBack = navController::navigateUp,
                    onOpenDetails = { navController.navigate(DetailRoutes.fileDetail(it)) },
                    onPreviewFile = { navController.navigate(DetailRoutes.filePreview(it)) },
                    onPreviewZip = { navController.navigate(DetailRoutes.zipPreview(it)) },
                    onLocateFile = { navController.navigate(DetailRoutes.folderLocation(it)) },
                    initialCategory = categoryPage.category,
                    showCategoryFilter = false,
                )
            }
        }
        composable(
            route = DetailRoutes.CustomFileCategoryPattern,
            arguments = listOf(navArgument("categoryId") { type = NavType.StringType }),
        ) { entry ->
            val categoryId = entry.arguments?.getString("categoryId") ?: return@composable
            val category = appPreferences.customFileCategories.firstOrNull { it.id == categoryId }
            if (category == null) {
                LaunchedEffect(categoryId) { navController.navigateUp() }
            } else {
                FileCollectionScreen(
                    title = category.name,
                    mode = FileCollectionMode.ALL,
                    repository = container.fileRepository,
                    preferencesStore = container.preferencesStore,
                    onBack = navController::navigateUp,
                    onOpenDetails = { navController.navigate(DetailRoutes.fileDetail(it)) },
                    onPreviewFile = { navController.navigate(DetailRoutes.filePreview(it)) },
                    onPreviewZip = { navController.navigate(DetailRoutes.zipPreview(it)) },
                    onLocateFile = { navController.navigate(DetailRoutes.folderLocation(it)) },
                    initialCategory = "全部",
                    showCategoryFilter = false,
                    customCategory = category,
                )
            }
        }
        composable(DetailRoutes.Recent) {
            FileCollectionScreen(
                title = "最近文件",
                mode = FileCollectionMode.RECENT,
                repository = container.fileRepository,
                preferencesStore = container.preferencesStore,
                onBack = navController::navigateUp,
                onOpenDetails = { navController.navigate(DetailRoutes.fileDetail(it)) },
                onPreviewFile = { navController.navigate(DetailRoutes.filePreview(it)) },
                onPreviewZip = { navController.navigate(DetailRoutes.zipPreview(it)) },
            )
        }
        composable(DetailRoutes.Favorites) {
            FileCollectionScreen(
                title = "收藏",
                mode = FileCollectionMode.FAVORITES,
                repository = container.fileRepository,
                preferencesStore = container.preferencesStore,
                onBack = navController::navigateUp,
                onOpenDetails = { navController.navigate(DetailRoutes.fileDetail(it)) },
                onPreviewFile = { navController.navigate(DetailRoutes.filePreview(it)) },
                onPreviewZip = { navController.navigate(DetailRoutes.zipPreview(it)) },
            )
        }
        composable(
            route = DetailRoutes.FileDetailPattern,
            arguments = listOf(navArgument("fileId") { type = NavType.LongType }),
        ) { entry ->
            val fileId = entry.arguments?.getLong("fileId") ?: return@composable
            FileDetailScreen(
                fileId = fileId,
                repository = container.fileRepository,
                onBack = navController::navigateUp,
                onPreviewFile = { navController.navigate(DetailRoutes.filePreview(it)) },
                onPreviewZip = { navController.navigate(DetailRoutes.zipPreview(it)) },
            )
        }
        composable(
            route = DetailRoutes.FolderLocationPattern,
            arguments = listOf(navArgument("fileId") { type = NavType.LongType }),
        ) { entry ->
            val fileId = entry.arguments?.getLong("fileId") ?: return@composable
            FolderLocationScreen(
                fileId = fileId,
                repository = container.fileRepository,
                preferencesStore = container.preferencesStore,
                onBack = navController::navigateUp,
                onOpenDetails = { navController.navigate(DetailRoutes.fileDetail(it)) },
                onPreviewFile = { navController.navigate(DetailRoutes.filePreview(it)) },
                onPreviewZip = { navController.navigate(DetailRoutes.zipPreview(it)) },
            )
        }
        composable(
            route = DetailRoutes.FilePreviewPattern,
            arguments = listOf(navArgument("fileId") { type = NavType.LongType }),
        ) { entry ->
            val fileId = entry.arguments?.getLong("fileId") ?: return@composable
            FilePreviewScreen(
                fileId = fileId,
                repository = container.fileRepository,
                onBack = navController::navigateUp,
                onSendToAgent = { navController.navigate(DetailRoutes.agentWithFile(it)) },
            )
        }
        composable(
            route = DetailRoutes.ZipPreviewPattern,
            arguments = listOf(navArgument("fileId") { type = NavType.LongType }),
        ) { entry ->
            val fileId = entry.arguments?.getLong("fileId") ?: return@composable
            ZipPreviewScreen(fileId, container.fileRepository, navController::navigateUp)
        }
        composable(DetailRoutes.Suggestions) {
            CleanupScreen(
                repository = container.fileRepository,
                onBack = navController::navigateUp,
                onOpenDetails = { navController.navigate(DetailRoutes.fileDetail(it)) },
                onPreviewFile = { navController.navigate(DetailRoutes.filePreview(it)) },
                onPreviewZip = { navController.navigate(DetailRoutes.zipPreview(it)) },
            )
        }
        composable(DetailRoutes.Login) {
            LoginScreen(repository = container.authRepository, onBack = navController::navigateUp)
        }
        composable(DetailRoutes.ApiKey) {
            ApiKeyScreen(keyStore = container.apiKeyStore, onBack = navController::navigateUp)
        }
    }
}
