package com.example.aiadventchatbot.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.aiadventchatbot.domain.ChatPrompts
import com.example.aiadventchatbot.domain.ChatRepository
import com.example.aiadventchatbot.models.ComparativeAnalysis
import com.example.aiadventchatbot.models.MessageInfo
import com.example.aiadventchatbot.models.ResponseQuality
import com.example.aiadventchatbot.models.Roles
import com.example.aiadventchatbot.models.TestResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChatViewModel(
    private val repository: ChatRepository,
) : ViewModel() {

    // State
    private val _messages = MutableStateFlow<List<MessageInfo>>(emptyList())
    val messages: StateFlow<List<MessageInfo>> = _messages.asStateFlow()

    private val _userInput = MutableStateFlow("")
    val userInput: StateFlow<String> = _userInput.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _testResults = MutableStateFlow<List<TestResult>>(emptyList())
    val testResults: StateFlow<List<TestResult>> = _testResults.asStateFlow()

    private val _comparativeAnalysis = MutableStateFlow<ComparativeAnalysis?>(null)
    val comparativeAnalysis: StateFlow<ComparativeAnalysis?> = _comparativeAnalysis.asStateFlow()

    private val _isTesting = MutableStateFlow(false)
    val isTesting: StateFlow<Boolean> = _isTesting.asStateFlow()

    init {
        initChat()
    }

    fun initChat() {
        _messages.value = listOf(ChatPrompts.systemPrompt)
    }

    fun onUserInputChanged(newValue: String) {
        _userInput.update { newValue }
    }

    fun sendMessage() {
        viewModelScope.launch {
            _isLoading.value = true
            val userText = _userInput.value
            addMessage(MessageInfo(Roles.VISIBLE_USER, userText))

            try {
                // Проверяем, не является ли это командой для показа полного ответа
                if (userText.matches(Regex("показать ответ (\\d+)", RegexOption.IGNORE_CASE))) {
                    val matchResult =
                        Regex("показать ответ (\\d+)", RegexOption.IGNORE_CASE).find(userText)
                    val resultNumber = matchResult?.groupValues?.get(1)?.toIntOrNull()
                    if (resultNumber != null && resultNumber > 0) {
                        showFullResponse(resultNumber - 1) // Индексация с 0
                    } else {
                        addMessage(
                            MessageInfo(
                                Roles.ASSISTANT,
                                "❌ Неверный номер результата. Используйте формат: 'показать ответ N'"
                            )
                        )
                    }
                } else {
                    val response = repository.sendMessage(
                        _messages.value + listOf(
                            MessageInfo(
                                Roles.USER,
                                userText
                            )
                        )
                    )
                    addMessage(MessageInfo(Roles.ASSISTANT, response))
                }
            } catch (e: Exception) {
                addMessage(MessageInfo(Roles.ASSISTANT, "Ошибка: ${e.message}"))
            } finally {
                _isLoading.value = false
                _userInput.update { "" }
            }
        }
    }

    // Функция для тестирования с разными параметрами
    fun testWithParameters() {
        viewModelScope.launch {
            _isTesting.value = true
            addMessage(
                MessageInfo(
                    Roles.ASSISTANT,
                    "🚀 Начинаю тестирование с разными параметрами..."
                )
            )

            try {
                val results = mutableListOf<TestResult>()
                val temperatures = listOf(0.0, 0.2, 0.4, 0.6, 0.8, 1.0)
                val maxTokensList = listOf(100, 500, 1000, 2000, 3000)
                val totalTests = temperatures.size * maxTokensList.size
                var currentTest = 0

                for (temp in temperatures) {
                    for (maxTokens in maxTokensList) {
                        currentTest++

                        // Показываем прогресс каждые 5 тестов или для каждого изменения температуры
                        if (currentTest % 5 == 1 || maxTokens == maxTokensList.first()) {
                            val progress = (currentTest.toDouble() / totalTests * 100).toInt()
                            addMessage(
                                MessageInfo(
                                    Roles.ASSISTANT,
                                    "⏳ Прогресс: $progress% | Тестирую T=${temp}, Tokens=${maxTokens} | Тест ${currentTest}/$totalTests"
                                )
                            )
                        }

                        val startTime = System.currentTimeMillis()
                        val response = repository.sendMessage(_messages.value, temp, maxTokens)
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

                        // Небольшая пауза между запросами
                        kotlinx.coroutines.delay(100)
                    }
                }

                _testResults.value = results

                addMessage(
                    MessageInfo(
                        Roles.ASSISTANT,
                        "✅ Тестирование завершено! Получено ${results.size} результатов."
                    )
                )

                // Получаем сравнительный анализ
                val analysis = repository.getComparativeAnalysis(results)
                _comparativeAnalysis.value = analysis

                addMessage(MessageInfo(Roles.ASSISTANT, analysis.recommendations))

            } catch (e: Exception) {
                addMessage(MessageInfo(Roles.ASSISTANT, "❌ Ошибка при тестировании: ${e.message}"))
            } finally {
                _isTesting.value = false
            }
        }
    }

    // Функция для показа полного ответа конкретного результата
    fun showFullResponse(resultIndex: Int) {
        val results = _testResults.value
        if (resultIndex in results.indices) {
            val result = results[resultIndex]
            val fullResponse = buildString {
                appendLine("📄 ПОЛНЫЙ ОТВЕТ #${resultIndex + 1}")
                appendLine("=".repeat(50))
                appendLine("Параметры: T=${result.temperature}, Tokens=${result.maxTokens}")
                appendLine("Время: ${result.responseTime} мс, Длина: ${result.responseLength} символов")
                appendLine("=".repeat(50))
                appendLine()
                appendLine(result.response)
                appendLine()
                appendLine("=".repeat(50))
                appendLine("Качество ответа:")
                appendLine(
                    "• Связность: ${
                        String.format(
                            "%.2f",
                            result.responseQuality.coherence
                        )
                    }"
                )
                appendLine(
                    "• Релевантность: ${
                        String.format(
                            "%.2f",
                            result.responseQuality.relevance
                        )
                    }"
                )
                appendLine(
                    "• Полнота: ${
                        String.format(
                            "%.2f",
                            result.responseQuality.completeness
                        )
                    }"
                )
                appendLine(
                    "• Креативность: ${
                        String.format(
                            "%.2f",
                            result.responseQuality.creativity
                        )
                    }"
                )
                appendLine(
                    "• Техническая точность: ${
                        String.format(
                            "%.2f",
                            result.responseQuality.technicalAccuracy
                        )
                    }"
                )
            }

            addMessage(MessageInfo(Roles.ASSISTANT, fullResponse))
        }
    }

    // Функция для показа детальных результатов тестирования
    fun showDetailedResults() {
        val results = _testResults.value
        if (results.isNotEmpty()) {
            val detailedResults = buildString {
                appendLine("📋 КРАТКИЙ АНАЛИЗ РЕЗУЛЬТАТОВ")
                appendLine("=".repeat(50))

                // Сводная таблица
                appendLine("📊 СВОДКА ПО ПАРАМЕТРАМ:")
                appendLine("№ | T  | Tokens | Время | Качество | Особенности")
                appendLine("--|----|--------|-------|----------|------------")

                results.forEachIndexed { index, result ->
                    val avgQuality = (result.responseQuality.coherence +
                            result.responseQuality.relevance +
                            result.responseQuality.completeness +
                            result.responseQuality.creativity +
                            result.responseQuality.technicalAccuracy) / 5.0

                    appendLine(
                        "${String.format("%2d", index + 1)} | ${
                            String.format(
                                "%3.1f",
                                result.temperature
                            )
                        } | ${String.format("%6d", result.maxTokens)} | ${
                            String.format(
                                "%5d",
                                result.responseTime
                            )
                        } | ${String.format("%7.2f", avgQuality)} | ${getResponseFeatures(result)}"
                    )
                }

                appendLine()

                // Лучшие результаты по категориям
                appendLine("🏆 ЛУЧШИЕ РЕЗУЛЬТАТЫ:")
                val bestCoherence = results.maxByOrNull { it.responseQuality.coherence }
                val bestRelevance = results.maxByOrNull { it.responseQuality.relevance }
                val bestCreativity = results.maxByOrNull { it.responseQuality.creativity }
                val bestSpeed = results.minByOrNull { it.responseTime }

                appendLine(
                    "• Лучшая связность: T=${bestCoherence?.temperature}, Tokens=${bestCoherence?.maxTokens} (${
                        String.format(
                            "%.2f",
                            bestCoherence?.responseQuality?.coherence ?: 0.0
                        )
                    })"
                )
                appendLine(
                    "• Лучшая релевантность: T=${bestRelevance?.temperature}, Tokens=${bestRelevance?.maxTokens} (${
                        String.format(
                            "%.2f",
                            bestRelevance?.responseQuality?.relevance ?: 0.0
                        )
                    })"
                )
                appendLine(
                    "• Лучшая креативность: T=${bestCreativity?.temperature}, Tokens=${bestCreativity?.maxTokens} (${
                        String.format(
                            "%.2f",
                            bestCreativity?.responseQuality?.creativity ?: 0.0
                        )
                    })"
                )
                appendLine("• Самый быстрый: T=${bestSpeed?.temperature}, Tokens=${bestSpeed?.maxTokens} (${bestSpeed?.responseTime} мс)")

                appendLine()
                appendLine("💡 Для полного ответа используйте: 'показать ответ N'")
            }

            addMessage(MessageInfo(Roles.ASSISTANT, detailedResults))
        }
    }

    // Функция для экспорта результатов в удобном формате
    fun exportResults() {
        val results = _testResults.value
        if (results.isNotEmpty()) {
            val exportData = buildString {
                appendLine("📊 ЭКСПОРТ РЕЗУЛЬТАТОВ ТЕСТИРОВАНИЯ YANDEXGPT")
                appendLine("=".repeat(60))
                appendLine("Дата: ${java.time.LocalDateTime.now()}")
                appendLine("Всего тестов: ${results.size}")
                appendLine()

                // Сводная таблица
                appendLine("📋 СВОДНАЯ ТАБЛИЦА:")
                appendLine("№ | T  | Tokens | Время(мс) | Длина | Качество | Особенности")
                appendLine("--|----|--------|-----------|-------|----------|------------")

                results.forEachIndexed { index, result ->
                    val avgQuality = (result.responseQuality.coherence +
                            result.responseQuality.relevance +
                            result.responseQuality.completeness +
                            result.responseQuality.creativity +
                            result.responseQuality.technicalAccuracy) / 5.0

                    appendLine(
                        "${String.format("%2d", index + 1)} | ${
                            String.format(
                                "%3.1f",
                                result.temperature
                            )
                        } | ${String.format("%6d", result.maxTokens)} | ${
                            String.format(
                                "%9d",
                                result.responseTime
                            )
                        } | ${String.format("%5d", result.responseLength)} | ${
                            String.format(
                                "%7.2f",
                                avgQuality
                            )
                        } | ${getResponseFeatures(result)}"
                    )
                }

                appendLine()
                appendLine("📈 АНАЛИЗ ПО ТЕМПЕРАТУРЕ:")
                results.groupBy { it.temperature }.forEach { (temp, tempResults) ->
                    val avgTime = tempResults.map { it.responseTime }.average()
                    val avgQuality = tempResults.map {
                        (it.responseQuality.coherence + it.responseQuality.relevance +
                                it.responseQuality.completeness + it.responseQuality.creativity +
                                it.responseQuality.technicalAccuracy) / 5.0
                    }.average()
                    appendLine(
                        "T=$temp: ${
                            String.format(
                                "%.2f",
                                avgTime
                            )
                        } мс, Качество: ${String.format("%.2f", avgQuality)}"
                    )
                }

                appendLine()
                appendLine("🔢 АНАЛИЗ ПО ТОКЕНАМ:")
                results.groupBy { it.maxTokens }.forEach { (tokens, tokenResults) ->
                    val avgTime = tokenResults.map { it.responseTime }.average()
                    val avgQuality = tokenResults.map {
                        (it.responseQuality.coherence + it.responseQuality.relevance +
                                it.responseQuality.completeness + it.responseQuality.creativity +
                                it.responseQuality.technicalAccuracy) / 5.0
                    }.average()
                    appendLine(
                        "${tokens} токенов: ${
                            String.format(
                                "%.2f",
                                avgTime
                            )
                        } мс, Качество: ${String.format("%.2f", avgQuality)}"
                    )
                }

                appendLine()
                appendLine("🎯 ЛУЧШИЕ РЕЗУЛЬТАТЫ:")
                val bestOverall = results.maxByOrNull {
                    (it.responseQuality.coherence + it.responseQuality.relevance +
                            it.responseQuality.completeness + it.responseQuality.creativity +
                            it.responseQuality.technicalAccuracy) / 5.0
                }
                if (bestOverall != null) {
                    val avgQuality = (bestOverall.responseQuality.coherence +
                            bestOverall.responseQuality.relevance +
                            bestOverall.responseQuality.completeness +
                            bestOverall.responseQuality.creativity +
                            bestOverall.responseQuality.technicalAccuracy) / 5.0
                    appendLine("Лучший общий результат: T=${bestOverall.temperature}, Tokens=${bestOverall.maxTokens}")
                    appendLine(
                        "Качество: ${
                            String.format(
                                "%.2f",
                                avgQuality
                            )
                        }, Время: ${bestOverall.responseTime} мс"
                    )
                }
            }

            addMessage(MessageInfo(Roles.ASSISTANT, exportData))
        }
    }


    private fun getResponseFeatures(result: TestResult): String {
        val features = mutableListOf<String>()
        if (result.hasCodeBlocks) features.add("код")
        if (result.hasEmojis) features.add("эмодзи")
        if (result.hasMarkdown) features.add("markdown")
        if (features.isEmpty()) features.add("обычный текст")
        return features.joinToString(", ")
    }

    // Функция для очистки результатов тестирования
    fun clearTestResults() {
        _testResults.value = emptyList()
        _comparativeAnalysis.value = null
        addMessage(MessageInfo(Roles.ASSISTANT, "🧹 Результаты тестирования очищены."))
    }

    private fun addMessage(message: MessageInfo) {
        val last = _messages.value.lastOrNull()
        if (last?.role == message.role && last.text == message.text) return
        _messages.value = _messages.value + message
    }

    // Анализ качества ответа (перенесено из YandexGPT для локального использования)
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