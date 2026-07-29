package com.example.filemanageragent.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "files",
    indices = [
        Index(value = ["uri"], unique = true),
        Index(value = ["fileUid"], unique = true),
        Index(value = ["rootTreeUri"]),
        Index(value = ["discoveredAtMillis"]),
        Index(value = ["isFavorite"]),
        Index(value = ["mediaStoreVolume", "mediaStoreId"], unique = true),
    ],
)
data class FileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 跨扫描、跨同步保持不变的文件身份；云端绝不能使用本地自增 id 代替它。 */
    val fileUid: String,
    val uri: String,
    val rootTreeUri: String,
    val parentUri: String?,
    val displayName: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val modifiedAtMillis: Long,
    val discoveredAtMillis: Long,
    val category: String?,
    val sha256: String? = null,
    val isFavorite: Boolean = false,
    val note: String = "",
    val isProcessed: Boolean = false,
    val exists: Boolean = true,
    val mediaStoreVolume: String? = null,
    val mediaStoreId: Long? = null,
    /** 本地元数据版本，后续增量同步用它识别新旧变更。 */
    val syncVersion: Long = 1,
)
