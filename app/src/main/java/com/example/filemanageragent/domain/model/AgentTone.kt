package com.example.filemanageragent.domain.model

enum class AgentTone(
    val label: String,
    val description: String,
) {
    FRIENDLY(
        label = "亲切自然",
        description = "温和耐心，像可靠的日常助手",
    ),
    HUMOROUS(
        label = "幽默调皮",
        description = "适度玩梗和调侃，保持分寸",
    ),
    PLAYFUL(
        label = "热情俏皮",
        description = "积极有活力，轻松可爱但不过度",
    ),
    PROFESSIONAL(
        label = "专业严谨",
        description = "表达正式，优先给出准确结论",
    ),
    CONCISE(
        label = "简洁直接",
        description = "减少寒暄，快速说明重点和步骤",
    ),
    CUSTOM(
        label = "自定义",
        description = "按照你填写的表达方式回复",
    );

    companion object {
        const val MAX_CUSTOM_INSTRUCTION_LENGTH = 300
    }
}
