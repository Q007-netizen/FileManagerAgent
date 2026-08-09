package com.example.filemanageragent.ui.feature.files

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.example.filemanageragent.ui.feature.preview.FilePreviewKind
import com.example.filemanageragent.ui.feature.preview.filePreviewKind
import com.example.filemanageragent.ui.feature.preview.previewActionLabel
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.data.preferences.FileSortOrder
import com.example.filemanageragent.ui.feature.common.EmptyState
import com.example.filemanageragent.ui.theme.FileManagerColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CategorySortOption(val label: String) {
    RELEVANCE("按相关性排序"),
    MODIFIED("按修改时间排序"),
    SIZE("按文件大小排序"),
    NAME("按文件名称排序"),
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun CategoryFileCollection(
    title: String,
    category: String,
    files: List<IndexedFile>,
    defaultSortOrder: FileSortOrder,
    isLoading: Boolean,
    isWorking: Boolean,
    onBack: () -> Unit,
    onOpen: (IndexedFile) -> Unit,
    onLocate: (IndexedFile) -> Unit,
    onShare: (IndexedFile) -> Unit,
    onShareMultiple: (List<IndexedFile>) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onFavoriteMultiple: (List<IndexedFile>) -> Unit,
    onDetails: (Long) -> Unit,
    onRename: (Long, String) -> Unit,
    onMove: (List<Long>) -> Unit,
    onCategorize: (List<Long>) -> Unit,
    onMoveToTrash: (Collection<Long>) -> Unit,
    emptyMessage: String? = null,
) {
    var sortOption by remember(defaultSortOrder) { mutableStateOf(defaultSortOrder.toCategorySortOption()) }
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    var renameTarget by remember { mutableStateOf<IndexedFile?>(null) }
    var trashTargets by remember { mutableStateOf<List<IndexedFile>>(emptyList()) }
    val sortedFiles = remember(files, sortOption) { files.sortedFor(sortOption) }
    val selectedFiles = remember(files, selectedIds) { files.filter { it.id in selectedIds } }
    val selectionMode = selectedIds.isNotEmpty()

    LaunchedEffect(files.map { it.id }) {
        selectedIds = selectedIds.intersect(files.mapTo(mutableSetOf()) { it.id })
    }
    BackHandler(enabled = selectionMode) { selectedIds = emptySet() }

    Column(modifier = Modifier.fillMaxSize().background(FileManagerColors.Background)) {
        TopAppBar(
            title = {
                Text(
                    text = if (selectionMode) "已选择 ${selectedIds.size} 项" else title,
                    color = FileManagerColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            navigationIcon = {
                IconButton(onClick = { if (selectionMode) selectedIds = emptySet() else onBack() }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = if (selectionMode) "退出多选" else "返回")
                }
            },
            expandedHeight = 52.dp,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            windowInsets = WindowInsets(0.dp),
        )

        if (!isLoading && files.isEmpty()) {
            EmptyState(
                title = "该分类暂无文件",
                message = emptyMessage ?: if (category == ALL_FILE_CATEGORY) {
                    "当前还没有已索引文件。"
                } else {
                    "当前没有找到“$title”分类中的文件。"
                },
                modifier = Modifier.weight(1f),
            )
        } else {
            CategoryResultHeader(
                count = files.size,
                sortOption = sortOption,
                onSortSelected = { sortOption = it },
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                items(sortedFiles, key = { it.id }) { file ->
                    CategoryFileResultCard(
                        file = file,
                        selected = file.id in selectedIds,
                        selectionMode = selectionMode,
                        enabled = !isWorking,
                        onClick = {
                            if (selectionMode) {
                                selectedIds = selectedIds.toggle(file.id)
                            } else {
                                onDetails(file.id)
                            }
                        },
                        onLongClick = { selectedIds = selectedIds.toggle(file.id) },
                        onOpen = { onOpen(file) },
                        onLocate = { onLocate(file) },
                        onMove = { onMove(listOf(file.id)) },
                        onCategorize = { onCategorize(listOf(file.id)) },
                        onDetails = { onDetails(file.id) },
                        onShare = { onShare(file) },
                        onToggleFavorite = { onToggleFavorite(file.id) },
                        onRename = { renameTarget = file },
                        onMoveToTrash = { trashTargets = listOf(file) },
                    )
                }
            }
            if (selectionMode) {
                CategoryBulkActionBar(
                    enabled = !isWorking,
                    onCategorize = {
                        onCategorize(selectedIds.toList())
                        selectedIds = emptySet()
                    },
                    onMove = {
                        onMove(selectedIds.toList())
                        selectedIds = emptySet()
                    },
                    onShare = {
                        onShareMultiple(selectedFiles)
                        selectedIds = emptySet()
                    },
                    onFavorite = {
                        onFavoriteMultiple(selectedFiles)
                        selectedIds = emptySet()
                    },
                    onTrash = { trashTargets = selectedFiles },
                )
            }
        }
    }

    renameTarget?.let { file ->
        var newName by remember(file.id, file.displayName) { mutableStateOf(file.displayName) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("重命名文件") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text("文件名称") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRename(file.id, newName)
                        renameTarget = null
                    },
                    enabled = newName.isNotBlank() && newName != file.displayName && !isWorking,
                ) { Text("确认") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("取消") } },
        )
    }

    if (trashTargets.isNotEmpty()) {
        val targets = trashTargets
        AlertDialog(
            onDismissRequest = { trashTargets = emptyList() },
            title = { Text(if (targets.size > 1) "将 ${targets.size} 个文件移入回收站？" else "移入回收站？") },
                text = { Text("文件将在安全回收站中保留，并按照回收站设置自动清理，期间可以恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onMoveToTrash(targets.map { it.id })
                        selectedIds = emptySet()
                        trashTargets = emptyList()
                    },
                    enabled = !isWorking,
                ) { Text("确认", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { trashTargets = emptyList() }) { Text("取消") } },
        )
    }
}

