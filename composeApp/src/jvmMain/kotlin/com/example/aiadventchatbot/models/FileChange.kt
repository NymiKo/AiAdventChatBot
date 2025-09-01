package com.example.aiadventchatbot.models

/**
 * Представляет изменения в файле
 */
data class FileChange(
    val filePath: String,
    val status: String, // modified, added, deleted, renamed, copied
    val diff: String,
    val currentContent: String,
    val previousContent: String,
    val fileSize: Long,
    val isBinary: Boolean
) {
    /**
     * Получает краткое описание изменений
     */
    fun getChangeSummary(): String {
        return when (status) {
            "added" -> "➕ Добавлен новый файл"
            "deleted" -> "🗑️ Файл удален"
            "renamed" -> "🔄 Файл переименован"
            "copied" -> "📋 Файл скопирован"
            "modified" -> "✏️ Файл изменен"
            else -> "❓ Неизвестный статус"
        }
    }

    /**
     * Получает размер файла в читаемом формате
     */
    fun getFormattedSize(): String {
        return when {
            fileSize < 1024 -> "$fileSize B"
            fileSize < 1024 * 1024 -> "${fileSize / 1024} KB"
            fileSize < 1024 * 1024 * 1024 -> "${fileSize / (1024 * 1024)} MB"
            else -> "${fileSize / (1024 * 1024 * 1024)} GB"
        }
    }

    /**
     * Проверяет, является ли файл кодом
     */
    fun isCodeFile(): Boolean {
        val codeExtensions = setOf(
            "kt", "java", "py", "js", "ts", "jsx", "tsx", "html", "css", "scss", "sass",
            "cpp", "c", "h", "hpp", "cs", "php", "rb", "go", "rs", "swift", "scala",
            "groovy", "gradle", "xml", "json", "yaml", "yml", "toml", "ini", "conf",
            "sh", "bash", "zsh", "fish", "ps1", "bat", "cmd", "sql", "r", "m", "pl",
            "lua", "dart", "elm", "hs", "ml", "fs", "clj", "edn", "ex", "exs"
        )

        val extension = filePath.substringAfterLast('.', "").lowercase()
        return codeExtensions.contains(extension)
    }

    /**
     * Получает краткий diff для отображения
     */
    fun getShortDiff(): String {
        if (diff.isBlank() || diff == "Файл новый или полностью изменен") {
            return when (status) {
                "added" -> "Новый файл"
                "deleted" -> "Файл удален"
                else -> "Изменения не отображаются"
            }
        }

        // Ограничиваем diff для лучшего отображения
        val lines = diff.lines()
        if (lines.size <= 20) {
            return diff
        }

        val firstLines = lines.take(10)
        val lastLines = lines.takeLast(10)

        return firstLines.joinToString("\n") + "\n... (${lines.size - 20} строк пропущено) ...\n" + lastLines.joinToString(
            "\n"
        )
    }

    /**
     * Получает статистику изменений
     */
    fun getChangeStats(): ChangeStats {
        val addedLines = diff.lines().count { it.startsWith("+") && !it.startsWith("+++") }
        val removedLines = diff.lines().count { it.startsWith("-") && !it.startsWith("---") }

        return ChangeStats(
            addedLines = addedLines,
            removedLines = removedLines,
            totalChanges = addedLines + removedLines
        )
    }
}

/**
 * Статистика изменений в файле
 */
data class ChangeStats(
    val addedLines: Int,
    val removedLines: Int,
    val totalChanges: Int
) {
    fun getChangeType(): String {
        return when {
            addedLines > 0 && removedLines == 0 -> "только добавления"
            addedLines == 0 && removedLines > 0 -> "только удаления"
            addedLines > 0 && removedLines > 0 -> "добавления и удаления"
            else -> "без изменений"
        }
    }
}

