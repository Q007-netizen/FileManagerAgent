package com.example.filemanageragent.ui.feature.zip

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.domain.model.ZipEntryInfo
import com.example.filemanageragent.domain.model.ZipPreview
import com.example.filemanageragent.ui.feature.common.EmptyState
import com.example.filemanageragent.ui.feature.files.FileTypeBadge
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.theme.FileManagerColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZipPreviewScreen(
    fileId: Long,
    repository: FileRepository,
    onBack: () -> Unit,
    viewModel: ZipPreviewViewModel = viewModel(
        key = "zip-$fileId",
        factory = ZipPreviewViewModel.factory(repository, fileId),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FileManagerColors.Background),
    ) {
        TopAppBar(
            title = {
                Text(
                    text = "压缩包预览",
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
            windowInsets = WindowInsets(0.dp),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = FileManagerColors.Background),
        )

        when {
            state.isLoading -> ZipLoadingState(modifier = Modifier.weight(1f))
            state.error != null -> EmptyState(
                title = "无法预览压缩包",
                message = state.error.orEmpty(),
                modifier = Modifier.weight(1f),
                actionLabel = "重新读取目录",
                onAction = viewModel::retry,
            )
            state.preview?.entries.isNullOrEmpty() -> EmptyState(
                title = "压缩包为空",
                message = "没有可显示的目录条目。",
                modifier = Modifier.weight(1f),
            )
            else -> ZipDirectoryContent(
                preview = requireNotNull(state.preview),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ZipDirectoryContent(
    preview: ZipPreview,
    modifier: Modifier = Modifier,
) {
    val tree = remember(preview.entries) { buildZipTree(preview.entries) }
    var expandedPaths by remember(tree) { mutableStateOf(collectDirectoryPaths(tree)) }
    val visibleNodes = remember(tree, expandedPaths) { flattenVisibleNodes(tree, expandedPaths) }
    val fileCount = remember(preview.entries) { preview.entries.count { !it.isDirectory } }
    val totalBytes = remember(preview.entries) { preview.entries.filterNot { it.isDirectory }.sumOf { it.sizeBytes } }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 18.dp),
    ) {
        item(key = "archive-summary") {
            ArchiveSummaryCard(
                preview = preview,
                fileCount = fileCount,
                totalBytes = totalBytes,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        item(key = "tree-heading") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "目录结构",
                    modifier = Modifier.weight(1f),
                    color = FileManagerColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "共 ${preview.entries.size} 项",
                    color = FileManagerColors.TextMuted,
                    fontSize = 10.sp,
                )
            }
        }
        if (preview.truncated) {
            item(key = "truncated-warning") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = FileManagerColors.OrangeSoft,
                    shadowElevation = 0.dp,
                ) {
                    Text(
                        text = "条目超过 5000 个，当前仅展示前 5000 个。",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        color = FileManagerColors.Orange,
                        fontSize = 11.sp,
                    )
                }
            }
        }
        item(key = "archive-root") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                color = FileManagerColors.Surface,
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderZip,
                        contentDescription = null,
                        tint = FileManagerColors.Blue,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = preview.fileName,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                        color = FileManagerColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${tree.size} 项",
                        color = FileManagerColors.TextMuted,
                        fontSize = 10.sp,
                    )
                }
            }
        }
        items(visibleNodes, key = { it.node.path }) { visible ->
            ZipTreeRow(
                visible = visible,
                expanded = visible.node.path in expandedPaths,
                onToggle = {
                    if (visible.node.isDirectory) {
                        expandedPaths = if (visible.node.path in expandedPaths) {
                            expandedPaths - visible.node.path
                        } else {
                            expandedPaths + visible.node.path
                        }
                    }
                },
            )
        }
        item(key = "archive-tree-bottom") {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .background(
                        FileManagerColors.Surface,
                        RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp),
                    ),
            )
        }
    }
}

