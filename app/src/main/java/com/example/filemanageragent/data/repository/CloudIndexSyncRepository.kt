package com.example.filemanageragent.data.repository

import android.net.Uri
import androidx.room.withTransaction
import com.example.filemanageragent.BuildConfig
import com.example.filemanageragent.data.local.FileManagerDatabase
import com.example.filemanageragent.data.local.dao.FileActivityDao
import com.example.filemanageragent.data.local.dao.FileDao
import com.example.filemanageragent.data.local.dao.SyncOutboxDao
import com.example.filemanageragent.data.local.dao.SyncStateDao
import com.example.filemanageragent.data.local.entity.FileEntity
import com.example.filemanageragent.data.local.entity.SyncStateEntity
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.data.remote.BaselineCompleteRequest
import com.example.filemanageragent.data.remote.BaselineFileItemDto
import com.example.filemanageragent.data.remote.BaselineFilesRequest
import com.example.filemanageragent.data.remote.BaselineStartRequest
import com.example.filemanageragent.data.remote.DeviceRegistrationRequest
import com.example.filemanageragent.data.remote.DeviceSyncStateDto
import com.example.filemanageragent.data.remote.FileMateApiService
import com.example.filemanageragent.data.remote.PrincipalType
import com.example.filemanageragent.data.remote.SyncChangeItemDto
import com.example.filemanageragent.data.remote.SyncChangeResultStatus
import com.example.filemanageragent.data.remote.SyncChangesRequest
import com.example.filemanageragent.data.remote.apiResult
import com.example.filemanageragent.data.scanner.RawFileScanner
import com.example.filemanageragent.data.security.SecureSessionStore
import com.example.filemanageragent.data.shizuku.ShizukuQqContract
import com.google.gson.Gson
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * 把 Room 中的安全文件元数据分批复制到云端索引。
 *
 * 注意：请求模型中没有 uri/rootTreeUri/parentUri/note/sha256，因此即使调用方误用，
 * 这些敏感字段也无法被 Retrofit 序列化上传。
 */
