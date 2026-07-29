package com.example.filemanageragent.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.filemanageragent.data.local.entity.SyncStateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncStateDao {
    @Query("SELECT * FROM sync_state WHERE ownerKey = :ownerKey LIMIT 1")
    suspend fun find(ownerKey: String): SyncStateEntity?

    @Query("SELECT * FROM sync_state WHERE ownerKey = :ownerKey LIMIT 1")
    fun observe(ownerKey: String): Flow<SyncStateEntity?>

    @Upsert
    suspend fun upsert(state: SyncStateEntity)
}
