package com.example.aiadventchatbot.data

import com.example.aiadventchatbot.models.FileChange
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
     * Получает детальную информацию об изменениях в файлах
     */
    suspend fun getFileChanges(projectPath: String): List<FileChange> =
        withContext(Dispatchers.IO) {
            try {
                val changedFiles = getChangedFiles(projectPath)
                val changes = mutableListOf<FileChange>()

                for (filePath in changedFiles) {
                    val file = File(projectPath, filePath)
                    if (file.exists()) {
                        val diff = getFileDiff(projectPath, filePath)
                        val currentContent = getFileContent(projectPath, filePath)
                        val previousContent = getPreviousFileContent(projectPath, filePath)

                        changes.add(
                            FileChange(
                                filePath = filePath,
                                status = getFileStatus(projectPath, filePath),
                                diff = diff,
                                currentContent = currentContent,
                                previousContent = previousContent,
                                fileSize = file.length(),
                                isBinary = isBinaryFile(filePath)
                            )
                        )
                    }
                }

                changes
            } catch (e: Exception) {
                emptyList()
            }
        }

    /**
     * Получает diff для конкретного файла
     */
    private suspend fun getFileDiff(projectPath: String, filePath: String): String =
        withContext(Dispatchers.IO) {
            try {
                val process = ProcessBuilder("git", "diff", filePath)
                    .directory(File(projectPath))
                    .start()

                val output = process.inputStream.bufferedReader().readText()
                process.waitFor()

                output.ifBlank { "Файл новый или полностью изменен" }
            } catch (e: Exception) {
                "Не удалось получить diff: ${e.message}"
            }
        }

    /**
     * Получает текущее содержимое файла
     */
    private suspend fun getFileContent(projectPath: String, filePath: String): String =
        withContext(Dispatchers.IO) {
            try {
                val file = File(projectPath, filePath)
                if (file.exists()) {
                    file.readText()
                } else {
                    "Файл не существует"
                }
            } catch (e: Exception) {
                "Не удалось прочитать файл: ${e.message}"
            }
        }

    /**
     * Получает предыдущее содержимое файла (из последнего коммита)
     */
    private suspend fun getPreviousFileContent(projectPath: String, filePath: String): String =
        withContext(Dispatchers.IO) {
            try {
                val process = ProcessBuilder("git", "show", "HEAD:$filePath")
                    .directory(File(projectPath))
                    .start()

                val output = process.inputStream.bufferedReader().readText()
                val exitCode = process.waitFor()

                if (exitCode == 0) output else "Файл не был в предыдущем коммите"
            } catch (e: Exception) {
                "Не удалось получить предыдущую версию: ${e.message}"
            }
        }

    /**
     * Получает статус файла (modified, added, deleted)
     */
    private suspend fun getFileStatus(projectPath: String, filePath: String): String =
        withContext(Dispatchers.IO) {
            try {
                val process = ProcessBuilder("git", "status", "--porcelain", filePath)
                    .directory(File(projectPath))
                    .start()

                val output = process.inputStream.bufferedReader().readText()
                process.waitFor()

                when {
                    output.startsWith("M ") -> "modified"
                    output.startsWith("A ") -> "added"
                    output.startsWith("D ") -> "deleted"
                    output.startsWith("R ") -> "renamed"
                    output.startsWith("C ") -> "copied"
                    else -> "unknown"
                }
            } catch (e: Exception) {
                "unknown"
            }
        }

    /**
     * Проверяет, является ли файл бинарным
     */
    private fun isBinaryFile(filePath: String): Boolean {
        val binaryExtensions = setOf(
            "png", "jpg", "jpeg", "gif", "bmp", "ico", "svg",
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "zip", "rar", "7z", "tar", "gz", "bz2",
            "exe", "dll", "so", "dylib", "jar", "war",
            "mp3", "mp4", "avi", "mov", "wmv", "flv"
        )

        val extension = filePath.substringAfterLast('.', "").lowercase()
        return binaryExtensions.contains(extension)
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
