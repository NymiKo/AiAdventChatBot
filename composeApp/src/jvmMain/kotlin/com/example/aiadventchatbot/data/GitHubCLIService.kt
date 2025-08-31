package com.example.aiadventchatbot.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class GitHubCLIService {

    /**
     * Проверяет, установлен ли GitHub CLI
     */
    suspend fun isGitHubCLIInstalled(): Boolean = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("gh", "--version").start()
            val exitCode = process.waitFor()
            exitCode == 0
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Проверяет, аутентифицирован ли пользователь в GitHub CLI
     */
    suspend fun isAuthenticated(): Boolean = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("gh", "auth", "status").start()
            val output = process.inputStream.bufferedReader().readText()
            val exitCode = process.waitFor()

            exitCode == 0 && output.contains("Logged in to github.com")
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Аутентифицирует пользователя через GitHub CLI
     */
    suspend fun authenticate(): Boolean = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("gh", "auth", "login").start()
            val exitCode = process.waitFor()
            exitCode == 0
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Получает информацию о текущем пользователе
     */
    suspend fun getCurrentUser(): String? = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("gh", "api", "user", "--jq", ".login").start()
            val output = process.inputStream.bufferedReader().readText().trim()
            val exitCode = process.waitFor()

            if (exitCode == 0 && output.isNotBlank()) output else null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Создает Pull Request через GitHub CLI
     */
    suspend fun createPullRequest(
        projectPath: String,
        title: String,
        body: String,
        base: String = "main"
    ): PullRequestResult = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder(
                "gh", "pr", "create",
                "--title", title,
                "--body", body,
                "--base", base
            ).directory(File(projectPath)).start()

            val output = process.inputStream.bufferedReader().readText()
            val errorOutput = process.errorStream.bufferedReader().readText()
            val exitCode = process.waitFor()

            if (exitCode == 0) {
                // Извлекаем URL PR из вывода
                val prUrl = extractPRUrl(output)
                if (prUrl != null) {
                    PullRequestResult.Success(
                        PullRequest(
                            id = 0,
                            number = 0,
                            title = title,
                            body = body,
                            html_url = prUrl,
                            state = "open"
                        )
                    )
                } else {
                    PullRequestResult.Error("Не удалось извлечь URL Pull Request")
                }
            } else {
                PullRequestResult.Error("Ошибка создания PR: $errorOutput")
            }
        } catch (e: Exception) {
            PullRequestResult.Error("Исключение при создании PR: ${e.message}")
        }
    }

    /**
     * Извлекает URL Pull Request из вывода GitHub CLI
     */
    private fun extractPRUrl(output: String): String? {
        return output.lines()
            .find { it.contains("https://github.com") && it.contains("/pull/") }
            ?.trim()
    }
}

// Используем существующие классы из GitHubService
