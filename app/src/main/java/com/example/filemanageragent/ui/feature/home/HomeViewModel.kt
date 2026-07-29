package com.example.filemanageragent.ui.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.data.repository.CloudSyncOutboxWriter
import com.example.filemanageragent.domain.model.FileActivity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit

private data class HomeFileMetrics(
    val todayFileCount: Int,
    val todaySizeBytes: Long,
    val totalFileCount: Int,
    val categoryCounts: Map<String, Int>,
    val oldInstallerCount: Int,
    val oldInstallerBytes: Long,
    val largeFileCount: Int,
    val largeFileBytes: Long,
)

class HomeViewModel(
    private val repository: FileRepository,
    private val preferencesStore: AppPreferencesStore,
    private val cloudSyncOutboxWriter: CloudSyncOutboxWriter,
) : ViewModel() {
    private val dayStart = MutableStateFlow(startOfToday())
    private val mutableCategoryMessage = MutableStateFlow<String?>(null)

    val categoryMessage: StateFlow<String?> = mutableCategoryMessage

    @OptIn(ExperimentalCoroutinesApi::class)
    private val fileMetrics = dayStart.flatMapLatest { currentDayStart ->
        val oldInstallerCutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30)
        combine(
            repository.observeTodaySummary(currentDayStart),
            repository.observeFileCount(),
            repository.observeCategoryCounts(),
            repository.observeOldInstallerSummary(oldInstallerCutoff),
            repository.observeLargeFileSummary(),
        ) { today, totalCount, categoryCounts, oldInstallers, largeFiles ->
            HomeFileMetrics(
                todayFileCount = today.first,
                todaySizeBytes = today.second,
                totalFileCount = totalCount,
                categoryCounts = categoryCounts,
                oldInstallerCount = oldInstallers.first,
                oldInstallerBytes = oldInstallers.second,
                largeFileCount = largeFiles.first,
                largeFileBytes = largeFiles.second,
            )
        }
    }

    private val customCategorySummaries = combine(
        preferencesStore.state,
        repository.observeAllFiles(),
    ) { preferences, files ->
        preferences.customFileCategories.map { category ->
            HomeCustomCategory(
                id = category.id,
                name = category.name,
                fileCount = files.count { it.id in category.fileIds },
            )
        }
    }

    init {
        viewModelScope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                val nextDay = Calendar.getInstance().apply {
                    timeInMillis = now
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                delay((nextDay - now).coerceAtLeast(1_000L))
                dayStart.value = startOfToday()
            }
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observeManagedDirectories(),
        repository.observeRecentFiles(3),
        repository.observeActivities(),
        fileMetrics,
        customCategorySummaries,
    ) { directories, recentFiles, activities, metrics, customCategories ->
        val counts = metrics.categoryCounts.toMutableMap()
        counts["文档"] = listOf("PDF", "Word 文档", "Excel 表格", "PPT 演示", "文本文档", "文档")
            .sumOf { counts[it] ?: 0 }
        HomeUiState(
            todayFileCount = metrics.todayFileCount,
            todaySize = formatBytes(metrics.todaySizeBytes),
            totalFileCount = metrics.totalFileCount,
            hasManagedDirectories = directories.isNotEmpty(),
            isLoading = false,
            chartValues = chartValues(activities),
            categoryCounts = counts,
            customCategories = customCategories,
            suggestions = listOf(
                HomeSuggestion(
                    title = "旧安装包",
                    count = metrics.oldInstallerCount,
                    size = formatBytes(metrics.oldInstallerBytes),
                    tone = SuggestionTone.Installers,
                    actionLabel = "去清理",
                ),
                HomeSuggestion(
                    title = "重复文件",
                    count = 0,
                    size = "",
                    tone = SuggestionTone.Duplicates,
                    actionLabel = "去检测",
                    detectionPending = true,
                ),
                HomeSuggestion(
                    title = "大文件",
                    count = metrics.largeFileCount,
                    size = formatBytes(metrics.largeFileBytes),
                    tone = SuggestionTone.LargeFiles,
                    actionLabel = "去查看",
                ),
            ),
            recentFiles = recentFiles,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun toggleFavorite(fileId: Long) = viewModelScope.launch {
        repository.toggleFavorite(fileId)
    }

    fun createCustomCategory(
        name: String,
    ) = viewModelScope.launch {
        preferencesStore.addCustomFileCategory(name)
            .onSuccess { category ->
                cloudSyncOutboxWriter.enqueueCategoryUpsert(category)
                mutableCategoryMessage.value = "已创建虚拟分类“${category.name}”"
            }
            .onFailure { error ->
                mutableCategoryMessage.value = error.message ?: "创建分类失败"
            }
    }

    fun deleteCustomCategory(categoryId: String) = viewModelScope.launch {
        val category = preferencesStore.state.value.customFileCategories
            .firstOrNull { it.id == categoryId }
        if (category == null) {
            mutableCategoryMessage.value = "分类不存在或已被删除"
            return@launch
        }
        preferencesStore.removeCustomFileCategory(categoryId)
        cloudSyncOutboxWriter.enqueueCategoryDelete(category)
        mutableCategoryMessage.value = "已删除虚拟分类“${category.name}”"
    }

    fun clearCategoryMessage() {
        mutableCategoryMessage.value = null
    }

    companion object {
        private fun startOfToday(): Long = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        fun factory(
            repository: FileRepository,
            preferencesStore: AppPreferencesStore,
            cloudSyncOutboxWriter: CloudSyncOutboxWriter,
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HomeViewModel(repository, preferencesStore, cloudSyncOutboxWriter) as T
        }

        private fun formatBytes(bytes: Long): String = when {
            bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
            bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
            bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
            else -> "$bytes B"
        }

        private fun chartValues(activities: List<FileActivity>): List<Float> {
            val todayStart = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val dayMillis = TimeUnit.DAYS.toMillis(1)
            val dailyCounts = (6 downTo 0).map { daysAgo ->
                val start = todayStart - daysAgo * dayMillis
                val end = start + dayMillis
                activities.count {
                    it.action == "新增" && it.occurredAtMillis >= start && it.occurredAtMillis < end
                }
            }
            val peak = dailyCounts.maxOrNull()?.coerceAtLeast(1) ?: 1
            return dailyCounts.map { it.toFloat() / peak }
        }
    }
}
