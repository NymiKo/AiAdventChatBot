package com.example.aiadventchatbot.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class GitService {

    /**
     * Проверяет, является ли директория Git репозиторием
     */
    suspend fun isGitRepository(projectPath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val gitDir = File(projectPath, ".git")
            gitDir.exists() && gitDir.isDirectory
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Получает статус Git репозитория
     */
    suspend fun getGitStatus(projectPath: String): String = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("git", "status", "--porcelain")
                .directory(File(projectPath))
                .start()

            val output = process.inputStream.bufferedReader().readText()
            val exitCode = process.waitFor()

            if (exitCode == 0) output else "Error getting git status"
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }

    /**
     * Получает список измененных файлов
     */
    suspend fun getChangedFiles(projectPath: String): List<String> = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("git", "status", "--porcelain")
                .directory(File(projectPath))
                .start()

            val output = process.inputStream.bufferedReader().readText()
            process.waitFor()

            output.lines()
                .filter { it.isNotBlank() }
                .map { it.substring(3) } // Убираем статус файла
                .filter { it != ".idea/" && !it.startsWith(".idea/") } // Исключаем IDE файлы
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Добавляет все изменения в staging area
     */
    suspend fun addAllChanges(projectPath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("git", "add", ".")
                .directory(File(projectPath))
                .start()

            val exitCode = process.waitFor()
            exitCode == 0
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Создает коммит с заданным сообщением
     */
    suspend fun createCommit(projectPath: String, message: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val process = ProcessBuilder("git", "commit", "-m", message)
                    .directory(File(projectPath))
                    .start()

                val exitCode = process.waitFor()
                exitCode == 0
            } catch (e: Exception) {
                false
            }
        }

    /**
     * Пушит изменения в удаленный репозиторий
     */
    suspend fun pushChanges(projectPath: String, branch: String? = null): Boolean =
        withContext(Dispatchers.IO) {
            try {
                // Если ветка не указана, получаем текущую ветку
                val targetBranch = branch ?: getCurrentBranch(projectPath)
                println("DEBUG: Pushing to branch: $targetBranch")
                println("DEBUG: Project path: $projectPath")

                val process = ProcessBuilder("git", "push", "origin", targetBranch)
                    .directory(File(projectPath))
                    .start()

                val output = process.inputStream.bufferedReader().readText()
                val errorOutput = process.errorStream.bufferedReader().readText()
                val exitCode = process.waitFor()

                println("DEBUG: Push exit code: $exitCode")
                println("DEBUG: Push output: $output")
                if (errorOutput.isNotBlank()) {
                    println("DEBUG: Push error output: $errorOutput")
                }

                if (exitCode != 0) {
                    println("DEBUG: Push failed with exit code $exitCode")
                    false
                } else {
                    true
                }
            } catch (e: Exception) {
                println("DEBUG: Push exception: ${e.message}")
                false
            }
        }

    /**
     * Получает текущую ветку
     */
    suspend fun getCurrentBranch(projectPath: String): String = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("git", "branch", "--show-current")
                .directory(File(projectPath))
                .start()

            val output = process.inputStream.bufferedReader().readText().trim()
            process.waitFor()

            if (output.isNotBlank()) output else "main"
        } catch (e: Exception) {
            "main"
        }
    }

    /**
     * Получает URL удаленного репозитория
     */
    suspend fun getRemoteUrl(projectPath: String): String? = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("git", "remote", "get-url", "origin")
                .directory(File(projectPath))
                .start()

            val output = process.inputStream.bufferedReader().readText().trim()
            val exitCode = process.waitFor()

            if (exitCode == 0 && output.isNotBlank()) output else null
        } catch (e: Exception) {
            null
        }
    }
}
