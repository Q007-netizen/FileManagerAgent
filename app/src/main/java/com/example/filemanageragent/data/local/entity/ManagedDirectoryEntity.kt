package com.example.filemanageragent.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "managed_directories")
data class ManagedDirectoryEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val grantedAtMillis: Long,
    val lastScannedAtMillis: Long? = null,
)

