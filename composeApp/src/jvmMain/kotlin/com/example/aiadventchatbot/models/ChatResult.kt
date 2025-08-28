package com.example.aiadventchatbot.models

import kotlinx.serialization.Serializable

@Serializable
data class ChatResponse(
    val result: ChatResult
)

@Serializable
data class ChatResult(
    val alternatives: List<ChatMessage> = emptyList(),
    val usage: TokenUsage? = null
)

@Serializable
data class ChatMessage(
    val message: MessageInfo,
)

@Serializable
data class MessageInfo(
    val role: String,
    val text: String,
    val isVisible: Boolean = true,
    val tokenUsage: TokenUsage? = null
) {
    constructor(role: Roles, content: String) : this(role.role, content, role.isVisible)
    constructor(role: Roles, content: String, tokenUsage: TokenUsage?) : this(
        role.role,
        content,
        role.isVisible,
        tokenUsage
    )
}

@Serializable
data class TokenUsage(
    val inputTextTokens: String,
    val completionTokens: String,
    val totalTokens: String
)