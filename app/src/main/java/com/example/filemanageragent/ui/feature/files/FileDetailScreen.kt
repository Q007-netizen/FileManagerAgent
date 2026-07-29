package com.example.filemanageragent.ui.feature.files

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.data.repository.LocalFileRepository
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.ui.FileMateMark
import com.example.filemanageragent.ui.feature.common.EmptyState
import com.example.filemanageragent.ui.feature.preview.FilePreviewKind
import com.example.filemanageragent.ui.feature.preview.filePreviewKind
import com.example.filemanageragent.ui.feature.preview.previewActionLabel
import com.example.filemanageragent.ui.theme.FileManagerColors
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileDetailScreen(
    fileId: Long,
    repository: FileRepository,
    onBack: () -> Unit,
    onPreviewFile: (Long) -> Unit,
    onPreviewZip: (Long) -> Unit,
    viewModel: FileDetailViewModel = viewModel(
        key = "file-$fileId",
        factory = FileDetailViewModel.factory(repository, fileId),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val file = state.file
    var note by remember(file?.id, file?.note) { mutableStateOf(file?.note.orEmpty()) }
    var showNoteEditor by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showTrashConfirm by remember { mutableStateOf(false) }

    val moveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                LocalFileRepository.takeDirectoryPermission(
                    context.contentResolver,
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                viewModel.move(uri.toString())
            }.onFailure {
                Toast.makeText(context, it.message ?: "无法获得目录权限", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearMessage()
        }
    }
    LaunchedEffect(state.movedToTrash) {
        if (state.movedToTrash) onBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FileManagerColors.Background),
    ) {
        DetailTopBar(
            showActions = file != null,
            isZip = file?.displayName?.endsWith(".zip", ignoreCase = true) == true,
            onBack = onBack,
            onEditNote = { showNoteEditor = true },
            onMove = { moveLauncher.launch(null) },
            onPreviewZip = { file?.let { onPreviewZip(it.id) } },
            onMoveToTrash = { showTrashConfirm = true },
        )

        if (file == null) {
            EmptyState(
                title = "文件不可用",
                message = "该文件可能已被外部应用移动或删除。",
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                item { FileHeaderSection(file) }
                item { DetailSectionDivider() }
                item {
                    FileActionsSection(
                        primaryActionLabel = previewActionLabel(file),
                        primaryActionIcon = if (filePreviewKind(file) == FilePreviewKind.EXTERNAL) {
                            Icons.AutoMirrored.Outlined.OpenInNew
                        } else {
                            Icons.Outlined.Visibility
                        },
                        isFavorite = file.isFavorite,
                        enabled = !state.isWorking,
                        onOpen = {
                            when (filePreviewKind(file)) {
                                FilePreviewKind.ZIP -> onPreviewZip(file.id)
                                FilePreviewKind.EXTERNAL -> {
                                    openFile(context, file)
                                        .onSuccess { viewModel.recordOpened() }
                                        .onFailure { Toast.makeText(context, it.message ?: "无法打开文件", Toast.LENGTH_SHORT).show() }
                                }
                                else -> onPreviewFile(file.id)
                            }
                        },
                        onShare = {
                            shareFile(context, file).onFailure {
                                Toast.makeText(context, it.message ?: "无法分享文件", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onRename = { showRename = true },
                        onMove = { moveLauncher.launch(null) },
                        onFavorite = viewModel::toggleFavorite,
                    )
                }
                item { DetailSectionDivider() }
                item {
                    FileAttributesSection(
                        file = file,
                        onEditNote = { showNoteEditor = true },
                        onCopy = { label, value -> copyToClipboard(context, label, value) },
                    )
                }
                item { DetailSectionDivider() }
                item {
                    AgentSuggestionSection(
                        file = file,
                        enabled = !state.isWorking,
                        onMove = { moveLauncher.launch(null) },
                    )
                }
                item { DetailSectionDivider() }
                item { RecentOperationsSection(file) }
            }
        }
    }

    if (showNoteEditor && file != null) {
        AlertDialog(
            onDismissRequest = {
                note = file.note
                showNoteEditor = false
            },
            title = { Text("编辑备注") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("添加便于 Agent 理解文件内容的备注") },
                    minLines = 3,
                    maxLines = 6,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (note != file.note) viewModel.saveNote(note)
                        showNoteEditor = false
                    },
                    enabled = !state.isWorking,
                ) {
                    Text(if (note == file.note) "完成" else "保存")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        note = file.note
                        showNoteEditor = false
                    },
                ) { Text("取消") }
            },
        )
    }

    if (showRename && file != null) {
        var newName by remember(file.displayName) { mutableStateOf(file.displayName) }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("重命名文件") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.rename(newName)
                        showRename = false
                    },
                    enabled = newName.isNotBlank() && newName != file.displayName && !state.isWorking,
                ) { Text("确认") }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("取消") }
            },
        )
    }

    if (showTrashConfirm && file != null) {
        AlertDialog(
            onDismissRequest = { showTrashConfirm = false },
            title = { Text("移入回收站？") },
            text = { Text("应用会保留一份可恢复副本，再从原目录移除文件，并按照回收站设置自动清理。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.moveToTrash()
                        showTrashConfirm = false
                    },
                    enabled = !state.isWorking,
                ) {
                    Text("确认", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTrashConfirm = false }) { Text("取消") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailTopBar(
    showActions: Boolean,
    isZip: Boolean,
    onBack: () -> Unit,
    onEditNote: () -> Unit,
    onMove: () -> Unit,
    onPreviewZip: () -> Unit,
    onMoveToTrash: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    TopAppBar(
        title = {
            Text(
                text = "文件详情",
                color = FileManagerColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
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
            if (showActions) {
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = "更多操作",
                            tint = FileManagerColors.MenuIcon,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("编辑备注") },
                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEditNote()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("移动到其他目录") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onMove()
                            },
                        )
                        if (isZip) {
                            DropdownMenuItem(
                                text = { Text("预览 ZIP 目录") },
                                leadingIcon = { Icon(Icons.Outlined.FolderZip, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onPreviewZip()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("移入安全回收站", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onMoveToTrash()
                            },
                        )
                    }
                }
            }
        },
        expandedHeight = 52.dp,
        windowInsets = WindowInsets(0.dp),
        colors = TopAppBarDefaults.topAppBarColors(containerColor = FileManagerColors.Background),
    )
}

@Composable
private fun FileHeaderSection(file: IndexedFile) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileTypeBadge(
                fileName = file.displayName,
                modifier = Modifier.size(54.dp),
                category = file.category,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp),
            ) {
                Text(
                    text = file.displayName,
                    color = FileManagerColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${fileTypeLabel(file)}  ·  ${formatFileSize(file.sizeBytes)}",
                    modifier = Modifier.padding(top = 5.dp),
                    color = FileManagerColors.TextMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                color = FileManagerColors.PurpleSoft,
                shape = RoundedCornerShape(8.dp),
                shadowElevation = 0.dp,
            ) {
                Text(
                    text = "本地",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    color = FileManagerColors.Purple,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun FileActionsSection(
    primaryActionLabel: String,
    primaryActionIcon: ImageVector,
    isFavorite: Boolean,
    enabled: Boolean,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onFavorite: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            DetailAction(primaryActionLabel, primaryActionIcon, FileManagerColors.Blue, FileManagerColors.BlueSoft, enabled, onOpen)
            DetailAction("分享", Icons.Outlined.Share, FileManagerColors.Mint, FileManagerColors.MintSoft, enabled, onShare)
            DetailAction("重命名", Icons.Outlined.Edit, FileManagerColors.Purple, FileManagerColors.PurpleSoft, enabled, onRename)
            DetailAction("移动", Icons.AutoMirrored.Outlined.DriveFileMove, FileManagerColors.Orange, FileManagerColors.OrangeSoft, enabled, onMove)
            DetailAction(
                label = if (isFavorite) "已收藏" else "收藏",
                icon = if (isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                accent = FileManagerColors.Amber,
                container = FileManagerColors.AmberSoft,
                enabled = enabled,
                onClick = onFavorite,
            )
        }
    }
}

@Composable
private fun RowScope.DetailAction(
    label: String,
    icon: ImageVector,
    accent: Color,
    container: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(container, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) accent else accent.copy(alpha = .4f),
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = label,
            modifier = Modifier.padding(top = 5.dp),
            color = if (enabled) FileManagerColors.TextSecondary else FileManagerColors.TextMuted,
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun FileAttributesSection(
    file: IndexedFile,
    onEditNote: () -> Unit,
    onCopy: (String, String) -> Unit,
) {
    val location = fullFileLocation(file)
    val sha256 = file.sha256
    val tags = buildList {
        file.category?.takeIf { it.isNotBlank() }?.let(::add)
        if (file.isFavorite) add("已收藏")
        if (file.isProcessed) add("已处理")
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White,
        shadowElevation = 0.dp,
    ) {
        Column {
            DetailSectionTitle("文件属性")
            AttributeRow(
                icon = Icons.Outlined.FolderOpen,
                label = "文件位置",
                value = location,
                trailingText = "复制",
                onClick = { onCopy("文件位置", location) },
            )
            AttributeDivider()
            AttributeRow(
                icon = Icons.Outlined.Info,
                label = "文件大小",
                value = "${formatFileSize(file.sizeBytes)}（${NumberFormat.getIntegerInstance(Locale.CHINA).format(file.sizeBytes)} 字节）",
            )
            AttributeDivider()
            AttributeRow(
                icon = Icons.Outlined.Schedule,
                label = "修改时间",
                value = formatDetailDate(file.modifiedAtMillis),
            )
            AttributeDivider()
            AttributeRow(
                icon = Icons.AutoMirrored.Outlined.InsertDriveFile,
                label = "文件类型",
                value = fileTypeLabel(file),
            )
            AttributeDivider()
            AttributeTagsRow(tags.ifEmpty { listOf("未分类") })
            AttributeDivider()
            AttributeRow(
                icon = Icons.Outlined.Edit,
                label = "备注",
                value = file.note.ifBlank { "点击添加备注" },
                valueMuted = file.note.isBlank(),
                trailingText = "编辑",
                onClick = onEditNote,
            )
            if (!sha256.isNullOrBlank()) {
                AttributeDivider()
                AttributeRow(
                    icon = Icons.Outlined.Info,
                    label = "文件哈希",
                    value = sha256,
                    trailingText = "复制",
                    onClick = { onCopy("文件哈希", sha256) },
                )
            }
        }
    }
}

@Composable
private fun DetailSectionTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
        color = FileManagerColors.TextPrimary,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun AttributeRow(
    icon: ImageVector,
    label: String,
    value: String,
    valueMuted: Boolean = false,
    trailingText: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val rowModifier = if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)

    Row(
        modifier = rowModifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = FileManagerColors.TextMuted,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            modifier = Modifier
                .width(86.dp)
                .padding(start = 10.dp),
            color = FileManagerColors.TextBody,
            fontSize = 12.sp,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            color = if (valueMuted) FileManagerColors.TextMuted else FileManagerColors.TextSecondary,
            fontSize = 12.sp,
            maxLines = if (label == "文件位置") 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailingText != null) {
            Text(
                text = trailingText,
                modifier = Modifier.padding(start = 10.dp),
                color = FileManagerColors.Blue,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun AttributeTagsRow(tags: List<String>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.StarBorder,
            contentDescription = null,
            tint = FileManagerColors.TextMuted,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = "标签",
            modifier = Modifier
                .width(86.dp)
                .padding(start = 10.dp),
            color = FileManagerColors.TextBody,
            fontSize = 12.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tags.take(3).forEachIndexed { index, tag ->
                Surface(
                    color = if (index == 0) FileManagerColors.BlueSoft else FileManagerColors.PurpleSoft,
                    shape = RoundedCornerShape(8.dp),
                    shadowElevation = 0.dp,
                ) {
                    Text(
                        text = tag,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        color = if (index == 0) FileManagerColors.Blue else FileManagerColors.Purple,
                        fontSize = 10.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun AgentSuggestionSection(
    file: IndexedFile,
    enabled: Boolean,
    onMove: () -> Unit,
) {
    val suggestedFolder = suggestedFolder(file)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(FileManagerColors.BlueSoft, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                FileMateMark(modifier = Modifier.size(26.dp))
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Agent 整理建议",
                        color = FileManagerColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = FileManagerColors.Purple,
                        modifier = Modifier
                            .padding(start = 5.dp)
                            .size(14.dp),
                    )
                }
                Text(
                    text = "建议归入 $suggestedFolder，便于后续搜索与管理。",
                    modifier = Modifier.padding(top = 3.dp),
                    color = FileManagerColors.TextMuted,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "移动",
                modifier = Modifier
                    .background(FileManagerColors.BlueSoft, RoundedCornerShape(8.dp))
                    .clickable(enabled = enabled, onClick = onMove)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                color = if (enabled) FileManagerColors.Blue else FileManagerColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun RecentOperationsSection(file: IndexedFile) {
    val records = remember(file) { buildRecentRecords(file) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White,
        shadowElevation = 0.dp,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "最近操作",
                    modifier = Modifier.weight(1f),
                    color = FileManagerColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${records.size} 条记录",
                    color = FileManagerColors.TextMuted,
                    fontSize = 11.sp,
                )
            }
            records.forEachIndexed { index, record ->
                RecentOperationRow(record)
                if (index != records.lastIndex) AttributeDivider()
            }
        }
    }
}

@Composable
private fun RecentOperationRow(record: DetailRecord) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(record.container, RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = record.icon,
                contentDescription = null,
                tint = record.accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 11.dp),
        ) {
            Text(
                text = record.title,
                color = FileManagerColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = record.description,
                color = FileManagerColors.TextMuted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = record.time,
            color = FileManagerColors.TextMuted,
            fontSize = 10.sp,
        )
    }
}

@Composable
private fun AttributeDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 130.dp),
        thickness = 1.dp,
        color = FileManagerColors.ResultDivider,
    )
}

@Composable
private fun DetailSectionDivider() {
    HorizontalDivider(
        thickness = 1.dp,
        color = FileManagerColors.ResultDivider,
    )
}

private data class DetailRecord(
    val title: String,
    val description: String,
    val time: String,
    val icon: ImageVector,
    val accent: Color,
    val container: Color,
)

private fun buildRecentRecords(file: IndexedFile): List<DetailRecord> {
    val records = mutableListOf<DetailRecord>()
    if (file.isFavorite) {
        records += DetailRecord(
            title = "已收藏",
            description = "当前文件保存在收藏列表",
            time = "当前",
            icon = Icons.Rounded.Star,
            accent = FileManagerColors.Amber,
            container = FileManagerColors.AmberSoft,
        )
    }
    if (file.modifiedAtMillis > 0L) {
        records += DetailRecord(
            title = "最近修改",
            description = "文件内容或属性发生更新",
            time = formatRecordDate(file.modifiedAtMillis),
            icon = Icons.Outlined.Schedule,
            accent = FileManagerColors.Blue,
            container = FileManagerColors.BlueSoft,
        )
    }
    if (file.discoveredAtMillis in 1L..(System.currentTimeMillis() + ONE_DAY_MILLIS)) {
        records += DetailRecord(
            title = "建立索引",
            description = "FileMate 已记录该文件",
            time = formatRecordDate(file.discoveredAtMillis),
            icon = Icons.Outlined.AutoAwesome,
            accent = FileManagerColors.Purple,
            container = FileManagerColors.PurpleSoft,
        )
    }
    return records.take(3)
}

private fun fullFileLocation(file: IndexedFile): String {
    val folder = formatFileLocation(file).trimEnd('/')
    return if (folder.isBlank() || folder == "内部存储") {
        "内部存储/${file.displayName}"
    } else {
        "$folder/${file.displayName}"
    }
}

private fun fileTypeLabel(file: IndexedFile): String =
    file.category
        ?.takeIf { it.isNotBlank() }
        ?: file.mimeType
            ?.takeIf { it.isNotBlank() }
        ?: file.displayName.substringAfterLast('.', "未知").uppercase(Locale.ROOT)

private fun suggestedFolder(file: IndexedFile): String = when (file.category) {
    "PDF", "Word 文档", "Excel 表格", "PPT 演示", "文本文档", "文档" -> "文档/${file.category}"
    "图片" -> "图片/已整理"
    "视频" -> "视频/已整理"
    "音频" -> "音频/已整理"
    "压缩包" -> "归档/压缩包"
    "安装包" -> "安装包"
    "代码文件", "代码与文本" -> "文档/代码文件"
    else -> "文档/待整理"
}

private fun formatDetailDate(timestamp: Long): String =
    formatDate(timestamp, "yyyy/MM/dd HH:mm")

private fun formatRecordDate(timestamp: Long): String =
    formatDate(timestamp, "MM/dd HH:mm")

private fun formatDate(timestamp: Long, pattern: String): String {
    if (timestamp <= 0L) return "未知"
    return SimpleDateFormat(pattern, Locale.CHINA).format(Date(timestamp))
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "$label 已复制", Toast.LENGTH_SHORT).show()
}

private const val ONE_DAY_MILLIS = 24L * 60L * 60L * 1_000L
