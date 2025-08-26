package com.example.aiadventchatbot.data

import com.example.aiadventchatbot.models.ProjectFile
import java.io.File
import java.nio.charset.Charset

class FileSystemService {

    fun getProjectFiles(projectPath: String): List<ProjectFile> {
        val projectDir = File(projectPath)
        if (!projectDir.exists() || !projectDir.isDirectory) {
            return emptyList()
        }

        return projectDir.listFiles()
            ?.filter { !it.isHidden }
            ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            ?.map { file ->
                ProjectFile(
                    name = file.name,
                    path = file.absolutePath,
                    isDirectory = file.isDirectory,
                    file = file
                )
            } ?: emptyList()
    }

    fun getFileContent(filePath: String): String? {
        return try {
            val file = File(filePath)
            if (file.exists() && file.isFile && file.canRead()) {
                file.readText(Charset.forName("UTF-8"))
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    fun saveFileContent(filePath: String, content: String): Boolean {
        return try {
            val file = File(filePath)
            if (file.exists() && file.isFile && file.canWrite()) {
                file.writeText(content, Charset.forName("UTF-8"))
                true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    fun getParentDirectory(currentPath: String): String? {
        val currentDir = File(currentPath)
        val parent = currentDir.parentFile
        return if (parent != null && parent.exists()) parent.absolutePath else null
    }

    fun getCurrentDirectoryName(path: String): String {
        return File(path).name
    }
}
