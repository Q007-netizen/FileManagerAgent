package com.example.filemanageragent.data.repository

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import com.example.filemanageragent.data.local.FileManagerDatabase
import com.example.filemanageragent.data.local.dao.FileActivityDao
import com.example.filemanageragent.data.local.dao.FileDao
import com.example.filemanageragent.data.local.dao.ManagedDirectoryDao
import com.example.filemanageragent.data.local.dao.TrashDao
import com.example.filemanageragent.data.local.entity.FileActivityEntity
import com.example.filemanageragent.data.local.entity.FileEntity
import com.example.filemanageragent.data.local.entity.ManagedDirectoryEntity
import com.example.filemanageragent.data.local.entity.TrashEntity
import com.example.filemanageragent.data.local.query.LocalFileQuerySqlBuilder
import com.example.filemanageragent.data.local.toDomain
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.data.scanner.SafFileScanner
import com.example.filemanageragent.data.scanner.RawFileScanner
import com.example.filemanageragent.data.scanner.MediaStoreIncrementalScanner
import com.example.filemanageragent.data.scanner.ShizukuQqFileScanner
import com.example.filemanageragent.data.shizuku.ShizukuAccessManager
import com.example.filemanageragent.data.shizuku.ShizukuQqContract
import com.example.filemanageragent.domain.model.FileActivity
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.domain.model.LocalFileQuery
import com.example.filemanageragent.domain.model.LocalActivityQuery
import com.example.filemanageragent.domain.model.ActivityQuerySource
import com.example.filemanageragent.domain.model.FileQuerySortDirection
import com.example.filemanageragent.domain.model.ManagedDirectory
import com.example.filemanageragent.domain.model.TrashItem
import com.example.filemanageragent.domain.model.DuplicateGroup
import com.example.filemanageragent.domain.model.ZipEntryInfo
import com.example.filemanageragent.domain.model.ZipPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.Charset
import java.util.UUID
import java.security.MessageDigest
import java.util.zip.ZipFile

