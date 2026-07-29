package com.example.filemanageragent.ui.feature.files

import android.content.Context
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import com.example.filemanageragent.domain.model.IndexedFile
import androidx.core.content.FileProvider
import java.io.File
import com.example.filemanageragent.data.shizuku.ShizukuQqContract

fun openFile(context: Context, file: IndexedFile): Result<Unit> = runCatching {
    val uri = shareableUri(context, file.uri)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, resolvedMimeType(file))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "打开 ${file.displayName}"))
}

fun shareFile(context: Context, file: IndexedFile): Result<Unit> = runCatching {
    val uri = shareableUri(context, file.uri)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = resolvedMimeType(file)
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "分享文件"))
}

fun shareFiles(context: Context, files: List<IndexedFile>): Result<Unit> = runCatching {
    require(files.isNotEmpty()) { "没有可分享的文件" }
    val uris = ArrayList(files.map { shareableUri(context, it.uri) })
    val commonMimeType = files.map(::resolvedMimeType).distinct().singleOrNull() ?: "*/*"
    val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = commonMimeType
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "分享 ${files.size} 个文件"))
}

fun formatFileLocation(file: IndexedFile): String {
    val raw = file.parentUri ?: file.rootTreeUri
    val uri = Uri.parse(raw)
    if (file.rootTreeUri == ShizukuQqContract.ROOT_URI) {
        return ShizukuQqContract.displayLocation(ShizukuQqContract.relativePath(uri))
    }
    val path = when (uri.scheme) {
        ContentResolver.SCHEME_FILE -> uri.path.orEmpty()
        ContentResolver.SCHEME_CONTENT -> Uri.decode(uri.lastPathSegment.orEmpty()).substringAfter(':')
        else -> raw
    }.replace('\\', '/').trimEnd('/')
    return path.substringAfter("/storage/emulated/0/", path).ifBlank { "内部存储" }
}

private fun shareableUri(context: Context, rawUri: String): Uri {
    val uri = Uri.parse(rawUri)
    return if (uri.scheme == ContentResolver.SCHEME_FILE) {
        FileProvider.getUriForFile(context, "${context.packageName}.files", File(requireNotNull(uri.path)))
    } else uri
}

private fun resolvedMimeType(file: IndexedFile): String {
    file.mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }?.let { return it }
    val extension = file.displayName.substringAfterLast('.', "").lowercase()
    return when (extension) {
        "apk" -> "application/vnd.android.package-archive"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "md", "log", "java", "kt", "sql", "yaml", "yml" -> "text/plain"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "*/*"
    }
}

fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
