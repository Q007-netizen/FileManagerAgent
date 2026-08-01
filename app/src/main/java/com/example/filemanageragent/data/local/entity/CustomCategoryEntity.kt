package com.example.filemanageragent.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 用户创建的虚拟分类。
 *
 * categoryUid 使用 UUID，既是本地稳定主键，也是上传云端时使用的实体 ID。
 */
@Entity(tableName = "custom_categories")
data class CustomCategoryEntity(
    @PrimaryKey val categoryUid: String,
    val name: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncVersion: Long,
)
