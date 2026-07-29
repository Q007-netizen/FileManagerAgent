package com.example.filemanageragent.ui.feature.home

import com.example.filemanageragent.domain.model.IndexedFile

data class HomeUiState(
    val greeting: String = "早上好",
    val todayFileCount: Int = 0,
    val todaySize: String = "0 B",
    val totalFileCount: Int = 0,
    val hasManagedDirectories: Boolean = false,
    val isLoading: Boolean = true,
    val chartValues: List<Float> = List(7) { 0f },
    val suggestions: List<HomeSuggestion> = emptyList(),
    val categoryCounts: Map<String, Int> = emptyMap(),
    val customCategories: List<HomeCustomCategory> = emptyList(),
    val recentFiles: List<IndexedFile> = emptyList(),
)

data class HomeCustomCategory(
    val id: String,
    val name: String,
    val fileCount: Int,
)

data class HomeSuggestion(
    val title: String,
    val count: Int,
    val size: String,
    val tone: SuggestionTone,
    val actionLabel: String,
    val detectionPending: Boolean = false,
)

enum class SuggestionTone {
    Installers,
    Duplicates,
    LargeFiles,
}
