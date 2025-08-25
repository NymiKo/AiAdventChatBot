package com.example.aiadventchatbot.data

import com.example.aiadventchatbot.data.network.YandexGPT
import com.example.aiadventchatbot.domain.ChatRepository
import com.example.aiadventchatbot.models.ComparativeAnalysis
import com.example.aiadventchatbot.models.MessageInfo
import com.example.aiadventchatbot.models.QualityAnalysis
import com.example.aiadventchatbot.models.Roles
import com.example.aiadventchatbot.models.TestResult

class ChatRepositoryImpl(
    private val yandexGPT: YandexGPT
) : ChatRepository {
    override suspend fun sendMessage(messages: List<MessageInfo>): String {
        return yandexGPT.sendMessage(messages)
    }

    override suspend fun sendMessage(
        messages: List<MessageInfo>,
        temperature: Double,
        maxTokens: Int
    ): String {
        return yandexGPT.sendMessage(messages, temperature = temperature, maxTokens = maxTokens)
    }

    override suspend fun validateMenu(
        messagesForValidator: List<MessageInfo>,
        prompt: String
    ): String {
        return yandexGPT.sendMessage(messagesForValidator + MessageInfo(Roles.USER.role, prompt))
    }

    override suspend fun testWithParameters(messages: List<MessageInfo>): List<TestResult> {
        return yandexGPT.testWithParameters(messages)
    }

    override suspend fun getComparativeAnalysis(testResults: List<TestResult>): ComparativeAnalysis {
        // Группируем результаты по температуре
        val temperatureAnalysis = testResults.groupBy { it.temperature }

        // Группируем результаты по maxTokens
        val maxTokensAnalysis = testResults.groupBy { it.maxTokens }

        // Анализируем качество ответов
        val qualityAnalysis = analyzeQuality(testResults)

        // Анализируем результаты и формируем рекомендации
        val recommendations = analyzeResults(testResults, qualityAnalysis)

        return ComparativeAnalysis(
            temperatureAnalysis = temperatureAnalysis,
            maxTokensAnalysis = maxTokensAnalysis,
            qualityAnalysis = qualityAnalysis,
            recommendations = recommendations
        )
    }

    private fun analyzeQuality(testResults: List<TestResult>): QualityAnalysis {
        if (testResults.isEmpty()) {
            return QualityAnalysis(
                bestOverallQuality = null,
                bestCoherence = null,
                bestRelevance = null,
                bestCompleteness = null,
                bestCreativity = null,
                bestTechnicalAccuracy = null,
                qualityByTemperature = emptyMap(),
                qualityByMaxTokens = emptyMap()
            )
        }

        // Находим лучшие результаты по каждому критерию
        val bestOverallQuality = testResults.maxByOrNull {
            it.responseQuality.coherence + it.responseQuality.relevance + it.responseQuality.completeness +
                    it.responseQuality.creativity + it.responseQuality.technicalAccuracy
        }

        val bestCoherence = testResults.maxByOrNull { it.responseQuality.coherence }
        val bestRelevance = testResults.maxByOrNull { it.responseQuality.relevance }
        val bestCompleteness = testResults.maxByOrNull { it.responseQuality.completeness }
        val bestCreativity = testResults.maxByOrNull { it.responseQuality.creativity }
        val bestTechnicalAccuracy = testResults.maxByOrNull { it.responseQuality.technicalAccuracy }

        // Анализируем качество по температуре
        val qualityByTemperature = testResults.groupBy { it.temperature }
            .mapValues { (_, results) ->
                results.map {
                    it.responseQuality.coherence + it.responseQuality.relevance +
                            it.responseQuality.completeness + it.responseQuality.creativity +
                            it.responseQuality.technicalAccuracy
                }.average() / 5.0
            }

        // Анализируем качество по maxTokens
        val qualityByMaxTokens = testResults.groupBy { it.maxTokens }
            .mapValues { (_, results) ->
                results.map {
                    it.responseQuality.coherence + it.responseQuality.relevance +
                            it.responseQuality.completeness + it.responseQuality.creativity +
                            it.responseQuality.technicalAccuracy
                }.average() / 5.0
            }

        return QualityAnalysis(
            bestOverallQuality = bestOverallQuality,
            bestCoherence = bestCoherence,
            bestRelevance = bestRelevance,
            bestCompleteness = bestCompleteness,
            bestCreativity = bestCreativity,
            bestTechnicalAccuracy = bestTechnicalAccuracy,
            qualityByTemperature = qualityByTemperature,
            qualityByMaxTokens = qualityByMaxTokens
        )
    }

    private fun analyzeResults(
        testResults: List<TestResult>,
        qualityAnalysis: QualityAnalysis
    ): String {
        if (testResults.isEmpty()) return "Нет данных для анализа"

        val avgResponseTime = testResults.map { it.responseTime }.average()
        val fastestResponse = testResults.minByOrNull { it.responseTime }
        val slowestResponse = testResults.maxByOrNull { it.responseTime }

        val temperatureGroups = testResults.groupBy { it.temperature }
        val maxTokensGroups = testResults.groupBy { it.maxTokens }

        val bestTemperature = temperatureGroups.entries
            .minByOrNull { (_, results) -> results.map { it.responseTime }.average() }
            ?.key

        val bestMaxTokens = maxTokensGroups.entries
            .minByOrNull { (_, results) -> results.map { it.responseTime }.average() }
            ?.key

        // Анализ качества
        val avgQuality = testResults.map {
            it.responseQuality.coherence + it.responseQuality.relevance +
                    it.responseQuality.completeness + it.responseQuality.creativity +
                    it.responseQuality.technicalAccuracy
        }.average() / 5.0

        return buildString {
            appendLine("📊 СРАВНИТЕЛЬНЫЙ АНАЛИЗ РЕЗУЛЬТАТОВ")
            appendLine("=".repeat(50))
            appendLine()
            appendLine("⏱️ ВРЕМЯ ОТВЕТА:")
            appendLine("   • Среднее время: ${String.format("%.2f", avgResponseTime)} мс")
            appendLine("   • Самый быстрый: ${fastestResponse?.responseTime} мс (T=${fastestResponse?.temperature}, Tokens=${fastestResponse?.maxTokens})")
            appendLine("   • Самый медленный: ${slowestResponse?.responseTime} мс (T=${slowestResponse?.temperature}, Tokens=${slowestResponse?.maxTokens})")
            appendLine()
            appendLine("🎯 КАЧЕСТВО ОТВЕТОВ:")
            appendLine("   • Среднее качество: ${String.format("%.2f", avgQuality)}")
            appendLine("   • Лучшая связность: T=${qualityAnalysis.bestCoherence?.temperature}, Tokens=${qualityAnalysis.bestCoherence?.maxTokens}")
            appendLine("   • Лучшая релевантность: T=${qualityAnalysis.bestRelevance?.temperature}, Tokens=${qualityAnalysis.bestRelevance?.maxTokens}")
            appendLine("   • Лучшая полнота: T=${qualityAnalysis.bestCompleteness?.temperature}, Tokens=${qualityAnalysis.bestCompleteness?.maxTokens}")
            appendLine("   • Лучшая креативность: T=${qualityAnalysis.bestCreativity?.temperature}, Tokens=${qualityAnalysis.bestCreativity?.maxTokens}")
            appendLine("   • Лучшая техническая точность: T=${qualityAnalysis.bestTechnicalAccuracy?.temperature}, Tokens=${qualityAnalysis.bestTechnicalAccuracy?.maxTokens}")
            appendLine()
            appendLine("🚀 РЕКОМЕНДАЦИИ:")
            appendLine("   • Оптимальная температура: $bestTemperature")
            appendLine("   • Оптимальное количество токенов: $bestMaxTokens")
            appendLine()
            appendLine("📈 АНАЛИЗ ПО ТЕМПЕРАТУРЕ:")
            temperatureGroups.forEach { (temp, results) ->
                val avgTime = results.map { it.responseTime }.average()
                val avgQuality = results.map {
                    it.responseQuality.coherence + it.responseQuality.relevance +
                            it.responseQuality.completeness + it.responseQuality.creativity +
                            it.responseQuality.technicalAccuracy
                }.average() / 5.0
                appendLine(
                    "   • T=$temp: ${
                        String.format(
                            "%.2f",
                            avgTime
                        )
                    } мс, Качество: ${String.format("%.2f", avgQuality)} (${results.size} тестов)"
                )
            }
            appendLine()
            appendLine("🔢 АНАЛИЗ ПО ТОКЕНАМ:")
            maxTokensGroups.forEach { (tokens, results) ->
                val avgTime = results.map { it.responseTime }.average()
                val avgQuality = results.map {
                    it.responseQuality.coherence + it.responseQuality.relevance +
                            it.responseQuality.completeness + it.responseQuality.creativity +
                            it.responseQuality.technicalAccuracy
                }.average() / 5.0
                appendLine(
                    "   • ${tokens} токенов: ${
                        String.format(
                            "%.2f",
                            avgTime
                        )
                    } мс, Качество: ${String.format("%.2f", avgQuality)} (${results.size} тестов)"
                )
            }
        }
    }
}