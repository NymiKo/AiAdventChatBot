package com.example.aiadventchatbot.models

import kotlinx.serialization.Serializable

@Serializable
data class Chat(
    val id: Long? = null,
    val name: String,
    val mode: ChatMode,
    val createdAt: Long,
    val updatedAt: Long
)

enum class ChatMode(val value: String) {
    AGENT("agent")
}
