package com.example.aiadventchatbot.domain

import com.example.aiadventchatbot.models.ComparativeAnalysis
import com.example.aiadventchatbot.models.MessageInfo
import com.example.aiadventchatbot.models.TestResult

interface ChatRepository {
    suspend fun sendMessage(messages: List<MessageInfo>): String
    suspend fun sendMessage(
        messages: List<MessageInfo>,
        temperature: Double,
        maxTokens: Int
    ): String
    suspend fun validateMenu(messagesForValidator: List<MessageInfo>, prompt: String): String
    suspend fun testWithParameters(messages: List<MessageInfo>): List<TestResult>
    suspend fun getComparativeAnalysis(testResults: List<TestResult>): ComparativeAnalysis
}