package com.example.filemanageragent.data.repository

import com.example.filemanageragent.data.remote.AgentPlanDto
import com.example.filemanageragent.data.remote.ActivityCandidateDto
import com.example.filemanageragent.data.remote.ActivityQueryPlanDto
import com.example.filemanageragent.data.remote.AgentResponseDto
import com.example.filemanageragent.data.remote.AgentResponseMode
import com.example.filemanageragent.data.remote.AgentStreamEvent
import com.example.filemanageragent.data.remote.CandidateFileDto
import com.example.filemanageragent.data.remote.FileMateApiService
import com.example.filemanageragent.data.remote.FileQueryPlanDto
import com.example.filemanageragent.data.remote.FileQueryPlanRequest
import com.example.filemanageragent.data.remote.PlanDecision
import com.example.filemanageragent.data.remote.PlanDecisionRequest
import com.example.filemanageragent.data.remote.PlanExecutionStartDto
import com.example.filemanageragent.data.remote.PlanExecutionStartRequest
import com.example.filemanageragent.data.remote.PlanResultRequest
import com.example.filemanageragent.data.remote.SendMessageRequest
import com.example.filemanageragent.data.remote.UsageDto
import com.example.filemanageragent.data.remote.MessageDto
import com.example.filemanageragent.data.remote.ApiException
import com.example.filemanageragent.data.remote.apiResult
import com.example.filemanageragent.data.remote.apiUnitResult
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.domain.model.FileActivity
import com.example.filemanageragent.domain.model.AgentTone
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources

interface AgentRepository {
    suspend fun sendMessage(
        conversationId: String,
        content: String,
        candidates: List<IndexedFile> = emptyList(),
        activityCandidates: List<FileActivity> = emptyList(),
        attachmentIds: List<String> = emptyList(),
        deepSeekApiKey: String? = null,
        responseMode: AgentResponseMode = AgentResponseMode.ANSWER_AND_PLAN,
        queryPlanId: String? = null,
        activityQueryPlanId: String? = null,
        assistantTone: AgentTone = AgentTone.HUMOROUS,
        customToneInstruction: String? = null,
    ): Result<AgentResponseDto>

    suspend fun createFileQueryPlan(
        request: FileQueryPlanRequest,
        deepSeekApiKey: String? = null,
    ): Result<FileQueryPlanDto>

    suspend fun createActivityQueryPlan(
        request: FileQueryPlanRequest,
        deepSeekApiKey: String? = null,
    ): Result<ActivityQueryPlanDto>

    fun streamMessage(
        conversationId: String,
        content: String,
        candidates: List<IndexedFile> = emptyList(),
        activityCandidates: List<FileActivity> = emptyList(),
        attachmentIds: List<String> = emptyList(),
        deepSeekApiKey: String? = null,
        responseMode: AgentResponseMode = AgentResponseMode.ANSWER_AND_PLAN,
        queryPlanId: String? = null,
        activityQueryPlanId: String? = null,
        assistantTone: AgentTone = AgentTone.HUMOROUS,
        customToneInstruction: String? = null,
    ): Flow<AgentStreamEvent>

    suspend fun decidePlan(planId: String, decision: PlanDecision): Result<Unit>
    suspend fun startPlanExecution(
        planId: String,
        clientExecutionId: String,
    ): Result<PlanExecutionStartDto>
    suspend fun reportPlanResult(planId: String, result: PlanResultRequest): Result<Unit>
}

