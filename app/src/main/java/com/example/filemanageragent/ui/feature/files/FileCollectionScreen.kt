package com.example.filemanageragent.ui.feature.files

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.data.preferences.CustomFileCategory
import com.example.filemanageragent.data.repository.CloudSyncOutboxWriter
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.data.repository.LocalFileRepository
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.feature.common.EmptyState
import com.example.filemanageragent.ui.feature.preview.FilePreviewKind
import com.example.filemanageragent.ui.feature.preview.filePreviewKind

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileCollectionScreen(
    title: String,
    mode: FileCollectionMode,
    repository: FileRepository,
    preferencesStore: AppPreferencesStore,
    cloudSyncOutboxWriter: CloudSyncOutboxWriter? = null,
    onBack: () -> Unit,
    onOpenDetails: (Long) -> Unit,
    onPreviewFile: (Long) -> Unit,
    onPreviewZip: (Long) -> Unit,
    onLocateFile: (Long) -> Unit = {},
    initialCategory: String = ALL_FILE_CATEGORY,
    showCategoryFilter: Boolean = true,
    customCategory: CustomFileCategory? = null,
    viewModel: FileCollectionViewModel = viewModel(
        key = "${mode.name}:$initialCategory:${customCategory?.id.orEmpty()}:${if (showCategoryFilter) "filter" else "fixed"}",
        factory = FileCollectionViewModel.factory(
            repository,
            preferencesStore,
            mode,
            cloudSyncOutboxWriter,
        ),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by preferencesStore.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedCategory by rememberSaveable(initialCategory) { mutableStateOf(initialCategory) }
    val categories = remember(state.files) { availableFileCategories(state.files).map { it.first } }
    val visibleFiles = remember(state.files, selectedCategory, customCategory) {
        customCategory?.let { category -> state.files.filter { it.id in category.fileIds } }
            ?: filesForCategory(state.files, selectedCategory)
    }
    val sections = remember(state.files, visibleFiles, selectedCategory, customCategory) {
        if (customCategory == null) {
            fileCategorySections(state.files, selectedCategory)
        } else {
            fileCategorySections(visibleFiles, ALL_FILE_CATEGORY)
        }
    }
    var pendingMoveIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var pendingCategoryIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showCategoryAssignment by remember { mutableStateOf(false) }
    val openFromApp: (IndexedFile) -> Unit = { file ->
        when (filePreviewKind(file)) {
            FilePreviewKind.ZIP -> onPreviewZip(file.id)
            FilePreviewKind.EXTERNAL -> {
                openFile(context, file)
                    .onSuccess { viewModel.recordOpened(file.id) }
                    .onFailure { Toast.makeText(context, "无法打开文件", Toast.LENGTH_SHORT).show() }
            }
            else -> onPreviewFile(file.id)
        }
    }
    val moveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null && pendingMoveIds.isNotEmpty()) {
            runCatching {
                LocalFileRepository.takeDirectoryPermission(
                    context.contentResolver,
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                viewModel.move(pendingMoveIds, uri.toString())
            }.onFailure { Toast.makeText(context, it.message ?: "无法获得目录权限", Toast.LENGTH_SHORT).show() }
        }
        pendingMoveIds = emptyList()
    }

    LaunchedEffect(categories, state.isLoading, showCategoryFilter) {
        if (showCategoryFilter && !state.isLoading && state.files.isNotEmpty() && selectedCategory !in categories) {
            selectedCategory = ALL_FILE_CATEGORY
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearMessage()
        }
    }

    if (showCategoryAssignment) {
        CategoryAssignmentDialog(
            categories = preferences.customFileCategories,
            selectedFileIds = pendingCategoryIds,
            onMembershipChanged = { category, assigned ->
                viewModel.setCustomCategoryMembership(category.id, pendingCategoryIds, assigned)
            },
            onDismiss = {
                showCategoryAssignment = false
                pendingCategoryIds = emptySet()
            },
        )
    }

    val isDedicatedCategoryPage = mode == FileCollectionMode.ALL && !showCategoryFilter

    if (isDedicatedCategoryPage) {
        CategoryFileCollection(
            title = title,
            category = customCategory?.name ?: initialCategory,
            files = visibleFiles,
            defaultSortOrder = state.fileSortOrder,
            isLoading = state.isLoading,
            isWorking = state.isWorking,
            onBack = onBack,
            onOpen = openFromApp,
            onLocate = { file -> onLocateFile(file.id) },
            onShare = { file ->
                shareFile(context, file).onFailure {
                    Toast.makeText(context, "无法分享文件", Toast.LENGTH_SHORT).show()
                }
            },
            onShareMultiple = { files ->
                shareFiles(context, files).onFailure {
                    Toast.makeText(context, "无法分享所选文件", Toast.LENGTH_SHORT).show()
                }
            },
            onToggleFavorite = { fileId -> viewModel.toggleFavorite(fileId) },
            onFavoriteMultiple = { files ->
                files.filterNot { it.isFavorite }.forEach { viewModel.toggleFavorite(it.id) }
            },
            onDetails = onOpenDetails,
            onRename = { fileId, newName -> viewModel.rename(fileId, newName) },
            onMove = { fileIds ->
                pendingMoveIds = fileIds
                moveLauncher.launch(null)
            },
            onCategorize = { fileIds ->
                if (preferences.customFileCategories.isEmpty()) {
                    Toast.makeText(context, "请先在首页新建虚拟分类", Toast.LENGTH_SHORT).show()
                } else {
                    pendingCategoryIds = fileIds.toSet()
                    showCategoryAssignment = true
                }
            },
            onMoveToTrash = { fileIds -> viewModel.moveToTrash(fileIds) },
            emptyMessage = customCategory?.let {
                "前往任意文件分类，长按选择文件后点击“分类”，再勾选“${it.name}”即可添加到这里。"
            },
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = {
                Column {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${visibleFiles.size} 个文件 · 已按类型整理",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )
        if (!state.isLoading && visibleFiles.isEmpty()) {
            EmptyState(
                title = when {
                    mode == FileCollectionMode.FAVORITES -> "还没有收藏文件"
                    !showCategoryFilter -> "该分类暂无文件"
                    else -> "还没有索引文件"
                },
                message = when {
                    mode == FileCollectionMode.FAVORITES -> "在文件卡片上点击收藏即可在这里集中查看。"
                    !showCategoryFilter -> "当前没有找到属于“$title”的文件。"
                    else -> "首次进入时选择要管理的目录，应用会自动建立分类索引。"
                },
                modifier = Modifier.weight(1f),
            )
        } else {
            if (showCategoryFilter) {
                FileCategoryFilter(
                    files = state.files,
                    selectedCategory = selectedCategory,
                    onSelected = { selectedCategory = it },
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                sections.forEach { section ->
                    if (showCategoryFilter || selectedCategory == ALL_FILE_CATEGORY) {
                        item(key = "category-${section.category}") {
                            FileCategoryHeader(section.category, section.files.size)
                        }
                    }
                    items(section.files, key = { it.id }) { file ->
                        FileListItem(
                            file = file,
                            onOpen = { openFromApp(file) },
                            onShare = { shareFile(context, file) },
                            onToggleFavorite = { viewModel.toggleFavorite(file.id) },
                            onDetails = { onOpenDetails(file.id) },
                        )
                    }
                }
            }
        }
    }
}