class LocalFileRepository(
    private val context: Context,
    private val database: FileManagerDatabase,
    private val fileDao: FileDao,
    private val activityDao: FileActivityDao,
    private val directoryDao: ManagedDirectoryDao,
    private val trashDao: TrashDao,
    private val scanner: SafFileScanner,
    private val rawScanner: RawFileScanner,
    private val mediaStoreScanner: MediaStoreIncrementalScanner,
    private val qqScanner: ShizukuQqFileScanner,
    private val shizukuAccessManager: ShizukuAccessManager,
    private val preferencesStore: AppPreferencesStore,
    private val cloudSyncOutboxWriter: CloudSyncOutboxWriter,
) : FileRepository {
    private val qqRefreshMutex = Mutex()
    private val scanMutex = Mutex()

    override fun observeAllFiles(): Flow<List<IndexedFile>> =
        fileDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeRecentFiles(limit: Int): Flow<List<IndexedFile>> =
        fileDao.observeRecent(limit).map { rows -> rows.map { it.toDomain() } }

    override fun observeFavorites(): Flow<List<IndexedFile>> =
        fileDao.observeFavorites().map { rows -> rows.map { it.toDomain() } }

    override fun observeInbox(): Flow<List<IndexedFile>> =
        fileDao.observeInbox().map { rows -> rows.map { it.toDomain() } }

    override fun observeProcessedFiles(limit: Int): Flow<List<IndexedFile>> =
        fileDao.observeProcessed(limit).map { rows -> rows.map { it.toDomain() } }

    override fun observeActivityFiles(limit: Int): Flow<List<IndexedFile>> =
        fileDao.observeActivityFiles(limit).map { rows -> rows.map { it.toDomain() } }

    override fun observeActivities(): Flow<List<FileActivity>> =
        activityDao.observeRecent(ACTIVITY_QUERY_LIMIT).map { rows -> rows.map { it.toDomain() } }

    override fun observeManagedDirectories(): Flow<List<ManagedDirectory>> =
        directoryDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeFileCount(): Flow<Int> = fileDao.observeCount()

    override fun observeTrashCount(): Flow<Int> = trashDao.observeCount()

    override fun observeInboxSummary(): Flow<Pair<Int, Long>> =
        fileDao.observeInboxSummary().map { it.fileCount to it.totalBytes }

    override fun observeCategoryCounts(): Flow<Map<String, Int>> =
        fileDao.observeCategoryCounts().map { rows ->
            buildMap {
                rows.forEach { row ->
                    val category = row.category ?: "其他"
                    put(category, getOrDefault(category, 0) + row.fileCount)
                }
            }
        }

    override fun observeOldInstallerSummary(cutoffMillis: Long): Flow<Pair<Int, Long>> =
        fileDao.observeOldInstallerSummary(cutoffMillis).map { it.fileCount to it.totalBytes }

    override fun observeLargeFileSummary(minimumBytes: Long): Flow<Pair<Int, Long>> =
        fileDao.observeLargeFileSummary(minimumBytes).map { it.fileCount to it.totalBytes }

    override fun observeFile(fileId: Long): Flow<IndexedFile?> =
        fileDao.observeById(fileId).map { it?.toDomain() }

    override fun observeTrash(): Flow<List<TrashItem>> =
        trashDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeLargeFiles(minimumBytes: Long): Flow<List<IndexedFile>> =
        fileDao.observeLargeFiles(minimumBytes).map { rows -> rows.map { it.toDomain() } }

    override fun observeTodaySummary(dayStartMillis: Long): Flow<Pair<Int, Long>> = combine(
        fileDao.observeDiscoveredCountSince(dayStartMillis),
        fileDao.observeDiscoveredSizeSince(dayStartMillis),
    ) { count, size -> count to size }

    override suspend fun search(query: String): List<IndexedFile> = withContext(Dispatchers.IO) {
        if (query.isBlank()) emptyList() else fileDao.search(query.trim()).map { it.toDomain() }
    }

    override suspend fun queryFiles(query: LocalFileQuery): List<IndexedFile> =
        withContext(Dispatchers.IO) {
            fileDao.queryFiles(LocalFileQuerySqlBuilder.build(query)).map { it.toDomain() }
        }

    override suspend fun queryActivities(query: LocalActivityQuery): List<FileActivity> =
        withContext(Dispatchers.IO) {
            val normalized = query.normalized()
            val allowedActions = normalized.actions
                .flatMap { it.timelineActions }
                .toSet()
            val categoryValues = normalized.categories
                .flatMap { it.databaseValues }
                .toSet()

            activityDao.findRecent(ACTIVITY_QUERY_LIMIT)
                .asSequence()
                .map { it.toDomain() }
                .filter { activity ->
                    allowedActions.isEmpty() || activity.action in allowedActions
                }
                .filter { activity ->
                    normalized.occurredAfterMillis == null ||
                        activity.occurredAtMillis >= normalized.occurredAfterMillis
                }
                .filter { activity ->
                    normalized.occurredBeforeMillis == null ||
                        activity.occurredAtMillis <= normalized.occurredBeforeMillis
                }
                .filter { activity ->
                    normalized.keywords.isEmpty() ||
                        normalized.keywords.any { keyword ->
                            activity.fileName.contains(keyword, ignoreCase = true) ||
                                activity.detail.contains(keyword, ignoreCase = true)
                        }
                }
                .filter { activity ->
                    categoryValues.isEmpty() ||
                        activity.fileName.activityCategory() in categoryValues
                }
                .filter { activity ->
                    normalized.sources.isEmpty() ||
                        activity.activitySource() in normalized.sources
                }
                .let { activities ->
                    if (normalized.sortDirection == FileQuerySortDirection.ASC) {
                        activities.sortedBy(FileActivity::occurredAtMillis)
                    } else {
                        activities.sortedByDescending(FileActivity::occurredAtMillis)
                    }
                }
                .take(normalized.limit)
                .toList()
        }

    override suspend fun findFilesByIds(fileIds: List<Long>): List<IndexedFile> =
        withContext(Dispatchers.IO) {
            if (fileIds.isEmpty()) {
                emptyList()
            } else {
                val uniqueFileIds = fileIds.distinct()
                val filesById = uniqueFileIds
                    .chunked(MAX_SQL_IN_ARGUMENTS)
                    .flatMap { ids -> fileDao.findByIds(ids) }
                    .associateBy { it.id }
                uniqueFileIds.mapNotNull { fileId ->
                    filesById[fileId]?.toDomain()
                }
            }
        }

    override suspend fun findFilesByUids(fileUids: List<String>): List<IndexedFile> =
        withContext(Dispatchers.IO) {
            if (fileUids.isEmpty()) {
                emptyList()
            } else {
                fileUids.chunked(MAX_SQL_IN_ARGUMENTS)
                    .flatMap { fileDao.findByUids(it) }
                    .filter(FileEntity::exists)
                    .map { it.toDomain() }
            }
        }

    override suspend fun registerDirectory(treeUri: String, displayName: String): Boolean {
        val existing = directoryDao.findByTreeUri(treeUri)
        directoryDao.upsert(
            ManagedDirectoryEntity(
                treeUri = treeUri,
                displayName = displayName,
                grantedAtMillis = existing?.grantedAtMillis ?: System.currentTimeMillis(),
                lastScannedAtMillis = existing?.lastScannedAtMillis,
            )
        )
        return existing == null
    }

    override suspend fun removeDirectory(treeUri: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(treeUri != RawFileScanner.ROOT_URI && treeUri != ShizukuQqContract.ROOT_URI) {
                "该系统目录不能从这里移除"
            }
            val removedFiles = fileDao.filesForRoot(treeUri).filter(FileEntity::exists)
            database.withTransaction {
                fileDao.markRootMissing(treeUri)
                cloudSyncOutboxWriter.enqueueFileDeletes(
                    removedFiles.map { it.copy(syncVersion = it.syncVersion + 1, exists = false) }
                )
                directoryDao.deleteByTreeUri(treeUri)
            }
            val uri = Uri.parse(treeUri)
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            Unit
        }
    }

    override suspend fun scanDirectory(treeUri: String): Result<Int> = scanDirectoryInternal(treeUri, baseline = false)

    override suspend fun initializeDirectory(treeUri: String): Result<Int> = scanDirectoryInternal(treeUri, baseline = true)

    private suspend fun scanDirectoryInternal(treeUri: String, baseline: Boolean): Result<Int> = withContext(Dispatchers.IO) {
        scanMutex.withLock { runCatching {
            if (hasFullStorageAccess() && directoryDao.findByTreeUri(RawFileScanner.ROOT_URI) != null) {
                val removed = fileDao.filesForRoot(treeUri).filter(FileEntity::exists)
                database.withTransaction {
                    fileDao.markRootMissing(treeUri)
                    cloudSyncOutboxWriter.enqueueFileDeletes(
                        removed.map { it.copy(syncVersion = it.syncVersion + 1, exists = false) }
                    )
                    directoryDao.updateScannedAt(treeUri, System.currentTimeMillis())
                }
                return@runCatching 0
            }
            val scanStartedAt = System.currentTimeMillis()
            val managedDirectory = directoryDao.findByTreeUri(treeUri)
            val existing = fileDao.filesForRoot(treeUri).associateBy { it.uri }
            val result = scanner.scan(Uri.parse(treeUri), existing)
            require(result.warning == null) { result.warning.orEmpty() }
            val scannedFiles = prepareScannedFiles(
                files = result.files,
                baseline = baseline,
                existingByUri = existing,
                lastSuccessfulScanAtMillis = managedDirectory?.lastScannedAtMillis,
                scanStartedAtMillis = scanStartedAt,
            )
            val newFiles = scannedFiles.filter { scanned ->
                !scanned.isProcessed && existing[scanned.uri]?.discoveredAtMillis != scanned.discoveredAtMillis
            }
            val modifiedFiles = scannedFiles.filter { scanned ->
                existing[scanned.uri]?.takeIf { it.exists }?.let { previous ->
                    previous.sizeBytes != scanned.sizeBytes || previous.modifiedAtMillis != scanned.modifiedAtMillis
                } == true
            }
            val activities = if (!baseline) {
                newFiles.take(500).map {
                    fileActivity("新增", it, formatBytes(it.sizeBytes), it.discoveredAtMillis)
                } + modifiedFiles.take(500).map {
                    fileActivity("修改", it, formatBytes(it.sizeBytes))
                }
            } else {
                emptyList()
            }
            database.withTransaction {
                fileDao.replaceRootSnapshot(treeUri, scannedFiles)
                enqueueScanFileChanges(existing, scannedFiles)
                insertActivities(activities)
                directoryDao.updateScannedAt(treeUri, scanStartedAt)
            }
            scannedFiles.size
        } }
    }

    override suspend fun scanAllStorage(): Result<Int> = scanAllStorageInternal(baseline = false)

    override suspend fun initializeAllStorage(): Result<Int> = scanAllStorageInternal(baseline = true)

    override suspend fun syncMediaStoreIncrementally(): Result<Int> = withContext(Dispatchers.IO) {
        scanMutex.withLock { runCatching {
            if (!hasFullStorageAccess()) return@runCatching 0

            val existingByUri = fileDao.filesForRoot(RawFileScanner.ROOT_URI)
                .associateBy { it.uri }
            val existingMediaRows = fileDao.filesForMediaStoreVolume(
                android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY,
            )
            val existingByMediaStoreId = existingMediaRows
                .mapNotNull { row -> row.mediaStoreId?.let { it to row } }
                .toMap()
            val result = mediaStoreScanner.scan(
                existingByUri = existingByUri,
                existingByMediaStoreId = existingByMediaStoreId,
            )
            val missingDatabaseIds = existingMediaRows
                .filter { row ->
                    val mediaStoreId = row.mediaStoreId
                    mediaStoreId == null || mediaStoreId !in result.currentIds
                }
                .map { it.id }

            val missingUids = existingMediaRows
                .filter { it.id in missingDatabaseIds }
                .map(FileEntity::fileUid)
            val newFiles = result.changedFiles.filter { scanned ->
                !scanned.isProcessed && existingByUri[scanned.uri] == null
            }
            database.withTransaction {
                fileDao.applyMediaStoreChanges(
                    missingIds = missingDatabaseIds,
                    changedFiles = result.changedFiles,
                )
                val persistedChanged = fileDao.findByUids(result.changedFiles.map(FileEntity::fileUid))
                cloudSyncOutboxWriter.enqueueFileUpserts(
                    persistedChanged.filter { current ->
                        val previous = existingByUri[current.uri]
                            ?: current.mediaStoreId?.let(existingByMediaStoreId::get)
                        previous == null ||
                            !previous.exists ||
                            previous.sizeBytes != current.sizeBytes ||
                            previous.modifiedAtMillis != current.modifiedAtMillis
                    }
                )
                if (missingUids.isNotEmpty()) {
                    cloudSyncOutboxWriter.enqueueFileDeletes(fileDao.findByUids(missingUids))
                }
                insertActivities(
                    newFiles.take(500).map {
                        fileActivity("新增", it, formatBytes(it.sizeBytes), it.discoveredAtMillis)
                    }
                )
            }
            mediaStoreScanner.commitCheckpoint(result)
            result.changedFiles.size + missingDatabaseIds.size
        } }
    }

    private suspend fun scanAllStorageInternal(baseline: Boolean): Result<Int> = withContext(Dispatchers.IO) {
        scanMutex.withLock { runCatching {
            if (!hasFullStorageAccess()) {
                error("全部文件访问权限已关闭")
            }
            val scanStartedAt = System.currentTimeMillis()
            val managedRoot = directoryDao.findByTreeUri(RawFileScanner.ROOT_URI)
            val existing = fileDao.filesForRoot(RawFileScanner.ROOT_URI).associateBy { it.uri }
            val result = rawScanner.scan(existing)
            require(result.warning == null) { result.warning.orEmpty() }
            val scannedFiles = prepareScannedFiles(
                files = result.files,
                baseline = baseline,
                existingByUri = existing,
                lastSuccessfulScanAtMillis = managedRoot?.lastScannedAtMillis,
                scanStartedAtMillis = scanStartedAt,
            )
            val overlappingRoots = directoryDao.getAll()
                .asSequence()
                .map { it.treeUri }
                .filter { it != RawFileScanner.ROOT_URI && it != ShizukuQqContract.ROOT_URI }
                .toList()
            val overlappingFiles = overlappingRoots
                .flatMap { root -> fileDao.filesForRoot(root).filter(FileEntity::exists) }
            val newFiles = scannedFiles.filter { scanned ->
                !scanned.isProcessed && existing[scanned.uri]?.discoveredAtMillis != scanned.discoveredAtMillis
            }
            val modifiedFiles = scannedFiles.filter { scanned ->
                existing[scanned.uri]?.takeIf { it.exists }?.let { previous ->
                    previous.sizeBytes != scanned.sizeBytes || previous.modifiedAtMillis != scanned.modifiedAtMillis
                } == true
            }
            val activities = if (!baseline) {
                newFiles.take(500).map {
                    fileActivity("新增", it, formatBytes(it.sizeBytes), it.discoveredAtMillis)
                } + modifiedFiles.take(500).map {
                    fileActivity("修改", it, formatBytes(it.sizeBytes))
                }
            } else {
                emptyList()
            }
            database.withTransaction {
                fileDao.replaceRootSnapshot(RawFileScanner.ROOT_URI, scannedFiles)
                enqueueScanFileChanges(existing, scannedFiles)
                // 完整存储扫描成为权威来源后，旧 SAF 重叠记录也必须同步为删除。
                overlappingRoots.forEach { fileDao.markRootMissing(it) }
                cloudSyncOutboxWriter.enqueueFileDeletes(
                    overlappingFiles.map {
                        it.copy(syncVersion = it.syncVersion + 1, exists = false)
                    }
                )
                directoryDao.upsert(
                    ManagedDirectoryEntity(
                        treeUri = RawFileScanner.ROOT_URI,
                        displayName = "共享存储（完整管理）",
                        grantedAtMillis = managedRoot?.grantedAtMillis ?: scanStartedAt,
                        lastScannedAtMillis = scanStartedAt,
                    )
                )
                insertActivities(activities)
            }
            scannedFiles.size
        } }
    }

    override suspend fun refreshQqStorage(): Result<Int> = withContext(Dispatchers.IO) {
        if (!qqRefreshMutex.tryLock()) {
            return@withContext Result.failure(IllegalStateException("QQ 文件正在同步，请稍候"))
        }
        try {
            scanMutex.withLock { runCatching {
                val managedRoot = directoryDao.findByTreeUri(ShizukuQqContract.ROOT_URI)
                val baseline = managedRoot == null ||
                    managedRoot.displayName == EXPANDED_ANDROID_DATA_DISPLAY_NAME
                val scanStartedAt = System.currentTimeMillis()
                val existing = fileDao.filesForRoot(ShizukuQqContract.ROOT_URI).associateBy { it.uri }
                val result = qqScanner.scan(existing)
                require(result.warning == null) { result.warning.orEmpty() }
                val scannedFiles = prepareScannedFiles(
                    files = result.files,
                    baseline = baseline,
                    existingByUri = existing,
                    lastSuccessfulScanAtMillis = managedRoot?.lastScannedAtMillis,
                    scanStartedAtMillis = scanStartedAt,
                )
                val newFiles = scannedFiles.filter { scanned ->
                    !scanned.isProcessed && existing[scanned.uri]?.discoveredAtMillis != scanned.discoveredAtMillis
                }
                val modifiedFiles = scannedFiles.filter { scanned ->
                    existing[scanned.uri]?.takeIf { it.exists }?.let { previous ->
                        previous.sizeBytes != scanned.sizeBytes || previous.modifiedAtMillis != scanned.modifiedAtMillis
                    } == true
                }
                val activities = if (!baseline) {
                    newFiles.take(500).map {
                            fileActivity(
                                action = "新增",
                                file = it,
                                detail = "QQ 接收 · ${formatBytes(it.sizeBytes)}",
                                occurredAtMillis = it.discoveredAtMillis,
                            )
                        } + modifiedFiles.take(500).map {
                            fileActivity("修改", it, "QQ 接收 · ${formatBytes(it.sizeBytes)}")
                        }
                } else {
                    emptyList()
                }
                database.withTransaction {
                    fileDao.replaceRootSnapshot(ShizukuQqContract.ROOT_URI, scannedFiles)
                    enqueueScanFileChanges(existing, scannedFiles)
                    directoryDao.upsert(
                        ManagedDirectoryEntity(
                            treeUri = ShizukuQqContract.ROOT_URI,
                            displayName = ShizukuQqContract.ROOT_DISPLAY_NAME,
                            grantedAtMillis = managedRoot?.grantedAtMillis ?: scanStartedAt,
                            lastScannedAtMillis = scanStartedAt,
                        )
                    )
                    insertActivities(activities)
                }
                scannedFiles.size
            } }
        } finally {
            qqRefreshMutex.unlock()
        }
    }

    override suspend fun toggleFavorite(fileId: Long) {
        val file = fileDao.findById(fileId) ?: return
        database.withTransaction {
            fileDao.toggleFavorite(fileId)
            insertActivity(fileActivity(if (file.isFavorite) "取消收藏" else "收藏", file, "手动操作"))
            cloudSyncOutboxWriter.enqueueFileUpsert(fileId)
        }
    }

    override suspend fun setFavorite(fileId: Long, favorite: Boolean) {
        val file = fileDao.findById(fileId) ?: error("文件不存在")
        if (file.isFavorite == favorite) {
            return
        }
        database.withTransaction {
            fileDao.setFavorite(fileId, favorite)
            insertActivity(
                fileActivity(
                    action = if (favorite) "收藏" else "取消收藏",
                    file = file,
                    detail = "Agent 操作",
                )
            )
            cloudSyncOutboxWriter.enqueueFileUpsert(fileId)
        }
    }

    override suspend fun markProcessed(fileId: Long) {
        val file = fileDao.findById(fileId) ?: return
        database.withTransaction {
            fileDao.markProcessed(fileId)
            insertActivity(fileActivity("标记已处理", file, "下载收件箱"))
            cloudSyncOutboxWriter.enqueueFileUpsert(fileId)
        }
    }

    override suspend fun recordFileOpened(fileId: Long) {
        val file = fileDao.findById(fileId)?.takeIf { it.exists } ?: return
        insertActivity(fileActivity("打开", file, "手动操作"))
    }

    override suspend fun updateNote(fileId: Long, note: String) {
        database.withTransaction {
            fileDao.updateNote(fileId, note.trim())
            cloudSyncOutboxWriter.enqueueFileUpsert(fileId)
        }
    }

    override suspend fun rename(fileId: Long, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(newName.isNotBlank()) { "文件名不能为空" }
            require('/' !in newName && '\\' !in newName) { "文件名不能包含路径分隔符" }
            val file = requireNotNull(fileDao.findById(fileId)) { "文件不存在" }
            val sourceUri = Uri.parse(file.uri)
            val renamedUri = if (ShizukuQqContract.isQqFileUri(context, sourceUri)) {
                val renamedRelative = shizukuAccessManager.rename(
                    ShizukuQqContract.relativePath(sourceUri),
                    newName,
                )
                ShizukuQqContract.buildFileUri(context, renamedRelative)
            } else if (sourceUri.scheme == ContentResolver.SCHEME_FILE) {
                val source = File(requireNotNull(sourceUri.path))
                val target = File(source.parentFile, newName)
                check(source.renameTo(target)) { "文件系统拒绝重命名" }
                Uri.fromFile(target)
            } else {
                DocumentsContract.renameDocument(context.contentResolver, sourceUri, newName)
                    ?: error("系统文件提供方不支持重命名")
            }
            database.withTransaction {
                fileDao.updateAfterRename(fileId, renamedUri.toString(), newName, System.currentTimeMillis())
                insertActivity(
                    fileActivity(
                        action = "重命名",
                        file = file,
                        detail = "原名称：${file.displayName}",
                        displayName = newName,
                        uri = renamedUri.toString(),
                    )
                )
                cloudSyncOutboxWriter.enqueueFileUpsert(fileId)
            }
        }
    }

    override suspend fun moveToTrash(fileId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = requireNotNull(fileDao.findById(fileId)) { "文件不存在" }
            val parentUri = requireNotNull(file.parentUri) { "无法确定文件原目录" }
            val trashDirectory = File(context.filesDir, "safe-trash").apply { mkdirs() }
            require(trashDirectory.usableSpace > file.sizeBytes + 10L * 1024 * 1024) { "应用存储空间不足，无法创建安全副本" }
            val backup = File(trashDirectory, UUID.randomUUID().toString())
            try {
                context.contentResolver.openInputStream(Uri.parse(file.uri)).use { input ->
                    requireNotNull(input) { "无法读取文件" }
                    backup.outputStream().use { output -> input.copyTo(output) }
                }
                val sourceUri = Uri.parse(file.uri)
                val deleted = if (ShizukuQqContract.isQqFileUri(context, sourceUri)) {
                    shizukuAccessManager.delete(ShizukuQqContract.relativePath(sourceUri))
                } else if (sourceUri.scheme == ContentResolver.SCHEME_FILE) {
                    File(requireNotNull(sourceUri.path)).delete()
                } else {
                    DocumentsContract.deleteDocument(context.contentResolver, sourceUri)
                }
                check(deleted) { "文件提供方拒绝移动" }
            } catch (error: Throwable) {
                backup.delete()
                throw error
            }
            val now = System.currentTimeMillis()
            val retentionPeriod = preferencesStore.state.value.trashRetentionPeriod
            database.withTransaction {
                trashDao.insert(
                    TrashEntity(
                        originalUri = file.uri,
                        originalParentUri = parentUri,
                        rootTreeUri = file.rootTreeUri,
                        originalName = file.displayName,
                        mimeType = file.mimeType,
                        sizeBytes = file.sizeBytes,
                        internalPath = backup.absolutePath,
                        trashedAtMillis = now,
                        expiresAtMillis = retentionPeriod.expiresAt(now),
                    )
                )
                fileDao.markMissing(fileId)
                val retentionDetail = if (retentionPeriod.isPermanent) {
                    "永久保留"
                } else {
                    "保留 ${retentionPeriod.label}"
                }
                insertActivity(fileActivity("移入回收站", file, retentionDetail, now))
                cloudSyncOutboxWriter.enqueueFileDelete(fileId)
            }
        }
    }

    override suspend fun move(fileId: Long, targetTreeUri: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = requireNotNull(fileDao.findById(fileId)) { "文件不存在" }
            val sourceParent = requireNotNull(file.parentUri) { "无法确定原目录" }
            val treeUri = Uri.parse(targetTreeUri)
            val targetDocument = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri),
            )
            val sourceUri = Uri.parse(file.uri)
            val movedUri = if (ShizukuQqContract.isQqFileUri(context, sourceUri)) {
                val created = DocumentsContract.createDocument(
                    context.contentResolver,
                    targetDocument,
                    file.mimeType ?: "application/octet-stream",
                    file.displayName,
                ) ?: error("目标目录不可写")
                context.contentResolver.openOutputStream(created, "w").use { output ->
                    requireNotNull(output) { "无法写入目标文件" }
                    context.contentResolver.openInputStream(sourceUri).use { input ->
                        requireNotNull(input) { "无法读取 QQ 文件" }
                        input.copyTo(output)
                    }
                }
                if (!shizukuAccessManager.delete(ShizukuQqContract.relativePath(sourceUri))) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, created) }
                    error("无法删除 QQ 原文件，已撤销目标副本")
                }
                created
            } else if (sourceUri.scheme == ContentResolver.SCHEME_FILE) {
                val created = DocumentsContract.createDocument(
                    context.contentResolver,
                    targetDocument,
                    file.mimeType ?: "application/octet-stream",
                    file.displayName,
                ) ?: error("目标目录不可写")
                context.contentResolver.openOutputStream(created, "w").use { output ->
                    requireNotNull(output) { "无法写入目标文件" }
                    File(requireNotNull(sourceUri.path)).inputStream().use { input -> input.copyTo(output) }
                }
                if (!File(requireNotNull(sourceUri.path)).delete()) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, created) }
                    error("无法删除原文件，已撤销目标副本")
                }
                created
            } else {
                DocumentsContract.moveDocument(context.contentResolver, sourceUri, Uri.parse(sourceParent), targetDocument)
                    ?: error("系统文件提供方不支持移动到该目录")
            }
            database.withTransaction {
                fileDao.updateAfterMove(fileId, movedUri.toString(), targetDocument.toString(), targetTreeUri, System.currentTimeMillis())
                insertActivity(fileActivity("移动", file, "移动到所选目录", uri = movedUri.toString()))
                cloudSyncOutboxWriter.enqueueFileUpsert(fileId)
            }
        }
    }

    override suspend fun restoreFromTrash(trashId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val item = requireNotNull(trashDao.findById(trashId)) { "回收站记录不存在" }
            val backup = File(item.internalPath)
            require(backup.exists()) { "回收站文件已丢失" }
            val parentUri = Uri.parse(item.originalParentUri)
            val restoredUri = if (item.rootTreeUri == ShizukuQqContract.ROOT_URI) {
                val originalUri = Uri.parse(item.originalUri)
                val relativePath = ShizukuQqContract.relativePath(originalUri)
                val existing = shizukuAccessManager.statBlocking(relativePath)
                require(!existing.containsKey(ShizukuQqContract.KEY_RELATIVE_PATH)) {
                    "QQ 原目录已存在同名文件"
                }
                context.contentResolver.openOutputStream(originalUri, "w").use { output ->
                    requireNotNull(output) { "无法写入 QQ 原目录" }
                    backup.inputStream().use { input -> input.copyTo(output) }
                }
                originalUri
            } else if (parentUri.scheme == ContentResolver.SCHEME_FILE) {
                val target = File(requireNotNull(parentUri.path), item.originalName)
                require(!target.exists()) { "原目录已存在同名文件" }
                backup.inputStream().use { input -> target.outputStream().use { output -> input.copyTo(output) } }
                Uri.fromFile(target)
            } else {
                val restoredUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentUri,
                    item.mimeType ?: "application/octet-stream",
                    item.originalName,
                ) ?: error("原目录不可写，无法恢复")
                context.contentResolver.openOutputStream(restoredUri, "w").use { output ->
                    requireNotNull(output) { "无法写入恢复文件" }
                    backup.inputStream().use { input -> input.copyTo(output) }
                }
                restoredUri
            }
            try {
                database.withTransaction {
                    check(fileDao.reactivateAfterRestore(item.originalUri, restoredUri.toString()) == 1) {
                        "无法恢复本地文件索引"
                    }
                    val restoredFile = requireNotNull(fileDao.findByUri(restoredUri.toString())) {
                        "恢复后的文件索引不存在"
                    }
                    trashDao.deleteById(trashId)
                    cloudSyncOutboxWriter.enqueueFileUpserts(listOf(restoredFile))
                    insertActivity(
                        fileActivity(
                            action = "恢复",
                            file = restoredFile,
                            detail = "恢复到原目录",
                            displayName = item.originalName,
                            uri = restoredUri.toString(),
                        )
                    )
                }
            } catch (error: Throwable) {
                // 数据库事务失败时撤销刚恢复的真实文件，安全副本仍保留在回收站目录。
                if (!deleteUri(restoredUri)) {
                    throw IllegalStateException("文件已恢复，但索引写入失败，请重新扫描", error)
                }
                throw error
            }
            // 真实文件和 Room/Outbox 已经提交；残留副本删除失败不应把恢复结果误报为失败。
            runCatching { backup.delete() }
            Unit
        }
    }

    override suspend fun permanentlyDelete(trashId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val item = requireNotNull(trashDao.findById(trashId)) { "回收站记录不存在" }
            check(File(item.internalPath).delete() || !File(item.internalPath).exists()) { "无法删除回收站文件" }
            trashDao.deleteById(trashId)
            val originalFile = fileDao.findByUri(item.originalUri)
            insertActivity(
                originalFile?.let { file ->
                    fileActivity(
                        action = "永久删除",
                        file = file,
                        detail = formatBytes(item.sizeBytes),
                        displayName = item.originalName,
                        uri = item.originalUri,
                    )
                } ?: FileActivityEntity(
                    action = "永久删除",
                    fileName = item.originalName,
                    detail = formatBytes(item.sizeBytes),
                    occurredAtMillis = System.currentTimeMillis(),
                    fileUri = item.originalUri,
                )
            )
        }
    }

    override suspend fun purgeExpiredTrash(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val expired = trashDao.findExpired(System.currentTimeMillis())
            var deletedCount = 0
            expired.forEach { item ->
                if (File(item.internalPath).delete() || !File(item.internalPath).exists()) {
                    trashDao.deleteById(item.id)
                    deletedCount++
                }
            }
            deletedCount
        }
    }

    override suspend fun detectDuplicates(): Result<List<DuplicateGroup>> = withContext(Dispatchers.IO) {
        runCatching {
            val candidates = fileDao.duplicateCandidates()
            val hashed = candidates.mapNotNull { file ->
                runCatching {
                    val hash = file.sha256 ?: calculateSha256(Uri.parse(file.uri)).also { fileDao.updateHash(file.id, it) }
                    file.copy(sha256 = hash).toDomain()
                }.getOrNull()
            }
            hashed.groupBy { it.sha256.orEmpty() }
                .filterKeys { it.isNotEmpty() }
                .filterValues { it.size > 1 }
                .map { (hash, files) -> DuplicateGroup(hash, files) }
        }
    }

    private fun calculateSha256(uri: Uri): String {
        val digest = MessageDigest.getInstance("SHA-256")
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "无法读取候选文件" }
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    override suspend fun previewZip(fileId: Long): Result<ZipPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val file = requireNotNull(fileDao.findById(fileId)) { "压缩包不存在" }
            require(file.sizeBytes <= 2L * 1024 * 1024 * 1024) { "压缩包超过 2 GB，暂不提供内置预览" }
            require(context.cacheDir.usableSpace > file.sizeBytes + 20L * 1024 * 1024) {
                "缓存空间不足，无法预览该压缩包"
            }
            val temporary = File.createTempFile("zip-preview-", ".zip", context.cacheDir)
            try {
                context.contentResolver.openInputStream(Uri.parse(file.uri)).use { rawInput ->
                    requireNotNull(rawInput) { "无法读取压缩包" }
                    temporary.outputStream().use { output -> rawInput.copyTo(output) }
                }
                val directory = readZipDirectory(temporary)
                insertActivity(fileActivity("打开", file, "压缩包目录预览"))
                ZipPreview(file.displayName, directory.entries, directory.truncated)
            } finally {
                temporary.delete()
            }
        }
    }

    private fun readZipDirectory(archive: File): ZipDirectoryRead {
        var lastError: Throwable? = null
        val candidates = zipNameCharsets().mapNotNull { charset ->
            runCatching { readZipDirectory(archive, charset) }
                .onFailure { lastError = it }
                .getOrNull()
        }
        if (candidates.isEmpty()) {
            throw lastError ?: IllegalArgumentException("无法解析压缩包目录")
        }
        return candidates.minByOrNull { candidate ->
            candidate.entries.sumOf { entry -> zipNameCorruptionScore(entry.path) }
        } ?: error("压缩包目录为空")
    }

    private fun readZipDirectory(archive: File, charset: Charset): ZipDirectoryRead {
        val entries = mutableListOf<ZipEntryInfo>()
        var truncated = false
        ZipFile(archive, charset).use { zip ->
            val iterator = zip.entries()
            while (iterator.hasMoreElements()) {
                val entry = iterator.nextElement()
                val normalized = entry.name.replace('\\', '/')
                if (normalized.startsWith("/") || normalized.split('/').any { it == ".." }) {
                    continue
                }
                entries += ZipEntryInfo(normalized, entry.isDirectory, entry.size.coerceAtLeast(0))
                if (entries.size >= MAX_ZIP_PREVIEW_ENTRIES) {
                    truncated = true
                    break
                }
            }
        }
        return ZipDirectoryRead(entries, truncated)
    }

    private fun zipNameCharsets(): List<Charset> =
        listOf("UTF-8", "GB18030", "GBK", "CP437")
            .mapNotNull { name -> runCatching { Charset.forName(name) }.getOrNull() }
            .distinctBy { it.name() }

    private fun zipNameCorruptionScore(value: String): Int {
        var score = 0
        value.forEach { character ->
            score += when {
                character == '\uFFFD' -> 100
                character.code in 0x2500..0x259F -> 12
                character.code in 0x0080..0x009F -> 20
                character.code < 0x20 && character != '\t' -> 30
                character in ZIP_MOJIBAKE_MARKERS -> 4
                else -> 0
            }
        }
        if ("锟斤拷" in value || "ï¿½" in value) score += 100
        return score
    }

    private fun hasFullStorageAccess(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
    }

    private suspend fun deleteUri(uri: Uri): Boolean = runCatching {
        when {
            ShizukuQqContract.isQqFileUri(context, uri) ->
                shizukuAccessManager.delete(ShizukuQqContract.relativePath(uri))
            uri.scheme == ContentResolver.SCHEME_FILE ->
                File(requireNotNull(uri.path)).delete()
            else -> DocumentsContract.deleteDocument(context.contentResolver, uri)
        }
    }.getOrDefault(false)

    private fun fileActivity(
        action: String,
        file: FileEntity,
        detail: String,
        occurredAtMillis: Long = System.currentTimeMillis(),
        displayName: String = file.displayName,
        uri: String = file.uri,
    ) = FileActivityEntity(
        action = action,
        fileName = displayName,
        detail = detail,
        occurredAtMillis = occurredAtMillis,
        fileId = file.id.takeIf { it > 0L },
        fileUri = uri,
        fileUid = file.fileUid,
    )

    private suspend fun insertActivity(activity: FileActivityEntity) {
        database.withTransaction {
            activityDao.insert(activity)
            cloudSyncOutboxWriter.enqueueActivities(listOf(activity))
        }
    }

    private suspend fun insertActivities(activities: List<FileActivityEntity>) {
        if (activities.isEmpty()) return
        database.withTransaction {
            activityDao.insertAll(activities)
            cloudSyncOutboxWriter.enqueueActivities(activities)
        }
    }

    private fun prepareScannedFiles(
        files: List<FileEntity>,
        baseline: Boolean,
        existingByUri: Map<String, FileEntity>,
        lastSuccessfulScanAtMillis: Long?,
        scanStartedAtMillis: Long,
    ): List<FileEntity> = files.map { scanned ->
        val previous = existingByUri[scanned.uri]
        val effectiveBaseline = baseline || lastSuccessfulScanAtMillis == null

        val prepared = when {
            effectiveBaseline -> scanned.copy(
                discoveredAtMillis = 0L,
                isProcessed = true,
                isFavorite = previous?.isFavorite ?: scanned.isFavorite,
                note = previous?.note ?: scanned.note,
                mediaStoreVolume = previous?.mediaStoreVolume,
                mediaStoreId = previous?.mediaStoreId,
            )

            previous?.exists == true -> scanned.copy(
                discoveredAtMillis = previous.discoveredAtMillis,
                isProcessed = previous.isProcessed,
                isFavorite = previous.isFavorite,
                note = previous.note,
                mediaStoreVolume = previous.mediaStoreVolume,
                mediaStoreId = previous.mediaStoreId,
            )

            previous != null && !hasChangedSincePreviousRecord(scanned, previous) -> scanned.copy(
                // A temporarily inaccessible file is not a newly downloaded file when it
                // reappears with the same identity and metadata.
                discoveredAtMillis = previous.discoveredAtMillis,
                isProcessed = previous.isProcessed,
                isFavorite = previous.isFavorite,
                note = previous.note,
                mediaStoreVolume = previous.mediaStoreVolume,
                mediaStoreId = previous.mediaStoreId,
            )

            scanned.modifiedAtMillis > (lastSuccessfulScanAtMillis ?: Long.MAX_VALUE) -> scanned.copy(
                // Only a file created or replaced after the last successful scan belongs
                // in the inbox. The scan time is used instead of an arbitrary app-session time.
                discoveredAtMillis = scanStartedAtMillis,
                isProcessed = false,
                isFavorite = previous?.isFavorite ?: scanned.isFavorite,
                note = previous?.note ?: scanned.note,
                mediaStoreVolume = previous?.mediaStoreVolume,
                mediaStoreId = previous?.mediaStoreId,
            )

            else -> scanned.copy(
                // Historical files found by a bulk/system rescan form part of the index
                // baseline and must not flood the inbox.
                discoveredAtMillis = 0L,
                isProcessed = true,
                isFavorite = previous?.isFavorite ?: scanned.isFavorite,
                note = previous?.note ?: scanned.note,
                mediaStoreVolume = previous?.mediaStoreVolume,
                mediaStoreId = previous?.mediaStoreId,
            )
        }
        prepared.copy(
            syncVersion = when {
                previous == null -> 1
                !previous.exists || hasChangedSincePreviousRecord(prepared, previous) ->
                    previous.syncVersion + 1
                else -> previous.syncVersion
            }
        )
    }

    private suspend fun enqueueScanFileChanges(
        existingByUri: Map<String, FileEntity>,
        scannedFiles: List<FileEntity>,
    ) {
        val scannedUris = scannedFiles.asSequence().map(FileEntity::uri).toHashSet()
        val changedUids = scannedFiles.asSequence()
            .filter { scanned ->
                val previous = existingByUri[scanned.uri]
                previous == null ||
                    !previous.exists ||
                    hasChangedSincePreviousRecord(scanned, previous)
            }
            .map(FileEntity::fileUid)
            .distinct()
            .toList()
        if (changedUids.isNotEmpty()) {
            cloudSyncOutboxWriter.enqueueFileUpserts(fileDao.findByUids(changedUids))
        }
        val deletedUids = existingByUri.values
            .filter { previous ->
                previous.exists && previous.uri !in scannedUris
            }
            .map(FileEntity::fileUid)
        if (deletedUids.isNotEmpty()) {
            cloudSyncOutboxWriter.enqueueFileDeletes(fileDao.findByUids(deletedUids))
        }
    }

    private fun hasChangedSincePreviousRecord(scanned: FileEntity, previous: FileEntity): Boolean =
        scanned.sizeBytes != previous.sizeBytes ||
            scanned.modifiedAtMillis != previous.modifiedAtMillis

    companion object {
        private const val EXPANDED_ANDROID_DATA_DISPLAY_NAME = "Android/data（Shizuku）"
        private const val ACTIVITY_QUERY_LIMIT = 500
        private const val MAX_SQL_IN_ARGUMENTS = 900
        private const val MAX_ZIP_PREVIEW_ENTRIES = 5_000
        private val ZIP_MOJIBAKE_MARKERS = setOf('Ã', 'Â', 'Ð', 'Ñ', 'Ø', 'Þ')

        fun takeDirectoryPermission(contentResolver: ContentResolver, uri: Uri, flags: Int) {
            val persistFlags = flags and (android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            contentResolver.takePersistableUriPermission(uri, persistFlags)
        }

        private fun formatBytes(bytes: Long): String = when {
            bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
            bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
            bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}

private fun FileActivity.activitySource(): ActivityQuerySource {
    val searchable = "$fileUri $detail".lowercase()
    return when {
        "com.tencent.mobileqq" in searchable ||
            "qqfile_recv" in searchable ||
            "来自qq" in searchable -> ActivityQuerySource.QQ
        "/download" in searchable || "下载收件箱" in searchable ->
            ActivityQuerySource.DOWNLOADS
        "/documents" in searchable -> ActivityQuerySource.DOCUMENTS
        "agent" in searchable -> ActivityQuerySource.AGENT
        "手动操作" in searchable ||
            action in setOf("收藏", "取消收藏", "重命名", "移动", "移入回收站", "恢复", "永久删除") ->
            ActivityQuerySource.MANUAL
        action == "新增" -> ActivityQuerySource.SCAN
        else -> ActivityQuerySource.FILEMATE
    }
}

private fun String.activityCategory(): String {
    val extension = substringAfterLast('.', "").lowercase()
    return when (extension) {
        "pdf" -> "PDF"
        "doc", "docx", "rtf" -> "Word 文档"
        "xls", "xlsx", "csv" -> "Excel 表格"
        "ppt", "pptx" -> "PPT 演示"
        "txt", "log" -> "文本文档"
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic" -> "图片"
        "mp4", "mkv", "avi", "mov", "webm", "3gp" -> "视频"
        "mp3", "wav", "flac", "aac", "m4a", "ogg" -> "音频"
        "zip", "rar", "7z", "tar", "gz" -> "压缩包"
        "apk", "xapk", "apks" -> "安装包"
        "kt", "java", "xml", "json", "sql", "md", "yaml", "yml", "py", "js", "ts", "html", "css" ->
            "代码文件"
        else -> "其他"
    }
}

private data class ZipDirectoryRead(
    val entries: List<ZipEntryInfo>,
    val truncated: Boolean,
)
