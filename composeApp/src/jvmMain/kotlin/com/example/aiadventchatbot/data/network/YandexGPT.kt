package com.example.aiadventchatbot.data.network

import com.example.aiadventchatbot.models.ChatRequest
import com.example.aiadventchatbot.models.ChatResponse
import com.example.aiadventchatbot.models.CompletionOptions
import com.example.aiadventchatbot.models.MessageInfo
import com.example.aiadventchatbot.models.ResponseQuality
import com.example.aiadventchatbot.models.TestResult
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType

class YandexGPT(
    private val apiKey: String,
    private val folderId: String,
) {
    private val client: HttpClient by lazy { createHttpClient() }
    private val baseUrl = "https://llm.api.cloud.yandex.net/foundationModels/v1/completion"

    suspend fun sendMessage(
        messages: List<MessageInfo>,
        modelUri: String = "gpt://$folderId/yandexgpt-lite/latest",
        temperature: Double = 0.6,
        maxTokens: Int = 2500,
    ): String {
        return try {
            val request = ChatRequest(
                modelUri = modelUri,
                messages = messages,
                completionOptions = CompletionOptions(
                    temperature = temperature,
                    maxTokens = maxTokens
                )
            )

            val response = client.post(baseUrl) {
                header("Authorization", "Bearer $apiKey")
                contentType(ContentType.Application.Json)
                setBody(request)
            }

            if (response.status == HttpStatusCode.Companion.UnprocessableEntity) {
                val errorBody = response.bodyAsText()
                return "API Validation Error: $errorBody"
            }
            print("RESPONSE ${response.bodyAsText()}")
            val responseBody = response.body<ChatResponse>()
            responseBody.result.alternatives.first().message.text
        } catch (e: Exception) {
            "Request failed: ${e.message ?: "Unknown error"}"
        }
    }

    // Метод для тестирования с разными параметрами
    suspend fun testWithParameters(
        messages: List<MessageInfo>,
        modelUri: String = "gpt://$folderId/yandexgpt-lite/latest",
    ): List<TestResult> {
        val results = mutableListOf<TestResult>()

        // Тестируем разные температуры
        val temperatures = listOf(0.0, 0.2, 0.4, 0.6, 0.8, 1.0)
        val maxTokensList = listOf(100, 500, 1000, 2000, 3000)

        for (temp in temperatures) {
            for (maxTokens in maxTokensList) {
                val startTime = System.currentTimeMillis()
                val response = sendMessage(messages, modelUri, temp, maxTokens)
                val endTime = System.currentTimeMillis()

                // Анализируем качество ответа
                val responseQuality = analyzeResponseQuality(response, temp, maxTokens)

                results.add(
                    TestResult(
                        temperature = temp,
                        maxTokens = maxTokens,
                        response = response,
                        responseTime = endTime - startTime,
                        responseLength = response.length,
                        hasCodeBlocks = response.contains("```") || response.contains("`"),
                        hasEmojis = response.any { it.code in 0x1F600..0x1F64F || it.code in 0x1F300..0x1F5FF },
                        hasMarkdown = response.contains("*") || response.contains("_") || response.contains(
                            "#"
                        ),
                        responseQuality = responseQuality
                    )
                )
            }
        }

        return results
    }

    // Анализ качества ответа
    private fun analyzeResponseQuality(
        response: String,
        temperature: Double,
        maxTokens: Int
    ): ResponseQuality {
        val responseLength = response.length

        // Анализ связности (проверяем наличие логических связок)
        val coherence = analyzeCoherence(response)

        // Анализ релевантности (проверяем соответствие запросу)
        val relevance = analyzeRelevance(response)

        // Анализ полноты (отношение длины к maxTokens)
        val completeness = (responseLength.toDouble() / maxTokens).coerceIn(0.0, 1.0)

        // Анализ креативности (зависит от температуры)
        val creativity = analyzeCreativity(response, temperature)

        // Анализ технической точности
        val technicalAccuracy = analyzeTechnicalAccuracy(response)

        return ResponseQuality(
            coherence = coherence,
            relevance = relevance,
            completeness = completeness,
            creativity = creativity,
            technicalAccuracy = technicalAccuracy
        )
    }

    private fun analyzeCoherence(response: String): Double {
        val logicalConnectors =
            listOf("поэтому", "следовательно", "таким образом", "итак", "в результате", "в итоге")
        val hasConnectors = logicalConnectors.any { response.contains(it, ignoreCase = true) }
        val hasStructure =
            response.contains("\n") || response.contains("•") || response.contains("-")
        val hasConclusion = response.contains("вывод", ignoreCase = true) || response.contains(
            "заключение",
            ignoreCase = true
        )

        var score = 0.0
        if (hasConnectors) score += 0.3
        if (hasStructure) score += 0.3
        if (hasConclusion) score += 0.2
        if (response.length > 100) score += 0.2

        return score.coerceIn(0.0, 1.0)
    }

    private fun analyzeRelevance(response: String): Double {
        val technicalTerms = listOf("параметр", "температура", "токен", "API", "модель", "алгоритм")
        val hasTechnicalTerms = technicalTerms.any { response.contains(it, ignoreCase = true) }
        val hasExplanation = response.contains("объясн", ignoreCase = true) || response.contains(
            "описани",
            ignoreCase = true
        )
        val hasExamples = response.contains("пример", ignoreCase = true) || response.contains(
            "например",
            ignoreCase = true
        )

        var score = 0.0
        if (hasTechnicalTerms) score += 0.4
        if (hasExplanation) score += 0.3
        if (hasExamples) score += 0.3

        return score.coerceIn(0.0, 1.0)
    }

    private fun analyzeCreativity(response: String, temperature: Double): Double {
        val hasEmojis = response.any { it.code in 0x1F600..0x1F64F || it.code in 0x1F300..0x1F5FF }
        val hasMetaphors = response.contains("как", ignoreCase = true) && response.contains(
            "подобно",
            ignoreCase = true
        )
        val hasVariety = response.split(" ").distinct().size > response.split(" ").size * 0.7

        var score = 0.0
        if (hasEmojis) score += 0.2
        if (hasMetaphors) score += 0.3
        if (hasVariety) score += 0.3
        if (temperature > 0.7) score += 0.2

        return score.coerceIn(0.0, 1.0)
    }

    private fun analyzeTechnicalAccuracy(response: String): Double {
        val hasCode = response.contains("```") || response.contains("`")
        val hasNumbers = response.contains(Regex("\\d+"))
        val hasUnits =
            response.contains(Regex("\\d+\\s*(мс|сек|токен|байт|KB|MB)", RegexOption.IGNORE_CASE))
        val hasStructuredInfo =
            response.contains("•") || response.contains("-") || response.contains(":")

        var score = 0.0
        if (hasCode) score += 0.3
        if (hasNumbers) score += 0.2
        if (hasUnits) score += 0.3
        if (hasStructuredInfo) score += 0.2

        return score.coerceIn(0.0, 1.0)
    }
}