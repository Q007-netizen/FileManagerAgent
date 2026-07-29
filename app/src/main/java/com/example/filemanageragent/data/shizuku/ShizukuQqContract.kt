package com.example.filemanageragent.data.shizuku

import android.content.Context
import android.net.Uri

object ShizukuQqContract {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val ROOT_URI = "shizuku://qq-file-recv"
    const val ROOT_DISPLAY_NAME = "QQ 接收文件（Shizuku）"
    const val AUTHORITY_SUFFIX = ".shizuku-files"

    const val KEY_NAME = "name"
    const val KEY_RELATIVE_PATH = "relative_path"
    const val KEY_IS_DIRECTORY = "is_directory"
    const val KEY_SIZE = "size"
    const val KEY_MODIFIED = "modified"

    private const val PATH_QUERY = "path"

    fun buildFileUri(context: Context, relativePath: String): Uri = Uri.Builder()
        .scheme("content")
        .authority(context.packageName + AUTHORITY_SUFFIX)
        .appendPath("qq")
        .appendQueryParameter(PATH_QUERY, normalizeRelativePath(relativePath))
        .build()

    fun isQqFileUri(context: Context, uri: Uri): Boolean =
        uri.scheme == "content" && uri.authority == context.packageName + AUTHORITY_SUFFIX

    fun relativePath(uri: Uri): String = normalizeRelativePath(
        requireNotNull(uri.getQueryParameter(PATH_QUERY)) { "缺少 QQ 文件路径" },
    )

    fun displayLocation(relativePath: String): String {
        val parent = normalizeRelativePath(relativePath).substringBeforeLast('/', "")
        return buildString {
            append("Android/data/com.tencent.mobileqq/tencent/qqfile_recv")
            if (parent.isNotBlank()) append('/').append(parent)
        }
    }

    private fun normalizeRelativePath(path: String): String =
        path.replace('\\', '/').trim('/').also {
            require(it.split('/').none { segment -> segment == ".." || segment == "." }) {
                "QQ 文件路径无效"
            }
        }
}
