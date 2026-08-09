package com.example.filemanageragent.data.repository

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.room.withTransaction
import com.example.filemanageragent.data.local.FileManagerDatabase
import com.example.filemanageragent.data.local.dao.FileDao
import com.example.filemanageragent.data.local.dao.SyncOutboxDao
import com.example.filemanageragent.data.local.dao.SyncStateDao
import com.example.filemanageragent.data.local.entity.FileActivityEntity
import com.example.filemanageragent.data.local.entity.FileEntity
import com.example.filemanageragent.data.local.entity.SyncOutboxEntity
import com.example.filemanageragent.data.preferences.CustomFileCategory
import com.example.filemanageragent.data.remote.PrincipalType
import com.example.filemanageragent.data.scanner.RawFileScanner
import com.example.filemanageragent.data.security.SecureSessionStore
import com.example.filemanageragent.data.shizuku.ShizukuQqContract
import com.example.filemanageragent.worker.CloudIndexSyncScheduler
import com.google.gson.Gson
import com.google.gson.JsonObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/**
 * 将本地已经成功的文件变更追加到可靠 Outbox。
 *
 * 未登录固定账号或尚未创建同步状态时不入队：这类文件会被下一次基线完整覆盖。
 * 一旦设备注册并开始基线，后续本地变更都会入队，待基线完成后按序上传。
 */
