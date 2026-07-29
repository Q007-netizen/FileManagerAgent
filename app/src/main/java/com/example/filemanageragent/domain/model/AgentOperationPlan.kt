package com.example.filemanageragent.domain.model

data class AgentOperationPlan(
    val id: String,
    val summary: String,
    val reason: String,
    val affectedFileIds: List<Long>,
    val action: Action,
    val requiresConfirmation: Boolean = true,
) {
    enum class Action { SEARCH, MOVE, RENAME, MOVE_TO_TRASH }
}