@Composable
private fun ArchiveSummaryCard(
    preview: ZipPreview,
    fileCount: Int,
    totalBytes: Long,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = FileManagerColors.Surface,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileTypeBadge(fileName = preview.fileName, modifier = Modifier.size(52.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = preview.fileName,
                    color = FileManagerColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "解压后 ${formatFileSize(totalBytes)}  ·  $fileCount 个文件",
                    modifier = Modifier.padding(top = 4.dp),
                    color = FileManagerColors.TextMuted,
                    fontSize = 10.sp,
                )
                Text(
                    text = "仅读取目录结构，不解压文件内容",
                    modifier = Modifier.padding(top = 4.dp),
                    color = FileManagerColors.Blue,
                    fontSize = 10.sp,
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = FileManagerColors.PurpleSoft,
            ) {
                Text(
                    text = "ZIP",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    color = FileManagerColors.Purple,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun ZipTreeRow(
    visible: VisibleZipNode,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val node = visible.node
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FileManagerColors.Surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = node.isDirectory, onClick = onToggle)
                .padding(
                    start = (12 + visible.depth * 18).dp,
                    end = 12.dp,
                    top = 8.dp,
                    bottom = 8.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (node.isDirectory) {
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandMore else Icons.Outlined.ChevronRight,
                    contentDescription = if (expanded) "收起 ${node.name}" else "展开 ${node.name}",
                    tint = FileManagerColors.TextMuted,
                    modifier = Modifier.size(17.dp),
                )
                Box(
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(30.dp)
                        .background(FileManagerColors.BlueSoft, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = null,
                        tint = FileManagerColors.Blue,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                Spacer(Modifier.width(21.dp))
                FileTypeBadge(
                    fileName = node.name,
                    modifier = Modifier.size(30.dp),
                )
            }
            Text(
                text = node.name,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 9.dp),
                color = FileManagerColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = if (node.isDirectory) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (node.isDirectory) "${node.children.size} 项" else formatFileSize(node.sizeBytes),
                color = FileManagerColors.TextMuted,
                fontSize = 9.sp,
            )
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = (63 + visible.depth * 18).dp),
            color = FileManagerColors.ResultDivider,
        )
    }
}

@Composable
private fun ZipLoadingState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
        Text(
            text = "正在读取压缩包目录…",
            modifier = Modifier.padding(top = 12.dp),
            color = FileManagerColors.TextMuted,
            fontSize = 12.sp,
        )
    }
}

private data class ZipTreeNode(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val children: List<ZipTreeNode>,
)

private data class VisibleZipNode(
    val node: ZipTreeNode,
    val depth: Int,
)

private class MutableZipNode(
    val name: String,
    val path: String,
    var isDirectory: Boolean,
    var sizeBytes: Long = 0L,
    val children: LinkedHashMap<String, MutableZipNode> = linkedMapOf(),
)

private fun buildZipTree(entries: List<ZipEntryInfo>): List<ZipTreeNode> {
    val roots = linkedMapOf<String, MutableZipNode>()
    entries.forEach { entry ->
        val segments = entry.path.replace('\\', '/').trim('/').split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) return@forEach
        var children = roots
        var currentPath = ""
        segments.forEachIndexed { index, segment ->
            currentPath = if (currentPath.isEmpty()) segment else "$currentPath/$segment"
            val isDirectory = index < segments.lastIndex || entry.isDirectory
            val node = children.getOrPut(segment) {
                MutableZipNode(segment, currentPath, isDirectory)
            }
            if (isDirectory) node.isDirectory = true
            if (index == segments.lastIndex && !entry.isDirectory) node.sizeBytes = entry.sizeBytes
            children = node.children
        }
    }
    return roots.values.map(MutableZipNode::toImmutable).sortedZipNodes()
}

private fun MutableZipNode.toImmutable(): ZipTreeNode = ZipTreeNode(
    name = name,
    path = path,
    isDirectory = isDirectory,
    sizeBytes = sizeBytes,
    children = children.values.map(MutableZipNode::toImmutable).sortedZipNodes(),
)

private fun List<ZipTreeNode>.sortedZipNodes(): List<ZipTreeNode> =
    sortedWith(compareByDescending<ZipTreeNode> { it.isDirectory }.thenBy { it.name.lowercase() })

private fun collectDirectoryPaths(nodes: List<ZipTreeNode>): Set<String> = buildSet {
    fun collect(current: List<ZipTreeNode>) {
        current.forEach { node ->
            if (node.isDirectory) {
                add(node.path)
                collect(node.children)
            }
        }
    }
    collect(nodes)
}

private fun flattenVisibleNodes(
    nodes: List<ZipTreeNode>,
    expandedPaths: Set<String>,
    depth: Int = 0,
): List<VisibleZipNode> = buildList {
    nodes.forEach { node ->
        add(VisibleZipNode(node, depth))
        if (node.isDirectory && node.path in expandedPaths) {
            addAll(flattenVisibleNodes(node.children, expandedPaths, depth + 1))
        }
    }
}
