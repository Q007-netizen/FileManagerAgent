package com.example.filemanageragent.data.remote

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

interface FileMateApiService {
    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): ApiEnvelope<AuthTokensDto>

    @POST("auth/guest-session")
    suspend fun createGuestSession(@Body request: GuestSessionRequest): ApiEnvelope<AuthTokensDto>

    @POST("auth/refresh")
    suspend fun refreshToken(@Body request: RefreshTokenRequest): ApiEnvelope<AuthTokensDto>

    @POST("auth/logout")
    suspend fun logout(@Body request: RefreshTokenRequest): ApiEnvelope<Unit>

    @GET("users/me")
    suspend fun getCurrentPrincipal(): ApiEnvelope<PrincipalDto>

    @POST("devices")
    suspend fun registerDevice(
        @Body request: DeviceRegistrationRequest,
    ): ApiEnvelope<DeviceSyncStateDto>

    @GET("devices/{deviceId}/sync-state")
    suspend fun getDeviceSyncState(
        @Path("deviceId") deviceId: String,
    ): ApiEnvelope<DeviceSyncStateDto>

    @POST("sync/baseline/start")
    suspend fun startBaseline(
        @Body request: BaselineStartRequest,
    ): ApiEnvelope<DeviceSyncStateDto>

    @POST("sync/baseline/files")
    suspend fun uploadBaselineFiles(
        @Body request: BaselineFilesRequest,
    ): ApiEnvelope<BaselineBatchDto>

    @POST("sync/baseline/complete")
    suspend fun completeBaseline(
        @Body request: BaselineCompleteRequest,
    ): ApiEnvelope<DeviceSyncStateDto>

    @POST("sync/changes")
    suspend fun uploadSyncChanges(
        @Body request: SyncChangesRequest,
    ): ApiEnvelope<SyncChangesResultDto>

    @GET("conversations")
    suspend fun listConversations(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 20,
    ): ApiEnvelope<CursorPageDto<ConversationDto>>

    @POST("conversations")
    suspend fun createConversation(
        @Body request: CreateConversationRequest = CreateConversationRequest(),
    ): ApiEnvelope<ConversationDto>

    @GET("conversations/{conversationId}")
    suspend fun getConversation(
        @Path("conversationId") conversationId: String,
    ): ApiEnvelope<ConversationDto>

    @PATCH("conversations/{conversationId}")
    suspend fun updateConversation(
        @Path("conversationId") conversationId: String,
        @Body request: UpdateConversationRequest,
    ): ApiEnvelope<Unit>

    @DELETE("conversations/{conversationId}")
    suspend fun deleteConversation(
        @Path("conversationId") conversationId: String,
    ): ApiEnvelope<Unit>

    @GET("conversations/{conversationId}/messages")
    suspend fun listMessages(
        @Path("conversationId") conversationId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 50,
    ): ApiEnvelope<CursorPageDto<MessageDto>>

    @POST("conversations/{conversationId}/messages")
    suspend fun sendAgentMessage(
        @Path("conversationId") conversationId: String,
        @Header("X-DeepSeek-Api-Key") deepSeekApiKey: String?,
        @Body request: SendMessageRequest,
    ): ApiEnvelope<AgentResponseDto>

    @Streaming
    @POST("conversations/{conversationId}/messages/stream")
    suspend fun streamAgentMessage(
        @Path("conversationId") conversationId: String,
        @Header("X-DeepSeek-Api-Key") deepSeekApiKey: String?,
        @Body request: SendMessageRequest,
    ): Response<ResponseBody>

    @POST("agent/file-query-plans")
    suspend fun createFileQueryPlan(
        @Header("X-DeepSeek-Api-Key") deepSeekApiKey: String?,
        @Body request: FileQueryPlanRequest,
    ): ApiEnvelope<FileQueryPlanDto>

    @POST("agent/activity-query-plans")
    suspend fun createActivityQueryPlan(
        @Header("X-DeepSeek-Api-Key") deepSeekApiKey: String?,
        @Body request: FileQueryPlanRequest,
    ): ApiEnvelope<ActivityQueryPlanDto>

    @Multipart
    @POST("conversations/{conversationId}/attachments")
    suspend fun uploadAttachment(
        @Path("conversationId") conversationId: String,
        @Part file: MultipartBody.Part,
        @Part("clientAttachmentId") clientAttachmentId: RequestBody,
    ): ApiEnvelope<AttachmentDto>

    @GET("attachments/{attachmentId}")
    suspend fun getAttachment(
        @Path("attachmentId") attachmentId: String,
    ): ApiEnvelope<AttachmentDto>

    @DELETE("attachments/{attachmentId}")
    suspend fun deleteAttachment(
        @Path("attachmentId") attachmentId: String,
    ): ApiEnvelope<Unit>

    @POST("agent/plans/{planId}/decision")
    suspend fun decideAgentPlan(
        @Path("planId") planId: String,
        @Body request: PlanDecisionRequest,
    ): ApiEnvelope<Unit>

    @POST("agent/plans/{planId}/execution")
    suspend fun startAgentPlanExecution(
        @Path("planId") planId: String,
        @Body request: PlanExecutionStartRequest,
    ): ApiEnvelope<PlanExecutionStartDto>

    @POST("agent/plans/{planId}/result")
    suspend fun reportAgentPlanResult(
        @Path("planId") planId: String,
        @Body request: PlanResultRequest,
    ): ApiEnvelope<Unit>
}
