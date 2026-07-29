package com.example.filemanageragent.data.shizuku

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.example.filemanageragent.FileManagerApplication
import java.io.FileNotFoundException
import java.net.URLConnection

class ShizukuQqFileProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val relativePath = ShizukuQqContract.relativePath(uri)
        return runCatching {
            when (mode) {
                "r" -> manager().openReadBlocking(relativePath)
                "w", "wt" -> manager().openWriteBlocking(relativePath)
                else -> throw FileNotFoundException("QQ 文件只支持只读打开或应用内部恢复")
            }
        }.getOrElse { throw FileNotFoundException(it.message ?: "无法访问 QQ 文件") }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val relativePath = ShizukuQqContract.relativePath(uri)
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val stat = runCatching { manager().statBlocking(relativePath) }.getOrNull()
        return MatrixCursor(columns).apply {
            addRow(columns.map { column ->
                when (column) {
                    OpenableColumns.DISPLAY_NAME -> relativePath.substringAfterLast('/')
                    OpenableColumns.SIZE -> stat?.getLong(ShizukuQqContract.KEY_SIZE)
                    else -> null
                }
            })
        }
    }

    override fun getType(uri: Uri): String = URLConnection.guessContentTypeFromName(
        ShizukuQqContract.relativePath(uri).substringAfterLast('/'),
    ) ?: "application/octet-stream"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    private fun manager(): ShizukuAccessManager {
        val application = requireNotNull(context?.applicationContext as? FileManagerApplication) {
            "FileMate 应用尚未初始化"
        }
        return application.container.shizukuAccessManager
    }
}
