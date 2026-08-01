package com.example.filemanageragent.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.filemanageragent.data.local.FileManagerDatabase
import com.example.filemanageragent.data.local.dao.CustomCategoryDao
import com.example.filemanageragent.data.local.dao.FileDao
import com.example.filemanageragent.data.local.entity.CustomCategoryEntity
import com.example.filemanageragent.data.local.entity.CustomCategoryFileEntity
import com.example.filemanageragent.data.preferences.CustomFileCategory
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray

/**
 * Room 中虚拟分类的唯一写入口。
 *
 * 分类数据、成员关系和云同步 Outbox 共用一个数据库事务，避免应用退出或异常时只完成一半。
 */
class CustomCategoryRepository(
    context: Context,
    private val database: FileManagerDatabase,
    private val categoryDao: CustomCategoryDao,
    private val fileDao: FileDao,
    private val outboxWriter: CloudSyncOutboxWriter,
) {
    private val appContext = context.applicationContext
    private val legacyPreferences = appContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )
    private val migrationMutex = Mutex()
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val categories: StateFlow<List<CustomFileCategory>> = combine(
        categoryDao.observeCategories(),
        categoryDao.observePresentMembers(),
    ) { categories, members ->
        val fileIdsByCategory = members
            .groupBy({ it.categoryUid }, { it.fileId })
            .mapValues { (_, ids) -> ids.toSet() }
        categories.map { category ->
            CustomFileCategory(
                id = category.categoryUid,
                name = category.name,
                fileIds = fileIdsByCategory[category.categoryUid].orEmpty(),
            )
        }
    }.stateIn(repositoryScope, SharingStarted.Eagerly, emptyList())

    init {
        // 应用启动即执行一次旧数据导入，用户无需先进行分类操作。
        repositoryScope.launch { ensureLegacyMigrated() }
    }

    suspend fun currentCategories(): List<CustomFileCategory> {
        ensureLegacyMigrated()
        return categoryDao.findAll().map { it.toModel() }
    }

    suspend fun add(name: String): Result<CustomFileCategory> = runCatching {
        ensureLegacyMigrated()
        val normalizedName = name.trim()
        require(normalizedName.isNotBlank()) { "请输入分类名称" }
        require(normalizedName.length <= 20) { "分类名称不能超过 20 个字符" }

        val now = System.currentTimeMillis()
        val category = CustomFileCategory(
            id = UUID.randomUUID().toString(),
            name = normalizedName,
        )
        database.withTransaction {
            require(categoryDao.findByName(normalizedName) == null) { "已存在同名分类" }
            categoryDao.upsertCategory(category.toEntity(now))
            outboxWriter.enqueueCategoryUpsert(category)
        }
        category
    }

    suspend fun remove(categoryId: String): Result<CustomFileCategory> = runCatching {
        ensureLegacyMigrated()
        database.withTransaction {
            val entity = categoryDao.findById(categoryId) ?: error("分类不存在或已被删除")
            val category = entity.toModel(categoryDao.findLocalFileIds(categoryId))
            // 先写入删除变更，再由外层 Room 事务删除分类和级联成员关系。
            outboxWriter.enqueueCategoryDelete(category)
            categoryDao.deleteCategory(categoryId)
            category
        }
    }

    suspend fun setFiles(
        categoryId: String,
        fileIds: Collection<Long>,
        assigned: Boolean,
    ): Result<Unit> = runCatching {
        ensureLegacyMigrated()
        require(fileIds.isNotEmpty()) { "没有选择文件" }
        database.withTransaction {
            require(categoryDao.findById(categoryId) != null) { "分类不存在" }
            val files = fileDao.findAnyByIds(fileIds.distinct())
            require(files.size == fileIds.distinct().size) { "部分文件不存在" }
            val now = System.currentTimeMillis()
            val fileUids = files.map { it.fileUid }
            if (assigned) {
                categoryDao.insertMembers(
                    fileUids.map { fileUid ->
                        CustomCategoryFileEntity(
                            categoryUid = categoryId,
                            fileUid = fileUid,
                            assignedAtMillis = now,
                            syncVersion = now,
                        )
                    }
                )
            } else {
                categoryDao.deleteMembers(categoryId, fileUids)
            }
            outboxWriter.enqueueCategoryMembership(categoryId, files.map { it.id }, assigned)
        }
    }

    /**
     * Agent 的“查找或创建分类 + 批量分配”必须是一次事务，重试时复用同名分类。
     */
    suspend fun createOrAssign(
        categoryId: String?,
        categoryName: String?,
        fileIds: Collection<Long>,
        assigned: Boolean,
        createIfMissing: Boolean,
    ): Result<CustomFileCategory> = runCatching {
        ensureLegacyMigrated()
        require(fileIds.isNotEmpty()) { "没有选择文件" }
        val normalizedId = categoryId?.trim()?.takeIf(String::isNotEmpty)
        val normalizedName = categoryName?.trim()?.takeIf(String::isNotEmpty)
        require(normalizedName == null || normalizedName.length <= 20) {
            "分类名称不能超过 20 个字符"
        }

        database.withTransaction {
            val byId = normalizedId?.let { categoryDao.findById(it) }
            if (normalizedId != null) {
                require(byId != null) { "分类不存在" }
                require(
                    normalizedName == null || byId.name.equals(normalizedName, ignoreCase = true)
                ) { "分类 ID 与分类名称不一致" }
            }
            var entity = byId ?: normalizedName?.let { categoryDao.findByName(it) }
            val created = entity == null
            if (entity == null) {
                require(assigned && createIfMissing && normalizedName != null) { "分类不存在" }
                val now = System.currentTimeMillis()
                entity = CustomCategoryEntity(
                    categoryUid = UUID.randomUUID().toString(),
                    name = normalizedName,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    syncVersion = now,
                )
                categoryDao.upsertCategory(entity)
            }

            val files = fileDao.findAnyByIds(fileIds.distinct())
            require(files.size == fileIds.distinct().size) { "部分文件不存在" }
            val now = System.currentTimeMillis()
            if (assigned) {
                categoryDao.insertMembers(
                    files.map { file ->
                        CustomCategoryFileEntity(
                            categoryUid = entity.categoryUid,
                            fileUid = file.fileUid,
                            assignedAtMillis = now,
                            syncVersion = now,
                        )
                    }
                )
            } else {
                categoryDao.deleteMembers(entity.categoryUid, files.map { it.fileUid })
            }

            val updated = entity.toModel(categoryDao.findLocalFileIds(entity.categoryUid))
            if (created) {
                outboxWriter.enqueueCategoryUpsert(updated)
            } else {
                outboxWriter.enqueueCategoryMembership(
                    categoryId = entity.categoryUid,
                    fileIds = files.map { it.id },
                    assigned = assigned,
                )
            }
            updated
        }
    }

    /**
     * 首次升级后将旧 SharedPreferences JSON 导入 Room。
     *
     * 导入使用 upsert/ignore，因此即使进程在写迁移标记前退出，下一次执行仍然安全。
     */
    suspend fun ensureLegacyMigrated() {
        if (legacyPreferences.getBoolean(KEY_ROOM_MIGRATION_COMPLETED, false)) return
        migrationMutex.withLock {
            if (legacyPreferences.getBoolean(KEY_ROOM_MIGRATION_COMPLETED, false)) return@withLock
            val legacyCategories = readLegacyCategories()
            database.withTransaction {
                val now = System.currentTimeMillis()
                legacyCategories.forEachIndexed { index, legacy ->
                    categoryDao.upsertCategory(
                        CustomCategoryEntity(
                            categoryUid = legacy.id,
                            name = legacy.name,
                            createdAtMillis = now + index,
                            updatedAtMillis = now,
                            syncVersion = now,
                        )
                    )
                    val files = fileDao.findAnyByIds(legacy.fileIds.toList())
                    categoryDao.insertMembers(
                        files.map { file ->
                            CustomCategoryFileEntity(
                                categoryUid = legacy.id,
                                fileUid = file.fileUid,
                                assignedAtMillis = now,
                                syncVersion = now,
                            )
                        }
                    )
                }
            }
            legacyPreferences.edit()
                .remove(KEY_CUSTOM_FILE_CATEGORIES)
                .putBoolean(KEY_ROOM_MIGRATION_COMPLETED, true)
                .apply()
        }
    }

    private suspend fun CustomCategoryEntity.toModel(): CustomFileCategory =
        toModel(categoryDao.findLocalFileIds(categoryUid))

    private fun CustomCategoryEntity.toModel(fileIds: Collection<Long>) = CustomFileCategory(
        id = categoryUid,
        name = name,
        fileIds = fileIds.toSet(),
    )

    private fun CustomFileCategory.toEntity(now: Long) = CustomCategoryEntity(
        categoryUid = id,
        name = name,
        createdAtMillis = now,
        updatedAtMillis = now,
        syncVersion = now,
    )

    private fun readLegacyCategories(): List<CustomFileCategory> = runCatching {
        val json = JSONArray(
            legacyPreferences.getString(KEY_CUSTOM_FILE_CATEGORIES, "[]") ?: "[]"
        )
        buildList {
            for (index in 0 until json.length()) {
                val item = json.optJSONObject(index) ?: continue
                val id = item.optString("id")
                val name = item.optString("name")
                if (id.isBlank() || name.isBlank()) continue
                val storedIds = item.optJSONArray("fileIds")
                val fileIds = buildSet {
                    if (storedIds != null) {
                        for (fileIndex in 0 until storedIds.length()) {
                            storedIds.optLong(fileIndex, -1L)
                                .takeIf { it > 0L }
                                ?.let(::add)
                        }
                    }
                }
                add(CustomFileCategory(id = id, name = name, fileIds = fileIds))
            }
        }
    }.getOrDefault(emptyList())

    private companion object {
        const val PREFERENCES_NAME = "file_manager_preferences"
        const val KEY_CUSTOM_FILE_CATEGORIES = "custom_file_categories"
        const val KEY_ROOM_MIGRATION_COMPLETED = "custom_categories_room_migration_v1"
    }
}
