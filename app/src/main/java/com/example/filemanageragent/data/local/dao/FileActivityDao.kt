package com.example.filemanageragent.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SupportSQLiteQuery
import com.example.filemanageragent.data.local.entity.FileActivityEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FileActivityDao {
    @Query("SELECT * FROM file_activities ORDER BY occurredAtMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int = 2_000): Flow<List<FileActivityEntity>>

    @Query("SELECT * FROM file_activities ORDER BY occurredAtMillis DESC LIMIT :limit")
    suspend fun findRecent(limit: Int = 2_000): List<FileActivityEntity>

    @RawQuery
    suspend fun query(query: SupportSQLiteQuery): List<FileActivityEntity>

    @Insert
    suspend fun insert(activity: FileActivityEntity)

    @Insert
    suspend fun insertAll(activities: List<FileActivityEntity>)
}
