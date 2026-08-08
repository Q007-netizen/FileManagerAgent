package com.example.filemanageragent.data.repository

import com.example.filemanageragent.data.remote.ActivityCandidateDto
import com.example.filemanageragent.data.remote.AgentChatRequest
import com.example.filemanageragent.data.remote.AgentChatResponseDto
import com.example.filemanageragent.data.remote.FileMateApiService
import com.example.filemanageragent.data.remote.PlanDecision
import com.example.filemanageragent.data.remote.PlanDecisionRequest
import com.example.filemanageragent.data.remote.PlanExecutionStartDto
import com.example.filemanageragent.data.remote.PlanExecutionStartRequest
import com.example.filemanageragent.data.remote.PlanResultRequest
import com.example.filemanageragent.data.remote.VirtualCategorySummaryDto
import com.example.filemanageragent.data.remote.apiResult
import com.example.filemanageragent.data.remote.apiUnitResult
import com.example.filemanageragent.domain.model.AgentTone
import com.example.filemanageragent.domain.model.FileActivity
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

interface AgentRepository {
    suspend fun chat(
        conversationId: String,
        content: String,
        deviceId: String,
        clientMessageId: String = UUID.randomUUID().toString(),
        selectedFileUids: List<String> = emptyList(),
        attachmentIds: List<String> = emptyList(),
        activityQueryPlanId: String? = null,
        activityCandidates: List<FileActivity> = emptyList(),
        virtualCategories: List<VirtualCategorySummaryDto> = emptyList(),
        deepSeekApiKey: String? = null,
        assistantTone: AgentTone = AgentTone.HUMOROUS,
        customToneInstruction: String? = null,
    ): Result<AgentChatResponseDto>

    suspend fun decidePlan(planId: String, decision: PlanDecision): Result<Unit>

    suspend fun startPlanExecution(
        planId: String,
        clientExecutionId: String,
    ): Result<PlanExecutionStartDto>

    suspend fun reportPlanResult(planId: String, result: PlanResultRequest): Result<Unit>
}

class BackendAgentRepository(
    private val api: FileMateApiService,
) : AgentRepository {
    override suspend fun chat(
        conversationId: String,
        content: String,
        deviceId: String,
        clientMessageId: String,
        selectedFileUids: List<String>,
        attachmentIds: List<String>,
        activityQueryPlanId: String?,
        activityCandidates: List<FileActivity>,
        virtualCategories: List<VirtualCategorySummaryDto>,
        deepSeekApiKey: String?,
        assistantTone: AgentTone,
        customToneInstruction: String?,
    ): Result<AgentChatResponseDto> = apiResult {
        api.chatWithAgent(
            conversationId = conversationId,
            deepSeekApiKey = deepSeekApiKey?.takeIf(String::isNotBlank),
            request = AgentChatRequest(
                clientMessageId = clientMessageId,
                question = content.trim(),
                deviceId = deviceId,
                selectedFileUids = selectedFileUids.distinct().take(MAX_CANDIDATE_FILES),
                attachmentIds = attachmentIds.distinct().take(MAX_ATTACHMENTS),
                clientRequestId = clientMessageId,
                locale = Locale.getDefault().toLanguageTag().ifBlank { "zh-CN" },
                timezone = ZoneId.systemDefault().id,
                clientNow = Instant.now().toString(),
                activityQueryPlanId = activityQueryPlanId?.trim()?.takeIf(String::isNotEmpty),
                activityCandidates = activityCandidates
                    .distinctBy(FileActivity::id)
                    .take(MAX_CANDIDATE_FILES)
                    .map { it.toActivityCandidateDto() },
                virtualCategories = virtualCategories.take(MAX_VIRTUAL_CATEGORIES),
                assistantTone = assistantTone,
                customToneInstruction = customToneInstruction
                    ?.trim()
                    ?.take(AgentTone.MAX_CUSTOM_INSTRUCTION_LENGTH)
                    ?.takeIf(String::isNotEmpty),
            ),
        )
    }

    override suspend fun decidePlan(planId: String, decision: PlanDecision): Result<Unit> =
        apiUnitResult {
            api.decideAgentPlan(
                planId,
                PlanDecisionRequest(decision = decision, decidedAt = Instant.now().toString()),
            )
        }

    override suspend fun startPlanExecution(
        planId: String,
        clientExecutionId: String,
    ): Result<PlanExecutionStartDto> = apiResult {
        api.startAgentPlanExecution(
            planId = planId,
            request = PlanExecutionStartRequest(clientExecutionId),
        )
    }

    override suspend fun reportPlanResult(
        planId: String,
        result: PlanResultRequest,
    ): Result<Unit> = apiUnitResult { api.reportAgentPlanResult(planId, result) }

    private fun FileActivity.toActivityCandidateDto() = ActivityCandidateDto(
        activityId = id,
        action = action,
        fileName = fileName,
        detail = detail,
        occurredAtMillis = occurredAtMillis,
        localFileId = fileId,
        source = activitySource(),
    )

    private fun FileActivity.activitySource(): String {
        val searchable = "$fileUri $detail".lowercase()
        return when {
            "com.tencent.mobileqq" in searchable ||
                "qqfile_recv" in searchable ||
                "来自qq" in searchable -> "QQ"
            "/download" in searchable || "下载收件箱" in searchable -> "DOWNLOADS"
            "/documents" in searchable -> "DOCUMENTS"
            "agent" in searchable -> "AGENT"
            "手动操作" in searchable || action in MANUAL_ACTIONS -> "MANUAL"
            action == "新增" -> "SCAN"
            else -> "FILEMATE"
        }
    }

    private companion object {
        const val MAX_CANDIDATE_FILES = 30
        const val MAX_ATTACHMENTS = 5
        const val MAX_VIRTUAL_CATEGORIES = 100
        val MANUAL_ACTIONS = setOf(
            "收藏",
            "取消收藏",
            "重命名",
            "移动",
            "移入回收站",
            "恢复",
            "永久删除",
        )
    }
}
