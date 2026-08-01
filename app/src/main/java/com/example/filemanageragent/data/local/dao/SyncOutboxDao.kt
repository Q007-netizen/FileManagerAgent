package com.example.filemanageragent.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.example.filemanageragent.data.local.entity.SyncOutboxEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncOutboxDao {
    @Upsert
    suspend fun upsert(change: SyncOutboxEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(change: SyncOutboxEntity)

    @Query("SELECT COALESCE(MAX(clientSequence), 0) FROM sync_outbox WHERE ownerKey = :ownerKey")
    suspend fun maxSequence(ownerKey: String): Long

    @Query(
        "SELECT * FROM sync_outbox WHERE ownerKey = :ownerKey AND status = 'PENDING' " +
            "ORDER BY clientSequence LIMIT :limit"
    )
    suspend fun pending(ownerKey: String, limit: Int = 100): List<SyncOutboxEntity>

    @Query(
        "UPDATE sync_outbox SET status = 'APPLIED', lastError = NULL " +
            "WHERE ownerKey = :ownerKey AND clientChangeId IN (:changeIds)"
    )
    suspend fun markApplied(ownerKey: String, changeIds: List<String>)

    @Query(
        "UPDATE sync_outbox SET status = :status, lastError = :error " +
            "WHERE ownerKey = :ownerKey AND clientChangeId = :changeId"
    )
    suspend fun markTerminal(ownerKey: String, changeId: String, status: String, error: String?)

    @Query(
        "UPDATE sync_outbox SET retryCount = retryCount + 1, nextAttemptAtMillis = :nextAttemptAt, " +
            "lastError = :error WHERE ownerKey = :ownerKey AND clientChangeId IN (:changeIds)"
    )
    suspend fun markRetry(
        ownerKey: String,
        changeIds: List<String>,
        nextAttemptAt: Long,
        error: String?,
    )

    @Query("DELETE FROM sync_outbox WHERE ownerKey = :ownerKey AND status = 'APPLIED'")
    suspend fun deleteApplied(ownerKey: String)

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE ownerKey = :ownerKey AND status = 'PENDING'")
    suspend fun pendingCount(ownerKey: String): Int

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE ownerKey = :ownerKey AND status = 'PENDING'")
    fun observePendingCount(ownerKey: String): Flow<Int>

    @Query(
        "SELECT * FROM sync_outbox WHERE ownerKey = :ownerKey " +
            "AND entityType = 'CATEGORY_FILE' AND status = 'PENDING' " +
            "ORDER BY clientSequence"
    )
    suspend fun pendingCategoryFileChanges(ownerKey: String): List<SyncOutboxEntity>

    @Query(
        "UPDATE sync_outbox SET entityUid = :entityUid, nextAttemptAtMillis = 0, " +
            "lastError = NULL WHERE ownerKey = :ownerKey AND clientChangeId = :changeId " +
            "AND entityType = 'CATEGORY_FILE' AND status = 'PENDING'"
    )
    suspend fun repairCategoryFileEntityUid(
        ownerKey: String,
        changeId: String,
        entityUid: String,
    )
}
