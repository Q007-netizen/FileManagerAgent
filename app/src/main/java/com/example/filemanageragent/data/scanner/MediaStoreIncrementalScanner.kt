package com.example.filemanageragent.data.scanner

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.example.filemanageragent.data.local.entity.FileEntity
import java.io.File
import java.util.UUID

/**
 * Reads MediaStore changes without walking the shared-storage directory tree.
 *
 * API 30+ uses MediaStore generation numbers. API 29 falls back to a compact
 * metadata query and compares MediaStore ids with the local index.
 */
class MediaStoreIncrementalScanner(context: Context) {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver
    private val preferences = appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun scan(
        existingByUri: Map<String, FileEntity>,
        existingByMediaStoreId: Map<Long, FileEntity>,
    ): MediaStoreScanResult {
        val now = System.currentTimeMillis()
        val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
        val collection = MediaStore.Files.getContentUri(volume)
        val storedVersion = preferences.getString(KEY_VERSION, null)
        val storedGeneration = preferences.getLong(KEY_GENERATION, -1L)
        val storedSyncAt = preferences.getLong(KEY_SYNC_AT, 0L)
        val currentVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            MediaStore.getVersion(appContext, volume)
        } else {
            LEGACY_VERSION
        }
        val currentGeneration = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            MediaStore.getGeneration(appContext, volume)
        } else {
            -1L
        }
        val baseline = storedVersion == null || storedVersion != currentVersion
        val rows = queryChangedRows(
            collection = collection,
            baseline = baseline,
            storedGeneration = storedGeneration,
            storedSyncAtMillis = storedSyncAt,
        )
        val currentIds = queryCurrentIds(collection)
        val changedFiles = rows.mapNotNull { row ->
            row.toFileEntity(
                existingByUri = existingByUri,
                existingByMediaStoreId = existingByMediaStoreId,
                baseline = baseline,
                storedGeneration = storedGeneration,
                storedSyncAtMillis = storedSyncAt,
                discoveredAtMillis = now,
            )
        }

        return MediaStoreScanResult(
            volume = volume,
            version = currentVersion,
            generation = currentGeneration,
            syncedAtMillis = now,
            baseline = baseline,
            changedFiles = changedFiles,
            currentIds = currentIds,
        )
    }

    fun commitCheckpoint(result: MediaStoreScanResult) {
        preferences.edit()
            .putString(KEY_VERSION, result.version)
            .putLong(KEY_GENERATION, result.generation)
            .putLong(KEY_SYNC_AT, result.syncedAtMillis)
            .apply()
    }

    private fun queryChangedRows(
        collection: Uri,
        baseline: Boolean,
        storedGeneration: Long,
        storedSyncAtMillis: Long,
    ): List<MediaStoreRow> {
        val supportsGeneration = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.RELATIVE_PATH)
            if (supportsGeneration) {
                add(MediaStore.MediaColumns.GENERATION_ADDED)
                add(MediaStore.MediaColumns.GENERATION_MODIFIED)
            }
        }.toTypedArray()
        val selection = when {
            supportsGeneration && !baseline && storedGeneration >= 0L ->
                "${MediaStore.MediaColumns.GENERATION_ADDED} > ? OR " +
                    "${MediaStore.MediaColumns.GENERATION_MODIFIED} > ?"

            !supportsGeneration && !baseline && storedSyncAtMillis > 0L ->
                "${MediaStore.MediaColumns.DATE_ADDED} >= ? OR " +
                    "${MediaStore.MediaColumns.DATE_MODIFIED} >= ?"

            else -> null
        }
        val selectionArgs = selection?.let {
            val checkpoint = if (supportsGeneration) {
                storedGeneration
            } else {
                (storedSyncAtMillis / 1_000L - 1L).coerceAtLeast(0L)
            }
            arrayOf(checkpoint.toString(), checkpoint.toString())
        }

        return resolver.query(
            collection,
            projection,
            selection,
            selectionArgs,
            null,
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val sizeIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val addedIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val modifiedIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val relativePathIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
            val generationAddedIndex = if (supportsGeneration) {
                cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.GENERATION_ADDED)
            } else {
                -1
            }
            val generationModifiedIndex = if (supportsGeneration) {
                cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.GENERATION_MODIFIED)
            } else {
                -1
            }

            buildList {
                while (cursor.moveToNext()) {
                    add(
                        MediaStoreRow(
                            id = cursor.getLong(idIndex),
                            displayName = cursor.getString(nameIndex).orEmpty(),
                            mimeType = cursor.getString(mimeIndex),
                            sizeBytes = cursor.getLong(sizeIndex).coerceAtLeast(0L),
                            dateAddedMillis = cursor.getLong(addedIndex).secondsToMillis(),
                            dateModifiedMillis = cursor.getLong(modifiedIndex).secondsToMillis(),
                            relativePath = cursor.getString(relativePathIndex).orEmpty(),
                            generationAdded = generationAddedIndex.takeIf { it >= 0 }
                                ?.let(cursor::getLong) ?: -1L,
                            generationModified = generationModifiedIndex.takeIf { it >= 0 }
                                ?.let(cursor::getLong) ?: -1L,
                        )
                    )
                }
            }
        }.orEmpty()
    }

    private fun queryCurrentIds(collection: Uri): Set<Long> = resolver.query(
        collection,
        arrayOf(MediaStore.MediaColumns._ID),
        null,
        null,
        null,
    )?.use { cursor ->
        val idIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
        buildSet {
            while (cursor.moveToNext()) add(cursor.getLong(idIndex))
        }
    }.orEmpty()

    private fun MediaStoreRow.toFileEntity(
        existingByUri: Map<String, FileEntity>,
        existingByMediaStoreId: Map<Long, FileEntity>,
        baseline: Boolean,
        storedGeneration: Long,
        storedSyncAtMillis: Long,
        discoveredAtMillis: Long,
    ): FileEntity? {
        if (displayName.isBlank()) return null
        val root = Environment.getExternalStorageDirectory()
        val parent = if (relativePath.isBlank()) root else File(root, relativePath)
        val file = File(parent, displayName)
        val uri = Uri.fromFile(file).toString()
        // MediaStore ids may be reused when its database version changes. During a
        // baseline rebuild, path identity is safer than an id from the old version.
        val previous = if (baseline) {
            existingByUri[uri]
        } else {
            existingByMediaStoreId[id] ?: existingByUri[uri]
        }
        val addedAfterCheckpoint = when {
            baseline -> false
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> generationAdded > storedGeneration
            // API 29 stores DATE_ADDED with second precision, so include the
            // previous second to avoid losing a file created at the boundary.
            else -> dateAddedMillis >= (storedSyncAtMillis - 1_000L).coerceAtLeast(0L)
        }
        val shouldEnterInbox = previous == null && addedAfterCheckpoint
        val modified = dateModifiedMillis.takeIf { it > 0L }
            ?: previous?.modifiedAtMillis
            ?: discoveredAtMillis
        val resolvedMimeType = mimeType ?: mimeTypeOf(displayName)

        return FileEntity(
            id = previous?.id ?: 0L,
            fileUid = previous?.fileUid ?: UUID.randomUUID().toString(),
            uri = uri,
            rootTreeUri = RawFileScanner.ROOT_URI,
            parentUri = Uri.fromFile(parent).toString(),
            displayName = displayName,
            mimeType = resolvedMimeType,
            sizeBytes = sizeBytes,
            modifiedAtMillis = modified,
            discoveredAtMillis = when {
                previous != null -> previous.discoveredAtMillis
                shouldEnterInbox -> discoveredAtMillis
                else -> 0L
            },
            category = categoryOf(displayName, resolvedMimeType),
            sha256 = previous?.sha256?.takeIf {
                previous.sizeBytes == sizeBytes && previous.modifiedAtMillis == modified
            },
            isFavorite = previous?.isFavorite ?: false,
            note = previous?.note.orEmpty(),
            isProcessed = previous?.isProcessed ?: !shouldEnterInbox,
            exists = true,
            mediaStoreVolume = MediaStore.VOLUME_EXTERNAL_PRIMARY,
            mediaStoreId = id,
            syncVersion = when {
                previous == null -> 1
                previous.sizeBytes != sizeBytes ||
                    previous.modifiedAtMillis != modified ||
                    !previous.exists -> previous.syncVersion + 1
                else -> previous.syncVersion
            },
        )
    }

    private fun mimeTypeOf(name: String): String? = MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())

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

    private fun Long.secondsToMillis(): Long = when {
        this <= 0L -> 0L
        this > Long.MAX_VALUE / 1_000L -> Long.MAX_VALUE
        else -> this * 1_000L
    }

    private data class MediaStoreRow(
        val id: Long,
        val displayName: String,
        val mimeType: String?,
        val sizeBytes: Long,
        val dateAddedMillis: Long,
        val dateModifiedMillis: Long,
        val relativePath: String,
        val generationAdded: Long,
        val generationModified: Long,
    )

    private companion object {
        const val PREFERENCES_NAME = "media_store_incremental_sync"
        const val KEY_VERSION = "version"
        const val KEY_GENERATION = "generation"
        const val KEY_SYNC_AT = "sync_at"
        const val LEGACY_VERSION = "api29"
    }
}

data class MediaStoreScanResult(
    val volume: String,
    val version: String,
    val generation: Long,
    val syncedAtMillis: Long,
    val baseline: Boolean,
    val changedFiles: List<FileEntity>,
    val currentIds: Set<Long>,
)
