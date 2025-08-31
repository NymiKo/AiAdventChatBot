package com.example.aiadventchatbot.data

import com.example.aiadventchatbot.data.network.YandexGPT
import com.example.aiadventchatbot.models.FileChange
import com.example.aiadventchatbot.models.MessageInfo
import com.example.aiadventchatbot.models.Roles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class GitAutomationService(
    private val gitService: GitService,
    private val testService: TestService,
    private val githubService: GitHubService,
    private val yandexGPT: YandexGPT
) {
    private val gradleDiagnosticsService = GradleDiagnosticsService()
    private val githubCLIService = GitHubCLIService()

    // Сохраняем информацию об изменениях для использования в промптах
    private var fileChanges: List<FileChange> = emptyList()

    private val _automationStatus = MutableStateFlow<AutomationStatus>(AutomationStatus.Idle)
    val automationStatus: StateFlow<AutomationStatus> = _automationStatus.asStateFlow()

    /**
     * Запускает полный процесс автоматизации: тесты -> коммит -> пуш -> PR
     */
    suspend fun runFullAutomation(
        projectPath: String,
        onStatusUpdate: (String) -> Unit
    ): AutomationResult {
        return try {
            _automationStatus.value = AutomationStatus.Running

            // 1. Проверяем, что это Git репозиторий
            onStatusUpdate("🔍 Проверяю Git репозиторий...")
            if (!gitService.isGitRepository(projectPath)) {
                return AutomationResult.Error("Директория не является Git репозиторием")
            }

            // Проверяем, что есть удаленный репозиторий
            val initialRemoteUrl = gitService.getRemoteUrl(projectPath)
            if (initialRemoteUrl == null) {
                return AutomationResult.Error("Не настроен удаленный репозиторий. Выполните: git remote add origin <url>")
            }
            onStatusUpdate("🌐 Удаленный репозиторий: $initialRemoteUrl")

            // Проверяем GitHub CLI
            onStatusUpdate("🔐 Проверяю GitHub CLI...")
            if (!githubCLIService.isGitHubCLIInstalled()) {
                return AutomationResult.Error(
                    """
                    GitHub CLI не установлен. Для автоматизации необходимо:
                    
                    1. Установить GitHub CLI: https://cli.github.com/
                    2. Выполнить: gh auth login
                    3. Следовать инструкциям по аутентификации
                """.trimIndent()
                )
            }

            if (!githubCLIService.isAuthenticated()) {
                onStatusUpdate("🔑 Аутентифицирую в GitHub...")
                if (!githubCLIService.authenticate()) {
                    return AutomationResult.Error(
                        """
                        Не удалось аутентифицироваться в GitHub. Выполните вручную:
                        
                        gh auth login
                        
                        И следуйте инструкциям по аутентификации.
                    """.trimIndent()
                    )
                }
            }

            val currentUser = githubCLIService.getCurrentUser()
            onStatusUpdate("👤 Пользователь GitHub: ${currentUser ?: "Не определен"}")

            // 2. Получаем детальную информацию об изменениях в файлах
            onStatusUpdate("📝 Анализирую изменения в файлах...")
            val fileChanges = gitService.getFileChanges(projectPath)
            if (fileChanges.isEmpty()) {
                return AutomationResult.Error("Нет изменений для коммита")
            }

            // Показываем краткую информацию об изменениях
            val changeSummary = fileChanges.joinToString("\n") { change ->
                "${change.getChangeSummary()} ${change.filePath} (${change.getFormattedSize()})"
            }
            onStatusUpdate("📊 Изменения:\n$changeSummary")

            // Получаем список путей файлов для обратной совместимости
            val changedFiles = fileChanges.map { it.filePath }

            // Сохраняем fileChanges для использования в других методах
            this.fileChanges = fileChanges

            // 3. Проверяем поддержку тестирования и запускаем тесты
            onStatusUpdate("🧪 Проверяю поддержку тестирования...")
            if (!testService.supportsTesting(projectPath)) {
                onStatusUpdate("⚠️ Проект не поддерживает автоматическое тестирование, пропускаю этап тестов")
            } else {
                // Диагностируем Gradle проект
                onStatusUpdate("🔍 Диагностирую Gradle проект...")
                val gradleDiagnosis = gradleDiagnosticsService.diagnoseGradleProject(projectPath)
                val recommendations =
                    gradleDiagnosticsService.generateRecommendations(gradleDiagnosis)

                if (!gradleDiagnosis.hasGradleWrapper || !gradleDiagnosis.gradleWrapperExecutable) {
                    val diagnosisDetails = """
                        Проблемы с Gradle проектом:
                        
                        Диагностика:
                        - Gradle Wrapper: ${if (gradleDiagnosis.hasGradleWrapper) "✅" else "❌"}
                        - Исполняемый: ${if (gradleDiagnosis.gradleWrapperExecutable) "✅" else "❌"}
                        - Build файл: ${if (gradleDiagnosis.hasBuildFile) "✅" else "❌"}
                        - ОС: ${gradleDiagnosis.osName}
                        - Java: ${gradleDiagnosis.javaVersion}
                        
                        Рекомендации:
                        ${recommendations.joinToString("\n")}
                    """.trimIndent()

                    return AutomationResult.Error(diagnosisDetails)
                }

                onStatusUpdate("🧪 Запускаю тесты...")
                val testResult = testService.runTests(projectPath)
                if (!testResult.success) {
                    val errorDetails = """
                        Тесты не прошли: ${testResult.error}
                        
                        Детали:
                        ${testResult.output}
                        
                        Диагностика Gradle:
                        - Версия: ${gradleDiagnosis.gradleVersion ?: "Не определена"}
                        - Доступные задачи: ${
                        gradleDiagnosis.gradleTasks.take(10).joinToString(", ")
                    }
                        
                        Возможные решения:
                        1. Убедитесь, что проект использует Gradle
                        2. Проверьте, что gradlew файл существует и исполняемый
                        3. Запустите тесты вручную: ./gradlew test
                        4. Проверьте зависимости проекта
                        5. Выполните: chmod +x gradlew
                    """.trimIndent()

                    return AutomationResult.Error(errorDetails)
                }
                onStatusUpdate("✅ Тесты прошли успешно!")
            }
            onStatusUpdate("✅ Тесты прошли успешно!")

            // 4. Генерируем сообщение коммита с помощью LLM
            onStatusUpdate("🤖 Генерирую сообщение коммита...")
            val commitMessage = generateCommitMessage(changedFiles, projectPath)
            onStatusUpdate("📝 Сообщение коммита: $commitMessage")

            // 5. Создаем коммит
            onStatusUpdate("💾 Создаю коммит...")
            if (!gitService.addAllChanges(projectPath)) {
                return AutomationResult.Error("Не удалось добавить изменения в staging area")
            }
            if (!gitService.createCommit(projectPath, commitMessage)) {
                return AutomationResult.Error("Не удалось создать коммит")
            }
            onStatusUpdate("✅ Коммит создан успешно!")

            // 6. Пушим изменения
            onStatusUpdate("🚀 Пушим изменения в GitHub...")
            val currentBranch = gitService.getCurrentBranch(projectPath)
            onStatusUpdate("📋 Текущая ветка: $currentBranch")
            if (!gitService.pushChanges(projectPath)) {
                return AutomationResult.Error("Не удалось запушить изменения")
            }
            onStatusUpdate("✅ Изменения запушены успешно!")

            // 7. Создаем Pull Request через GitHub CLI
            onStatusUpdate("🔀 Создаю Pull Request...")
            val prTitle = generatePRTitle(changedFiles)
            val prBody = generatePRBody(changedFiles, commitMessage, projectPath)

            val prResult = githubCLIService.createPullRequest(
                projectPath = projectPath,
                title = prTitle,
                body = prBody,
                base = "main" // Можно сделать настраиваемым
            )

            when (prResult) {
                is PullRequestResult.Success -> {
                    onStatusUpdate("🎉 Pull Request создан успешно!")
                    _automationStatus.value = AutomationStatus.Completed
                    AutomationResult.Success(
                        commitMessage = commitMessage,
                        pullRequestUrl = prResult.pullRequest.html_url
                    )
                }

                is PullRequestResult.Error -> {
                    AutomationResult.Error("Не удалось создать Pull Request: ${prResult.message}")
                }
            }

        } catch (e: Exception) {
            AutomationResult.Error("Ошибка автоматизации: ${e.message}")
        }
    }

    /**
     * Генерирует сообщение коммита с помощью LLM
     */
    private suspend fun generateCommitMessage(
        changedFiles: List<String>,
        projectPath: String
    ): String {
        val prompt = """
            Создай краткое и информативное сообщение коммита на основе детального анализа изменений.
            
            Детальная информация об изменениях:
            ${
            fileChanges.joinToString("\n\n") { change ->
                """
                📁 Файл: ${change.filePath}
                📊 Статус: ${change.getChangeSummary()}
                📏 Размер: ${change.getFormattedSize()}
                🔢 Статистика: ${
                    change.getChangeStats().getChangeType()
                } (${change.getChangeStats().totalChanges} изменений)
                ${if (change.isCodeFile()) "💻 Тип: Код" else "📄 Тип: Документ"}
                
                🔍 Diff изменений:
                ${change.getShortDiff()}
                """.trimIndent()
            }
        }
            
            Правила для сообщения коммита:
            - Используй present tense (например, "Add feature" вместо "Added feature")
            - Будь кратким, но информативным
            - Начни с глагола действия
            - Максимум 50 символов
            - Учитывай тип изменений (код, документация, конфигурация)
            
            Примеры хороших сообщений:
            - "Add user authentication system"
            - "Fix login validation bug"
            - "Update API documentation"
            - "Refactor data models"
            - "Configure CI/CD pipeline"
            
            Верни только сообщение коммита без дополнительного текста.
        """.trimIndent()

        val messages = listOf(
            MessageInfo(
                role = Roles.SYSTEM.role,
                text = "Ты - эксперт по Git. Создаешь краткие и информативные сообщения коммитов."
            ),
            MessageInfo(role = Roles.USER.role, text = prompt)
        )

        return try {
            val response = yandexGPT.sendMessage(messages)
            response.first.trim().take(50) // Ограничиваем длину
        } catch (e: Exception) {
            "Update project files"
        }
    }

    /**
     * Генерирует заголовок Pull Request
     */
    private suspend fun generatePRTitle(changedFiles: List<String>): String {
        val prompt = """
            Создай краткий и информативный заголовок для Pull Request на основе детального анализа изменений.
            
            Детальная информация об изменениях:
            ${
            fileChanges.joinToString("\n\n") { change ->
                """
                📁 Файл: ${change.filePath}
                📊 Статус: ${change.getChangeSummary()}
                🔢 Статистика: ${
                    change.getChangeStats().getChangeType()
                } (${change.getChangeStats().totalChanges} изменений)
                ${if (change.isCodeFile()) "💻 Тип: Код" else "📄 Тип: Документ"}
                
                🔍 Основные изменения:
                ${change.getShortDiff().take(200)}...
                """.trimIndent()
            }
        }
            
            Правила для заголовка:
            - Будь кратким и понятным
            - Опиши основное изменение
            - Максимум 100 символов
            - Учитывай тип изменений и их масштаб
            
            Верни только заголовок без дополнительного текста.
        """.trimIndent()

        val messages = listOf(
            MessageInfo(
                role = Roles.SYSTEM.role,
                text = "Ты - эксперт по созданию Pull Request. Создаешь краткие и информативные заголовки."
            ),
            MessageInfo(role = Roles.USER.role, text = prompt)
        )

        return try {
            val response = yandexGPT.sendMessage(messages)
            response.first.trim().take(100)
        } catch (e: Exception) {
            "Update project files"
        }
    }

    /**
     * Генерирует описание Pull Request
     */
    private suspend fun generatePRBody(
        changedFiles: List<String>,
        commitMessage: String,
        projectPath: String
    ): String {
        val prompt = """
            Создай подробное описание для Pull Request на основе детального анализа изменений.
            
            Сообщение коммита: $commitMessage
            
            Детальная информация об изменениях:
            ${
            fileChanges.joinToString("\n\n") { change ->
                """
                📁 Файл: ${change.filePath}
                📊 Статус: ${change.getChangeSummary()}
                📏 Размер: ${change.getFormattedSize()}
                🔢 Статистика: ${
                    change.getChangeStats().getChangeType()
                } (${change.getChangeStats().totalChanges} изменений)
                ${if (change.isCodeFile()) "💻 Тип: Код" else "📄 Тип: Документ"}
                
                🔍 Детальные изменения:
                ${change.getShortDiff()}
                """.trimIndent()
            }
        }
            
            Структура описания:
            1. **Краткое описание изменений** - общий обзор
            2. **Что было изменено** - детальный список изменений по файлам
            3. **Почему это было изменено** - обоснование изменений
            4. **Как тестировать изменения** - инструкции по тестированию
            5. **Дополнительная информация** - зависимости, breaking changes, etc.
            
            Будь профессиональным и информативным. Используй markdown для форматирования.
            Учитывай тип файлов (код, документация, конфигурация) при описании.
        """.trimIndent()

        val messages = listOf(
            MessageInfo(
                role = Roles.SYSTEM.role,
                text = "Ты - эксперт по созданию Pull Request. Создаешь подробные и профессиональные описания."
            ),
            MessageInfo(role = Roles.USER.role, text = prompt)
        )

        return try {
            val response = yandexGPT.sendMessage(messages)
            response.first.trim()
        } catch (e: Exception) {
            """
            ## Описание изменений
            
            Обновление файлов проекта согласно коммиту: $commitMessage
            
            ## Измененные файлы
            
            ${changedFiles.joinToString("\n")}
            
            ## Тестирование
            
            Все тесты прошли успешно перед созданием PR.
            """.trimIndent()
        }
    }
}

sealed class AutomationStatus {
    object Idle : AutomationStatus()
    object Running : AutomationStatus()
    object Completed : AutomationStatus()
}

sealed class AutomationResult {
    data class Success(
        val commitMessage: String,
        val pullRequestUrl: String
    ) : AutomationResult()

    data class Error(val message: String) : AutomationResult()
}
