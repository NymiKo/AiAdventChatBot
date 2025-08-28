package com.example.aiadventchatbot.domain

import com.example.aiadventchatbot.models.MessageInfo
import com.example.aiadventchatbot.models.TokenUsage

interface ChatRepository {
    suspend fun sendMessage(messages: List<MessageInfo>): Pair<String, TokenUsage?>
    suspend fun validateMenu(
        messagesForValidator: List<MessageInfo>,
        prompt: String
    ): Pair<String, TokenUsage?>
}