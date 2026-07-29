package com.example.filemanageragent.data.scanner

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.example.filemanageragent.data.local.entity.FileEntity
import java.util.ArrayDeque
import java.util.UUID

class SafFileScanner(private val context: Context) {
    fun scan(
        treeUri: Uri,
        existingByUri: Map<String, FileEntity>,
        maxEntries: Int = 30_000,
    ): ScanResult {
        val root = requireNotNull(DocumentFile.fromTreeUri(context, treeUri)) {
            "无法读取所选目录，请重新授权"
        }
        require(root.exists() && root.canRead()) { "目录授权已失效，请重新授权" }
        val queue = ArrayDeque<Pair<DocumentFile, String?>>()
        queue.add(root to null)
        val files = mutableListOf<FileEntity>()
        var visited = 0

        while (queue.isNotEmpty() && visited < maxEntries) {
            val (directory, _) = queue.removeFirst()
            val children = runCatching { directory.listFiles() }.getOrElse { error ->
                throw IllegalStateException("读取目录失败，请检查文件访问权限", error)
            }
            children.forEach { child ->
                if (visited >= maxEntries) return@forEach
                visited++
                if (child.isDirectory) {
                    queue.add(child to directory.uri.toString())
                } else if (child.isFile) {
                    val uri = child.uri.toString()
                    val previous = existingByUri[uri]
                    val activePrevious = previous?.takeIf { it.exists }
                    val now = System.currentTimeMillis()
                    files += FileEntity(
                        id = previous?.id ?: 0,
                        fileUid = previous?.fileUid ?: UUID.randomUUID().toString(),
                        uri = uri,
                        rootTreeUri = treeUri.toString(),
                        parentUri = directory.uri.toString(),
                        displayName = child.name ?: "未命名文件",
                        mimeType = child.type,
                        sizeBytes = child.length().coerceAtLeast(0),
                        modifiedAtMillis = child.lastModified().takeIf { it > 0 } ?: now,
                        discoveredAtMillis = activePrevious?.discoveredAtMillis ?: now,
                        category = categoryOf(child.name.orEmpty(), child.type),
                        sha256 = activePrevious?.sha256?.takeIf { activePrevious.sizeBytes == child.length() && activePrevious.modifiedAtMillis == child.lastModified() },
                        isFavorite = activePrevious?.isFavorite ?: false,
                        note = activePrevious?.note.orEmpty(),
                        isProcessed = activePrevious?.isProcessed ?: false,
                        exists = true,
                        syncVersion = previous?.syncVersion ?: 1,
                    )
                }
            }
        }
        val warning = if (visited >= maxEntries) "目录文件过多，本次最多索引 $maxEntries 项" else null
        return ScanResult(files, warning)
    }

    private fun categoryOf(name: String, mimeType: String?): String {
        val extension = name.substringAfterLast('.', "").lowercase()
        return when {
            extension == "pdf" || mimeType == "application/pdf" -> "PDF"
            extension in setOf("doc", "docx", "odt") || mimeType?.contains("word") == true -> "Word 文档"
            extension in setOf("xls", "xlsx", "csv", "ods") || mimeType?.contains("spreadsheet") == true -> "Excel 表格"
            extension in setOf("ppt", "pptx", "odp") || mimeType?.contains("presentation") == true -> "PPT 演示"
            extension in setOf("txt", "md", "rtf") -> "文本文档"
            extension in setOf("zip", "rar", "7z", "tar", "gz") -> "压缩包"
            extension in setOf("apk", "xapk", "apks") -> "安装包"
            mimeType?.startsWith("image/") == true -> "图片"
            mimeType?.startsWith("video/") == true -> "视频"
            mimeType?.startsWith("audio/") == true -> "音频"
            extension in setOf("java", "kt", "xml", "json", "sql", "yaml", "yml", "log", "html", "css", "js", "ts", "py") -> "代码文件"
            else -> "其他"
        }
    }
}

data class ScanResult(
    val files: List<FileEntity>,
    val warning: String?,
)
