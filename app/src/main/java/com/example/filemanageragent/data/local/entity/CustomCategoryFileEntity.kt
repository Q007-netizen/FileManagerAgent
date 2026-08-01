package com.example.filemanageragent.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * 虚拟分类与文件的多对多关系。
 *
 * 这里保存稳定的 fileUid，而不是 Room 自增 fileId，避免重新扫描或跨设备同步时关系失效。
 */
@Entity(
    tableName = "custom_category_files",
    primaryKeys = ["categoryUid", "fileUid"],
    foreignKeys = [
        ForeignKey(
            entity = CustomCategoryEntity::class,
            parentColumns = ["categoryUid"],
            childColumns = ["categoryUid"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("categoryUid"),
        Index("fileUid"),
    ],
)
data class CustomCategoryFileEntity(
    val categoryUid: String,
    val fileUid: String,
    val assignedAtMillis: Long,
    val syncVersion: Long,
)
