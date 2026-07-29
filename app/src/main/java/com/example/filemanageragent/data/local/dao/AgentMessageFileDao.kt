package com.example.filemanageragent.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.filemanageragent.data.local.entity.AgentMessageFileEntity

@Dao
interface AgentMessageFileDao {
    @Query(
        """
        SELECT * FROM agent_message_files
        WHERE conversationId = :conversationId
        ORDER BY messageId, itemIndex
        """
    )
    suspend fun findByConversation(conversationId: String): List<AgentMessageFileEntity>

    @Query(
        """
        DELETE FROM agent_message_files
        WHERE conversationId = :conversationId AND messageId = :messageId
        """
    )
    suspend fun deleteByMessage(conversationId: String, messageId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<AgentMessageFileEntity>)

    @Query("DELETE FROM agent_message_files WHERE conversationId = :conversationId")
    suspend fun deleteByConversation(conversationId: String)

    @Transaction
    suspend fun replaceMessageFiles(
        conversationId: String,
        messageId: String,
        fileIds: List<Long>,
    ) {
        deleteByMessage(conversationId, messageId)
        val rows = fileIds
            .distinct()
            .mapIndexed { index, fileId ->
                AgentMessageFileEntity(
                    conversationId = conversationId,
                    messageId = messageId,
                    fileId = fileId,
                    itemIndex = index,
                )
            }
        if (rows.isNotEmpty()) {
            insertAll(rows)
        }
    }
}
