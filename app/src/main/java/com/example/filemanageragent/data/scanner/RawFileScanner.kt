package com.example.filemanageragent.data.scanner

import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import com.example.filemanageragent.data.local.entity.FileEntity
import java.io.File
import java.util.ArrayDeque
import java.util.UUID

class RawFileScanner {
    fun scan(existingByUri: Map<String, FileEntity>, maxEntries: Int = 50_000): ScanResult {
        val root = Environment.getExternalStorageDirectory()
        require(root.canRead()) { "共享存储不可读" }
        val queue = ArrayDeque<File>().apply { add(root) }
        val files = mutableListOf<FileEntity>()
        var visited = 0

        while (queue.isNotEmpty() && visited < maxEntries) {
            val directory = queue.removeFirst()
            directory.listFiles()?.forEach { child ->
                if (visited >= maxEntries) return@forEach
                visited++
                if (child.isDirectory) {
                    if (!shouldSkip(child)) queue.add(child)
                } else if (child.isFile) {
                    val uri = Uri.fromFile(child).toString()
                    val previous = existingByUri[uri]
                    val activePrevious = previous?.takeIf { it.exists }
                    val modified = child.lastModified().takeIf { it > 0 } ?: System.currentTimeMillis()
                    files += FileEntity(
                        id = previous?.id ?: 0,
                        fileUid = previous?.fileUid ?: UUID.randomUUID().toString(),
                        uri = uri,
                        rootTreeUri = ROOT_URI,
                        parentUri = Uri.fromFile(child.parentFile).toString(),
                        displayName = child.name,
                        mimeType = mimeTypeOf(child.name),
                        sizeBytes = child.length().coerceAtLeast(0),
                        modifiedAtMillis = modified,
                        discoveredAtMillis = activePrevious?.discoveredAtMillis ?: System.currentTimeMillis(),
                        category = categoryOf(child.extension),
                        sha256 = activePrevious?.sha256?.takeIf { activePrevious.sizeBytes == child.length() && activePrevious.modifiedAtMillis == modified },
                        isFavorite = activePrevious?.isFavorite ?: false,
                        note = activePrevious?.note.orEmpty(),
                        isProcessed = activePrevious?.isProcessed ?: false,
                        syncVersion = previous?.syncVersion ?: 1,
                    )
                }
            }
        }
        return ScanResult(files, if (visited >= maxEntries) "完整扫描最多索引 $maxEntries 项" else null)
    }

    private fun shouldSkip(directory: File): Boolean {
        val relative = directory.absolutePath.replace('\\', '/').lowercase()
        return relative.endsWith("/android/data") || relative.endsWith("/android/obb") || relative.contains("/.thumbnails")
    }

    private fun mimeTypeOf(name: String): String? {
        val extension = name.substringAfterLast('.', "").lowercase()
        return when (extension) {
            "apk" -> "application/vnd.android.package-archive"
            "json" -> "application/json"
            "xml" -> "application/xml"
            "md", "log", "java", "kt", "sql", "yaml", "yml" -> "text/plain"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
        }
    }

    private fun categoryOf(extension: String): String = when (extension.lowercase()) {
        "pdf" -> "PDF"
        "doc", "docx", "odt" -> "Word 文档"
        "xls", "xlsx", "csv", "ods" -> "Excel 表格"
        "ppt", "pptx", "odp" -> "PPT 演示"
        "txt", "md", "rtf" -> "文本文档"
        "zip", "rar", "7z", "tar", "gz" -> "压缩包"
        "apk", "xapk", "apks" -> "安装包"
        "jpg", "jpeg", "png", "webp", "gif", "heic", "bmp", "svg" -> "图片"
        "mp4", "mkv", "avi", "mov", "webm", "3gp" -> "视频"
        "mp3", "wav", "flac", "m4a", "aac", "ogg" -> "音频"
        "java", "kt", "xml", "json", "sql", "yaml", "yml", "log", "html", "css", "js", "ts", "py" -> "代码文件"
        else -> "其他"
    }

    companion object {
        const val ROOT_URI = "all-files://shared"
    }
}
