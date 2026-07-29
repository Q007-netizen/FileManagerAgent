package com.example.filemanageragent.data.scanner

import android.content.Context
import android.webkit.MimeTypeMap
import com.example.filemanageragent.data.local.entity.FileEntity
import com.example.filemanageragent.data.shizuku.ShizukuAccessManager
import com.example.filemanageragent.data.shizuku.ShizukuQqContract
import java.util.ArrayDeque
import java.util.UUID

class ShizukuQqFileScanner(
    private val context: Context,
    private val accessManager: ShizukuAccessManager,
) {
    suspend fun scan(existingByUri: Map<String, FileEntity>, maxEntries: Int = 30_000): ScanResult {
        val directories = ArrayDeque<String>().apply { add("") }
        val files = mutableListOf<FileEntity>()
        var visited = 0

        while (directories.isNotEmpty() && visited < maxEntries) {
            val directory = directories.removeFirst()
            var offset = 0
            var pageSize: Int
            do {
                val page = accessManager.listChildren(directory, offset, PAGE_SIZE)
                pageSize = page.size
                page.forEach { entry ->
                    if (visited >= maxEntries) return@forEach
                    visited++
                    val relativePath = entry.getString(ShizukuQqContract.KEY_RELATIVE_PATH).orEmpty()
                    if (relativePath.isBlank()) return@forEach
                    if (entry.getBoolean(ShizukuQqContract.KEY_IS_DIRECTORY)) {
                        directories.add(relativePath)
                    } else {
                        files += entry.toFileEntity(directory, existingByUri)
                    }
                }
                offset += pageSize
            } while (pageSize == PAGE_SIZE && visited < maxEntries)
        }

        return ScanResult(
            files = files,
            warning = if (visited >= maxEntries) "QQ 接收目录内容较多，本次最多索引 $maxEntries 项" else null,
        )
    }

    private fun android.os.Bundle.toFileEntity(
        parentRelativePath: String,
        existingByUri: Map<String, FileEntity>,
    ): FileEntity {
        val relativePath = getString(ShizukuQqContract.KEY_RELATIVE_PATH).orEmpty()
        val name = getString(ShizukuQqContract.KEY_NAME).orEmpty().ifBlank { relativePath.substringAfterLast('/') }
        val uri = ShizukuQqContract.buildFileUri(context, relativePath).toString()
        val previous = existingByUri[uri]
        val activePrevious = previous?.takeIf { it.exists }
        val size = getLong(ShizukuQqContract.KEY_SIZE).coerceAtLeast(0L)
        val modified = getLong(ShizukuQqContract.KEY_MODIFIED).takeIf { it > 0L }
            ?: System.currentTimeMillis()
        val mimeType = mimeTypeOf(name)
        return FileEntity(
            id = previous?.id ?: 0L,
            fileUid = previous?.fileUid ?: UUID.randomUUID().toString(),
            uri = uri,
            rootTreeUri = ShizukuQqContract.ROOT_URI,
            parentUri = ShizukuQqContract.buildFileUri(context, parentRelativePath).toString(),
            displayName = name,
            mimeType = mimeType,
            sizeBytes = size,
            modifiedAtMillis = modified,
            discoveredAtMillis = activePrevious?.discoveredAtMillis ?: System.currentTimeMillis(),
            category = categoryOf(name, mimeType),
            sha256 = activePrevious?.sha256?.takeIf {
                activePrevious.sizeBytes == size && activePrevious.modifiedAtMillis == modified
            },
            isFavorite = activePrevious?.isFavorite ?: false,
            note = activePrevious?.note.orEmpty(),
            isProcessed = activePrevious?.isProcessed ?: false,
            exists = true,
            syncVersion = previous?.syncVersion ?: 1,
        )
    }

    private fun mimeTypeOf(name: String): String? {
        val extension = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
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

    companion object {
        private const val PAGE_SIZE = 300
    }
}
