package com.example.filemanageragent.data.local.dao

data class FileAggregateRow(
    val fileCount: Int,
    val totalBytes: Long,
)

data class FileCategoryCountRow(
    val category: String?,
    val fileCount: Int,
)
