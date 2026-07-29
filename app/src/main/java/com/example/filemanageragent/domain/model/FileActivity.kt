package com.example.filemanageragent.domain.model

data class FileActivity(
    val id: Long,
    val action: String,
    val fileName: String,
    val detail: String,
    val occurredAtMillis: Long,
    val fileId: Long? = null,
    val fileUri: String? = null,
)
