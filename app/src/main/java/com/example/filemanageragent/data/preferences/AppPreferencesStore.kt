package com.example.filemanageragent.data.preferences

import android.content.Context
import com.example.filemanageragent.data.repository.CustomCategoryRepository
import com.example.filemanageragent.domain.model.AgentTone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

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
    val agentTone: AgentTone = AgentTone.HUMOROUS,
    val customAgentToneInstruction: String = "",
    val customFileCategories: List<CustomFileCategory> = emptyList(),
)

class AppPreferencesStore(
    context: Context,
    private val categoryRepository: CustomCategoryRepository,
) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val mutableState = MutableStateFlow(readPreferences())
    private val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val state: StateFlow<AppPreferences> = combine(
        mutableState,
        categoryRepository.categories,
    ) { appPreferences, categories ->
        appPreferences.copy(customFileCategories = categories)
    }.stateIn(storeScope, SharingStarted.Eagerly, mutableState.value)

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

    fun setAgentTone(
        value: AgentTone,
        customInstruction: String,
    ) {
        val normalizedInstruction = customInstruction
            .trim()
            .take(AgentTone.MAX_CUSTOM_INSTRUCTION_LENGTH)
        preferences.edit()
            .putString(KEY_AGENT_TONE, value.name)
            .putString(KEY_CUSTOM_AGENT_TONE, normalizedInstruction)
            .apply()
        mutableState.value = mutableState.value.copy(
            agentTone = value,
            customAgentToneInstruction = normalizedInstruction,
        )
    }

    suspend fun addCustomFileCategory(
        name: String,
    ): Result<CustomFileCategory> = categoryRepository.add(name)

    suspend fun removeCustomFileCategory(
        categoryId: String,
    ): Result<CustomFileCategory> = categoryRepository.remove(categoryId)

    suspend fun setFilesInCustomCategory(
        categoryId: String,
        fileIds: Collection<Long>,
        assigned: Boolean,
    ): Result<Unit> = categoryRepository.setFiles(categoryId, fileIds, assigned)

    /**
     * 在一次状态写入中完成“查找或创建分类 + 批量更新成员”。
     * Agent 重试时会复用同名分类，Set 也保证文件成员不会重复。
     */
    suspend fun createOrAssignCustomCategory(
        categoryId: String?,
        categoryName: String?,
        fileIds: Collection<Long>,
        assigned: Boolean,
        createIfMissing: Boolean,
    ): Result<CustomFileCategory> = categoryRepository.createOrAssign(
        categoryId = categoryId,
        categoryName = categoryName,
        fileIds = fileIds,
        assigned = assigned,
        createIfMissing = createIfMissing,
    )

    suspend fun currentCustomFileCategories(): List<CustomFileCategory> =
        categoryRepository.currentCategories()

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
        agentTone = enumValueOrDefault(
            preferences.getString(KEY_AGENT_TONE, null),
            AgentTone.HUMOROUS,
        ),
        customAgentToneInstruction = preferences
            .getString(KEY_CUSTOM_AGENT_TONE, "")
            .orEmpty()
            .trim()
            .take(AgentTone.MAX_CUSTOM_INSTRUCTION_LENGTH),
        customFileCategories = emptyList(),
    )

    private inline fun <reified T : Enum<T>> enumValueOrDefault(value: String?, fallback: T): T =
        value?.let { stored -> enumValues<T>().firstOrNull { it.name == stored } } ?: fallback

    private companion object {
        const val PREFERENCES_NAME = "file_manager_preferences"
        const val KEY_FILE_SORT_ORDER = "file_sort_order"
        const val KEY_FONT_SCALE = "font_scale"
        const val KEY_TRASH_RETENTION_PERIOD = "trash_retention_period"
        const val KEY_AGENT_TONE = "agent_tone"
        const val KEY_CUSTOM_AGENT_TONE = "custom_agent_tone"
    }
}
