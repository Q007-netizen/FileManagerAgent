package com.example.filemanageragent.ui.feature.home

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.data.repository.CloudSyncOutboxWriter
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
fun HomeRoute(
    repository: FileRepository,
    preferencesStore: AppPreferencesStore,
    cloudSyncOutboxWriter: CloudSyncOutboxWriter,
    onOpenAgent: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenRecent: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenSuggestions: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenFile: (Long) -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenCustomCategory: (String) -> Unit,
    viewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(repository, preferencesStore, cloudSyncOutboxWriter),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val categoryMessage by viewModel.categoryMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showCreateCategory by rememberSaveable { mutableStateOf(false) }
    var categoryName by rememberSaveable { mutableStateOf("") }
    var pendingDeleteCategoryId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(categoryMessage) {
        categoryMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.clearCategoryMessage()
        }
    }

    HomeScreen(
        state = state,
        onOpenAgent = onOpenAgent,
        onVoiceInput = onOpenAgent,
        onOpenInbox = onOpenInbox,
        onOpenTrash = onOpenTrash,
        onOpenRecent = onOpenRecent,
        onOpenFavorites = onOpenFavorites,
        onOpenSuggestions = onOpenSuggestions,
        onOpenProfile = onOpenProfile,
        onOpenFile = onOpenFile,
        onToggleFavorite = viewModel::toggleFavorite,
        onOpenCategory = onOpenCategory,
        onOpenCustomCategory = onOpenCustomCategory,
        onCreateCategory = { showCreateCategory = true },
        onDeleteCustomCategory = { category -> pendingDeleteCategoryId = category.id },
    )

    if (showCreateCategory) {
        CreateCustomCategoryDialog(
            name = categoryName,
            onNameChange = { categoryName = it },
            onDismiss = {
                showCreateCategory = false
                categoryName = ""
            },
            onConfirm = {
                viewModel.createCustomCategory(name = categoryName)
                showCreateCategory = false
                categoryName = ""
            },
        )
    }

    state.customCategories
        .firstOrNull { it.id == pendingDeleteCategoryId }
        ?.let { category ->
            DeleteCustomCategoryDialog(
                category = category,
                onDismiss = { pendingDeleteCategoryId = null },
                onConfirm = {
                    viewModel.deleteCustomCategory(category.id)
                    pendingDeleteCategoryId = null
                },
            )
        }
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenAgent: () -> Unit,
    onVoiceInput: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenRecent: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenSuggestions: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenFile: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenCustomCategory: (String) -> Unit,
    onCreateCategory: () -> Unit,
    onDeleteCustomCategory: (HomeCustomCategory) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(FileManagerColors.BlueGlow, FileManagerColors.Background),
                    endY = 460f,
                )
            ),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(HomeDimens.SectionSpacing),
        ) {
            item { HomeTopBar(onOpenMenu = onOpenProfile) }
            item {
                FileSearchBar(
                    onOpenSearch = onOpenAgent,
                    onVoiceInput = onVoiceInput,
                    onOpenSmartSearch = onOpenAgent,
                )
            }
            item {
                TodayOverviewCard(
                    state = state,
                    onOpenDetails = { onOpenCategory("全部") },
                )
            }
            item {
                QuickActionsSection(
                    onOpenRecent = onOpenRecent,
                    onOpenInbox = onOpenInbox,
                    onOpenFavorites = onOpenFavorites,
                    onOpenTrash = onOpenTrash,
                )
            }
            item {
                FileCategorySection(
                    state = state,
                    onOpenCategory = onOpenCategory,
                    onOpenCustomCategory = onOpenCustomCategory,
                    onCreateCategory = onCreateCategory,
                    onDeleteCustomCategory = onDeleteCustomCategory,
                )
            }
            item {
                CleanupSuggestionSection(
                    suggestions = state.suggestions,
                    onOpenAll = onOpenSuggestions,
                    onOpenSuggestion = { suggestion ->
                        if (suggestion.tone == SuggestionTone.Installers) {
                            onOpenCategory("安装包")
                        } else {
                            onOpenSuggestions()
                        }
                    },
                )
            }
            item {
                RecentFilesSection(
                    files = state.recentFiles,
                    isLoading = state.isLoading,
                    onOpenMore = onOpenRecent,
                    onOpenFile = onOpenFile,
                    onToggleFavorite = onToggleFavorite,
                )
            }
        }
    }
}
