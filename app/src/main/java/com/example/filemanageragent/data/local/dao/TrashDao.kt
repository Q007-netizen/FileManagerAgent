package com.example.filemanageragent.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.filemanageragent.data.local.entity.TrashEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TrashDao {
    @Query("SELECT * FROM trash ORDER BY trashedAtMillis DESC")
    fun observeAll(): Flow<List<TrashEntity>>

    @Query("SELECT COUNT(*) FROM trash")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM trash WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): TrashEntity?

    @Query("SELECT * FROM trash WHERE expiresAtMillis <= :now")
    suspend fun findExpired(now: Long): List<TrashEntity>

    @Insert
    suspend fun insert(entity: TrashEntity): Long

    @Query("DELETE FROM trash WHERE id = :id")
    suspend fun deleteById(id: Long)
}
