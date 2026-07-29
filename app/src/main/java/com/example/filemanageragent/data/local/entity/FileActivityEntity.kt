package com.example.filemanageragent.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "file_activities",
    indices = [
        Index(value = ["activityUid"], unique = true),
        Index(value = ["occurredAtMillis"]),
    ],
)
data class FileActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val activityUid: String = java.util.UUID.randomUUID().toString(),
    val action: String,
    val fileName: String,
    val detail: String,
    val occurredAtMillis: Long,
    val fileId: Long? = null,
    val fileUri: String? = null,
    val fileUid: String? = null,
    val syncVersion: Long = 1,
)
