package com.example.filemanageragent.data.local.entity

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "agent_message_files",
    primaryKeys = ["conversationId", "messageId", "fileId"],
    indices = [
        Index(value = ["conversationId"]),
        Index(value = ["messageId"]),
    ],
)
data class AgentMessageFileEntity(
    val conversationId: String,
    val messageId: String,
    val fileId: Long,
    val itemIndex: Int,
)
