package com.example.aiadventchatbot.models

import kotlinx.serialization.Serializable

@Serializable
data class ChatRequest(
    val modelUri: String,
    val messages: List<MessageInfo> = emptyList(),
    val completionOptions: CompletionOptions = CompletionOptions(),
)

@Serializable
data class CompletionOptions(
    val stream: Boolean = false,
    val temperature: Double = 0.6,
    val maxTokens: Int = 2500,
)

// Модель для результатов тестирования
@Serializable
data class TestResult(
    val temperature: Double,
    val maxTokens: Int,
    val response: String,
    val responseTime: Long,
    val tokenCount: Int? = null,
    // Новые поля для анализа качества
    val responseLength: Int,
    val hasCodeBlocks: Boolean,
    val hasEmojis: Boolean,
    val hasMarkdown: Boolean,
    val responseQuality: ResponseQuality
)

// Модель для оценки качества ответа
@Serializable
data class ResponseQuality(
    val coherence: Double,        // Связность и логичность
    val relevance: Double,        // Релевантность запросу
    val completeness: Double,     // Полнота ответа
    val creativity: Double,       // Креативность (для высоких температур)
    val technicalAccuracy: Double // Техническая точность
)

// Модель для сравнительного анализа
@Serializable
data class ComparativeAnalysis(
    val temperatureAnalysis: Map<Double, List<TestResult>>,
    val maxTokensAnalysis: Map<Int, List<TestResult>>,
    val qualityAnalysis: QualityAnalysis,
    val recommendations: String
)

// Модель для анализа качества
@Serializable
data class QualityAnalysis(
    val bestOverallQuality: TestResult?,
    val bestCoherence: TestResult?,
    val bestRelevance: TestResult?,
    val bestCompleteness: TestResult?,
    val bestCreativity: TestResult?,
    val bestTechnicalAccuracy: TestResult?,
    val qualityByTemperature: Map<Double, Double>,
    val qualityByMaxTokens: Map<Int, Double>
)