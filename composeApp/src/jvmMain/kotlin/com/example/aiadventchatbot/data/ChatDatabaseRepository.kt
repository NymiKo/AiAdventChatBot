package com.example.aiadventchatbot.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.example.aiadventchatbot.db.ChatDatabase
import com.example.aiadventchatbot.models.Chat
import com.example.aiadventchatbot.models.ChatMode
import com.example.aiadventchatbot.models.MessageInfo
import com.example.aiadventchatbot.models.TokenUsage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ChatDatabaseRepository(
    private val database: ChatDatabase
) {

    fun getAllChats(): Flow<List<Chat>> {
        return database.chatQueries.getAllChats().asFlow().mapToList(Dispatchers.IO).map { chats ->
            chats.map { chat ->
                Chat(
                    id = chat.id,
                    name = chat.name,
                    mode = try {
                        ChatMode.valueOf(chat.mode.uppercase())
                    } catch (e: IllegalArgumentException) {
                        // Если старый чат имеет режим CHAT, конвертируем его в AGENT
                        ChatMode.AGENT
                    },
                    createdAt = chat.created_at,
                    updatedAt = chat.updated_at
                )
            }
        }
    }

    suspend fun getChatById(id: Long): Chat? {
        return database.chatQueries.getChatById(id).executeAsOneOrNull()?.let { chat ->
            Chat(
                id = chat.id,
                name = chat.name,
                mode = try {
                    ChatMode.valueOf(chat.mode.uppercase())
                } catch (e: IllegalArgumentException) {
                    // Если старый чат имеет режим CHAT, конвертируем его в AGENT
                    ChatMode.AGENT
                },
                createdAt = chat.created_at,
                updatedAt = chat.updated_at
            )
        }
    }

    suspend fun insertChat(chat: Chat): Long {
        val timestamp = System.currentTimeMillis()
        database.chatQueries.insertChat(
            name = chat.name,
            mode = chat.mode.value,
            created_at = timestamp,
            updated_at = timestamp
        )

        // Получаем ID последнего вставленного чата
        return database.chatQueries.getAllChats().executeAsList().first().id
    }

    suspend fun updateChat(chat: Chat) {
        val timestamp = System.currentTimeMillis()
        database.chatQueries.updateChat(
            name = chat.name,
            updated_at = timestamp,
            id = chat.id!!
        )
    }

    suspend fun deleteChat(id: Long) {
        database.chatQueries.deleteChat(id)
    }

    suspend fun getMessagesByChatId(chatId: Long): List<MessageInfo> {
        return database.messageQueries.getMessagesByChatId(chatId).executeAsList().map { message ->
            MessageInfo(
                role = message.role,
                text = message.text,
                isVisible = message.is_visible == 1L,
                tokenUsage = if (message.token_usage_input != null) {
                    TokenUsage(
                        inputTextTokens = message.token_usage_input,
                        completionTokens = message.token_usage_completion ?: "0",
                        totalTokens = message.token_usage_total ?: "0"
                    )
                } else null
            )
        }
    }

    suspend fun insertMessage(chatId: Long, message: MessageInfo) {
        database.messageQueries.insertMessage(
            chat_id = chatId,
            role = message.role,
            text = message.text,
            is_visible = if (message.isVisible) 1L else 0L,
            token_usage_input = message.tokenUsage?.inputTextTokens,
            token_usage_completion = message.tokenUsage?.completionTokens,
            token_usage_total = message.tokenUsage?.totalTokens,
            created_at = System.currentTimeMillis()
        )
    }

    suspend fun deleteMessagesByChatId(chatId: Long) {
        database.messageQueries.deleteMessagesByChatId(chatId)
    }
}
