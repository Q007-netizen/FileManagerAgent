package com.example.filemanageragent.data.preferences

/** 虚拟分类只保存文件索引 ID，不改变文件原始目录。 */
data class CustomFileCategory(
    val id: String,
    val name: String,
    val fileIds: Set<Long> = emptySet(),
)
