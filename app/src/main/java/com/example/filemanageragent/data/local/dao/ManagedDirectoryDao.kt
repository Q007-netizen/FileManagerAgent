package com.example.filemanageragent.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.filemanageragent.data.local.entity.ManagedDirectoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ManagedDirectoryDao {
    @Query("SELECT * FROM managed_directories ORDER BY grantedAtMillis ASC")
    fun observeAll(): Flow<List<ManagedDirectoryEntity>>

    @Query("SELECT * FROM managed_directories ORDER BY grantedAtMillis ASC")
    suspend fun getAll(): List<ManagedDirectoryEntity>

    @Query("SELECT * FROM managed_directories WHERE treeUri = :treeUri LIMIT 1")
    suspend fun findByTreeUri(treeUri: String): ManagedDirectoryEntity?

    @Upsert
    suspend fun upsert(directory: ManagedDirectoryEntity)

    @Query("UPDATE managed_directories SET lastScannedAtMillis = :scannedAt WHERE treeUri = :treeUri")
    suspend fun updateScannedAt(treeUri: String, scannedAt: Long)

    @Query("DELETE FROM managed_directories WHERE treeUri = :treeUri")
    suspend fun deleteByTreeUri(treeUri: String)
}
