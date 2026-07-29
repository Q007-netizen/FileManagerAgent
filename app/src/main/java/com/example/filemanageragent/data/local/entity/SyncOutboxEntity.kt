package com.example.filemanageragent.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 云端增量同步使用的本地可靠队列。
 * 文件、活动和虚拟分类变更先持久化到这里，再由 WorkManager 按序上传并重试。
 */
@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(value = ["ownerKey", "clientSequence"], unique = true),
        Index(value = ["status", "nextAttemptAtMillis"]),
    ],
)
data class SyncOutboxEntity(
    @PrimaryKey val clientChangeId: String,
    val ownerKey: String,
    val clientSequence: Long,
    val entityType: String,
    val entityUid: String,
    val operationType: String,
    val clientVersion: Long,
    val payloadHash: String,
    val payloadJson: String,
    val status: String = "PENDING",
    val retryCount: Int = 0,
    val nextAttemptAtMillis: Long = 0,
    val lastError: String? = null,
    val createdAtMillis: Long,
)
