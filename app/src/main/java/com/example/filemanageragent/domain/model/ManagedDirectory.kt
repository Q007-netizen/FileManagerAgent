package com.example.filemanageragent.domain.model

data class ManagedDirectory(
    val treeUri: String,
    val displayName: String,
    val grantedAtMillis: Long,
    val lastScannedAtMillis: Long?,
)

