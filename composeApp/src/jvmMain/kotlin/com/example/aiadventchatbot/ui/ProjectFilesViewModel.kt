package com.example.aiadventchatbot.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.aiadventchatbot.data.FileSystemService
import com.example.aiadventchatbot.models.ProjectFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class ProjectFilesViewModel : ViewModel() {

    private val fileSystemService = FileSystemService()

    // State
    private val _currentPath = MutableStateFlow("")
    val currentPath: StateFlow<String> = _currentPath.asStateFlow()

    private val _projectFiles = MutableStateFlow<List<ProjectFile>>(emptyList())
    val projectFiles: StateFlow<List<ProjectFile>> = _projectFiles.asStateFlow()

    private val _selectedFile = MutableStateFlow<ProjectFile?>(null)
    val selectedFile: StateFlow<ProjectFile?> = _selectedFile.asStateFlow()

    private val _fileContent = MutableStateFlow("")
    val fileContent: StateFlow<String> = _fileContent.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    // Отслеживание изменений в файле
    private val _changedLines = MutableStateFlow<Set<Int>>(emptySet())
    val changedLines: StateFlow<Set<Int>> = _changedLines.asStateFlow()

    private val _originalContent = MutableStateFlow<String>("")
    val originalContent: StateFlow<String> = _originalContent.asStateFlow()

    fun openProject(projectPath: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                val path = File(projectPath).absolutePath
                _currentPath.value = path
                loadProjectFiles(path)
            } catch (e: Exception) {
                _error.value = "Ошибка при открытии проекта: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun navigateToDirectory(path: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                _currentPath.value = path
                loadProjectFiles(path)
                _selectedFile.value = null
                _fileContent.value = ""
            } catch (e: Exception) {
                _error.value = "Ошибка при переходе в папку: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun navigateToParent() {
        val parentPath = fileSystemService.getParentDirectory(_currentPath.value)
        if (parentPath != null) {
            navigateToDirectory(parentPath)
        }
    }

    fun selectFile(file: ProjectFile) {
        if (file.isDirectory) {
            navigateToDirectory(file.path)
        } else if (file.isCodeFile) {
            loadFileContent(file)
        }
    }

    private fun loadProjectFiles(path: String) {
        val files = fileSystemService.getProjectFiles(path)
        _projectFiles.value = files
    }

    private fun loadFileContent(file: ProjectFile) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                val content = fileSystemService.getFileContent(file.path)
                if (content != null) {
                    _selectedFile.value = file
                    _fileContent.value = content
                    _originalContent.value = content
                    _changedLines.value =
                        emptySet() // Сбрасываем изменения при загрузке нового файла
                } else {
                    _error.value = "Не удалось прочитать файл"
                }
            } catch (e: Exception) {
                _error.value = "Ошибка при чтении файла: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun saveFileContent(content: String) {
        val selectedFile = _selectedFile.value
        if (selectedFile != null) {
            viewModelScope.launch {
                _isLoading.value = true
                _error.value = null

                try {
                    val success = fileSystemService.saveFileContent(selectedFile.path, content)
                    if (success) {
                        _fileContent.value = content
                    } else {
                        _error.value = "Не удалось сохранить файл"
                    }
                } catch (e: Exception) {
                    _error.value = "Ошибка при сохранении файла: ${e.message}"
                } finally {
                    _isLoading.value = false
                }
            }
        }
    }

    fun clearError() {
        _error.value = null
    }

    /**
     * Обновляет содержимое файла (например, после исправлений от ИИ)
     */
    fun updateFileContent(newContent: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                val selectedFile = _selectedFile.value
                if (selectedFile != null) {
                    val success = fileSystemService.saveFileContent(selectedFile.path, newContent)
                    if (success) {
                        // Обновляем содержимое файла
                        _fileContent.value = newContent

                        // Вычисляем измененные строки
                        val changedLines = calculateChangedLines(_originalContent.value, newContent)
                        _changedLines.value = changedLines

                        // Показываем уведомление об успешном обновлении
                        _error.value = null
                    } else {
                        _error.value = "Не удалось обновить содержимое файла"
                    }
                }
            } catch (e: Exception) {
                _error.value = "Ошибка при обновлении файла: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Вычисляет номера измененных строк
     */
    private fun calculateChangedLines(originalContent: String, newContent: String): Set<Int> {
        val originalLines = originalContent.lines()
        val newLines = newContent.lines()
        val changedLines = mutableSetOf<Int>()

        val maxLines = maxOf(originalLines.size, newLines.size)

        for (i in 0 until maxLines) {
            val originalLine = if (i < originalLines.size) originalLines[i] else ""
            val newLine = if (i < newLines.size) newLines[i] else ""

            if (originalLine != newLine) {
                changedLines.add(i + 1) // +1 потому что строки нумеруются с 1
            }
        }

        return changedLines
    }
}
