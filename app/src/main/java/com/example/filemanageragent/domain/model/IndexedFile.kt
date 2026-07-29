package com.example.filemanageragent.domain.model

data class IndexedFile(
    val id: Long,
    val fileUid: String,
    val syncVersion: Long,
    val displayName: String,
    val uri: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val modifiedAtMillis: Long,
    val discoveredAtMillis: Long,
    val category: String?,
    val sha256: String?,
    val isFavorite: Boolean,
    val note: String,
    val isProcessed: Boolean,
    val rootTreeUri: String,
    val parentUri: String?,
)
