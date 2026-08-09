package com.example.filemanageragent.ui.feature.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.feature.files.FileTypeBadge
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.feature.files.openFile
import com.example.filemanageragent.ui.feedback.LocalAppSnackbarController
import com.example.filemanageragent.ui.theme.FileManagerColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilePreviewScreen(
    fileId: Long,
    repository: FileRepository,
    onBack: () -> Unit,
    onSendToAgent: (Long) -> Unit,
) {
    val context = LocalContext.current
    val snackbar = LocalAppSnackbarController.current
    val previewViewModel: FilePreviewViewModel = viewModel(
        key = "preview-$fileId",
        factory = FilePreviewViewModel.factory(context, repository, fileId),
    )
    val state by previewViewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FileManagerColors.Background),
    ) {
        TopAppBar(
            title = {
                Text(
                    text = state.file?.displayName ?: "文件预览",
                    color = FileManagerColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "返回",
                        tint = FileManagerColors.TextPrimary,
                    )
                }
            },
            actions = {
                state.file?.let { file ->
                    IconButton(
                        onClick = {
                            openFile(context, file).onFailure {
                                snackbar.show(it.message ?: "没有可打开该文件的应用")
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = "使用其他应用打开",
                            tint = FileManagerColors.TextSecondary,
                        )
                    }
                }
            },
            windowInsets = WindowInsets(0.dp),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = FileManagerColors.Background),
        )

        state.file?.let { file ->
            PreviewFileHeader(
                file = file,
                onSendToAgent = { onSendToAgent(file.id) },
            )
        }

        when {
            state.error != null -> PreviewErrorState(
                message = state.error.orEmpty(),
                onRetry = previewViewModel::retry,
                modifier = Modifier.weight(1f),
            )
            state.kind == FilePreviewKind.TEXT && state.text != null -> TextPreview(
                file = requireNotNull(state.file),
                content = requireNotNull(state.text),
                modifier = Modifier.weight(1f),
            )
            state.kind == FilePreviewKind.IMAGE && state.bitmap != null -> ImagePreview(
                file = requireNotNull(state.file),
                bitmap = requireNotNull(state.bitmap),
                modifier = Modifier.weight(1f),
            )
            state.kind == FilePreviewKind.PDF && state.bitmap != null -> PdfPreview(
                state = state,
                onPrevious = previewViewModel::showPreviousPdfPage,
                onNext = previewViewModel::showNextPdfPage,
                onPageSelected = previewViewModel::showPdfPage,
                modifier = Modifier.weight(1f),
            )
            else -> PreviewLoadingState(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun PreviewFileHeader(
    file: IndexedFile,
    onSendToAgent: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(14.dp),
        color = FileManagerColors.Surface,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileTypeBadge(fileName = file.displayName, category = file.category)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = file.displayName,
                    color = FileManagerColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${previewFormatLabel(file)}  ·  ${formatFileSize(file.sizeBytes)}",
                    modifier = Modifier.padding(top = 3.dp),
                    color = FileManagerColors.TextMuted,
                    fontSize = 10.sp,
                )
            }
            TextButton(
                onClick = onSendToAgent,
                shape = RoundedCornerShape(10.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Send,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = "发送给 Agent",
                    modifier = Modifier.padding(start = 5.dp),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun TextPreview(
    file: IndexedFile,
    content: TextPreviewContent,
    modifier: Modifier = Modifier,
) {
    val lines = remember(content.text) { content.text.split('\n') }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 17.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${previewFormatLabel(file)} · ${content.charsetName} · ${lines.size} 行",
                modifier = Modifier.weight(1f),
                color = FileManagerColors.TextMuted,
                fontSize = 10.sp,
            )
            if (content.truncated) {
                Text(
                    text = "仅显示前 1 MB",
                    color = FileManagerColors.Orange,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        HorizontalDivider(color = FileManagerColors.ResultDivider)
        SelectionContainer {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
            ) {
                itemsIndexed(lines, key = { index, _ -> index }) { index, line ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = (index + 1).toString(),
                            modifier = Modifier.width(42.dp),
                            color = FileManagerColors.TextSubtle,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                        )
                        Text(
                            text = line.ifEmpty { " " },
                            color = FileManagerColors.TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImagePreview(
    file: IndexedFile,
    bitmap: android.graphics.Bitmap,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        ZoomablePreviewImage(
            bitmap = bitmap,
            contentDescription = "${file.displayName} 图片预览",
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun PdfPreview(
    state: FilePreviewUiState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPageSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPageJump by rememberSaveable(state.pdfPageCount) { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .background(FileManagerColors.SurfaceVariant, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            state.bitmap?.let { bitmap ->
                ZoomablePreviewImage(
                    bitmap = bitmap,
                    contentDescription = "PDF 第 ${state.pdfPageIndex + 1} 页",
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (state.isLoading) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = FileManagerColors.Surface.copy(alpha = .9f),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(16.dp).size(24.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            shape = RoundedCornerShape(14.dp),
            color = FileManagerColors.Surface,
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = onPrevious,
                    enabled = state.pdfPageIndex > 0 && !state.isLoading,
                ) {
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = null)
                    Text("上一页")
                }
                TextButton(
                    onClick = { showPageJump = true },
                    enabled = state.pdfPageCount > 1 && !state.isLoading,
                ) {
                    Text(
                        text = "第 ${state.pdfPageIndex + 1} / ${state.pdfPageCount} 页",
                        color = FileManagerColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                TextButton(
                    onClick = onNext,
                    enabled = state.pdfPageIndex < state.pdfPageCount - 1 && !state.isLoading,
                ) {
                    Text("下一页")
                    Icon(Icons.Outlined.ChevronRight, contentDescription = null)
                }
            }
        }
    }
    if (showPageJump) {
        PdfPageJumpDialog(
            currentPageIndex = state.pdfPageIndex,
            pageCount = state.pdfPageCount,
            onDismiss = { showPageJump = false },
            onPageSelected = onPageSelected,
        )
    }
}

@Composable
private fun PreviewLoadingState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
        Text(
            text = "正在生成预览…",
            modifier = Modifier.padding(top = 12.dp),
            color = FileManagerColors.TextMuted,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun PreviewErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "无法生成预览",
            color = FileManagerColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = message,
            modifier = Modifier.padding(top = 7.dp),
            color = FileManagerColors.TextMuted,
            fontSize = 12.sp,
        )
        TextButton(onClick = onRetry, modifier = Modifier.padding(top = 8.dp)) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(5.dp))
            Text("重新加载")
        }
    }
}
