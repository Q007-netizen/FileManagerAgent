package com.example.filemanageragent.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trash")
data class TrashEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalUri: String,
    val originalParentUri: String,
    val rootTreeUri: String,
    val originalName: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val internalPath: String,
    val trashedAtMillis: Long,
    val expiresAtMillis: Long,
)