class BackendAgentRepository(
    private val api: FileMateApiService,
    private val client: OkHttpClient,
    private val gson: Gson,
    private val baseUrl: String,
) : AgentRepository {
    override suspend fun sendMessage(
        conversationId: String,
        content: String,
        candidates: List<IndexedFile>,
        activityCandidates: List<FileActivity>,
        attachmentIds: List<String>,
        deepSeekApiKey: String?,
        responseMode: AgentResponseMode,
        queryPlanId: String?,
        activityQueryPlanId: String?,
        assistantTone: AgentTone,
        customToneInstruction: String?,
    ): Result<AgentResponseDto> = apiResult {
        api.sendAgentMessage(
            conversationId = conversationId,
            deepSeekApiKey = deepSeekApiKey?.takeIf { it.isNotBlank() },
            request = createRequest(
                content,
                candidates,
                activityCandidates,
                attachmentIds,
                responseMode,
                queryPlanId,
                activityQueryPlanId,
                assistantTone,
                customToneInstruction,
            ),
        )
    }

    override suspend fun createFileQueryPlan(
        request: FileQueryPlanRequest,
        deepSeekApiKey: String?,
    ): Result<FileQueryPlanDto> = apiResult {
        api.createFileQueryPlan(
            deepSeekApiKey = deepSeekApiKey?.takeIf { it.isNotBlank() },
            request = request,
        )
    }

    override suspend fun createActivityQueryPlan(
        request: FileQueryPlanRequest,
        deepSeekApiKey: String?,
    ): Result<ActivityQueryPlanDto> = apiResult {
        api.createActivityQueryPlan(
            deepSeekApiKey = deepSeekApiKey?.takeIf { it.isNotBlank() },
            request = request,
        )
    }

    override fun streamMessage(
        conversationId: String,
        content: String,
        candidates: List<IndexedFile>,
        activityCandidates: List<FileActivity>,
        attachmentIds: List<String>,
        deepSeekApiKey: String?,
        responseMode: AgentResponseMode,
        queryPlanId: String?,
        activityQueryPlanId: String?,
        assistantTone: AgentTone,
        customToneInstruction: String?,
    ): Flow<AgentStreamEvent> = callbackFlow {
        val payload = gson.toJson(
            createRequest(
                content,
                candidates,
                activityCandidates,
                attachmentIds,
                responseMode,
                queryPlanId,
                activityQueryPlanId,
                assistantTone,
                customToneInstruction,
            )
        )
        val request = Request.Builder()
            .url("${baseUrl}conversations/$conversationId/messages/stream")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "text/event-stream")
            .apply {
                deepSeekApiKey?.takeIf { it.isNotBlank() }?.let {
                    header("X-DeepSeek-Api-Key", it)
                }
            }
            .build()
        val eventSource = EventSources.createFactory(client).newEventSource(
            request,
            object : EventSourceListener() {
                override fun onEvent(
                    eventSource: EventSource,
                    id: String?,
                    type: String?,
                    data: String,
                ) {
                    parseEvent(type, data)?.let { trySend(it) }
                }

                override fun onClosed(eventSource: EventSource) {
                    close()
                }

                override fun onFailure(
                    eventSource: EventSource,
                    t: Throwable?,
                    response: Response?,
                ) {
                    close(
                        t ?: ApiException(
                            statusCode = response?.code,
                            apiCode = null,
                            requestId = null,
                            message = "Agent 流式连接中断${response?.code?.let { "（HTTP $it）" }.orEmpty()}",
                        )
                    )
                }
            }
        )
        awaitClose { eventSource.cancel() }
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

    private fun createRequest(
        content: String,
        candidates: List<IndexedFile>,
        activityCandidates: List<FileActivity>,
        attachmentIds: List<String>,
        responseMode: AgentResponseMode,
        queryPlanId: String?,
        activityQueryPlanId: String?,
        assistantTone: AgentTone,
        customToneInstruction: String?,
    ) = SendMessageRequest(
        clientMessageId = UUID.randomUUID().toString(),
        content = content.trim(),
        attachmentIds = attachmentIds.distinct().take(5),
        candidateFiles = candidates.take(MAX_CANDIDATE_FILES).map { it.toCandidateDto() },
        activityCandidates = activityCandidates
            .take(MAX_CANDIDATE_FILES)
            .map { it.toActivityCandidateDto() },
        responseMode = responseMode,
        queryPlanId = queryPlanId?.trim()?.takeIf(String::isNotEmpty),
        activityQueryPlanId = activityQueryPlanId?.trim()?.takeIf(String::isNotEmpty),
        assistantTone = assistantTone,
        customToneInstruction = customToneInstruction
            ?.trim()
            ?.take(AgentTone.MAX_CUSTOM_INSTRUCTION_LENGTH)
            ?.takeIf(String::isNotEmpty),
    )

    private fun parseEvent(type: String?, data: String): AgentStreamEvent? {
        if (data == "[DONE]" || type == "done") return AgentStreamEvent.Done
        return runCatching {
            val json = JsonParser.parseString(data)
            val objectValue = json.takeIf { it.isJsonObject }?.asJsonObject
            when (type) {
                "message.created" -> AgentStreamEvent.MessageCreated(
                    gson.fromJson(objectValue.payload("message"), MessageDto::class.java)
                )
                "content.delta" -> AgentStreamEvent.ContentDelta(
                    objectValue?.stringValue("content")
                        ?: objectValue?.stringValue("delta")
                        ?: data,
                )
                "plan.created" -> AgentStreamEvent.PlanCreated(
                    gson.fromJson(objectValue.payload("plan"), AgentPlanDto::class.java)
                )
                "usage" -> AgentStreamEvent.Usage(
                    gson.fromJson(objectValue.payload("usage"), UsageDto::class.java)
                )
                "error" -> AgentStreamEvent.Error(
                    message = objectValue?.stringValue("message") ?: "Agent 返回错误",
                    code = objectValue?.stringValue("code"),
                )
                else -> null
            }
        }.getOrElse {
            AgentStreamEvent.Error("无法解析 Agent 流式事件：${it.message}")
        }
    }

    private fun JsonObject?.payload(field: String) =
        this?.get(field) ?: this ?: throw IllegalArgumentException("SSE 事件缺少 $field")

    private fun JsonObject.stringValue(field: String): String? =
        get(field)?.takeUnless { it.isJsonNull }?.asString

    private fun IndexedFile.toCandidateDto() = CandidateFileDto(
        localId = id,
        fileUid = fileUid,
        clientVersion = syncVersion,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        modifiedAtMillis = modifiedAtMillis,
        category = category,
        favorite = isFavorite,
        note = note,
        parentDisplayName = parentUri?.substringAfterLast('/'),
    )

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
            "手动操作" in searchable ||
                action in setOf(
                    "收藏",
                    "取消收藏",
                    "重命名",
                    "移动",
                    "移入回收站",
                    "恢复",
                    "永久删除",
                ) -> "MANUAL"
            action == "新增" -> "SCAN"
            else -> "FILEMATE"
        }
    }

    private companion object {
        const val MAX_CANDIDATE_FILES = 30
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