@Composable
private fun CategoryResultHeader(
    count: Int,
    sortOption: CategorySortOption,
    onSortSelected: (CategorySortOption) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = buildAnnotatedString {
                append("共找到 ")
                withStyle(SpanStyle(color = FileManagerColors.Blue, fontWeight = FontWeight.SemiBold)) {
                    append(count.toString())
                }
                append(" 个结果")
            },
            modifier = Modifier.weight(1f),
            color = FileManagerColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Box {
            Row(
                modifier = Modifier
                    .clickable { expanded = true }
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(sortOption.label, color = FileManagerColors.SearchPlaceholder, fontSize = 12.sp)
                Icon(
                    Icons.Outlined.ArrowDropDown,
                    contentDescription = "选择排序方式",
                    tint = FileManagerColors.ResultMenu,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                CategorySortOption.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        leadingIcon = if (option == sortOption) {
                            { Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = FileManagerColors.Blue) }
                        } else null,
                        onClick = {
                            onSortSelected(option)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryFileResultCard(
    file: IndexedFile,
    selected: Boolean,
    selectionMode: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpen: () -> Unit,
    onLocate: () -> Unit,
    onMove: () -> Unit,
    onCategorize: () -> Unit,
    onDetails: () -> Unit,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onMoveToTrash: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .border(
                width = if (selected) 1.dp else 0.5.dp,
                color = if (selected) FileManagerColors.Blue.copy(alpha = .48f) else FileManagerColors.CardBorder,
                shape = shape,
            )
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        shape = shape,
        colors = CardDefaults.cardColors(
                containerColor = if (selected) FileManagerColors.ResultBlueSoft.copy(alpha = .55f) else FileManagerColors.Surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(79.dp).padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                FileTypeBadge(
                    fileName = file.displayName,
                    modifier = Modifier.size(width = 40.dp, height = 44.dp),
                    category = file.category,
                )
                if (selectionMode) {
                    Checkbox(
                        checked = selected,
                        onCheckedChange = { onClick() },
                        modifier = Modifier.align(Alignment.TopStart).size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Text(
                    text = file.displayName,
                    color = FileManagerColors.TextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatFileSize(file.sizeBytes)}  ·  ${categoryDateFormat.format(Date(file.modifiedAtMillis))}  ·  ${formatFileLocation(file)}",
                    color = FileManagerColors.TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = FileManagerColors.Blue)) { append("匹配原因：") }
                            withStyle(SpanStyle(color = FileManagerColors.SearchPlaceholder)) { append(matchReason(file)) }
                        },
                        modifier = Modifier.weight(1f),
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(6.dp))
                    RelevanceBadge(file)
                }
            }
            CategoryMoreMenu(
                file = file,
                enabled = enabled,
                onOpen = onOpen,
                onDetails = onDetails,
                onShare = onShare,
                onToggleFavorite = onToggleFavorite,
                onRename = onRename,
                onMove = onMove,
                onCategorize = onCategorize,
                onMoveToTrash = onMoveToTrash,
            )
        }
        HorizontalDivider(color = FileManagerColors.ResultDivider)
        CategoryQuickActions(
            file = file,
            onOpen = onOpen,
            onLocate = onLocate,
            onCategorize = onCategorize,
            onMove = onMove,
            enabled = enabled,
        )
    }
}

