package com.example.aiadventchatbot.models

import java.io.File

data class ProjectFile(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val file: File,
    val extension: String = if (isDirectory) "" else file.extension.lowercase(),
    val size: Long = if (isDirectory) 0 else file.length(),
    val lastModified: Long = file.lastModified()
) {
    val isCodeFile: Boolean
        get() = !isDirectory && extension in codeExtensions

    companion object {
        private val codeExtensions = setOf(
            "kt", "java", "xml", "gradle", "kts", "properties",
            "txt", "md", "json", "yml", "yaml", "sh", "bat",
            "cpp", "c", "h", "hpp", "cs", "py", "js", "ts",
            "html", "css", "scss", "sass", "php", "rb", "go",
            "rs", "swift", "dart", "sql"
        )
    }
}
