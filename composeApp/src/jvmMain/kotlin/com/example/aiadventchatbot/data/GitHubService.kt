package com.example.aiadventchatbot.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

class GitHubService(
    private val apiKey: String
) {
    private val client: HttpClient by lazy { createHttpClient() }

    /**
     * Создает Pull Request
     */
    suspend fun createPullRequest(
        owner: String,
        repo: String,
        title: String,
        body: String,
        head: String,
        base: String = "main"
    ): PullRequestResult = withContext(Dispatchers.IO) {
        try {
            val request = CreatePullRequestRequest(
                title = title,
                body = body,
                head = head,
                base = base
            )

            val response = client.post("https://api.github.com/repos/$owner/$repo/pulls") {
                header("Authorization", "token $apiKey")
                header("Accept", "application/vnd.github.v3+json")
                contentType(ContentType.Application.Json)
                setBody(request)
            }

            if (response.status == HttpStatusCode.Created) {
                val pullRequest = response.body<PullRequest>()
                PullRequestResult.Success(pullRequest)
            } else {
                val errorBody = response.body<String>()
                PullRequestResult.Error("Failed to create PR: $errorBody")
            }
        } catch (e: Exception) {
            PullRequestResult.Error("Error creating PR: ${e.message}")
        }
    }

    /**
     * Извлекает owner и repo из GitHub URL
     */
    fun extractOwnerAndRepo(gitUrl: String): Pair<String, String>? {
        return try {
            // Поддерживаем разные форматы GitHub URL
            val patterns = listOf(
                Regex("https://github\\.com/([^/]+)/([^/]+?)(\\.git)?$"),
                Regex("git@github\\.com:([^/]+)/([^/]+?)(\\.git)?$")
            )

            for (pattern in patterns) {
                val match = pattern.find(gitUrl)
                if (match != null) {
                    val owner = match.groupValues[1]
                    val repo = match.groupValues[2]
                    return Pair(owner, repo)
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun createHttpClient(): HttpClient {
        return io.ktor.client.HttpClient()
    }
}

@Serializable
data class CreatePullRequestRequest(
    val title: String,
    val body: String,
    val head: String,
    val base: String
)

@Serializable
data class PullRequest(
    val id: Long,
    val number: Int,
    val title: String,
    val body: String,
    val html_url: String,
    val state: String
)

sealed class PullRequestResult {
    data class Success(val pullRequest: PullRequest) : PullRequestResult()
    data class Error(val message: String) : PullRequestResult()
}
