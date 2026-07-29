package com.example.filemanageragent.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 每个固定账号各自保存设备身份和基线上传进度，避免同一手机切换账号后串用云端设备。
 */
@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val ownerKey: String,
    val deviceId: String,
    val generationId: String,
    val baselineStatus: String = "NOT_STARTED",
    val expectedFileCount: Long = 0,
    val receivedFileCount: Long = 0,
    val lastClientSequence: Long = 0,
    val lastServerRevision: Long = 0,
    val lastSyncAtMillis: Long? = null,
    val lastError: String? = null,
)
