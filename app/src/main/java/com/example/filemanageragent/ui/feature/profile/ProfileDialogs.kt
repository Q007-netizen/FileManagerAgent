package com.example.filemanageragent.ui.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.domain.model.ManagedDirectory
import com.example.filemanageragent.data.preferences.AppFontScale
import com.example.filemanageragent.data.preferences.FileSortOrder
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.theme.FileManagerColors
import com.example.filemanageragent.data.scanner.RawFileScanner
import com.example.filemanageragent.data.shizuku.ShizukuQqContract

@Composable
internal fun FilePermissionDialog(
    directories: List<ManagedDirectory>,
    allFilesGranted: Boolean,
    isScanning: Boolean,
    message: String?,
    onAddDirectory: () -> Unit,
    onRemoveDirectory: (String) -> Unit,
    onScanAllFiles: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("文件权限管理") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                PermissionStatusLine(
                    title = "完整文件访问",
                    detail = if (allFilesGranted) "已授权，可读取共享存储" else "未授权，可按需开启",
                    granted = allFilesGranted,
                )
                Text(
                    text = if (directories.isEmpty()) "尚未选择单独管理的目录" else "已授权 ${directories.size} 个目录",
                    modifier = Modifier.padding(top = 14.dp),
                    color = FileManagerColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                directories.forEach { directory ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            tint = FileManagerColors.Blue,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = directory.displayName,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .weight(1f),
                            color = FileManagerColors.TextBody,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                        if (directory.treeUri != RawFileScanner.ROOT_URI && directory.treeUri != ShizukuQqContract.ROOT_URI) {
                            IconButton(
                                onClick = { onRemoveDirectory(directory.treeUri) },
                                enabled = !isScanning,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "移除 ${directory.displayName}",
                                    tint = FileManagerColors.TextMuted,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
                if (isScanning) {
                    Row(
                        modifier = Modifier.padding(top = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("正在读取文件…", modifier = Modifier.padding(start = 8.dp), fontSize = 12.sp)
                    }
                } else {
                    message?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            text = it,
                            modifier = Modifier.padding(top = 12.dp),
                            color = FileManagerColors.Blue,
                            fontSize = 12.sp,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onScanAllFiles,
                    enabled = !isScanning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                ) {
                    Text(if (allFilesGranted) "重新扫描全部文件" else "开启全部文件访问")
                }
                Button(
                    onClick = onAddDirectory,
                    enabled = !isScanning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    Text(if (directories.isEmpty()) "选择管理目录" else "添加管理目录")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        },
    )
}

@Composable
private fun PermissionStatusLine(
    title: String,
    detail: String,
    granted: Boolean,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(
                    if (granted) FileManagerColors.ProfileGreenSoft else FileManagerColors.AmberSoft,
                    RoundedCornerShape(10.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (granted) Icons.Outlined.CheckCircle else Icons.Outlined.FolderOpen,
                contentDescription = null,
                tint = if (granted) FileManagerColors.ProfileGreen else FileManagerColors.Amber,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.padding(start = 10.dp)) {
            Text(title, color = FileManagerColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(detail, color = FileManagerColors.TextMuted, fontSize = 11.sp)
        }
    }
}

@Composable
internal fun ProfileInfoDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message, color = FileManagerColors.TextBody, fontSize = 13.sp, lineHeight = 20.sp) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("知道了") }
        },
    )
}

@Composable
internal fun FileSortOrderDialog(
    selected: FileSortOrder,
    onSelect: (FileSortOrder) -> Unit,
    onDismiss: () -> Unit,
) {
    ProfileChoiceDialog(
        title = "默认文件排序",
        options = FileSortOrder.entries.map { order ->
            ProfileChoice(
                key = order.name,
                title = order.label,
                description = when (order) {
                    FileSortOrder.MODIFIED_DESC -> "最近修改的文件优先显示"
                    FileSortOrder.NAME_ASC -> "按文件名称从 A 到 Z 排列"
                    FileSortOrder.SIZE_DESC -> "占用空间较大的文件优先显示"
                },
            )
        },
        selectedKey = selected.name,
        onSelect = { key -> FileSortOrder.entries.firstOrNull { it.name == key }?.let(onSelect) },
        onDismiss = onDismiss,
    )
}

@Composable
internal fun DisplaySettingsDialog(
    selected: AppFontScale,
    onSelect: (AppFontScale) -> Unit,
    onDismiss: () -> Unit,
) {
    ProfileChoiceDialog(
        title = "显示与字体",
        options = AppFontScale.entries.map { scale ->
            ProfileChoice(
                key = scale.name,
                title = scale.label,
                description = when (scale) {
                    AppFontScale.STANDARD -> "保持当前字号，并继续跟随系统缩放"
                    AppFontScale.LARGE -> "在系统字号基础上额外放大 15%"
                },
            )
        },
        selectedKey = selected.name,
        onSelect = { key -> AppFontScale.entries.firstOrNull { it.name == key }?.let(onSelect) },
        onDismiss = onDismiss,
    )
}

private data class ProfileChoice(
    val key: String,
    val title: String,
    val description: String,
)

@Composable
private fun ProfileChoiceDialog(
    title: String,
    options: List<ProfileChoice>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClickLabel = option.title) { onSelect(option.key) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = option.key == selectedKey,
                            onClick = { onSelect(option.key) },
                        )
                        Column(modifier = Modifier.padding(start = 7.dp)) {
                            Text(
                                text = option.title,
                                color = FileManagerColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = option.description,
                                modifier = Modifier.padding(top = 2.dp),
                                color = FileManagerColors.TextMuted,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        },
    )
}

@Composable
internal fun ClearCacheDialog(
    cacheBytes: Long,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("清理缓存？") },
        text = {
            Text(
                text = "将清理 ${formatFileSize(cacheBytes)} 临时缓存，不会删除已索引文件、收藏或 API Key。",
                color = FileManagerColors.TextBody,
                fontSize = 13.sp,
                lineHeight = 20.sp,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("立即清理", color = FileManagerColors.Red) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
