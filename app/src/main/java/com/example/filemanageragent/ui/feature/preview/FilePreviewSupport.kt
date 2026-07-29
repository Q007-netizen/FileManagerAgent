package com.example.filemanageragent.ui.feature.preview

import com.example.filemanageragent.domain.model.IndexedFile
import java.util.Locale

enum class FilePreviewKind {
    IMAGE,
    TEXT,
    PDF,
    ZIP,
    EXTERNAL,
}

fun filePreviewKind(file: IndexedFile): FilePreviewKind {
    val extension = file.displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val mimeType = file.mimeType.orEmpty().lowercase(Locale.ROOT)
    return when {
        extension == "pdf" || mimeType == "application/pdf" -> FilePreviewKind.PDF
        extension == "zip" || mimeType == "application/zip" -> FilePreviewKind.ZIP
        extension == "svg" -> FilePreviewKind.TEXT
        extension in IMAGE_EXTENSIONS || mimeType.startsWith("image/") -> FilePreviewKind.IMAGE
        extension in TEXT_EXTENSIONS || mimeType.startsWith("text/") || mimeType in TEXT_MIME_TYPES -> FilePreviewKind.TEXT
        else -> FilePreviewKind.EXTERNAL
    }
}

fun previewActionLabel(file: IndexedFile): String = when (filePreviewKind(file)) {
    FilePreviewKind.EXTERNAL -> "打开"
    FilePreviewKind.ZIP -> "预览目录"
    else -> "预览"
}

fun previewFormatLabel(file: IndexedFile): String {
    val extension = file.displayName.substringAfterLast('.', "").uppercase(Locale.ROOT)
    return extension.ifBlank {
        when (filePreviewKind(file)) {
            FilePreviewKind.IMAGE -> "图片"
            FilePreviewKind.TEXT -> "文本"
            FilePreviewKind.PDF -> "PDF"
            FilePreviewKind.ZIP -> "ZIP"
            FilePreviewKind.EXTERNAL -> "文件"
        }
    }
}

private val IMAGE_EXTENSIONS = setOf(
    "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif",
)

private val TEXT_EXTENSIONS = setOf(
    "txt", "text", "log", "json", "xml", "svg", "java", "kt", "kts", "sql",
    "md", "markdown", "yaml", "yml", "properties", "gradle", "groovy", "py",
    "js", "jsx", "ts", "tsx", "html", "htm", "css", "scss", "sass", "less",
    "c", "cc", "cpp", "h", "hpp", "cs", "go", "rs", "swift", "dart", "sh",
    "bash", "bat", "cmd", "ps1", "ini", "cfg", "conf", "toml", "csv",
)

private val TEXT_MIME_TYPES = setOf(
    "application/json",
    "application/xml",
    "application/javascript",
    "application/sql",
    "application/x-yaml",
    "application/yaml",
)
