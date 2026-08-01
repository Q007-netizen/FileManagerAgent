package com.example.filemanageragent.data.remote

import com.example.filemanageragent.domain.model.AgentTone
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName

data class ApiEnvelope<T>(
    val code: String,
    val message: String,
    val data: T? = null,
    val requestId: String? = null,
    val timestamp: String? = null,
    val details: Map<String, JsonElement>? = null,
)

data class LoginRequest(
    val username: String,
    val password: String,
    val installationId: String,
    val deviceName: String?,
)

data class GuestSessionRequest(
    val installationId: String,
    val deviceName: String?,
)

data class RefreshTokenRequest(val refreshToken: String)

enum class PrincipalType { ACCOUNT, GUEST }

data class AuthTokensDto(
    val tokenType: String = "Bearer",
    val accessToken: String,
    val accessTokenExpiresIn: Long,
    val refreshToken: String,
    val refreshTokenExpiresIn: Long,
    val principalType: PrincipalType,
    val principalId: Long? = null,
    val displayName: String,
    @SerializedName(value = "usesServerAiKey", alternate = ["serverAiKey"])
    val usesServerAiKey: Boolean,
)

data class DeviceRegistrationRequest(
    val deviceId: String,
    val generationId: String,
    val deviceName: String,
    val platform: String = "ANDROID",
    val appVersion: String,
)

data class DeviceSyncStateDto(
    val deviceId: String,
    val generationId: String,
    val baselineStatus: String,
    val expectedFileCount: Long = 0,
    val receivedFileCount: Long = 0,
    val lastClientSequence: Long = 0,
    val lastServerRevision: Long = 0,
    val lastSyncAt: String? = null,
)

data class BaselineStartRequest(
    val deviceId: String,
    val generationId: String,
    val expectedFileCount: Long,
    val expectedDigest: String,
)

data class BaselineFileItemDto(
    val fileUid: String,
    val localFileId: Long,
    val displayName: String,
    val extension: String?,
    val mimeType: String?,
    val category: String,
    val sizeBytes: Long,
    val modifiedAtMillis: Long,
    val discoveredAtMillis: Long,
    val sourceType: String,
    val parentDisplayName: String?,
    val favorite: Boolean,
    val processed: Boolean,
    val metadataHash: String,
    val clientVersion: Long,
)

data class BaselineFilesRequest(
    val deviceId: String,
    val generationId: String,
    val batchId: String,
    val files: List<BaselineFileItemDto>,
)

data class BaselineCompleteRequest(
    val deviceId: String,
    val generationId: String,
)

data class BaselineBatchDto(
    val batchId: String,
    val acceptedCount: Int,
    val receivedFileCount: Long,
    val duplicate: Boolean,
)

data class SyncChangesRequest(
    val deviceId: String,
    val generationId: String,
    val changes: List<SyncChangeItemDto>,
)

data class SyncChangeItemDto(
    val clientChangeId: String,
    val clientSequence: Long,
    val entityType: String,
    val entityUid: String,
    val operationType: String,
    val clientVersion: Long,
    val payloadHash: String,
    val payload: JsonElement,
)

data class SyncChangesResultDto(
    val deviceId: String,
    val generationId: String,
    val lastClientSequence: Long,
    val lastServerRevision: Long,
    val results: List<SyncChangeResultItemDto> = emptyList(),
    val lastSyncAt: String? = null,
)

data class SyncChangeResultItemDto(
    val clientChangeId: String,
    val status: SyncChangeResultStatus,
    val serverRevision: Long? = null,
    val errorCode: String? = null,
    val message: String? = null,
)

enum class SyncChangeResultStatus {
    APPLIED,
    IGNORED,
    CONFLICT,
    REJECTED,
}

data class PrincipalDto(
    val principalType: PrincipalType,
    val displayName: String,
    @SerializedName(value = "usesServerAiKey", alternate = ["serverAiKey"])
    val usesServerAiKey: Boolean,
)

data class CreateConversationRequest(
    val title: String? = null,
    val model: String? = null,
)

data class UpdateConversationRequest(
    val title: String? = null,
    val status: ConversationStatus? = null,
)

enum class ConversationStatus { ACTIVE, ARCHIVED }

data class ConversationDto(
    val id: String,
    val title: String? = null,
    val model: String,
    val status: ConversationStatus,
    val lastMessagePreview: String? = null,
    val lastMessageAt: String? = null,
    val messageCount: Int,
    val attachmentCount: Int,
    val createdAt: String,
    val updatedAt: String,
)

data class CursorPageDto<T>(
    val items: List<T> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
)

enum class AttachmentParseStatus {
    QUEUED,
    PARSING,
    READY,
    TRUNCATED,
    UNSUPPORTED,
    FAILED,
    DELETED,
}