@Composable
private fun RelevanceBadge(file: IndexedFile) {
    val (label, foreground, background) = relevanceStyle(file)
    Surface(color = background, shape = RoundedCornerShape(12.dp)) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            color = foreground,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun CategoryMoreMenu(
    file: IndexedFile,
    enabled: Boolean,
    onOpen: () -> Unit,
    onDetails: () -> Unit,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onCategorize: () -> Unit,
    onMoveToTrash: () -> Unit,
) {
    var expanded by remember(file.id) { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.MoreVert, contentDescription = "更多文件操作", tint = FileManagerColors.ResultMenu, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (filePreviewKind(file) != FilePreviewKind.EXTERNAL) {
                CategoryMenuItem(previewActionLabel(file), Icons.Outlined.Visibility) { expanded = false; onOpen() }
            }
            CategoryMenuItem("查看详情", Icons.Outlined.Info) { expanded = false; onDetails() }
            CategoryMenuItem("分享文件", Icons.Outlined.Share) { expanded = false; onShare() }
            CategoryMenuItem(
                if (file.isFavorite) "取消收藏" else "添加收藏",
                if (file.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
            ) { expanded = false; onToggleFavorite() }
            CategoryMenuItem("重命名", Icons.Outlined.Edit) { expanded = false; onRename() }
            CategoryMenuItem("添加到分类", Icons.AutoMirrored.Outlined.Label) { expanded = false; onCategorize() }
            CategoryMenuItem("移动到", Icons.AutoMirrored.Outlined.DriveFileMove) { expanded = false; onMove() }
            CategoryMenuItem("移入回收站", Icons.Outlined.DeleteOutline, destructive = true) { expanded = false; onMoveToTrash() }
        }
    }
}

@Composable
private fun CategoryMenuItem(
    label: String,
    icon: ImageVector,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val color = if (destructive) MaterialTheme.colorScheme.error else FileManagerColors.TextSecondary
    DropdownMenuItem(
        text = { Text(label, color = color) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = color) },
        onClick = onClick,
    )
}

@Composable
private fun CategoryQuickActions(
    file: IndexedFile,
    onOpen: () -> Unit,
    onLocate: () -> Unit,
    onCategorize: () -> Unit,
    onMove: () -> Unit,
    enabled: Boolean,
) {
    Row(modifier = Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        CategoryQuickAction(
            previewActionLabel(file),
            if (filePreviewKind(file) == FilePreviewKind.EXTERNAL) Icons.AutoMirrored.Outlined.OpenInNew else Icons.Outlined.Visibility,
            onOpen,
            enabled,
            Modifier.weight(1f),
        )
        CategoryActionDivider()
        CategoryQuickAction("定位", Icons.Outlined.FolderOpen, onLocate, enabled, Modifier.weight(1f))
        CategoryActionDivider()
        CategoryQuickAction("分类", Icons.AutoMirrored.Outlined.Label, onCategorize, enabled, Modifier.weight(1f))
        CategoryActionDivider()
        CategoryQuickAction("移动", Icons.AutoMirrored.Outlined.DriveFileMove, onMove, enabled, Modifier.weight(1f))
    }
}

