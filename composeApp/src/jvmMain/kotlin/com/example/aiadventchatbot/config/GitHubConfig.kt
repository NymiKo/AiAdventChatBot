package com.example.aiadventchatbot.config

object GitHubConfig {

    /**
     * GitHub Personal Access Token
     *
     * Для получения токена:
     * 1. Перейдите в GitHub Settings -> Developer settings -> Personal access tokens
     * 2. Создайте новый токен с правами repo
     * 3. Скопируйте токен сюда
     *
     * ВНИМАНИЕ: Не коммитьте этот файл с реальным токеном в публичный репозиторий!
     */
    const val GITHUB_API_TOKEN = "API"

    /**
     * GitHub API URL
     */
    const val GITHUB_API_URL = "https://api.github.com"

    /**
     * GitHub API версия
     */
    const val GITHUB_API_VERSION = "application/vnd.github.v3+json"

    /**
     * Проверяет, установлен ли GitHub токен
     */
    fun isTokenConfigured(): Boolean {
        return GITHUB_API_TOKEN.isNotBlank() && GITHUB_API_TOKEN != "your_github_token_here"
    }

    /**
     * Получает GitHub токен
     */
    fun getToken(): String? {
        return if (isTokenConfigured()) GITHUB_API_TOKEN else null
    }
}
