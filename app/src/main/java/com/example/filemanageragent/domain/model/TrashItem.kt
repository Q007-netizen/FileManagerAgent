package com.example.filemanageragent.domain.model

data class TrashItem(
    val id: Long,
    val originalName: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val trashedAtMillis: Long,
    val expiresAtMillis: Long,
)