data class AttachmentDto(
    val attachmentId: String,
    val fileName: String,
    val mimeType: String? = null,
    val sizeBytes: Long = 0,
    val sha256: String = "",
    val parseStatus: AttachmentParseStatus,
    val extractedChars: Int = 0,
    val chunkCount: Int = 0,
    val summaryPreview: String? = null,
    val errorCode: String? = null,
    val createdAt: String = "",
)

enum class MessageRole { SYSTEM, USER, ASSISTANT, TOOL }
enum class MessageContentType { TEXT, MARKDOWN, JSON }
enum class MessageStatus { PENDING, STREAMING, COMPLETED, FAILED, CANCELLED }

data class MessageDto(
    val id: String,
    val role: MessageRole,
    val content: String,
    val contentType: MessageContentType = MessageContentType.TEXT,
    val status: MessageStatus,
    val attachments: List<AttachmentDto> = emptyList(),
    val plan: AgentPlanDto? = null,
    @SerializedName(value = "relatedFiles", alternate = ["fileRefs"])
    val relatedFiles: List<AgentFileRefDto>? = null,
    val createdAt: String,
)

data class CandidateFileDto(
    val localId: Long,
    /** 新后端优先使用稳定身份；旧后端仍可忽略这两个可选字段。 */
    val fileUid: String? = null,
    val deviceId: String? = null,
    val clientVersion: Long? = null,
    val displayName: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val modifiedAtMillis: Long,
    val category: String?,
    val favorite: Boolean,
    val note: String,
    val parentDisplayName: String?,
)

data class AgentFileRefDto(
    val deviceId: String,
    val fileUid: String,
    val localFileIdSnapshot: Long? = null,
    val clientVersion: Long? = null,
)

data class ActivityCandidateDto(
    val activityId: Long,
    val action: String,
    val fileName: String,
    val detail: String,
    val occurredAtMillis: Long,
    val localFileId: Long? = null,
    val source: String,
)

enum class AgentResponseMode { ANSWER_ONLY, PLAN_ONLY, ANSWER_AND_PLAN }

data class SendMessageRequest(
    val clientMessageId: String,
    val content: String,
    val attachmentIds: List<String> = emptyList(),
    val candidateFiles: List<CandidateFileDto> = emptyList(),
    val activityCandidates: List<ActivityCandidateDto> = emptyList(),
    val responseMode: AgentResponseMode = AgentResponseMode.ANSWER_AND_PLAN,
    val queryPlanId: String? = null,
    val activityQueryPlanId: String? = null,
    val assistantTone: AgentTone = AgentTone.HUMOROUS,
    val customToneInstruction: String? = null,
)

enum class AgentAction {
    SEARCH,
    RENAME,
    MOVE,
    MOVE_TO_TRASH,
    TOGGLE_FAVORITE,
    ADD_TO_VIRTUAL_CATEGORY,
    REMOVE_FROM_VIRTUAL_CATEGORY,
    CLEANUP_SUGGESTION,
    ANSWER_ONLY,
}

data class AgentPlanDto(
    val planId: String,
    val action: AgentAction,
    val summary: String,
    val reason: String? = null,
    val affectedFileIds: List<Long> = emptyList(),
    val affectedFiles: List<AgentFileRefDto>? = null,
    val parameters: Map<String, JsonElement> = emptyMap(),
    val requiresConfirmation: Boolean,
    val expiresAt: String,
)

data class UsageDto(
    val promptTokens: Int,
    val completionTokens: Int,
    val totalTokens: Int,
)

data class AgentResponseDto(
    val userMessageId: String,
    val assistantMessage: MessageDto,
    val plan: AgentPlanDto? = null,
    val usage: UsageDto,
)

enum class PlanDecision { CONFIRMED, REJECTED }

data class PlanDecisionRequest(
    val decision: PlanDecision,
    val decidedAt: String,
)

data class PlanExecutionStartRequest(
    val clientExecutionId: String,
)

data class PlanExecutionStartDto(
    val planId: String,
    val status: String,
    val executionGranted: Boolean,
    val startedNow: Boolean,
    val startedAt: String?,
)

enum class PlanExecutionStatus { SUCCEEDED, PARTIAL_SUCCESS, FAILED }

data class PlanResultItemDto(
    val localFileId: Long,
    val deviceId: String? = null,
    val fileUid: String? = null,
    val success: Boolean,
    val errorCode: String? = null,
    val message: String? = null,
)

data class PlanResultRequest(
    val status: PlanExecutionStatus,
    val items: List<PlanResultItemDto>,
    val completedAt: String,
)

sealed interface AgentStreamEvent {
    data class MessageCreated(val message: MessageDto) : AgentStreamEvent
    data class ContentDelta(val content: String) : AgentStreamEvent
    data class PlanCreated(val plan: AgentPlanDto) : AgentStreamEvent
    data class Usage(val usage: UsageDto) : AgentStreamEvent
    data object Done : AgentStreamEvent
    data class Error(val message: String, val code: String? = null) : AgentStreamEvent
}
