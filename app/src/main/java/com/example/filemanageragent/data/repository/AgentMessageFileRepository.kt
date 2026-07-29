package com.example.filemanageragent.data.repository

import com.example.filemanageragent.data.local.dao.AgentMessageFileDao

interface AgentMessageFileRepository {
    suspend fun replaceMessageFiles(
        conversationId: String,
        messageId: String,
        fileIds: List<Long>,
    )

    suspend fun findConversationFiles(conversationId: String): Map<String, List<Long>>

    suspend fun clearConversation(conversationId: String)
}

class LocalAgentMessageFileRepository(
    private val dao: AgentMessageFileDao,
) : AgentMessageFileRepository {
    override suspend fun replaceMessageFiles(
        conversationId: String,
        messageId: String,
        fileIds: List<Long>,
    ) {
        dao.replaceMessageFiles(conversationId, messageId, fileIds)
    }

    override suspend fun findConversationFiles(
        conversationId: String,
    ): Map<String, List<Long>> = dao.findByConversation(conversationId)
        .groupBy(
            keySelector = { it.messageId },
            valueTransform = { it },
        )
        .mapValues { (_, rows) ->
            rows.sortedBy { it.itemIndex }.map { it.fileId }
        }

    override suspend fun clearConversation(conversationId: String) {
        dao.deleteByConversation(conversationId)
    }
}
