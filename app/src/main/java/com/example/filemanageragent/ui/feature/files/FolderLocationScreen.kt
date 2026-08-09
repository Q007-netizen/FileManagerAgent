package com.example.filemanageragent.ui.feature.files

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.feature.common.EmptyState
import com.example.filemanageragent.ui.feature.preview.FilePreviewKind
import com.example.filemanageragent.ui.feature.preview.filePreviewKind
import com.example.filemanageragent.ui.feedback.LocalAppSnackbarController
import com.example.filemanageragent.ui.theme.FileManagerColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderLocationScreen(
    fileId: Long,
    repository: FileRepository,
    preferencesStore: AppPreferencesStore,
    onBack: () -> Unit,
    onOpenDetails: (Long) -> Unit,
    onPreviewFile: (Long) -> Unit,
    onPreviewZip: (Long) -> Unit,
    viewModel: FileCollectionViewModel = viewModel(
        key = "folder-$fileId",
        factory = FileCollectionViewModel.factory(repository, preferencesStore, FileCollectionMode.ALL),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = LocalAppSnackbarController.current
    val targetFile = remember(state.files, fileId) { state.files.firstOrNull { it.id == fileId } }
    val folderFiles = remember(state.files, targetFile?.parentUri) {
        targetFile?.let { target ->
            state.files
                .filter { file ->
                    file.id == target.id ||
                        (target.parentUri != null && file.parentUri == target.parentUri)
                }
                .sortedWith(
                    compareByDescending<IndexedFile> { it.id == fileId }
                        .thenBy { it.displayName.lowercase() },
                )
        }.orEmpty()
    }

    Column(modifier = Modifier.fillMaxSize().background(FileManagerColors.Background)) {
        TopAppBar(
            title = {
                Column {
                    Text("文件所在目录", color = FileManagerColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    targetFile?.let {
                        Text(
                            text = formatFileLocation(it),
                            color = FileManagerColors.TextMuted,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )

        if (!state.isLoading && targetFile == null) {
            EmptyState(
                title = "文件位置不可用",
                message = "该文件可能已经被移动或删除。",
                modifier = Modifier.weight(1f),
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                color = FileManagerColors.ResultBlueSoft,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = "该目录共 ${folderFiles.size} 个已索引文件，目标文件已置于首位",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    color = FileManagerColors.Blue,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(folderFiles, key = { it.id }) { file ->
                    Column {
                        if (file.id == fileId) {
                            Text(
                                text = "当前文件",
                                modifier = Modifier.padding(start = 4.dp, bottom = 5.dp),
                                color = FileManagerColors.Blue,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        FileListItem(
                            file = file,
                            onOpen = {
                                when (filePreviewKind(file)) {
                                    FilePreviewKind.ZIP -> onPreviewZip(file.id)
                                    FilePreviewKind.EXTERNAL -> {
                                        openFile(context, file)
                                            .onSuccess { viewModel.recordOpened(file.id) }
                                            .onFailure { snackbar.show(it.message ?: "无法打开文件") }
                                    }
                                    else -> onPreviewFile(file.id)
                                }
                            },
                            onShare = {
                                shareFile(context, file).onFailure {
                                    snackbar.show(it.message ?: "无法分享文件")
                                }
                            },
                            onToggleFavorite = { viewModel.toggleFavorite(file.id) },
                            onDetails = { onOpenDetails(file.id) },
                        )
                    }
                }
            }
        }
    }
}