class CloudSyncOutboxWriter(
    context: Context,
    private val database: FileManagerDatabase,
    private val fileDao: FileDao,
    private val syncStateDao: SyncStateDao,
    private val outboxDao: SyncOutboxDao,
    private val sessionStore: SecureSessionStore,
    private val gson: Gson = Gson(),
) {
    private val appContext = context.applicationContext
    private val categorySnapshotPreferences = appContext.getSharedPreferences(
        "cloud-category-snapshot-v1",
        Context.MODE_PRIVATE,
    )
    private val activitySnapshotPreferences = appContext.getSharedPreferences(
        "cloud-activity-snapshot-v1",
        Context.MODE_PRIVATE,
    )
    private val logicalVersion = AtomicLong(System.currentTimeMillis() * 1_000)

    suspend fun enqueueFileUpsert(fileId: Long) {
        fileDao.findById(fileId)?.let { enqueueFileUpserts(listOf(it)) }
    }

    suspend fun enqueueFileDelete(fileId: Long) {
        fileDao.findById(fileId)?.let { enqueueFileDeletes(listOf(it)) }
    }

    suspend fun enqueueFileUpserts(files: Collection<FileEntity>) {
        if (files.isEmpty()) return
        enqueue(
            files.distinctBy(FileEntity::fileUid).map { file ->
                PendingCloudChange(
                    entityType = "FILE",
                    entityUid = file.fileUid,
                    operationType = "UPSERT",
                    clientVersion = file.syncVersion.coerceAtLeast(1),
                    payload = filePayload(file, present = true),
                )
            }
        )
    }

    suspend fun enqueueFileDeletes(files: Collection<FileEntity>) {
        if (files.isEmpty()) return
        enqueue(
            files.distinctBy(FileEntity::fileUid).map { file ->
                PendingCloudChange(
                    entityType = "FILE",
                    entityUid = file.fileUid,
                    operationType = "DELETE",
                    clientVersion = file.syncVersion.coerceAtLeast(1),
                    payload = JsonObject().apply {
                        addProperty("fileUid", file.fileUid)
                        addProperty("clientVersion", file.syncVersion.coerceAtLeast(1))
                    },
                )
            }
        )
    }

    suspend fun enqueueActivities(
        activities: Collection<FileActivityEntity>,
        scheduleSync: Boolean = true,
    ) {
        if (activities.isEmpty()) return
        enqueue(
            activities.distinctBy(FileActivityEntity::activityUid).map { activity ->
                PendingCloudChange(
                    entityType = "ACTIVITY",
                    entityUid = activity.activityUid,
                    operationType = "UPSERT",
                    clientVersion = activity.syncVersion.coerceAtLeast(1),
                    payload = JsonObject().apply {
                        addProperty("activityUid", activity.activityUid)
                        addProperty("actionType", activityActionType(activity))
                        addProperty("fileUid", activity.fileUid)
                        addProperty("fileName", activity.fileName.take(255))
                        addProperty("sourceType", activitySourceType(activity))
                        addProperty("detail", sanitizedActivityDetail(activity))
                        addProperty("occurredAtMillis", activity.occurredAtMillis)
                        addProperty("clientVersion", activity.syncVersion.coerceAtLeast(1))
                    },
                )
            },
            scheduleSync = scheduleSync,
        )
    }

    suspend fun enqueueCategoryUpsert(
        category: CustomFileCategory,
        scheduleSync: Boolean = true,
    ) {
        val version = nextLogicalVersion()
        enqueue(
            listOf(
                PendingCloudChange(
                    entityType = "CATEGORY",
                    entityUid = category.id,
                    operationType = "UPSERT",
                    clientVersion = version,
                    payload = JsonObject().apply {
                        addProperty("categoryUid", category.id)
                        addProperty("name", category.name.take(20))
                        addProperty("clientVersion", version)
                    },
                )
            ) + categoryMembershipChanges(
                categoryId = category.id,
                fileIds = category.fileIds,
                assigned = true,
            ),
            scheduleSync = scheduleSync,
        )
    }

    suspend fun enqueueCategoryDelete(category: CustomFileCategory) {
        val version = nextLogicalVersion()
        enqueue(
            categoryMembershipChanges(
                categoryId = category.id,
                fileIds = category.fileIds,
                assigned = false,
            ) + listOf(
                PendingCloudChange(
                    entityType = "CATEGORY",
                    entityUid = category.id,
                    operationType = "DELETE",
                    clientVersion = version,
                    payload = JsonObject().apply {
                        addProperty("categoryUid", category.id)
                        addProperty("clientVersion", version)
                    },
                )
            )
        )
    }

    suspend fun enqueueCategoryMembership(
        categoryId: String,
        fileIds: Collection<Long>,
        assigned: Boolean,
    ) {
        if (fileIds.isEmpty()) return
        enqueue(categoryMembershipChanges(categoryId, fileIds, assigned))
    }

    private suspend fun categoryMembershipChanges(
        categoryId: String,
        fileIds: Collection<Long>,
        assigned: Boolean,
    ): List<PendingCloudChange> {
        if (fileIds.isEmpty()) return emptyList()
        val files = fileDao.findAnyByIds(fileIds.distinct())
        return files.distinctBy(FileEntity::fileUid).map { file ->
                val version = nextLogicalVersion()
                // V4 的 relation_uid 是 CHAR(36)，不能直接使用
                // "categoryUid:fileUid" 这种 73 字符组合键。
                val relationUid = UUID.nameUUIDFromBytes(
                    "CATEGORY_FILE:$categoryId:${file.fileUid}"
                        .toByteArray(StandardCharsets.UTF_8)
                ).toString()
                PendingCloudChange(
                    entityType = "CATEGORY_FILE",
                    entityUid = relationUid,
                    operationType = if (assigned) "UPSERT" else "DELETE",
                    clientVersion = version,
                    payload = JsonObject().apply {
                        addProperty("categoryUid", categoryId)
                        addProperty("fileUid", file.fileUid)
                        addProperty("assigned", assigned)
                        addProperty("clientVersion", version)
                    },
                )
            }
    }

    /**
     * 账号第一次启用云索引时，把此前已经存在的本地虚拟分类补入 Outbox。
     * 快照摘要按账号持久化，应用重启或 Worker 重试不会重复制造变更。
     */
    suspend fun reconcileCategorySnapshot(categories: List<CustomFileCategory>) {
        val owner = currentOwner() ?: return
        val fileIds = categories.flatMap { it.fileIds }.distinct()
        val fileUidsById = if (fileIds.isEmpty()) {
            emptyMap()
        } else {
            fileDao.findAnyByIds(fileIds).associate { it.id to it.fileUid }
        }
        val snapshot = categories
            .sortedBy(CustomFileCategory::id)
            .joinToString("|") { category ->
                val members = category.fileIds
                    .mapNotNull(fileUidsById::get)
                    .sorted()
                    .joinToString(",")
                "${category.id}:${category.name}:$members"
            }
        val snapshotHash = sha256(snapshot)
        val preferenceKey = snapshotPreferenceKey(owner)
        if (categorySnapshotPreferences.getString(preferenceKey, null) == snapshotHash) return

        // 当前方法由同步 Worker 调用，快照入队后由本轮继续上传，
        // 不应再次调度并替换正在运行的 Worker。
        categories.forEach { enqueueCategoryUpsert(it, scheduleSync = false) }
        categorySnapshotPreferences.edit().putString(preferenceKey, snapshotHash).apply()
    }

    /**
     * 固定账号第一次完成文件基线后，把此前已经存在的本地时间线补入 Outbox。
     *
     * 后续活动在产生时实时入队，因此历史快照按账号只执行一次。若进程在入队后、
     * 标记落盘前退出，服务端会使用 activityUid 和 clientVersion 幂等忽略重试。
     */
    suspend fun reconcileActivitySnapshot(activities: List<FileActivityEntity>) {
        val owner = currentOwner() ?: return
        val preferenceKey = snapshotPreferenceKey(owner)
        if (activitySnapshotPreferences.getBoolean(preferenceKey, false)) return

        // 当前方法由同步 Worker 调用，避免历史快照入队时递归替换自身。
        enqueueActivities(activities, scheduleSync = false)
        activitySnapshotPreferences.edit().putBoolean(preferenceKey, true).apply()
    }

    /**
     * 服务端要求重新建立文件基线时，云端可能已经不存在旧分类和时间线数据。
     * 清除当前 generation 的本地完成标记，确保文件基线完成后重新补传两类快照。
     */
    suspend fun resetSnapshotMarkersForCurrentGeneration() {
        val owner = currentOwner() ?: return
        val preferenceKey = snapshotPreferenceKey(owner)
        categorySnapshotPreferences.edit().remove(preferenceKey).apply()
        activitySnapshotPreferences.edit().remove(preferenceKey).apply()
    }

    private suspend fun enqueue(
        changes: List<PendingCloudChange>,
        scheduleSync: Boolean = true,
    ) {
        val owner = currentOwner() ?: return
        var inserted = false
        // Room 的写事务同时承担序号分配锁，避免“先算 maxSequence、后插入”
        // 在并发收藏/扫描时生成重复 clientSequence。
        database.withTransaction {
            val currentState = syncStateDao.find(owner.ownerKey) ?: return@withTransaction
            var sequence = maxOf(
                currentState.lastClientSequence,
                outboxDao.maxSequence(owner.ownerKey),
            )
            changes.forEach { change ->
                sequence += 1
                val payloadJson = gson.toJson(change.payload)
                outboxDao.insert(
                    SyncOutboxEntity(
                        clientChangeId = UUID.randomUUID().toString(),
                        ownerKey = owner.ownerKey,
                        clientSequence = sequence,
                        entityType = change.entityType,
                        entityUid = change.entityUid,
                        operationType = change.operationType,
                        clientVersion = change.clientVersion,
                        payloadHash = sha256(payloadJson),
                        payloadJson = payloadJson,
                        createdAtMillis = System.currentTimeMillis(),
                    )
                )
            }
            inserted = changes.isNotEmpty()
        }
        if (inserted && scheduleSync) CloudIndexSyncScheduler.enqueueNow(appContext)
    }

    private suspend fun currentOwner(): CloudOwner? {
        val session = sessionStore.read() ?: return null
        val principalId = session.principalId ?: return null
        val ownerKey = "${session.principalType.name}:$principalId"
        val state = syncStateDao.find(ownerKey) ?: return null
        return CloudOwner(ownerKey, state)
    }

    /**
     * 只上传可检索元数据，不包含 uri、rootTreeUri、绝对路径、备注或文件正文。
     */
    private fun filePayload(file: FileEntity, present: Boolean): JsonObject = JsonObject().apply {
        addProperty("fileUid", file.fileUid)
        addProperty("localFileId", file.id)
        addProperty("displayName", file.displayName.take(255))
        addProperty("extension", file.displayName.substringAfterLast('.', "").lowercase().take(24))
        addProperty("mimeType", file.mimeType?.take(160))
        addProperty("category", cloudCategory(file))
        addProperty("sizeBytes", file.sizeBytes.coerceAtLeast(0))
        addProperty("modifiedAtMillis", file.modifiedAtMillis)
        addProperty("discoveredAtMillis", file.discoveredAtMillis)
        addProperty("sourceType", sourceType(file))
        addProperty("parentDisplayName", safeParentDisplayName(file.parentUri))
        addProperty("favorite", file.isFavorite)
        addProperty("processed", file.isProcessed)
        addProperty("present", present)
        addProperty("clientVersion", file.syncVersion.coerceAtLeast(1))
    }

    private fun cloudCategory(file: FileEntity): String {
        val extension = file.displayName.substringAfterLast('.', "").lowercase()
        return when {
            extension == "pdf" -> "PDF"
            extension in setOf("doc", "docx", "odt") -> "WORD"
            extension in setOf("xls", "xlsx", "csv", "ods") -> "EXCEL"
            extension in setOf("ppt", "pptx", "odp") -> "PPT"
            extension in setOf("txt", "md", "rtf") -> "TEXT"
            extension in setOf("zip", "rar", "7z", "tar", "gz") -> "ARCHIVE"
            extension in setOf("apk", "xapk", "apks") -> "APK"
            extension in setOf(
                "java", "kt", "xml", "json", "sql", "yaml", "yml", "log",
                "html", "css", "js", "ts", "py",
            ) -> "CODE"
            file.mimeType?.startsWith("image/") == true -> "IMAGE"
            file.mimeType?.startsWith("video/") == true -> "VIDEO"
            file.mimeType?.startsWith("audio/") == true -> "AUDIO"
            file.category?.contains("文档") == true -> "DOCUMENT"
            else -> "OTHER"
        }
    }

    private fun sourceType(file: FileEntity): String {
        val localLocation = "${file.uri} ${file.parentUri.orEmpty()}".lowercase()
        return when {
            file.rootTreeUri == ShizukuQqContract.ROOT_URI ||
                "com.tencent.mobileqq" in localLocation ||
                "qqfile_recv" in localLocation -> "QQ"
            "/download/" in localLocation || "/downloads/" in localLocation -> "DOWNLOADS"
            "/document/" in localLocation || "/documents/" in localLocation -> "DOCUMENTS"
            file.mediaStoreId != null -> "MEDIA_STORE"
            file.rootTreeUri == RawFileScanner.ROOT_URI -> "OTHER"
            else -> "SAF"
        }
    }

    private fun activitySourceType(activity: FileActivityEntity): String {
        val searchable = "${activity.fileUri} ${activity.detail}".lowercase()
        return when {
            "com.tencent.mobileqq" in searchable ||
                "qqfile_recv" in searchable ||
                "qq 接收" in searchable -> "QQ"
            "/download" in searchable || "下载收件箱" in searchable -> "DOWNLOADS"
            "/documents" in searchable -> "DOCUMENTS"
            "agent" in searchable -> "AGENT"
            activity.action == "新增" -> "SCAN"
            activity.action in setOf(
                "收藏", "取消收藏", "重命名", "移动", "移入回收站",
                "恢复", "永久删除", "标记已处理", "打开",
            ) -> "MANUAL"
            else -> "FILEMATE"
        }
    }

    private fun activityActionType(activity: FileActivityEntity): String = when {
        activity.action == "新增" -> "NEW"
        activity.action == "修改" -> "MODIFIED"
        activity.action == "收藏" -> "FAVORITED"
        activity.action == "取消收藏" -> "UNFAVORITED"
        activity.action == "标记已处理" -> "PROCESSED"
        activity.action == "重命名" -> "RENAMED"
        activity.action == "移动" -> "MOVED"
        activity.action == "移入回收站" -> "TRASHED"
        activity.action == "恢复" -> "RESTORED"
        activity.action == "永久删除" -> "PERMANENTLY_DELETED"
        activity.action == "打开" && "压缩包" in activity.detail -> "ARCHIVE_PREVIEWED"
        else -> "OPENED"
    }

    private fun sanitizedActivityDetail(activity: FileActivityEntity): String {
        val detail = activity.detail.trim()
        val containsPath = containsSensitiveLocalPath(
            detail = detail,
            externalStorageRoot = Environment.getExternalStorageDirectory().absolutePath,
        )
        return if (containsPath) {
            "本地${activity.action}操作"
        } else {
            detail.take(500)
        }
    }

    private fun safeParentDisplayName(parentUri: String?): String? = parentUri
        ?.let { value -> runCatching { Uri.parse(value).lastPathSegment }.getOrNull() }
        ?.substringAfterLast('/')
        ?.substringAfterLast(':')
        ?.trim()
        ?.take(120)
        ?.ifBlank { null }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(StandardCharsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }

    private fun nextLogicalVersion(): Long {
        while (true) {
            val previous = logicalVersion.get()
            val currentTimeVersion = System.currentTimeMillis() * 1_000
            val next = maxOf(previous + 1, currentTimeVersion)
            if (logicalVersion.compareAndSet(previous, next)) return next
        }
    }

    private fun snapshotPreferenceKey(owner: CloudOwner): String = sha256(
        "${owner.ownerKey}:${owner.state.generationId}"
    )

    private data class PendingCloudChange(
        val entityType: String,
        val entityUid: String,
        val operationType: String,
        val clientVersion: Long,
        val payload: JsonObject,
    )

    private data class CloudOwner(
        val ownerKey: String,
        val state: com.example.filemanageragent.data.local.entity.SyncStateEntity,
    )
}

internal fun containsSensitiveLocalPath(
    detail: String,
    externalStorageRoot: String,
): Boolean {
    val lowercase = detail.lowercase()
    val normalizedExternalRoot = externalStorageRoot
        .trim()
        .replace('\\', '/')
        .trimEnd('/')
        .lowercase()
    val legacySdCardRoot = listOf("", "sdcard", "").joinToString("/")
    return buildList {
        add("content://")
        add("file://")
        add("/storage/")
        add(legacySdCardRoot)
        add("android/data/")
        add(":\\")
        if (normalizedExternalRoot.isNotEmpty()) add("$normalizedExternalRoot/")
    }.any(lowercase::contains)
}
