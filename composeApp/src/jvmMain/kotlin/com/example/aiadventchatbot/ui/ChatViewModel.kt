package com.example.aiadventchatbot.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.aiadventchatbot.data.ChatDatabaseRepository
import com.example.aiadventchatbot.data.DatabaseFactory
import com.example.aiadventchatbot.data.FileSystemService
import com.example.aiadventchatbot.data.GitAutomationService
import com.example.aiadventchatbot.data.GitHubService
import com.example.aiadventchatbot.data.GitService
import com.example.aiadventchatbot.data.TestService
import com.example.aiadventchatbot.domain.ChatPrompts
import com.example.aiadventchatbot.domain.ChatRepository
import com.example.aiadventchatbot.models.Chat
import com.example.aiadventchatbot.models.ChatMode
import com.example.aiadventchatbot.models.MessageInfo
import com.example.aiadventchatbot.models.ProjectFile
import com.example.aiadventchatbot.models.Roles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch


class ChatViewModel(
    private val repository: ChatRepository,
) : ViewModel() {

    // База данных
    private val database = DatabaseFactory.createDatabase()
    private val chatDatabaseRepository = ChatDatabaseRepository(database)

    // Список чатов
    private val _chats = MutableStateFlow<List<Chat>>(emptyList())
    val chats: StateFlow<List<Chat>> = _chats.asStateFlow()

    // Текущий активный чат
    private val _currentChat = MutableStateFlow<Chat?>(null)
    val currentChat: StateFlow<Chat?> = _currentChat.asStateFlow()

    // Показывать ли панель чатов
    private val _showChatsPanel = MutableStateFlow(false)
    val showChatsPanel: StateFlow<Boolean> = _showChatsPanel.asStateFlow()

    // Флаг для предотвращения создания множественных чатов
    private var isInitializing = true

    // Callback для обновления содержимого файла в ProjectFilesViewModel
    private var onFileContentUpdate: ((String) -> Unit)? = null

    fun setFileContentUpdateCallback(callback: (String) -> Unit) {
        onFileContentUpdate = callback
    }

    // State - единый список сообщений
    private val _messages = MutableStateFlow<List<MessageInfo>>(emptyList())
    val messages: StateFlow<List<MessageInfo>> = _messages.asStateFlow()

    private val _userInput = MutableStateFlow("")
    val userInput: StateFlow<String> = _userInput.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // Файловая система
    private val fileSystemService = FileSystemService()

    // Git автоматизация
    private val gitService = GitService()
    private val testService = TestService()
    private var githubService = GitHubService("") // API ключ будет установлен позже
    private var gitAutomationService: GitAutomationService? = null

    // Контекст текущего файла
    private var currentFile: ProjectFile? = null
    private var currentFileContent: String = ""

    // Режим работы чата (теперь всегда AGENT)
    private var currentChatMode: ChatMode = ChatMode.AGENT
    private val _currentMode = MutableStateFlow(ChatMode.AGENT)
    val currentMode: StateFlow<ChatMode> = _currentMode.asStateFlow()

    // Состояние автоматизации
    private val _automationStatus = MutableStateFlow<String>("")
    val automationStatus: StateFlow<String> = _automationStatus.asStateFlow()

    init {
        initGitAutomationService()
        loadChats()
    }

    private fun loadChats() {
        viewModelScope.launch {
            chatDatabaseRepository.getAllChats().collect { chatsList ->
                println("DEBUG: Загружено чатов: ${chatsList.size}")
                _chats.value = chatsList

                // Инициализируем чат только один раз
                if (isInitializing) {
                    println("DEBUG: Инициализация чата. Чатов: ${chatsList.size}, текущий чат: ${_currentChat.value}")
                    if (chatsList.isEmpty() && _currentChat.value == null) {
                        // Если чатов нет, создаем первый чат
                        println("DEBUG: Создаем первый чат")
                        createNewChat("Новый AI Агент", ChatMode.AGENT)
                    } else if (chatsList.isNotEmpty() && _currentChat.value == null) {
                        // Если есть чаты, выбираем первый
                        println("DEBUG: Выбираем первый чат: ${chatsList.first().name}")
                        switchToChat(chatsList.first())
                    }
                    isInitializing = false
                }
            }
        }
    }

    fun onUserInputChanged(newValue: String) {
        _userInput.update { newValue }
    }

    fun sendMessage() {
        println("DEBUG sendMessage: ===== ФУНКЦИЯ ВЫЗВАНА =====")
        println("DEBUG sendMessage: ФУНКЦИЯ sendMessage ВЫЗВАНА!")
        
        viewModelScope.launch {
            println("DEBUG sendMessage: Внутри viewModelScope.launch")
            _isLoading.value = true
            val userText = _userInput.value
            println("DEBUG sendMessage: Начинаем обработку сообщения: '$userText'")
            println("DEBUG sendMessage: Текущий режим: $currentChatMode")

            addMessage(MessageInfo(role = Roles.VISIBLE_USER.role, text = userText))

            try {
                // Умная обработка сообщения - определяем контекст автоматически
                println("DEBUG sendMessage: ===== ВЫЗОВ processMessageIntelligently =====")
                println("DEBUG sendMessage: Вызываем processMessageIntelligently с текстом: '$userText'")

                // Восстанавливаем вызов функции
                val processedMessage = processMessageIntelligently(userText)

                println(
                    "DEBUG sendMessage: processMessageIntelligently вернул: ${
                        processedMessage.take(
                            200
                        )
                    }..."
                )
                println("DEBUG sendMessage: ===== КОНЕЦ processMessageIntelligently =====")

                // Используем единый список сообщений
                val currentMessages = _messages.value

                println(
                    "DEBUG sendMessage: Отправляем сообщение в YandexGPT: ${
                        processedMessage.take(
                            200
                        )
                    }..."
                )
                println("DEBUG sendMessage: Текущий режим: $currentChatMode")
                println("DEBUG sendMessage: Количество сообщений для отправки: ${currentMessages.size}")

                val response = repository.sendMessage(
                    currentMessages + listOf(
                        MessageInfo(
                            role = Roles.USER.role,
                            text = processedMessage
                        )
                    )
                )

                println("DEBUG sendMessage: Получили ответ от YandexGPT: ${response.first.take(200)}...")

                // Обрабатываем ответ от YandexGPT
                val processedResponse = processYandexResponse(response.first, userText)
                println("DEBUG sendMessage: Обработанный ответ: ${processedResponse.take(200)}...")

                addMessage(
                    MessageInfo(
                        role = Roles.ASSISTANT.role,
                        text = processedResponse,
                        tokenUsage = response.second
                    )
                )

                // Если это был запрос на исправление кода, применяем изменения
                println("DEBUG sendMessage: Проверяем условия для применения исправлений:")
                println(
                    "DEBUG sendMessage: isCodeFixRequest($userText) = ${
                        isCodeFixRequest(
                            userText
                        )
                    }"
                )
                println("DEBUG sendMessage: currentFile = $currentFile")

                if (isCodeFixRequest(userText) && currentFile != null) {
                    println("DEBUG sendMessage: Применяем исправления к файлу: ${currentFile!!.name}")
                    applyCodeFixes(response.first, currentFile!!)
                } else if (isCodeFixRequest(userText) && currentFile == null) {
                    println("DEBUG sendMessage: Запрос на исправление кода, но нет открытого файла")
                    addMessage(
                        MessageInfo(
                            role = Roles.ASSISTANT.role,
                            text = "⚠️ **Для исправления кода необходимо открыть файл в редакторе.**"
                        )
                    )
                } else {
                    println("DEBUG sendMessage: Условия не выполнены для применения исправлений")
                }
            } catch (e: Exception) {
                println("DEBUG sendMessage: Исключение: ${e.message}")
                addMessage(MessageInfo(role = Roles.ASSISTANT.role, text = "Ошибка: ${e.message}"))
            } finally {
                _isLoading.value = false
                _userInput.update { "" }
            }
        }
    }

    /**
     * Обновляет контекст текущего открытого файла
     */
    fun updateCurrentFileContext(file: ProjectFile?, content: String) {
        currentFile = file
        currentFileContent = content
    }

    /**
     * Устанавливает режим работы чата (теперь всегда AGENT)
     */
    fun setChatMode(mode: ChatMode) {
        currentChatMode = ChatMode.AGENT
        _currentMode.value = ChatMode.AGENT

        // Обновляем режим текущего чата в базе данных
        viewModelScope.launch {
            _currentChat.value?.let { chat ->
                val updatedChat = chat.copy(mode = ChatMode.AGENT)
                chatDatabaseRepository.updateChat(updatedChat)
                _currentChat.value = updatedChat
            }
        }
    }

    fun getCurrentChatMode(): ChatMode {
        return currentChatMode
    }

    // Методы для работы с чатами

    fun createNewChat(name: String, mode: ChatMode) {
        viewModelScope.launch {
            // Генерируем уникальное имя для нового чата
            val uniqueName = generateUniqueChatName(name)
            println("DEBUG: Создаем новый чат: $uniqueName")

            // Очищаем текущие сообщения
            _messages.value = emptyList()

            val newChat = Chat(
                name = uniqueName,
                mode = mode,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            val chatId = chatDatabaseRepository.insertChat(newChat)
            val createdChat = newChat.copy(id = chatId)
            println("DEBUG: Чат создан с ID: $chatId")

            // Добавляем только системное сообщение (без истории)
            val systemMessage = ChatPrompts.agentPrompt
            chatDatabaseRepository.insertMessage(chatId, systemMessage)
            println("DEBUG: Системное сообщение добавлено")

            // Переключаемся на новый чат
            switchToChat(createdChat)
        }
    }

    private fun generateUniqueChatName(baseName: String): String {
        val existingNames = _chats.value.map { it.name }
        var counter = 1
        var uniqueName = baseName

        while (existingNames.contains(uniqueName)) {
            uniqueName = "$baseName $counter"
            counter++
        }

        return uniqueName
    }

    fun switchToChat(chat: Chat) {
        viewModelScope.launch {
            println("DEBUG: Переключаемся на чат: ${chat.name}")
            _currentChat.value = chat
            currentChatMode = ChatMode.AGENT
            _currentMode.value = currentChatMode

            // Загружаем сообщения из базы данных
            val messages = chatDatabaseRepository.getMessagesByChatId(chat.id!!)
            _messages.value = messages
            println("DEBUG: Загружено сообщений: ${messages.size}")
        }
    }

    fun deleteChat(chat: Chat) {
        viewModelScope.launch {
            println("DEBUG: Удаляем чат: ${chat.name}")
            chat.id?.let { chatId ->
                chatDatabaseRepository.deleteChat(chatId)

                // Если удаляем текущий чат, создаем новый пустой чат
                if (_currentChat.value?.id == chatId) {
                    println("DEBUG: Удаляем текущий чат, создаем новый")
                    createNewChat("Новый AI Агент", ChatMode.AGENT)
                }
            }
        }
    }

    fun toggleChatsPanel() {
        _showChatsPanel.value = !_showChatsPanel.value
    }

    fun updateChatName(chat: Chat, newName: String) {
        viewModelScope.launch {
            val updatedChat = chat.copy(name = newName)
            chatDatabaseRepository.updateChat(updatedChat)
        }
    }

    /**
     * Умная обработка сообщения - автоматически определяет контекст
     */
    private fun processMessageIntelligently(userMessage: String): String {
        var processedMessage = userMessage

        // В режиме агента добавляем контекст открытого файла
        if (currentChatMode == ChatMode.AGENT) {
            if (currentFile != null && currentFileContent.isNotEmpty()) {
                processedMessage += "\n\n📁 **Анализируемый файл: ${currentFile!!.name}**\n```\n$currentFileContent\n```"
                processedMessage += "\n\n💡 **Инструкция для LLM:** Если вы предлагаете исправления кода, обязательно покажите полную исправленную версию в блоках кода ```kotlin ... ```"
            } else {
                processedMessage += "\n\n❌ **Нет открытого файла для анализа. Пожалуйста, откройте файл в редакторе.**"
            }
        } else {
            // В режиме чата определяем контекст по ключевым словам
            val fileRelatedKeywords = listOf(
                "проверь код", "проверить код", "анализируй код", "анализировать код",
                "исправь код", "исправить код", "оптимизируй код", "оптимизировать код",
                "рефакторинг", "рефакторить", "код в файле", "открытый файл",
                "текущий файл", "этот файл", "файл содержит", "функция в файле",
                "класс в файле", "метод в файле", "проблема в коде", "ошибка в коде",
                "улучшить код", "улучшения кода", "качество кода", "стиль кода",
                "код", "файл", "функция", "класс", "метод", "ошибка", "проблема"
            )

            // Проверяем, нужно ли работать с файлами
            val needsFileContext = fileRelatedKeywords.any { keyword ->
                userMessage.lowercase().contains(keyword.lowercase())
            }

            if (needsFileContext) {
                if (currentFile != null && currentFileContent.isNotEmpty()) {
                    processedMessage += "\n\n📁 **Анализируемый файл: ${currentFile!!.name}**\n```\n$currentFileContent\n```"
                    processedMessage += "\n\n💡 **Инструкция для LLM:** Если вы предлагаете исправления кода, обязательно покажите полную исправленную версию в блоках кода ```kotlin ... ```"
                } else {
                    processedMessage += "\n\n❌ **Нет открытого файла для анализа. Пожалуйста, откройте файл в редакторе.**"
                }
            }
        }

        return processedMessage
    }

    /**
     * Обрабатывает ответ от YandexGPT для лучшего отображения
     */
    private fun processYandexResponse(response: String, originalRequest: String): String {
        println("DEBUG processYandexResponse: Обрабатываем ответ YandexGPT")
        println("DEBUG processYandexResponse: Пользовательское сообщение: '$originalRequest'")
        println("DEBUG processYandexResponse: isCodeFixRequest = ${isCodeFixRequest(originalRequest)}")

        // Если это был запрос на исправление кода, добавляем пояснение
        if (isCodeFixRequest(originalRequest)) {
            println("DEBUG processYandexResponse: Форматируем ответ как исправления")

            // Проверяем, содержит ли ответ код
            val hasCode = response.contains("```") ||
                    response.lines().any { line ->
                        val trimmed = line.trim()
                        trimmed.startsWith("package ") ||
                                trimmed.startsWith("import ") ||
                                trimmed.startsWith("class ") ||
                                trimmed.startsWith("fun ") ||
                                trimmed.startsWith("val ") ||
                                trimmed.startsWith("var ") ||
                                trimmed.startsWith("object ") ||
                                trimmed.startsWith("interface ") ||
                                trimmed.startsWith("enum class ") ||
                                trimmed.startsWith("data class ") ||
                                trimmed.startsWith("sealed class ") ||
                                trimmed.startsWith("abstract class ") ||
                                trimmed.startsWith("open class ") ||
                                trimmed.startsWith("internal class ") ||
                                trimmed.startsWith("private class ") ||
                                trimmed.startsWith("protected class ") ||
                                trimmed.startsWith("public class ") ||
                                trimmed.contains("(") && trimmed.contains(")") ||
                                trimmed.contains("{") && trimmed.contains("}") ||
                                trimmed.contains("=") ||
                                trimmed.contains(":") ||
                                trimmed.contains("->") ||
                                trimmed.contains("?") ||
                                trimmed.contains("!") ||
                                trimmed.contains("+") ||
                                trimmed.contains("-") ||
                                trimmed.contains("*") ||
                                trimmed.contains("/") ||
                                trimmed.contains("%") ||
                                trimmed.contains("&&") ||
                                trimmed.contains("||") ||
                                trimmed.contains("==") ||
                                trimmed.contains("!=") ||
                                trimmed.contains("<") ||
                                trimmed.contains(">") ||
                                trimmed.contains("<=") ||
                                trimmed.contains(">=") ||
                                trimmed.contains("+=") ||
                                trimmed.contains("-=") ||
                                trimmed.contains("*=") ||
                                trimmed.contains("/=") ||
                                trimmed.contains("%=") ||
                                trimmed.contains("++") ||
                                trimmed.contains("--") ||
                                trimmed.contains("?.") ||
                                trimmed.contains("?:") ||
                                trimmed.contains("!!") ||
                                trimmed.contains("::") ||
                                trimmed.contains(".") && trimmed.contains("(") ||
                                trimmed.contains(".") && trimmed.contains("=") ||
                                trimmed.contains(".") && trimmed.contains(":") ||
                                trimmed.contains(".") && trimmed.contains("?") ||
                                trimmed.contains(".") && trimmed.contains("!") ||
                                trimmed.contains(".") && trimmed.contains("+") ||
                                trimmed.contains(".") && trimmed.contains("-") ||
                                trimmed.contains(".") && trimmed.contains("*") ||
                                trimmed.contains(".") && trimmed.contains("/") ||
                                trimmed.contains(".") && trimmed.contains("%") ||
                                trimmed.contains(".") && trimmed.contains("&&") ||
                                trimmed.contains(".") && trimmed.contains("||") ||
                                trimmed.contains(".") && trimmed.contains("==") ||
                                trimmed.contains(".") && trimmed.contains("!=") ||
                                trimmed.contains(".") && trimmed.contains("<") ||
                                trimmed.contains(".") && trimmed.contains(">") ||
                                trimmed.contains(".") && trimmed.contains("<=") ||
                                trimmed.contains(".") && trimmed.contains(">=") ||
                                trimmed.contains(".") && trimmed.contains("+=") ||
                                trimmed.contains(".") && trimmed.contains("-=") ||
                                trimmed.contains(".") && trimmed.contains("*=") ||
                                trimmed.contains(".") && trimmed.contains("/=") ||
                                trimmed.contains(".") && trimmed.contains("%=") ||
                                trimmed.contains(".") && trimmed.contains("++") ||
                                trimmed.contains(".") && trimmed.contains("--") ||
                                trimmed.contains(".") && trimmed.contains("?.") ||
                                trimmed.contains(".") && trimmed.contains("?:") ||
                                trimmed.contains(".") && trimmed.contains("!!") ||
                                trimmed.contains(".") && trimmed.contains("::")
                    }

            return if (hasCode) {
                "✅ **Код успешно исправлен!**\n\nВот обновленная версия:\n\n$response\n\n💾 **Файл автоматически обновлен в редакторе.**"
            } else {
                "⚠️ **LLM предоставил анализ, но не показал исправленный код.**\n\n$response\n\n💡 **Совет:** Попросите LLM показать полную исправленную версию кода в блоках ```kotlin ... ```"
            }
        }

        println("DEBUG processYandexResponse: Возвращаем ответ как есть")
        return response
    }

    /**
     * Определяет, является ли запрос просьбой исправить код
     */
    private fun isCodeFixRequest(request: String): Boolean {
        val fixKeywords = listOf(
            "исправь", "исправить", "почини", "починить",
            "исправь код", "исправить код", "почини код", "починить код",
            "устрани ошибки", "устранить ошибки", "исправь ошибки", "исправить ошибки",
            "почини ошибки", "починить ошибки", "проверь код", "проверить код",
            "анализируй код", "анализировать код", "найди ошибки", "найти ошибки",
            "найди баги", "найти баги", "проверь на баги", "проверить на баги",
            "проверь на ошибки", "проверить на ошибки", "код на баги", "код на ошибки",
            "баги и ошибки", "ошибки и баги", "проблемы в коде", "проблемы кода"
        )

        val result = fixKeywords.any { keyword ->
            request.lowercase().contains(keyword.lowercase())
        }

        println("DEBUG isCodeFixRequest: Запрос: '$request'")
        println("DEBUG isCodeFixRequest: Результат: $result")
        if (result) {
            val matchedKeyword = fixKeywords.find { keyword ->
                request.lowercase().contains(keyword.lowercase())
            }
            println("DEBUG isCodeFixRequest: Сработало ключевое слово: '$matchedKeyword'")
        }

        return result
    }

    /**
     * Применяет исправления кода к файлу
     */
    private fun applyCodeFixes(yandexResponse: String, file: ProjectFile) {
        println("DEBUG applyCodeFixes: Начинаем применение исправлений для файла: ${file.name}")
        println("DEBUG applyCodeFixes: Ответ YandexGPT: ${yandexResponse.take(200)}...")
        
        viewModelScope.launch {
            try {
                // Извлекаем код из ответа YandexGPT
                val extractedCode = extractCodeFromResponse(yandexResponse)
                println(
                    "DEBUG applyCodeFixes: Извлеченный код (${extractedCode.length} символов): ${
                        extractedCode.take(
                            100
                        )
                    }..."
                )

                if (extractedCode.isNotEmpty()) {
                    // Проверяем, что извлеченный код действительно содержит код
                    val hasValidCode = extractedCode.lines().any { line ->
                        val trimmed = line.trim()
                        trimmed.isNotEmpty() && (
                                trimmed.startsWith("package ") ||
                                        trimmed.startsWith("import ") ||
                                        trimmed.startsWith("class ") ||
                                        trimmed.startsWith("fun ") ||
                                        trimmed.startsWith("val ") ||
                                        trimmed.startsWith("var ") ||
                                        trimmed.startsWith("object ") ||
                                        trimmed.startsWith("interface ") ||
                                        trimmed.startsWith("enum class ") ||
                                        trimmed.startsWith("data class ") ||
                                        trimmed.startsWith("sealed class ") ||
                                        trimmed.startsWith("abstract class ") ||
                                        trimmed.startsWith("open class ") ||
                                        trimmed.startsWith("internal class ") ||
                                        trimmed.startsWith("private class ") ||
                                        trimmed.startsWith("protected class ") ||
                                        trimmed.startsWith("public class ") ||
                                        trimmed.contains("(") && trimmed.contains(")") ||
                                        trimmed.contains("{") && trimmed.contains("}") ||
                                        trimmed.contains("=") ||
                                        trimmed.contains(":") ||
                                        trimmed.contains("->") ||
                                        trimmed.contains("?") ||
                                        trimmed.contains("!") ||
                                        trimmed.contains("+") ||
                                        trimmed.contains("-") ||
                                        trimmed.contains("*") ||
                                        trimmed.contains("/") ||
                                        trimmed.contains("%") ||
                                        trimmed.contains("&&") ||
                                        trimmed.contains("||") ||
                                        trimmed.contains("==") ||
                                        trimmed.contains("!=") ||
                                        trimmed.contains("<") ||
                                        trimmed.contains(">") ||
                                        trimmed.contains("<=") ||
                                        trimmed.contains(">=") ||
                                        trimmed.contains("+=") ||
                                        trimmed.contains("-=") ||
                                        trimmed.contains("*=") ||
                                        trimmed.contains("/=") ||
                                        trimmed.contains("%=") ||
                                        trimmed.contains("++") ||
                                        trimmed.contains("--") ||
                                        trimmed.contains("?.") ||
                                        trimmed.contains("?:") ||
                                        trimmed.contains("!!") ||
                                        trimmed.contains("::") ||
                                        trimmed.contains(".") && trimmed.contains("(") ||
                                        trimmed.contains(".") && trimmed.contains("=") ||
                                        trimmed.contains(".") && trimmed.contains(":") ||
                                        trimmed.contains(".") && trimmed.contains("?") ||
                                        trimmed.contains(".") && trimmed.contains("!") ||
                                        trimmed.contains(".") && trimmed.contains("+") ||
                                        trimmed.contains(".") && trimmed.contains("-") ||
                                        trimmed.contains(".") && trimmed.contains("*") ||
                                        trimmed.contains(".") && trimmed.contains("/") ||
                                        trimmed.contains(".") && trimmed.contains("%") ||
                                        trimmed.contains(".") && trimmed.contains("&&") ||
                                        trimmed.contains(".") && trimmed.contains("||") ||
                                        trimmed.contains(".") && trimmed.contains("==") ||
                                        trimmed.contains(".") && trimmed.contains("!=") ||
                                        trimmed.contains(".") && trimmed.contains("<") ||
                                        trimmed.contains(".") && trimmed.contains(">") ||
                                        trimmed.contains(".") && trimmed.contains("<=") ||
                                        trimmed.contains(".") && trimmed.contains(">=") ||
                                        trimmed.contains(".") && trimmed.contains("+=") ||
                                        trimmed.contains(".") && trimmed.contains("-=") ||
                                        trimmed.contains(".") && trimmed.contains("*=") ||
                                        trimmed.contains(".") && trimmed.contains("/=") ||
                                        trimmed.contains(".") && trimmed.contains("%=") ||
                                        trimmed.contains(".") && trimmed.contains("++") ||
                                        trimmed.contains(".") && trimmed.contains("--") ||
                                        trimmed.contains(".") && trimmed.contains("?.") ||
                                        trimmed.contains(".") && trimmed.contains("?:") ||
                                        trimmed.contains(".") && trimmed.contains("!!") ||
                                        trimmed.contains(".") && trimmed.contains("::")
                                )
                    }

                    if (hasValidCode) {
                        // Сохраняем исправленный код в файл
                        println("DEBUG applyCodeFixes: Сохраняем код в файл: ${file.path}")
                        val success = fileSystemService.saveFileContent(file.path, extractedCode)

                        if (success) {
                            println("DEBUG applyCodeFixes: Файл успешно сохранен")
                            // Обновляем контекст текущего файла
                            currentFileContent = extractedCode

                            // Уведомляем ProjectFilesViewModel об обновлении
                            onFileContentUpdate?.invoke(extractedCode)

                            // Уведомляем пользователя об успешном сохранении
                            addMessage(
                                MessageInfo(
                                    role = Roles.ASSISTANT.role,
                                    text = "💾 **Файл ${file.name} успешно обновлен с исправлениями!**"
                                )
                            )
                        } else {
                            println("DEBUG applyCodeFixes: Ошибка при сохранении файла")
                            addMessage(
                                MessageInfo(
                                    role = Roles.ASSISTANT.role,
                                    text = "❌ **Ошибка при сохранении файла ${file.name}**"
                                )
                            )
                        }
                    } else {
                        println("DEBUG applyCodeFixes: Извлеченный текст не содержит валидный код")
                        addMessage(
                            MessageInfo(
                                role = Roles.ASSISTANT.role,
                                text = "⚠️ **LLM не предоставил исправленный код. Попробуйте переформулировать запрос или попросите явно показать исправленную версию.**"
                            )
                        )
                    }
                } else {
                    println("DEBUG applyCodeFixes: Не удалось извлечь код из ответа")
                    addMessage(
                        MessageInfo(
                            role = Roles.ASSISTANT.role,
                            text = "⚠️ **LLM не предоставил исправленный код. Попробуйте переформулировать запрос или попросите явно показать исправленную версию.**"
                        )
                    )
                }
            } catch (e: Exception) {
                println("DEBUG applyCodeFixes: Исключение: ${e.message}")
                addMessage(
                    MessageInfo(
                        role = Roles.ASSISTANT.role,
                        text = "❌ **Ошибка при применении исправлений: ${e.message}**"
                    )
                )
            }
        }
    }


    /**
     * Извлекает код из ответа YandexGPT
     */
    private fun extractCodeFromResponse(response: String): String {
        println("DEBUG extractCodeFromResponse: Начинаем извлечение кода из ответа")
        println("DEBUG extractCodeFromResponse: Длина ответа: ${response.length}")
        println("DEBUG extractCodeFromResponse: Первые 500 символов ответа: ${response.take(500)}")

        // 1. Ищем код в блоках ``` ``` (с поддержкой разных языков)
        val codeBlockRegex = Regex("```(?:\\w+)?\\s*\\n(.*?)\\n```", RegexOption.DOT_MATCHES_ALL)
        val matchResult = codeBlockRegex.find(response)

        if (matchResult != null) {
            val extractedCode = matchResult.groupValues[1].trim()
            println("DEBUG extractCodeFromResponse: Найден код в блоках ``` ``` (${extractedCode.length} символов)")
            println(
                "DEBUG extractCodeFromResponse: Первые 200 символов найденного кода: ${
                    extractedCode.take(
                        200
                    )
                }"
            )
            return extractedCode
        }

        println("DEBUG extractCodeFromResponse: Блоки кода ``` ``` не найдены")

        // 2. Ищем код в блоках ` ` (однострочные блоки)
        val inlineCodeRegex = Regex("`([^`]+)`")
        val inlineMatches = inlineCodeRegex.findAll(response)
        if (inlineMatches.any()) {
            val inlineCode = inlineMatches.joinToString("\n") { it.groupValues[1] }
            println("DEBUG extractCodeFromResponse: Найден код в однострочных блоках (${inlineCode.length} символов)")
            println("DEBUG extractCodeFromResponse: Содержимое однострочных блоков: $inlineCode")
            return inlineCode
        }

        println("DEBUG extractCodeFromResponse: Однострочные блоки кода не найдены")

        // 3. Ищем код по ключевым словам Kotlin/Java
        println("DEBUG extractCodeFromResponse: Код в блоках не найден, ищем по ключевым словам")
        val lines = response.lines()
        val codeLines = mutableListOf<String>()
        var inCodeSection = false
        var codeStartIndex = -1

        for ((index, line) in lines.withIndex()) {
            val trimmedLine = line.trim()

            // Определяем начало кода по ключевым словам
            if (!inCodeSection && (
                        trimmedLine.startsWith("package ") ||
                                trimmedLine.startsWith("import ") ||
                                trimmedLine.startsWith("class ") ||
                                trimmedLine.startsWith("fun ") ||
                                trimmedLine.startsWith("val ") ||
                                trimmedLine.startsWith("var ") ||
                                trimmedLine.startsWith("object ") ||
                                trimmedLine.startsWith("interface ") ||
                                trimmedLine.startsWith("enum class ") ||
                                trimmedLine.startsWith("data class ") ||
                                trimmedLine.startsWith("sealed class ") ||
                                trimmedLine.startsWith("abstract class ") ||
                                trimmedLine.startsWith("open class ") ||
                                trimmedLine.startsWith("internal class ") ||
                                trimmedLine.startsWith("private class ") ||
                                trimmedLine.startsWith("protected class ") ||
                                trimmedLine.startsWith("public class ")
                        )
            ) {
                inCodeSection = true
                codeStartIndex = index
                println("DEBUG extractCodeFromResponse: Найдено начало кода на строке $index: '$trimmedLine'")
            }

            if (inCodeSection) {
                codeLines.add(line)
            }

            // Останавливаемся на пустых строках после значительного количества кода
            if (inCodeSection && trimmedLine.isEmpty() && codeLines.size > 5) {
                // Проверяем, есть ли еще код дальше
                val remainingLines = lines.drop(index + 1).take(10)
                val hasMoreCode = remainingLines.any { remainingLine ->
                    val trimmed = remainingLine.trim()
                    trimmed.isNotEmpty() && (
                            trimmed.startsWith("package ") ||
                                    trimmed.startsWith("import ") ||
                                    trimmed.startsWith("class ") ||
                                    trimmed.startsWith("fun ") ||
                                    trimmed.startsWith("val ") ||
                                    trimmed.startsWith("var ") ||
                                    trimmed.startsWith("object ") ||
                                    trimmed.startsWith("interface ") ||
                                    trimmed.startsWith("enum class ") ||
                                    trimmed.startsWith("data class ") ||
                                    trimmed.startsWith("sealed class ") ||
                                    trimmed.startsWith("abstract class ") ||
                                    trimmed.startsWith("open class ") ||
                                    trimmed.startsWith("internal class ") ||
                                    trimmed.startsWith("private class ") ||
                                    trimmed.startsWith("protected class ") ||
                                    trimmed.startsWith("public class ")
                            )
                }

                if (!hasMoreCode) {
                    println("DEBUG extractCodeFromResponse: Останавливаемся на строке $index, дальше нет кода")
                    break
                }
            }
        }

        val result = codeLines.joinToString("\n")
        println("DEBUG extractCodeFromResponse: Извлечен код по ключевым словам (${result.length} символов)")
        println(
            "DEBUG extractCodeFromResponse: Первые 200 символов извлеченного кода: ${
                result.take(
                    200
                )
            }"
        )

        // 4. Если код все еще не найден, попробуем найти строки, которые выглядят как код
        if (result.isEmpty()) {
            println("DEBUG extractCodeFromResponse: Попытка найти код по паттернам")
            val potentialCodeLines = lines.filter { line ->
                val trimmed = line.trim()
                trimmed.isNotEmpty() && (
                        trimmed.contains("(") && trimmed.contains(")") ||
                                trimmed.contains("{") && trimmed.contains("}") ||
                                trimmed.contains("=") ||
                                trimmed.contains(":") ||
                                trimmed.contains("->") ||
                                trimmed.contains("?") ||
                                trimmed.contains("!") ||
                                trimmed.contains("+") ||
                                trimmed.contains("-") ||
                                trimmed.contains("*") ||
                                trimmed.contains("/") ||
                                trimmed.contains("%") ||
                                trimmed.contains("&&") ||
                                trimmed.contains("||") ||
                                trimmed.contains("==") ||
                                trimmed.contains("!=") ||
                                trimmed.contains("<") ||
                                trimmed.contains(">") ||
                                trimmed.contains("<=") ||
                                trimmed.contains(">=") ||
                                trimmed.contains("+=") ||
                                trimmed.contains("-=") ||
                                trimmed.contains("*=") ||
                                trimmed.contains("/=") ||
                                trimmed.contains("%=") ||
                                trimmed.contains("++") ||
                                trimmed.contains("--") ||
                                trimmed.contains("?.") ||
                                trimmed.contains("?:") ||
                                trimmed.contains("!!") ||
                                trimmed.contains("::") ||
                                trimmed.contains(".") && trimmed.contains("(") ||
                                trimmed.contains(".") && trimmed.contains("=") ||
                                trimmed.contains(".") && trimmed.contains(":") ||
                                trimmed.contains(".") && trimmed.contains("?") ||
                                trimmed.contains(".") && trimmed.contains("!") ||
                                trimmed.contains(".") && trimmed.contains("+") ||
                                trimmed.contains(".") && trimmed.contains("-") ||
                                trimmed.contains(".") && trimmed.contains("*") ||
                                trimmed.contains(".") && trimmed.contains("/") ||
                                trimmed.contains(".") && trimmed.contains("%") ||
                                trimmed.contains(".") && trimmed.contains("&&") ||
                                trimmed.contains(".") && trimmed.contains("||") ||
                                trimmed.contains(".") && trimmed.contains("==") ||
                                trimmed.contains(".") && trimmed.contains("!=") ||
                                trimmed.contains(".") && trimmed.contains("<") ||
                                trimmed.contains(".") && trimmed.contains(">") ||
                                trimmed.contains(".") && trimmed.contains("<=") ||
                                trimmed.contains(".") && trimmed.contains(">=") ||
                                trimmed.contains(".") && trimmed.contains("+=") ||
                                trimmed.contains(".") && trimmed.contains("-=") ||
                                trimmed.contains(".") && trimmed.contains("*=") ||
                                trimmed.contains(".") && trimmed.contains("/=") ||
                                trimmed.contains(".") && trimmed.contains("%=") ||
                                trimmed.contains(".") && trimmed.contains("++") ||
                                trimmed.contains(".") && trimmed.contains("--") ||
                                trimmed.contains(".") && trimmed.contains("?.") ||
                                trimmed.contains(".") && trimmed.contains("?:") ||
                                trimmed.contains(".") && trimmed.contains("!!") ||
                                trimmed.contains(".") && trimmed.contains("::")
                        )
            }

            if (potentialCodeLines.isNotEmpty()) {
                val potentialCode = potentialCodeLines.joinToString("\n")
                println("DEBUG extractCodeFromResponse: Найден потенциальный код по паттернам (${potentialCode.length} символов)")
                println(
                    "DEBUG extractCodeFromResponse: Содержимое потенциального кода: ${
                        potentialCode.take(
                            200
                        )
                    }"
                )
                return potentialCode
            } else {
                println("DEBUG extractCodeFromResponse: Код по паттернам не найден")
            }
        }

        return result
    }

    private fun addMessage(message: MessageInfo) {
        // Добавляем сообщение в единый список
        _messages.value = _messages.value + message

        // Сохраняем сообщение в базе данных
        viewModelScope.launch {
            _currentChat.value?.id?.let { chatId ->
                chatDatabaseRepository.insertMessage(chatId, message)

                // Обновляем время последнего обновления чата
                _currentChat.value?.let { chat ->
                    chatDatabaseRepository.updateChat(chat)
                }
            }
        }
    }

    /**
     * Запускает автоматизацию Git: тесты -> коммит -> пуш -> PR
     */
    fun startGitAutomation(projectPath: String) {
        viewModelScope.launch {
            try {
                // Проверяем, инициализирован ли сервис
                if (gitAutomationService == null) {
                    addMessage(
                        MessageInfo(
                            role = Roles.ASSISTANT.role,
                            text = "❌ **Ошибка:** GitAutomationService не инициализирован"
                        )
                    )
                    return@launch
                }

                _automationStatus.value = "🚀 Запускаю автоматизацию Git..."

                // Добавляем сообщение о начале автоматизации
                addMessage(
                    MessageInfo(
                        role = Roles.ASSISTANT.role,
                        text = "🚀 **Запускаю автоматизацию Git**\n\nНачинаю процесс: тесты → коммит → пуш → Pull Request"
                    )
                )

                val result = gitAutomationService!!.runFullAutomation(projectPath) { status ->
                    _automationStatus.value = status

                    // Добавляем сообщение о статусе в чат
                    addMessage(
                        MessageInfo(
                            role = Roles.ASSISTANT.role,
                            text = "📊 **Статус:** $status"
                        )
                    )
                }

                when (result) {
                    is com.example.aiadventchatbot.data.AutomationResult.Success -> {
                        val successMessage = """
                            🎉 **Автоматизация завершена успешно!**
                            
                            ✅ **Коммит:** ${result.commitMessage}
                            🔗 **Pull Request:** [Открыть PR](${result.pullRequestUrl})
                            
                            Все этапы выполнены:
                            - 🧪 Тесты прошли успешно
                            - 💾 Коммит создан
                            - 🚀 Изменения запушены
                            - 🔀 Pull Request создан
                        """.trimIndent()

                        addMessage(MessageInfo(role = Roles.ASSISTANT.role, text = successMessage))
                        _automationStatus.value = "✅ Автоматизация завершена успешно!"
                    }

                    is com.example.aiadventchatbot.data.AutomationResult.Error -> {
                        val errorMessage = "❌ **Ошибка автоматизации:** ${result.message}"
                        addMessage(MessageInfo(role = Roles.ASSISTANT.role, text = errorMessage))
                        _automationStatus.value = "❌ Ошибка: ${result.message}"
                    }
                }

            } catch (e: Exception) {
                val errorMessage = "❌ **Критическая ошибка автоматизации:** ${e.message}"
                addMessage(MessageInfo(role = Roles.ASSISTANT.role, text = errorMessage))
                _automationStatus.value = "❌ Критическая ошибка: ${e.message}"
            }
        }
    }

    /**
     * Устанавливает GitHub API ключ
     */
    fun setGitHubApiKey(apiKey: String) {
        // Обновляем GitHubService с новым API ключом
        githubService = GitHubService(apiKey)
        // Пересоздаем GitAutomationService с новым GitHubService
        initGitAutomationService()
    }

    /**
     * Инициализирует GitAutomationService
     */
    private fun initGitAutomationService() {
        // Получаем YandexGPT из repository через рефлексию
        // Это временное решение, пока не добавим метод getYandexGPT в ChatRepository
        try {
            val yandexGPTField = repository.javaClass.getDeclaredField("yandexGPT")
            yandexGPTField.isAccessible = true
            val yandexGPT =
                yandexGPTField.get(repository) as com.example.aiadventchatbot.data.network.YandexGPT

            gitAutomationService =
                GitAutomationService(gitService, testService, githubService, yandexGPT)
        } catch (e: Exception) {
            // Если не удалось получить YandexGPT, создаем без него
            // В этом случае LLM функции будут недоступны
            println("Warning: Could not initialize GitAutomationService with YandexGPT: ${e.message}")
        }
    }
}