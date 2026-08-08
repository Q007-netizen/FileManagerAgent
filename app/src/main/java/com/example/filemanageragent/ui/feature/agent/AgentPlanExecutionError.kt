package com.example.filemanageragent.ui.feature.agent

import android.system.ErrnoException
import android.system.OsConstants
import com.example.filemanageragent.data.remote.AgentAction
import java.io.FileNotFoundException
import java.util.Locale

/**
 * Agent 文件操作对外使用的稳定错误码。
 *
 * 文件提供方、SAF、Shizuku 和本地文件系统可能抛出完全不同的异常。这里统一转换，
 * 避免把 IllegalStateException 等实现细节保存到会话或发送给后端。
 */
internal enum class AgentPlanErrorCode {
    FILE_NOT_FOUND,
    FILE_VERSION_CHANGED,
    NAME_CONFLICT,
    INVALID_FILE_NAME,
    PERMISSION_DENIED,
    STORAGE_FULL,
    FILE_BUSY,
    UNSUPPORTED_PROVIDER,
    CATEGORY_NOT_FOUND,
    USER_CANCELLED,
    INVALID_PLAN,
    OPERATION_FAILED,
}

internal data class AgentPlanExecutionError(
    val code: AgentPlanErrorCode,
    val userMessage: String,
)

/**
 * 将底层异常归一化为稳定业务错误。
 *
 * 优先使用异常类型和 errno；只有文件提供方未暴露结构化原因时，才使用已经过
 * 归一化的错误文本做兜底判断。返回给用户的文案为固定文本，不透传可能含路径的异常消息。
 */
internal fun Throwable.toAgentPlanExecutionError(
    action: AgentAction,
): AgentPlanExecutionError {
    val causes = causeChain()
    val errno = causes.filterIsInstance<ErrnoException>().firstOrNull()?.errno
    when (errno) {
        OsConstants.ENOENT -> return executionError(
            AgentPlanErrorCode.FILE_NOT_FOUND,
            "文件已经不存在，请重新查询后再操作",
        )
        OsConstants.EEXIST -> return executionError(
            AgentPlanErrorCode.NAME_CONFLICT,
            "当前目录已经存在同名文件，请更换名称",
        )
        OsConstants.EACCES, OsConstants.EPERM -> return executionError(
            AgentPlanErrorCode.PERMISSION_DENIED,
            "没有修改该文件的权限，请重新授权后再试",
        )
        OsConstants.ENOSPC -> return executionError(
            AgentPlanErrorCode.STORAGE_FULL,
            "存储空间不足，无法完成操作",
        )
        OsConstants.EBUSY -> return executionError(
            AgentPlanErrorCode.FILE_BUSY,
            "文件正在被其他应用占用，请稍后重试",
        )
    }

    if (causes.any { it is FileNotFoundException }) {
        return executionError(
            AgentPlanErrorCode.FILE_NOT_FOUND,
            "文件已经不存在，请重新查询后再操作",
        )
    }
    if (causes.any { it is SecurityException }) {
        return executionError(
            AgentPlanErrorCode.PERMISSION_DENIED,
            "没有修改该文件的权限，请重新授权后再试",
        )
    }

    val detail = causes
        .mapNotNull(Throwable::message)
        .joinToString(separator = " ")
        .lowercase(Locale.ROOT)
    return when {
        detail.containsAny("文件不存在", "找不到文件", "no such file", "enoent") ->
            executionError(
                AgentPlanErrorCode.FILE_NOT_FOUND,
                "文件已经不存在，请重新查询后再操作",
            )
        detail.containsAny("同名", "已存在", "already exists", "eexist") ->
            executionError(
                AgentPlanErrorCode.NAME_CONFLICT,
                "当前目录已经存在同名文件，请更换名称",
            )
        detail.containsAny("空间不足", "存储空间不足", "no space left", "enospc") ->
            executionError(
                AgentPlanErrorCode.STORAGE_FULL,
                "存储空间不足，无法完成操作",
            )
        detail.containsAny("权限", "未授权", "permission denied", "eacces", "eperm") ->
            executionError(
                AgentPlanErrorCode.PERMISSION_DENIED,
                "没有修改该文件的权限，请重新授权后再试",
            )
        detail.containsAny("正在使用", "被占用", "resource busy", "ebusy") ->
            executionError(
                AgentPlanErrorCode.FILE_BUSY,
                "文件正在被其他应用占用，请稍后重试",
            )
        detail.containsAny("不支持重命名", "不支持移动", "provider 不支持", "unsupported") ->
            executionError(
                AgentPlanErrorCode.UNSUPPORTED_PROVIDER,
                "当前文件来源不支持此操作",
            )
        detail.containsAny("新文件名不能为空", "文件名不能为空", "路径分隔符", "非法文件名") ->
            executionError(
                AgentPlanErrorCode.INVALID_FILE_NAME,
                "文件名不合法，请修改名称后重试",
            )
        detail.containsAny("分类不存在", "找不到分类") ->
            executionError(
                AgentPlanErrorCode.CATEGORY_NOT_FOUND,
                "目标分类已经不存在，请重新选择分类",
            )
        detail.containsAny("取消选择目标目录", "尚未选择目标目录", "user cancelled") ->
            executionError(
                AgentPlanErrorCode.USER_CANCELLED,
                "已取消选择目标目录，文件没有发生变化",
            )
        detail.containsAny("操作计划缺少", "必须通过批量执行入口") ->
            executionError(
                AgentPlanErrorCode.INVALID_PLAN,
                "操作计划信息不完整，请重新发起请求",
            )
        else -> executionError(
            AgentPlanErrorCode.OPERATION_FAILED,
            action.defaultFailureMessage(),
        )
    }
}

private fun Throwable.causeChain(): List<Throwable> {
    val chain = mutableListOf<Throwable>()
    var current: Throwable? = this
    while (current != null && current !in chain && chain.size < MAX_CAUSE_DEPTH) {
        chain += current
        current = current.cause
    }
    return chain
}

private fun String.containsAny(vararg values: String): Boolean =
    values.any(::contains)

private fun executionError(
    code: AgentPlanErrorCode,
    message: String,
): AgentPlanExecutionError = AgentPlanExecutionError(code, message)

private fun AgentAction.defaultFailureMessage(): String = when (this) {
    AgentAction.RENAME -> "文件重命名失败，请检查文件状态后重试"
    AgentAction.MOVE -> "文件移动失败，请检查目录权限后重试"
    AgentAction.MOVE_TO_TRASH -> "文件无法移入回收站，请检查存储空间和文件权限"
    AgentAction.TOGGLE_FAVORITE -> "收藏状态更新失败，请稍后重试"
    AgentAction.ADD_TO_VIRTUAL_CATEGORY,
    AgentAction.REMOVE_FROM_VIRTUAL_CATEGORY -> "虚拟分类更新失败，请稍后重试"
    AgentAction.CREATE_VIRTUAL_CATEGORY -> "虚拟分类创建失败，请检查名称后重试"
    AgentAction.SEARCH,
    AgentAction.CLEANUP_SUGGESTION,
    AgentAction.ANSWER_ONLY -> "操作执行失败，请稍后重试"
}

private const val MAX_CAUSE_DEPTH = 8
