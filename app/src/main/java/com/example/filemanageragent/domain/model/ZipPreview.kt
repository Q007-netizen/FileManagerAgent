package com.example.filemanageragent.domain.model

data class ZipPreview(
    val fileName: String,
    val entries: List<ZipEntryInfo>,
    val truncated: Boolean,
)

data class ZipEntryInfo(
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
)

