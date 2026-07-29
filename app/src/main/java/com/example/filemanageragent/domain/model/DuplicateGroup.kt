package com.example.filemanageragent.domain.model

data class DuplicateGroup(
    val sha256: String,
    val files: List<IndexedFile>,
) {
    val reclaimableBytes: Long
        get() = files.drop(1).sumOf { it.sizeBytes }
}

