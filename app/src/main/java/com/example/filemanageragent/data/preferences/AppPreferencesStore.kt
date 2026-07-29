package com.example.filemanageragent.data.preferences

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val TRASH_MILLIS_PER_DAY = 24L * 60L * 60L * 1_000L

enum class FileSortOrder(val label: String) {
    MODIFIED_DESC("最近修改"),
    NAME_ASC("文件名称"),
    SIZE_DESC("文件大小"),
}

enum class AppFontScale(val label: String, val multiplier: Float) {
    STANDARD("标准字体", 1f),
    LARGE("大字体", 1.15f),
}

enum class TrashRetentionPeriod(
    val label: String,
    val days: Int?,
    val description: String,
) {
    DAYS_7("7 天", 7, "适合经常清理的用户"),
    DAYS_15("15 天", 15, "兼顾空间与恢复时间"),
    DAYS_30("30 天", 30, "默认保留周期"),
    DAYS_60("60 天", 60, "保留更长的恢复窗口"),
    DAYS_90("90 天", 90, "适合存储空间充足的设备"),
    PERMANENT("永久保留", null, "仅在手动清理时删除");

    val isPermanent: Boolean get() = days == null

    fun expiresAt(trashedAtMillis: Long): Long {
        val retentionDays = days ?: return Long.MAX_VALUE
        val duration = retentionDays.toLong() * TRASH_MILLIS_PER_DAY
        return if (trashedAtMillis > Long.MAX_VALUE - duration) Long.MAX_VALUE else trashedAtMillis + duration
    }
}

data class AppPreferences(
    val fileSortOrder: FileSortOrder = FileSortOrder.MODIFIED_DESC,
    val fontScale: AppFontScale = AppFontScale.STANDARD,
    val trashRetentionPeriod: TrashRetentionPeriod = TrashRetentionPeriod.DAYS_30,
    val customFileCategories: List<CustomFileCategory> = emptyList(),
)

class AppPreferencesStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val mutableState = MutableStateFlow(readPreferences())

    val state: StateFlow<AppPreferences> = mutableState.asStateFlow()

    fun setFileSortOrder(value: FileSortOrder) {
        preferences.edit().putString(KEY_FILE_SORT_ORDER, value.name).apply()
        mutableState.value = mutableState.value.copy(fileSortOrder = value)
    }

    fun setFontScale(value: AppFontScale) {
        preferences.edit().putString(KEY_FONT_SCALE, value.name).apply()
        mutableState.value = mutableState.value.copy(fontScale = value)
    }

    fun setTrashRetentionPeriod(value: TrashRetentionPeriod) {
        preferences.edit().putString(KEY_TRASH_RETENTION_PERIOD, value.name).apply()
        mutableState.value = mutableState.value.copy(trashRetentionPeriod = value)
    }

    fun addCustomFileCategory(
        name: String,
    ): Result<CustomFileCategory> = runCatching {
        val normalizedName = name.trim()
        require(normalizedName.isNotBlank()) { "请输入分类名称" }
        require(normalizedName.length <= 20) { "分类名称不能超过 20 个字符" }
        val current = mutableState.value.customFileCategories
        require(current.none { it.name.equals(normalizedName, ignoreCase = true) }) { "已存在同名分类" }

        val category = CustomFileCategory(
            id = UUID.randomUUID().toString(),
            name = normalizedName,
        )
        updateCustomFileCategories(current + category)
        category
    }

    fun removeCustomFileCategory(categoryId: String) {
        updateCustomFileCategories(
            mutableState.value.customFileCategories.filterNot { it.id == categoryId },
        )
    }

    fun setFilesInCustomCategory(
        categoryId: String,
        fileIds: Collection<Long>,
        assigned: Boolean,
    ): Result<Unit> = runCatching {
        require(fileIds.isNotEmpty()) { "没有选择文件" }
        val current = mutableState.value.customFileCategories
        require(current.any { it.id == categoryId }) { "分类不存在" }
        updateCustomFileCategories(
            current.map { category ->
                if (category.id != categoryId) {
                    category
                } else {
                    category.copy(
                        fileIds = if (assigned) {
                            category.fileIds + fileIds
                        } else {
                            category.fileIds - fileIds.toSet()
                        },
                    )
                }
            },
        )
    }

    /**
     * 在一次状态写入中完成“查找或创建分类 + 批量更新成员”。
     * Agent 重试时会复用同名分类，Set 也保证文件成员不会重复。
     */
    @Synchronized
    fun createOrAssignCustomCategory(
        categoryId: String?,
        categoryName: String?,
        fileIds: Collection<Long>,
        assigned: Boolean,
        createIfMissing: Boolean,
    ): Result<CustomFileCategory> = runCatching {
        require(fileIds.isNotEmpty()) { "没有选择文件" }
        val normalizedId = categoryId?.trim()?.takeIf(String::isNotEmpty)
        val normalizedName = categoryName?.trim()?.takeIf(String::isNotEmpty)
        require(normalizedName == null || normalizedName.length <= 20) {
            "分类名称不能超过 20 个字符"
        }

        val current = mutableState.value.customFileCategories
        val categoryById = normalizedId?.let { id ->
            current.firstOrNull { it.id == id }
        }
        if (normalizedId != null) {
            require(categoryById != null) { "分类不存在" }
            require(
                normalizedName == null ||
                    categoryById.name.equals(normalizedName, ignoreCase = true)
            ) { "分类 ID 与分类名称不一致" }
        }
        var category = categoryById
            ?: normalizedName?.let { name ->
                current.firstOrNull { it.name.equals(name, ignoreCase = true) }
            }
        if (category == null) {
            require(assigned && createIfMissing && normalizedName != null) {
                "分类不存在"
            }
            category = CustomFileCategory(
                id = UUID.randomUUID().toString(),
                name = normalizedName,
            )
        }

        val updatedCategory = category.copy(
            fileIds = if (assigned) {
                category.fileIds + fileIds
            } else {
                category.fileIds - fileIds.toSet()
            },
        )
        updateCustomFileCategories(
            current
                .filterNot { it.id == updatedCategory.id }
                .plus(updatedCategory),
        )
        updatedCategory
    }

    private fun readPreferences(): AppPreferences = AppPreferences(
        fileSortOrder = enumValueOrDefault(
            preferences.getString(KEY_FILE_SORT_ORDER, null),
            FileSortOrder.MODIFIED_DESC,
        ),
        fontScale = enumValueOrDefault(
            preferences.getString(KEY_FONT_SCALE, null),
            AppFontScale.STANDARD,
        ),
        trashRetentionPeriod = enumValueOrDefault(
            preferences.getString(KEY_TRASH_RETENTION_PERIOD, null),
            TrashRetentionPeriod.DAYS_30,
        ),
        customFileCategories = readCustomFileCategories(),
    )

    private fun updateCustomFileCategories(categories: List<CustomFileCategory>) {
        val json = JSONArray().apply {
            categories.forEach { category ->
                put(
                    JSONObject()
                        .put("id", category.id)
                        .put("name", category.name)
                        .put("fileIds", JSONArray(category.fileIds.toList())),
                )
            }
        }
        preferences.edit().putString(KEY_CUSTOM_FILE_CATEGORIES, json.toString()).apply()
        mutableState.value = mutableState.value.copy(customFileCategories = categories)
    }

    private fun readCustomFileCategories(): List<CustomFileCategory> = runCatching {
        val json = JSONArray(preferences.getString(KEY_CUSTOM_FILE_CATEGORIES, "[]") ?: "[]")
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
                            val fileId = storedIds.optLong(fileIndex, -1L)
                            if (fileId > 0L) add(fileId)
                        }
                    }
                }
                add(
                    CustomFileCategory(
                        id = id,
                        name = name,
                        fileIds = fileIds,
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    private inline fun <reified T : Enum<T>> enumValueOrDefault(value: String?, fallback: T): T =
        value?.let { stored -> enumValues<T>().firstOrNull { it.name == stored } } ?: fallback

    private companion object {
        const val PREFERENCES_NAME = "file_manager_preferences"
        const val KEY_FILE_SORT_ORDER = "file_sort_order"
        const val KEY_FONT_SCALE = "font_scale"
        const val KEY_TRASH_RETENTION_PERIOD = "trash_retention_period"
        const val KEY_CUSTOM_FILE_CATEGORIES = "custom_file_categories"
    }
}