@Composable
private fun CategoryQuickAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxHeight(),
        color = Color.Transparent,
        contentColor = FileManagerColors.ResultAction,
    ) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp))
            Text(label, modifier = Modifier.padding(start = 6.dp), fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun CategoryActionDivider() {
    Box(modifier = Modifier.width(1.dp).height(18.dp).background(FileManagerColors.ResultDivider))
}

@Composable
private fun CategoryBulkActionBar(
    enabled: Boolean,
    onCategorize: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onFavorite: () -> Unit,
    onTrash: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = FileManagerColors.Surface,
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryBulkAction("分类", Icons.AutoMirrored.Outlined.Label, onCategorize, enabled, Modifier.weight(1f))
            CategoryBulkAction("移动", Icons.AutoMirrored.Outlined.DriveFileMove, onMove, enabled, Modifier.weight(1f))
            CategoryBulkAction("分享", Icons.Outlined.Share, onShare, enabled, Modifier.weight(1f))
            CategoryBulkAction("收藏", Icons.Outlined.StarBorder, onFavorite, enabled, Modifier.weight(1f))
            CategoryBulkAction("回收", Icons.Outlined.DeleteOutline, onTrash, enabled, Modifier.weight(1f), destructive = true)
        }
    }
}

@Composable
private fun CategoryBulkAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    val color = if (destructive) MaterialTheme.colorScheme.error else FileManagerColors.ResultAction
    Column(
        modifier = modifier.clickable(enabled = enabled, onClick = onClick).padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(18.dp))
        Text(label, color = color, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

private fun List<IndexedFile>.sortedFor(option: CategorySortOption): List<IndexedFile> = when (option) {
    CategorySortOption.RELEVANCE -> sortedWith(
        compareByDescending<IndexedFile> { relevanceScore(it) }
            .thenByDescending { it.modifiedAtMillis },
    )
    CategorySortOption.MODIFIED -> sortedByDescending { it.modifiedAtMillis }
    CategorySortOption.SIZE -> sortedByDescending { it.sizeBytes }
    CategorySortOption.NAME -> sortedBy { it.displayName.lowercase(Locale.CHINA) }
}

private fun FileSortOrder.toCategorySortOption(): CategorySortOption = when (this) {
    FileSortOrder.MODIFIED_DESC -> CategorySortOption.MODIFIED
    FileSortOrder.NAME_ASC -> CategorySortOption.NAME
    FileSortOrder.SIZE_DESC -> CategorySortOption.SIZE
}

private fun relevanceScore(file: IndexedFile): Int {
    val recent = System.currentTimeMillis() - file.modifiedAtMillis <= SEVEN_DAYS_MILLIS
    return (if (file.isFavorite) 2 else 0) + (if (recent) 1 else 0)
}

@Composable
private fun relevanceStyle(file: IndexedFile): Triple<String, Color, Color> = when {
    file.isFavorite -> Triple("高度相关", FileManagerColors.RelevanceGreen, FileManagerColors.RelevanceGreenSoft)
    System.currentTimeMillis() - file.modifiedAtMillis <= SEVEN_DAYS_MILLIS ->
        Triple("相关", FileManagerColors.Blue, FileManagerColors.ResultBlueSoft)
    else -> Triple("较相关", FileManagerColors.RelevanceNeutral, FileManagerColors.RelevanceNeutralSoft)
}

private fun matchReason(file: IndexedFile): String = when {
    file.note.isNotBlank() -> file.note
    file.isFavorite -> "已收藏的 ${categoryDisplayName(file)}"
    System.currentTimeMillis() - file.modifiedAtMillis <= SEVEN_DAYS_MILLIS -> "最近 7 天内修改"
    else -> "文件类型为 ${categoryDisplayName(file)}"
}

private fun categoryDisplayName(file: IndexedFile): String =
    normalizedFileCategory(file).takeUnless { it == "其他" }
        ?: file.displayName.substringAfterLast('.', "文件").uppercase(Locale.CHINA)

private fun Set<Long>.toggle(id: Long): Set<Long> = if (id in this) this - id else this + id

private const val SEVEN_DAYS_MILLIS = 7L * 24 * 60 * 60 * 1000
private val categoryDateFormat = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.CHINA)