class CloudIndexSyncRepository(
    private val api: FileMateApiService,
    private val database: FileManagerDatabase,
    private val fileDao: FileDao,
    private val activityDao: FileActivityDao,
    private val syncStateDao: SyncStateDao,
    private val outboxDao: SyncOutboxDao,
    private val sessionStore: SecureSessionStore,
    private val preferencesStore: AppPreferencesStore,
    private val outboxWriter: CloudSyncOutboxWriter,
    private val gson: Gson,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeStatus(): Flow<CloudIndexSyncStatus> =
        sessionStore.sessionFlow.flatMapLatest { session ->
            if (session?.principalId == null) {
                flowOf(CloudIndexSyncStatus(accountEnabled = false))
            } else {
                val ownerKey = ownerKey(session.principalType, session.principalId)
                combine(
                    syncStateDao.observe(ownerKey),
                    outboxDao.observePendingCount(ownerKey),
                ) { state, pendingCount ->
                    CloudIndexSyncStatus(
                        accountEnabled = true,
                        baselineStatus = state?.baselineStatus ?: "NOT_STARTED",
                        expectedFileCount = state?.expectedFileCount ?: 0,
                        receivedFileCount = state?.receivedFileCount ?: 0,
                        pendingChangeCount = pendingCount,
                        lastSyncAtMillis = state?.lastSyncAtMillis,
                        lastError = state?.lastError,
                    )
                }
            }
        }

    suspend fun synchronize(): Result<DeviceSyncStateDto?> = runCatching {
        val baseline = syncBaseline().getOrThrow() ?: return@runCatching null
        if (baseline.baselineStatus != "COMPLETED") return@runCatching baseline
        val session = sessionStore.read() ?: return@runCatching baseline
        val principalId = session.principalId ?: return@runCatching baseline
        val ownerKey = ownerKey(session.principalType, principalId)
        outboxWriter.reconcileCategorySnapshot(
            preferencesStore.currentCustomFileCategories(),
        )
        outboxWriter.reconcileActivitySnapshot(
            activityDao.findRecent(ACTIVITY_SNAPSHOT_LIMIT),
        )
        syncPendingChanges(ownerKey, syncStateDao.find(ownerKey) ?: return@runCatching baseline)
    }

    /**
     * Worker 每轮达到批次上限后用它判断是否需要继续排队。
     * 只检查当前账号或访客主体；主体切换后不会替旧主体继续上传。
     */
    suspend fun pendingChangeCount(): Int {
        val session = sessionStore.read() ?: return 0
        val principalId = session.principalId ?: return 0
        return outboxDao.pendingCount(ownerKey(session.principalType, principalId))
    }

    suspend fun syncBaseline(): Result<DeviceSyncStateDto?> = runCatching {
        val session = sessionStore.read() ?: return@runCatching null
        val principalId = session.principalId ?: error("当前登录会话缺少 principalId，请重新登录")
        val ownerKey = ownerKey(session.principalType, principalId)
        val localState = syncStateDao.find(ownerKey) ?: createState(ownerKey)

        try {
            var activeState = localState
            var registered = registerDevice(activeState)

            // A retry of an unfinished baseline keeps the same generation. If a
            // previously completed baseline is no longer accepted by the server,
            // start a genuinely new snapshot generation instead of reusing old
            // batch/idempotency keys.
            if (shouldRotateGeneration(localState.baselineStatus, registered.baselineStatus)) {
                activeState = rotateGeneration(ownerKey, localState)
                registered = registerDevice(activeState)
            }

            saveRemoteState(ownerKey, activeState, registered)
            if (registered.baselineStatus == "COMPLETED") {
                return@runCatching registered
            }
            // 服务端重新要求基线，说明旧的云端分类/时间线快照也不能继续视为有效。
            outboxWriter.resetSnapshotMarkersForCurrentGeneration()

            // 首次基线是一个稳定快照：先固定文件列表、逐项哈希，再开始分批上传。
            val files = fileDao.allPresentForBaseline()
                .map(::toBaselineItem)
                .sortedBy { it.fileUid }
            val expectedDigest = digestIndex(files)
            val started = apiResult {
                api.startBaseline(
                    BaselineStartRequest(
                        deviceId = activeState.deviceId,
                        generationId = activeState.generationId,
                        expectedFileCount = files.size.toLong(),
                        expectedDigest = expectedDigest,
                        // Virtual categories and their file relations are reconciled through the
                        // incremental outbox after the file baseline completes.
                        expectedCategoryCount = 0L,
                        expectedRelationCount = 0L,
                    )
                )
            }.getOrThrow()
            saveRemoteState(ownerKey, activeState, started)

            files.chunked(BATCH_SIZE).forEach { batch ->
                val batchId = deterministicBatchId(activeState.generationId, batch)
                val result = apiResult {
                    api.uploadBaselineFiles(
                        BaselineFilesRequest(
                            deviceId = activeState.deviceId,
                            generationId = activeState.generationId,
                            batchId = batchId,
                            files = batch,
                        )
                    )
                }.getOrThrow()
                syncStateDao.upsert(
                    activeState.copy(
                        baselineStatus = "UPLOADING",
                        expectedFileCount = files.size.toLong(),
                        receivedFileCount = result.receivedFileCount,
                        lastError = null,
                    )
                )
            }

            val completed = apiResult {
                api.completeBaseline(
                    BaselineCompleteRequest(
                        deviceId = activeState.deviceId,
                        generationId = activeState.generationId,
                    )
                )
            }.getOrThrow()
            saveRemoteState(ownerKey, activeState, completed)
            completed
        } catch (error: Throwable) {
            val latestState = syncStateDao.find(ownerKey) ?: localState
            syncStateDao.upsert(latestState.copy(lastError = error.message ?: "云端索引同步失败"))
            throw error
        }
    }

    private suspend fun createState(ownerKey: String): SyncStateEntity {
        // 安装 UUID 与账号 ID 共同派生设备 UUID：同账号重登保持稳定，切换账号也不会串设备。
        val deviceId = UUID.nameUUIDFromBytes(
            "${sessionStore.installationId}:$ownerKey".toByteArray(StandardCharsets.UTF_8)
        ).toString()
        return SyncStateEntity(
            ownerKey = ownerKey,
            deviceId = deviceId,
            generationId = UUID.randomUUID().toString(),
        ).also { syncStateDao.upsert(it) }
    }

    /** Registers the current account or guest device and returns its stable public UUID. */
    suspend fun ensureCurrentDeviceId(): Result<String> = runCatching {
        syncBaseline().getOrThrow()?.deviceId
            ?: error("当前会话无法建立文件索引设备")
    }

    private fun ownerKey(type: PrincipalType, principalId: Long): String =
        "${type.name}:$principalId"

    private suspend fun registerDevice(state: SyncStateEntity): DeviceSyncStateDto {
        val remote = apiResult {
            api.registerDevice(
                DeviceRegistrationRequest(
                    deviceId = state.deviceId,
                    generationId = state.generationId,
                    deviceName = sessionStore.deviceName,
                    appVersion = BuildConfig.VERSION_NAME,
                )
            )
        }.getOrThrow()
        check(remote.generationId == state.generationId) {
            "服务端返回了不匹配的同步 generationId"
        }
        return remote
    }

    private suspend fun rotateGeneration(
        ownerKey: String,
        previous: SyncStateEntity,
    ): SyncStateEntity {
        val next = previous.copy(
            generationId = UUID.randomUUID().toString(),
            baselineStatus = "NOT_STARTED",
            expectedFileCount = 0,
            receivedFileCount = 0,
            lastClientSequence = 0,
            lastServerRevision = 0,
            lastSyncAtMillis = null,
            lastError = null,
        )
        database.withTransaction {
            outboxDao.prepareForNewGeneration(ownerKey)
            syncStateDao.upsert(next)
        }
        return next
    }

    private suspend fun saveRemoteState(
        ownerKey: String,
        local: SyncStateEntity,
        remote: DeviceSyncStateDto,
    ) {
        syncStateDao.upsert(
            local.copy(
                ownerKey = ownerKey,
                baselineStatus = remote.baselineStatus,
                expectedFileCount = remote.expectedFileCount,
                receivedFileCount = remote.receivedFileCount,
                lastClientSequence = remote.lastClientSequence,
                lastServerRevision = remote.lastServerRevision,
                lastSyncAtMillis = remote.lastSyncAt
                    ?.let { value -> runCatching { Instant.parse(value).toEpochMilli() }.getOrNull() },
                lastError = null,
            )
        )
    }

    private suspend fun syncPendingChanges(
        ownerKey: String,
        initialState: SyncStateEntity,
    ): DeviceSyncStateDto {
        var state = initialState
        var terminalFailure: String? = null
        repairLegacyCategoryFileEntityUids(ownerKey)
        repeat(MAX_INCREMENTAL_BATCHES_PER_RUN) {
            val queued = outboxDao.pending(
                ownerKey = ownerKey,
                limit = BATCH_SIZE,
            )
            if (queued.isEmpty()) {
                outboxDao.deleteApplied(ownerKey)
                return state.toRemoteDto()
            }
            val now = System.currentTimeMillis()
            val pending = queued.takeWhile { it.nextAttemptAtMillis <= now }
            // clientSequence 必须连续；队首仍在退避时不能越过它上传后续变更。
            if (pending.isEmpty()) error("云端索引变更正在等待重试")

            val request = SyncChangesRequest(
                deviceId = state.deviceId,
                generationId = state.generationId,
                changes = pending.map { change ->
                    SyncChangeItemDto(
                        clientChangeId = change.clientChangeId,
                        clientSequence = change.clientSequence,
                        entityType = change.entityType,
                        entityUid = change.entityUid,
                        operationType = change.operationType,
                        clientVersion = change.clientVersion,
                        payloadHash = change.payloadHash,
                        payload = gson.fromJson(change.payloadJson, com.google.gson.JsonElement::class.java),
                    )
                },
            )

            val remote = try {
                apiResult { api.uploadSyncChanges(request) }.getOrThrow()
            } catch (error: Throwable) {
                outboxDao.markRetry(
                    ownerKey = ownerKey,
                    changeIds = pending.map { it.clientChangeId },
                    nextAttemptAt = System.currentTimeMillis() + RETRY_DELAY_MILLIS,
                    error = error.message?.take(500),
                )
                throw error
            }

            val resultsById = remote.results.associateBy { it.clientChangeId }
            val appliedIds = mutableListOf<String>()
            val missingIds = mutableListOf<String>()
            val terminalErrors = mutableListOf<String>()
            pending.forEach { local ->
                when (val result = resultsById[local.clientChangeId]) {
                    null -> missingIds += local.clientChangeId
                    else -> when (result.status) {
                        SyncChangeResultStatus.APPLIED,
                        SyncChangeResultStatus.IGNORED -> appliedIds += local.clientChangeId
                        SyncChangeResultStatus.CONFLICT -> {
                            val message = result.message
                                ?: result.errorCode
                                ?: "云端索引版本冲突"
                            terminalErrors += "${local.entityType}: $message"
                            outboxDao.markTerminal(
                                ownerKey,
                                local.clientChangeId,
                                "CONFLICT",
                                message,
                            )
                        }
                        SyncChangeResultStatus.REJECTED -> {
                            val message = result.message
                                ?: result.errorCode
                                ?: "云端拒绝该变更"
                            terminalErrors += "${local.entityType}: $message"
                            outboxDao.markTerminal(
                                ownerKey,
                                local.clientChangeId,
                                "REJECTED",
                                message,
                            )
                        }
                    }
                }
            }
            if (appliedIds.isNotEmpty()) outboxDao.markApplied(ownerKey, appliedIds)
            if (terminalFailure == null && terminalErrors.isNotEmpty()) {
                terminalFailure = terminalErrors.first().take(500)
            }
            if (missingIds.isNotEmpty()) {
                outboxDao.markRetry(
                    ownerKey = ownerKey,
                    changeIds = missingIds,
                    nextAttemptAt = System.currentTimeMillis() + RETRY_DELAY_MILLIS,
                    error = "服务端未返回对应的变更结果",
                )
            }

            state = state.copy(
                lastClientSequence = remote.lastClientSequence,
                lastServerRevision = remote.lastServerRevision,
                lastSyncAtMillis = remote.lastSyncAt
                    ?.let { value -> runCatching { Instant.parse(value).toEpochMilli() }.getOrNull() }
                    ?: System.currentTimeMillis(),
                lastError = when {
                    terminalFailure != null -> terminalFailure
                    missingIds.isNotEmpty() -> "部分变更等待重试"
                    else -> null
                },
            )
            syncStateDao.upsert(state)
            if (missingIds.isNotEmpty()) {
                error("服务端未完整确认本批变更，已安排重试")
            }
        }
        return state.toRemoteDto()
    }

    /**
     * 早期版本使用 "categoryUid:fileUid" 作为 CATEGORY_FILE.entityUid，
     * 但后端协议和 MySQL relation_uid 都要求 36 位 UUID。这里保持原序号和
     * clientChangeId 不变，仅根据 payload 中两个稳定 UUID 原地修复实体 ID。
     */
    private suspend fun repairLegacyCategoryFileEntityUids(ownerKey: String) {
        outboxDao.pendingCategoryFileChanges(ownerKey).forEach { change ->
            if (canonicalUuidOrNull(change.entityUid) != null) return@forEach

            val payload = runCatching {
                gson.fromJson(change.payloadJson, com.google.gson.JsonObject::class.java)
            }.getOrElse {
                error("旧虚拟分类同步记录无法解析，请重新创建该分类")
            }
            val categoryUid = payload.get("categoryUid")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
                ?.also(::requireUuid)
                ?: error("旧虚拟分类同步记录缺少 categoryUid")
            val fileUid = payload.get("fileUid")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
                ?.also(::requireUuid)
                ?: error("旧虚拟分类同步记录缺少 fileUid")
            val repairedUid = UUID.nameUUIDFromBytes(
                "CATEGORY_FILE:$categoryUid:$fileUid".toByteArray(StandardCharsets.UTF_8)
            ).toString()
            outboxDao.repairCategoryFileEntityUid(
                ownerKey = ownerKey,
                changeId = change.clientChangeId,
                entityUid = repairedUid,
            )
        }
    }

    private fun requireUuid(value: String) {
        if (canonicalUuidOrNull(value) == null) {
            error("旧虚拟分类同步记录包含无效 UUID")
        }
    }

    private fun canonicalUuidOrNull(value: String): UUID? =
        runCatching { UUID.fromString(value) }
            .getOrNull()
            ?.takeIf { parsed -> parsed.toString().equals(value, ignoreCase = true) }

    private fun SyncStateEntity.toRemoteDto() = DeviceSyncStateDto(
        deviceId = deviceId,
        generationId = generationId,
        baselineStatus = baselineStatus,
        expectedFileCount = expectedFileCount,
        receivedFileCount = receivedFileCount,
        lastClientSequence = lastClientSequence,
        lastServerRevision = lastServerRevision,
        lastSyncAt = lastSyncAtMillis?.let(Instant::ofEpochMilli)?.toString(),
    )

    private fun toBaselineItem(file: FileEntity): BaselineFileItemDto {
        val item = BaselineFileItemDto(
            fileUid = file.fileUid,
            localFileId = file.id,
            displayName = file.displayName.take(255),
            extension = file.displayName.substringAfterLast('.', "")
                .lowercase()
                .take(24)
                .ifBlank { null },
            mimeType = file.mimeType?.take(160),
            category = cloudCategory(file),
            sizeBytes = file.sizeBytes.coerceAtLeast(0),
            modifiedAtMillis = file.modifiedAtMillis,
            discoveredAtMillis = file.discoveredAtMillis,
            sourceType = sourceType(file),
            parentDisplayName = safeParentDisplayName(file.parentUri),
            favorite = file.isFavorite,
            processed = file.isProcessed,
            metadataHash = "",
            clientVersion = file.syncVersion.coerceAtLeast(1),
        )
        return item.copy(metadataHash = metadataHash(item))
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
            extension in setOf("java", "kt", "xml", "json", "sql", "yaml", "yml", "log", "html", "css", "js", "ts", "py") -> "CODE"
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

    /**
     * 只提取 URI 的最后一级展示名，不上传 URI 本身或多级相对路径。
     */
    private fun safeParentDisplayName(parentUri: String?): String? {
        val segment = parentUri
            ?.let { value -> runCatching { Uri.parse(value).lastPathSegment }.getOrNull() }
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')
            ?.trim()
            ?.take(120)
        return segment?.ifBlank { null }
    }

    private fun metadataHash(item: BaselineFileItemDto): String {
        val canonical = buildString {
            appendField(item.fileUid)
            appendField(item.localFileId)
            appendField(item.displayName)
            appendField(item.extension)
            appendField(item.mimeType)
            appendField(item.category)
            appendField(item.sizeBytes)
            appendField(item.modifiedAtMillis)
            appendField(item.discoveredAtMillis)
            appendField(item.sourceType)
            appendField(item.parentDisplayName)
            appendField(item.favorite)
            appendField(item.processed)
            appendField(item.clientVersion)
        }
        return sha256(canonical)
    }

    private fun digestIndex(files: List<BaselineFileItemDto>): String = sha256(
        buildString {
            files.sortedBy { it.fileUid }.forEach { file ->
                append(file.fileUid).append(':').append(file.metadataHash).append('\n')
            }
        }
    )

    private fun shouldRotateGeneration(
        localBaselineStatus: String,
        remoteBaselineStatus: String,
    ): Boolean = localBaselineStatus == "COMPLETED" && remoteBaselineStatus != "COMPLETED"

    private fun deterministicBatchId(
        generationId: String,
        files: List<BaselineFileItemDto>,
    ): String = UUID.nameUUIDFromBytes(
        "$generationId:${files.first().fileUid}:${files.last().fileUid}:${files.size}"
            .toByteArray(StandardCharsets.UTF_8)
    ).toString()

    private fun StringBuilder.appendField(value: Any?) {
        if (value == null) {
            append("-1:|")
        } else {
            val text = value.toString()
            append(text.length).append(':').append(text).append('|')
        }
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(StandardCharsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }

    private companion object {
        const val BATCH_SIZE = 100
        const val ACTIVITY_SNAPSHOT_LIMIT = 2_000
        const val MAX_INCREMENTAL_BATCHES_PER_RUN = 10
        const val RETRY_DELAY_MILLIS = 30_000L
    }
}

data class CloudIndexSyncStatus(
    val accountEnabled: Boolean,
    val baselineStatus: String = "NOT_STARTED",
    val expectedFileCount: Long = 0,
    val receivedFileCount: Long = 0,
    val pendingChangeCount: Int = 0,
    val lastSyncAtMillis: Long? = null,
    val lastError: String? = null,
) {
    val displayValue: String
        get() = when {
            !accountEnabled -> "建立会话后启用"
            lastError != null -> "需要重试"
            baselineStatus == "COMPLETED" && pendingChangeCount > 0 -> "待同步 $pendingChangeCount 项"
            baselineStatus == "COMPLETED" -> "已同步"
            baselineStatus == "UPLOADING" && expectedFileCount > 0 ->
                "$receivedFileCount/$expectedFileCount"
            else -> "等待首次同步"
        }
}
