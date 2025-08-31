package com.example.aiadventchatbot.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class TestService {

    /**
     * Запускает тесты проекта
     */
    suspend fun runTests(projectPath: String): TestResult = withContext(Dispatchers.IO) {
        try {
            // Проверяем, есть ли файл build.gradle или build.gradle.kts
            val gradleFile = File(projectPath, "build.gradle.kts")
            val gradleFileOld = File(projectPath, "build.gradle")

            if (!gradleFile.exists() && !gradleFileOld.exists()) {
                return@withContext TestResult(
                    success = false,
                    output = "Gradle файл не найден. Проект не поддерживает автоматический запуск тестов.",
                    error = "No Gradle file found"
                )
            }

            // Запускаем тесты через Gradle Wrapper
            val gradlewFile = File(projectPath, "gradlew")
            val gradlewBatFile = File(projectPath, "gradlew.bat")

            val gradleCommand = when {
                gradlewFile.exists() -> {
                    // Делаем gradlew исполняемым на Unix системах
                    if (!System.getProperty("os.name").lowercase().contains("windows")) {
                        gradlewFile.setExecutable(true)
                    }
                    "./gradlew"
                }

                gradlewBatFile.exists() -> "gradlew.bat"
                else -> "gradle" // Fallback к системному gradle
            }

            println("DEBUG: Using Gradle command: $gradleCommand")
            println("DEBUG: Project path: $projectPath")
            println("DEBUG: Working directory: ${File(projectPath).absolutePath}")

            val process = if (System.getProperty("os.name").lowercase().contains("windows")) {
                ProcessBuilder("cmd", "/c", gradleCommand, "test")
                    .directory(File(projectPath))
                    .start()
            } else {
                ProcessBuilder("sh", "-c", "$gradleCommand test")
                    .directory(File(projectPath))
                    .start()
            }

            val output = process.inputStream.bufferedReader().readText()
            val errorOutput = process.errorStream.bufferedReader().readText()
            val exitCode = process.waitFor()

            val fullOutput = if (errorOutput.isNotBlank()) {
                "$output\n\nError output:\n$errorOutput"
            } else {
                output
            }

            // Более детальная диагностика ошибок
            val errorMessage = when {
                exitCode == 0 -> null
                exitCode == 127 -> "Command not found: $gradleCommand. Please ensure Gradle is installed and accessible."
                exitCode == 126 -> "Permission denied: $gradleCommand. Please check file permissions."
                else -> "Tests failed with exit code $exitCode"
            }

            TestResult(
                success = exitCode == 0,
                output = fullOutput,
                error = errorMessage
            )

        } catch (e: Exception) {
            TestResult(
                success = false,
                output = "Error running tests: ${e.message}",
                error = e.message
            )
        }
    }

    /**
     * Проверяет, поддерживает ли проект тестирование
     */
    suspend fun supportsTesting(projectPath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val gradleFile = File(projectPath, "build.gradle.kts")
            val gradleFileOld = File(projectPath, "build.gradle")

            if (gradleFile.exists() || gradleFileOld.exists()) {
                // Проверяем, есть ли директория с тестами
                val testDir = File(projectPath, "src/test")
                val androidTestDir = File(projectPath, "src/androidTest")
                val commonTestDir = File(projectPath, "src/commonTest")

                testDir.exists() || androidTestDir.exists() || commonTestDir.exists()
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }
}

data class TestResult(
    val success: Boolean,
    val output: String,
    val error: String? = null
)
