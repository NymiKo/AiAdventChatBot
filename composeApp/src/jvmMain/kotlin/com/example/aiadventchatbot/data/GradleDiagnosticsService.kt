package com.example.aiadventchatbot.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class GradleDiagnosticsService {

    /**
     * Проверяет состояние Gradle в проекте
     */
    suspend fun diagnoseGradleProject(projectPath: String): GradleDiagnosis =
        withContext(Dispatchers.IO) {
            try {
                val gradlewFile = File(projectPath, "gradlew")
                val gradlewBatFile = File(projectPath, "gradlew.bat")
                val buildGradleFile = File(projectPath, "build.gradle")
                val buildGradleKtsFile = File(projectPath, "build.gradle.kts")
                val gradleDir = File(projectPath, ".gradle")

                // Дополнительная диагностика
                val gradleVersion = if (gradlewFile.exists() || gradlewBatFile.exists()) {
                    getGradleVersion(projectPath)
                } else null

                val gradleTasks = if (gradlewFile.exists() || gradlewBatFile.exists()) {
                    getAvailableGradleTasks(projectPath)
                } else emptyList()

                GradleDiagnosis(
                    hasGradleWrapper = gradlewFile.exists() || gradlewBatFile.exists(),
                    hasBuildFile = buildGradleFile.exists() || buildGradleKtsFile.exists(),
                    hasGradleCache = gradleDir.exists(),
                    gradleWrapperExecutable = gradlewFile.exists() && gradlewFile.canExecute(),
                    projectPath = projectPath,
                    osName = System.getProperty("os.name"),
                    javaVersion = System.getProperty("java.version"),
                    javaHome = System.getProperty("java.home"),
                    gradleVersion = gradleVersion,
                    gradleTasks = gradleTasks
                )
            } catch (e: Exception) {
                GradleDiagnosis(
                    hasGradleWrapper = false,
                    hasBuildFile = false,
                    hasGradleCache = false,
                    gradleWrapperExecutable = false,
                    projectPath = projectPath,
                    osName = System.getProperty("os.name"),
                    javaVersion = System.getProperty("java.version"),
                    javaHome = System.getProperty("java.home"),
                    error = e.message
                )
            }
        }

    /**
     * Получает версию Gradle
     */
    private suspend fun getGradleVersion(projectPath: String): String? =
        withContext(Dispatchers.IO) {
            try {
                val gradlewFile = File(projectPath, "gradlew")
                val gradlewBatFile = File(projectPath, "gradlew.bat")

                val gradleCommand = when {
                    gradlewFile.exists() -> "./gradlew"
                    gradlewBatFile.exists() -> "gradlew.bat"
                    else -> return@withContext null
                }

                val process = if (System.getProperty("os.name").lowercase().contains("windows")) {
                    ProcessBuilder("cmd", "/c", gradleCommand, "--version")
                        .directory(File(projectPath))
                        .start()
                } else {
                    ProcessBuilder("sh", "-c", "$gradleCommand --version")
                        .directory(File(projectPath))
                        .start()
                }

                val output = process.inputStream.bufferedReader().readText()
                process.waitFor()

                // Извлекаем версию из вывода
                output.lines()
                    .find { it.contains("Gradle") }
                    ?.let { line ->
                        Regex("Gradle (\\d+\\.\\d+(\\.\\d+)?)").find(line)?.groupValues?.get(1)
                    } ?: null
            } catch (e: Exception) {
                null
            }
        }

    /**
     * Получает доступные Gradle задачи
     */
    private suspend fun getAvailableGradleTasks(projectPath: String): List<String> =
        withContext(Dispatchers.IO) {
            try {
                val gradlewFile = File(projectPath, "gradlew")
                val gradlewBatFile = File(projectPath, "gradlew.bat")

                val gradleCommand = when {
                    gradlewFile.exists() -> "./gradlew"
                    gradlewBatFile.exists() -> "gradlew.bat"
                    else -> return@withContext emptyList()
                }

                val process = if (System.getProperty("os.name").lowercase().contains("windows")) {
                    ProcessBuilder("cmd", "/c", gradleCommand, "tasks", "--all")
                        .directory(File(projectPath))
                        .start()
                } else {
                    ProcessBuilder("sh", "-c", "$gradleCommand tasks --all")
                        .directory(File(projectPath))
                        .start()
                }

                val output = process.inputStream.bufferedReader().readText()
                process.waitFor()

                // Извлекаем задачи из вывода
                output.lines()
                    .filter { it.contains(" - ") }
                    .mapNotNull { line ->
                        Regex("([a-zA-Z]+) - ").find(line)?.groupValues?.get(1)
                    }
                    .distinct()
                    .sorted()
            } catch (e: Exception) {
                emptyList()
            }
        }

    /**
     * Генерирует рекомендации по исправлению проблем
     */
    fun generateRecommendations(diagnosis: GradleDiagnosis): List<String> {
        val recommendations = mutableListOf<String>()

        if (!diagnosis.hasBuildFile) {
            recommendations.add("❌ Проект не является Gradle проектом. Создайте build.gradle или build.gradle.kts файл.")
        }

        if (!diagnosis.hasGradleWrapper) {
            recommendations.add("❌ Gradle Wrapper не найден. Выполните: gradle wrapper")
        }

        if (diagnosis.hasGradleWrapper && !diagnosis.gradleWrapperExecutable) {
            recommendations.add("❌ Gradle Wrapper не исполняемый. Выполните: chmod +x gradlew")
        }

        if (diagnosis.hasGradleWrapper && diagnosis.gradleVersion == null) {
            recommendations.add("⚠️ Не удалось определить версию Gradle. Проверьте права доступа к gradlew.")
        }

        if (diagnosis.error != null) {
            recommendations.add("❌ Ошибка диагностики: ${diagnosis.error}")
        }

        if (recommendations.isEmpty()) {
            recommendations.add("✅ Gradle проект настроен корректно!")
        }

        return recommendations
    }
}

data class GradleDiagnosis(
    val hasGradleWrapper: Boolean,
    val hasBuildFile: Boolean,
    val hasGradleCache: Boolean,
    val gradleWrapperExecutable: Boolean,
    val projectPath: String,
    val osName: String,
    val javaVersion: String,
    val javaHome: String,
    val gradleVersion: String? = null,
    val gradleTasks: List<String> = emptyList(),
    val error: String? = null
)
