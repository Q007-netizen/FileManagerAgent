package com.example.filemanageragent.data.repository

import com.example.filemanageragent.data.remote.ConversationDto
import com.example.filemanageragent.data.remote.ConversationStatus
import com.example.filemanageragent.data.remote.CreateConversationRequest
import com.example.filemanageragent.data.remote.CursorPageDto
import com.example.filemanageragent.data.remote.FileMateApiService
import com.example.filemanageragent.data.remote.MessageDto
import com.example.filemanageragent.data.remote.UpdateConversationRequest
import com.example.filemanageragent.data.remote.apiResult
import com.example.filemanageragent.data.remote.apiUnitResult

interface ConversationRepository {
    suspend fun listConversations(cursor: String? = null, limit: Int = 20): Result<CursorPageDto<ConversationDto>>
    suspend fun createConversation(title: String? = null, model: String? = null): Result<ConversationDto>
    suspend fun getConversation(conversationId: String): Result<ConversationDto>
    suspend fun updateConversation(
        conversationId: String,
        title: String? = null,
        status: ConversationStatus? = null,
    ): Result<Unit>
    suspend fun archiveConversation(conversationId: String): Result<Unit>
    suspend fun unarchiveConversation(conversationId: String): Result<Unit>
    suspend fun deleteConversation(conversationId: String): Result<Unit>
    suspend fun listMessages(
        conversationId: String,
        cursor: String? = null,
        limit: Int = 50,
    ): Result<CursorPageDto<MessageDto>>
}

class BackendConversationRepository(
    private val api: FileMateApiService,
) : ConversationRepository {
    override suspend fun listConversations(
        cursor: String?,
        limit: Int,
    ): Result<CursorPageDto<ConversationDto>> =
        apiResult { api.listConversations(cursor, limit.coerceIn(1, 100)) }

    override suspend fun createConversation(
        title: String?,
        model: String?,
    ): Result<ConversationDto> = apiResult {
        api.createConversation(
            CreateConversationRequest(
                title = title?.takeIf { it.isNotBlank() },
                model = model?.takeIf { it.isNotBlank() },
            )
        )
    }

    override suspend fun getConversation(conversationId: String): Result<ConversationDto> =
        apiResult { api.getConversation(conversationId) }

    override suspend fun updateConversation(
        conversationId: String,
        title: String?,
        status: ConversationStatus?,
    ): Result<Unit> {
        if (title == null && status == null) {
            return Result.failure(IllegalArgumentException("标题和状态至少需要提供一项"))
        }
        return apiUnitResult {
            api.updateConversation(
                conversationId,
                UpdateConversationRequest(title = title?.trim(), status = status),
            )
        }
    }

    override suspend fun archiveConversation(conversationId: String): Result<Unit> =
        updateConversation(conversationId, status = ConversationStatus.ARCHIVED)

    override suspend fun unarchiveConversation(conversationId: String): Result<Unit> =
        updateConversation(conversationId, status = ConversationStatus.ACTIVE)

    override suspend fun deleteConversation(conversationId: String): Result<Unit> =
        apiUnitResult { api.deleteConversation(conversationId) }

    override suspend fun listMessages(
        conversationId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPageDto<MessageDto>> =
        apiResult { api.listMessages(conversationId, cursor, limit.coerceIn(1, 100)) }
}
