package com.example.filemanageragent.data.repository

import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.domain.model.LocalFileQuery
import com.example.filemanageragent.domain.model.LocalActivityQuery
import com.example.filemanageragent.domain.model.FileActivity
import com.example.filemanageragent.domain.model.ManagedDirectory
import com.example.filemanageragent.domain.model.TrashItem
import com.example.filemanageragent.domain.model.DuplicateGroup
import com.example.filemanageragent.domain.model.ZipPreview
import kotlinx.coroutines.flow.Flow

interface FileRepository {
    fun observeAllFiles(): Flow<List<IndexedFile>>
    fun observeRecentFiles(limit: Int = 20): Flow<List<IndexedFile>>
    fun observeFavorites(): Flow<List<IndexedFile>>
    fun observeInbox(): Flow<List<IndexedFile>>
    fun observeProcessedFiles(limit: Int = 500): Flow<List<IndexedFile>>
    fun observeActivityFiles(limit: Int = 500): Flow<List<IndexedFile>>
    fun observeActivities(): Flow<List<FileActivity>>
    fun observeManagedDirectories(): Flow<List<ManagedDirectory>>
    fun observeFileCount(): Flow<Int>
    fun observeTrashCount(): Flow<Int>
    fun observeInboxSummary(): Flow<Pair<Int, Long>>
    fun observeCategoryCounts(): Flow<Map<String, Int>>
    fun observeOldInstallerSummary(cutoffMillis: Long): Flow<Pair<Int, Long>>
    fun observeLargeFileSummary(minimumBytes: Long = 500L * 1024 * 1024): Flow<Pair<Int, Long>>
    fun observeFile(fileId: Long): Flow<IndexedFile?>
    fun observeTrash(): Flow<List<TrashItem>>
    fun observeLargeFiles(minimumBytes: Long = 500L * 1024 * 1024): Flow<List<IndexedFile>>
    fun observeTodaySummary(dayStartMillis: Long): Flow<Pair<Int, Long>>
    suspend fun search(query: String): List<IndexedFile>
    suspend fun queryFiles(query: LocalFileQuery): List<IndexedFile>
    suspend fun queryActivities(query: LocalActivityQuery): List<FileActivity>
    suspend fun findFilesByIds(fileIds: List<Long>): List<IndexedFile>
    suspend fun findFilesByUids(fileUids: List<String>): List<IndexedFile>
    /** Registers a directory and returns true only when it is being added for the first time. */
    suspend fun registerDirectory(treeUri: String, displayName: String): Boolean
    suspend fun removeDirectory(treeUri: String): Result<Unit>
    suspend fun scanDirectory(treeUri: String): Result<Int>
    suspend fun initializeDirectory(treeUri: String): Result<Int>
    suspend fun scanAllStorage(): Result<Int>
    suspend fun initializeAllStorage(): Result<Int>
    suspend fun syncMediaStoreIncrementally(): Result<Int>
    suspend fun refreshQqStorage(): Result<Int>
    suspend fun toggleFavorite(fileId: Long)
    /** Sets the desired state explicitly so an Agent retry cannot reverse it. */
    suspend fun setFavorite(fileId: Long, favorite: Boolean)
    suspend fun markProcessed(fileId: Long)
    suspend fun recordFileOpened(fileId: Long)
    suspend fun updateNote(fileId: Long, note: String)
    suspend fun rename(fileId: Long, newName: String): Result<Unit>
    suspend fun move(fileId: Long, targetTreeUri: String): Result<Unit>
    suspend fun moveToTrash(fileId: Long): Result<Unit>
    suspend fun restoreFromTrash(trashId: Long): Result<Unit>
    suspend fun permanentlyDelete(trashId: Long): Result<Unit>
    suspend fun purgeExpiredTrash(): Result<Int>
    suspend fun detectDuplicates(): Result<List<DuplicateGroup>>
    suspend fun previewZip(fileId: Long): Result<ZipPreview>
}
