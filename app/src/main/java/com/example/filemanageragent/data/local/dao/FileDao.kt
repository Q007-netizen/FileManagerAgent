package com.example.filemanageragent.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import com.example.filemanageragent.data.local.entity.FileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FileDao {
    @Query("SELECT * FROM files WHERE `exists` = 1 ORDER BY modifiedAtMillis DESC")
    fun observeAll(): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE `exists` = 1 ORDER BY modifiedAtMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE `exists` = 1 AND isFavorite = 1 ORDER BY modifiedAtMillis DESC")
    fun observeFavorites(): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE `exists` = 1 AND isProcessed = 0 ORDER BY discoveredAtMillis DESC")
    fun observeInbox(): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE `exists` = 1 AND isProcessed = 1 AND discoveredAtMillis > 0 ORDER BY discoveredAtMillis DESC LIMIT :limit")
    fun observeProcessed(limit: Int): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE `exists` = 1 AND sizeBytes >= :minimumBytes ORDER BY sizeBytes DESC")
    fun observeLargeFiles(minimumBytes: Long): Flow<List<FileEntity>>

    @Query("SELECT COUNT(*) FROM files WHERE `exists` = 1")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) AS fileCount, COALESCE(SUM(sizeBytes), 0) AS totalBytes FROM files WHERE `exists` = 1 AND isProcessed = 0")
    fun observeInboxSummary(): Flow<FileAggregateRow>

    @Query("SELECT category, COUNT(*) AS fileCount FROM files WHERE `exists` = 1 GROUP BY category")
    fun observeCategoryCounts(): Flow<List<FileCategoryCountRow>>

    @Query("SELECT COUNT(*) AS fileCount, COALESCE(SUM(sizeBytes), 0) AS totalBytes FROM files WHERE `exists` = 1 AND category = '安装包' AND modifiedAtMillis < :cutoffMillis")
    fun observeOldInstallerSummary(cutoffMillis: Long): Flow<FileAggregateRow>

    @Query("SELECT COUNT(*) AS fileCount, COALESCE(SUM(sizeBytes), 0) AS totalBytes FROM files WHERE `exists` = 1 AND sizeBytes >= :minimumBytes")
    fun observeLargeFileSummary(minimumBytes: Long): Flow<FileAggregateRow>

    @Query(
        """
        SELECT * FROM files
        WHERE `exists` = 1 AND (
            id IN (
                SELECT fileId FROM file_activities
                WHERE fileId IS NOT NULL
                ORDER BY occurredAtMillis DESC
                LIMIT :activityLimit
            )
            OR uri IN (
                SELECT fileUri FROM file_activities
                WHERE fileUri IS NOT NULL
                ORDER BY occurredAtMillis DESC
                LIMIT :activityLimit
            )
            OR displayName IN (
                SELECT fileName FROM file_activities
                ORDER BY occurredAtMillis DESC
                LIMIT :activityLimit
            )
        )
        ORDER BY modifiedAtMillis DESC
        """
    )
    fun observeActivityFiles(activityLimit: Int): Flow<List<FileEntity>>

    @Query("SELECT COUNT(*) FROM files WHERE `exists` = 1 AND discoveredAtMillis >= :since")
    fun observeDiscoveredCountSince(since: Long): Flow<Int>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM files WHERE `exists` = 1 AND discoveredAtMillis >= :since")
    fun observeDiscoveredSizeSince(since: Long): Flow<Long>

    @Query("SELECT * FROM files WHERE `exists` = 1 AND (displayName LIKE '%' || :query || '%' OR note LIKE '%' || :query || '%' OR category LIKE '%' || :query || '%') ORDER BY modifiedAtMillis DESC LIMIT :limit")
    suspend fun search(query: String, limit: Int = 100): List<FileEntity>

    @RawQuery
    suspend fun queryFiles(query: SupportSQLiteQuery): List<FileEntity>

    @Query("SELECT * FROM files WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): FileEntity?

    @Query("SELECT * FROM files WHERE fileUid = :fileUid LIMIT 1")
    suspend fun findByUid(fileUid: String): FileEntity?

    @Query("SELECT * FROM files WHERE uri = :uri LIMIT 1")
    suspend fun findByUri(uri: String): FileEntity?

    @Query("SELECT * FROM files WHERE fileUid IN (:fileUids)")
    suspend fun findByUids(fileUids: List<String>): List<FileEntity>

    @Query("SELECT * FROM files WHERE `exists` = 1 ORDER BY fileUid")
    suspend fun allPresentForBaseline(): List<FileEntity>

    @Query("SELECT * FROM files WHERE `exists` = 1 AND id IN (:ids)")
    suspend fun findByIds(ids: List<Long>): List<FileEntity>

    @Query("SELECT * FROM files WHERE id IN (:ids)")
    suspend fun findAnyByIds(ids: List<Long>): List<FileEntity>

    @Query("SELECT * FROM files WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<FileEntity?>

    @Query("SELECT * FROM files WHERE rootTreeUri = :rootTreeUri")
    suspend fun filesForRoot(rootTreeUri: String): List<FileEntity>

    @Query("SELECT * FROM files WHERE mediaStoreVolume = :volume AND mediaStoreId IS NOT NULL")
    suspend fun filesForMediaStoreVolume(volume: String): List<FileEntity>

    @Query("SELECT * FROM files WHERE `exists` = 1 AND sizeBytes > 0 AND sizeBytes IN (SELECT sizeBytes FROM files WHERE `exists` = 1 GROUP BY sizeBytes HAVING COUNT(*) > 1) ORDER BY sizeBytes DESC")
    suspend fun duplicateCandidates(): List<FileEntity>

    @Upsert
    suspend fun upsertAll(files: List<FileEntity>)

    @Query(
        "UPDATE files SET `exists` = 0, syncVersion = syncVersion + 1 " +
            "WHERE rootTreeUri = :rootTreeUri AND `exists` = 1"
    )
    suspend fun markRootMissing(rootTreeUri: String)

    @Transaction
    suspend fun replaceRootSnapshot(rootTreeUri: String, files: List<FileEntity>) {
        markRootMissing(rootTreeUri)
        upsertAll(files)
    }

    @Query(
        "UPDATE files SET `exists` = 0, mediaStoreVolume = NULL, mediaStoreId = NULL, " +
            "syncVersion = syncVersion + 1 WHERE id IN (:ids) AND `exists` = 1"
    )
    suspend fun markMissingByIds(ids: List<Long>)

    @Transaction
    suspend fun applyMediaStoreChanges(missingIds: List<Long>, changedFiles: List<FileEntity>) {
        missingIds.chunked(500).forEach { chunk -> markMissingByIds(chunk) }
        if (changedFiles.isNotEmpty()) upsertAll(changedFiles)
    }

    @Query(
        "UPDATE files SET isFavorite = CASE WHEN isFavorite = 1 THEN 0 ELSE 1 END, " +
            "syncVersion = syncVersion + 1 WHERE id = :id"
    )
    suspend fun toggleFavorite(id: Long)

    @Query("UPDATE files SET isFavorite = :favorite, syncVersion = syncVersion + 1 WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE files SET isProcessed = 1, syncVersion = syncVersion + 1 WHERE id = :id")
    suspend fun markProcessed(id: Long)

    @Query("UPDATE files SET note = :note, syncVersion = syncVersion + 1 WHERE id = :id")
    suspend fun updateNote(id: Long, note: String)

    @Query("UPDATE files SET `exists` = 0, syncVersion = syncVersion + 1 WHERE id = :id")
    suspend fun markMissing(id: Long)

    @Query(
        "UPDATE files SET uri = :uri, displayName = :displayName, modifiedAtMillis = :modifiedAt, " +
            "mediaStoreVolume = NULL, mediaStoreId = NULL, syncVersion = syncVersion + 1 WHERE id = :id"
    )
    suspend fun updateAfterRename(id: Long, uri: String, displayName: String, modifiedAt: Long)

    @Query(
        "UPDATE files SET uri = :uri, parentUri = :parentUri, rootTreeUri = :rootTreeUri, " +
            "modifiedAtMillis = :modifiedAt, mediaStoreVolume = NULL, mediaStoreId = NULL, " +
            "syncVersion = syncVersion + 1 WHERE id = :id"
    )
    suspend fun updateAfterMove(id: Long, uri: String, parentUri: String, rootTreeUri: String, modifiedAt: Long)

    @Query("UPDATE files SET sha256 = :hash WHERE id = :id")
    suspend fun updateHash(id: Long, hash: String)

    @Query(
        "UPDATE files SET uri = :restoredUri, `exists` = 1, discoveredAtMillis = 0, " +
            "isProcessed = 1, mediaStoreVolume = NULL, mediaStoreId = NULL, " +
            "syncVersion = syncVersion + 1 WHERE uri = :originalUri"
    )
    suspend fun reactivateAfterRestore(originalUri: String, restoredUri: String): Int

    @Query("UPDATE files SET uri = :originalUri, `exists` = 0 WHERE uri = :restoredUri")
    suspend fun rollbackRestoreIndex(restoredUri: String, originalUri: String)
}
