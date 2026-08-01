package com.example.filemanageragent.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.example.filemanageragent.data.local.entity.CustomCategoryEntity
import com.example.filemanageragent.data.local.entity.CustomCategoryFileEntity
import kotlinx.coroutines.flow.Flow

data class CustomCategoryMemberRow(
    val categoryUid: String,
    val fileId: Long,
)

@Dao
interface CustomCategoryDao {
    @Query("SELECT * FROM custom_categories ORDER BY createdAtMillis, categoryUid")
    fun observeCategories(): Flow<List<CustomCategoryEntity>>

    @Query(
        """
        SELECT relation.categoryUid, file.id AS fileId
        FROM custom_category_files relation
        INNER JOIN files file ON file.fileUid = relation.fileUid
        WHERE file.`exists` = 1
        ORDER BY relation.categoryUid, file.id
        """
    )
    fun observePresentMembers(): Flow<List<CustomCategoryMemberRow>>

    @Query("SELECT * FROM custom_categories ORDER BY createdAtMillis, categoryUid")
    suspend fun findAll(): List<CustomCategoryEntity>

    @Query("SELECT * FROM custom_categories WHERE categoryUid = :categoryUid LIMIT 1")
    suspend fun findById(categoryUid: String): CustomCategoryEntity?

    @Query("SELECT * FROM custom_categories WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): CustomCategoryEntity?

    @Query(
        """
        SELECT file.id
        FROM custom_category_files relation
        INNER JOIN files file ON file.fileUid = relation.fileUid
        WHERE relation.categoryUid = :categoryUid
        ORDER BY file.id
        """
    )
    suspend fun findLocalFileIds(categoryUid: String): List<Long>

    @Upsert
    suspend fun upsertCategory(category: CustomCategoryEntity)

    @Upsert
    suspend fun upsertCategories(categories: List<CustomCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMembers(members: List<CustomCategoryFileEntity>)

    @Query(
        "DELETE FROM custom_category_files " +
            "WHERE categoryUid = :categoryUid AND fileUid IN (:fileUids)"
    )
    suspend fun deleteMembers(categoryUid: String, fileUids: List<String>)

    @Query("DELETE FROM custom_categories WHERE categoryUid = :categoryUid")
    suspend fun deleteCategory(categoryUid: String)
}
