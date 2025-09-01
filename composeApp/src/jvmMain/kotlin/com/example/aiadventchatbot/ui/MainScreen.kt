package com.example.aiadventchatbot.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.aiadventchatbot.models.MessageInfo
import com.example.aiadventchatbot.models.ProjectFile
import com.example.aiadventchatbot.models.Roles
import com.example.aiadventchatbot.ui.utils.MarkdownText
import java.io.File

@Composable
fun MainScreen(
    chatViewModel: ChatViewModel,
    projectFilesViewModel: ProjectFilesViewModel
) {
    var isChatOpen by remember { mutableStateOf(false) }
    var showOpenProjectDialog by remember { mutableStateOf(false) }
    var projectPathInput by remember { mutableStateOf("") }

    val currentPath by projectFilesViewModel.currentPath.collectAsState()
    val projectFiles by projectFilesViewModel.projectFiles.collectAsState()
    val selectedFile by projectFilesViewModel.selectedFile.collectAsState()
    val fileContent by projectFilesViewModel.fileContent.collectAsState()
    val isLoading by projectFilesViewModel.isLoading.collectAsState()
    val error by projectFilesViewModel.error.collectAsState()

    // Передаем информацию о текущем файле в ChatViewModel
    LaunchedEffect(selectedFile, fileContent) {
        chatViewModel.updateCurrentFileContext(selectedFile, fileContent)
    }

    // Связываем ChatViewModel с ProjectFilesViewModel для обновления содержимого файла
    LaunchedEffect(Unit) {
        chatViewModel.setFileContentUpdateCallback { newContent ->
            projectFilesViewModel.updateFileContent(newContent)
        }
    }

    // Анимация для выдвижной панели чата
    val chatPanelOffset by animateFloatAsState(
        targetValue = if (isChatOpen) 0f else 1f,
        animationSpec = tween(durationMillis = 300),
        label = "chat_panel_animation"
    )

    LaunchedEffect(Unit) {
        if (currentPath.isEmpty()) {
            showOpenProjectDialog = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Основной контент (файловый менеджер)
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Заголовок
            MainHeader(
                currentPath = currentPath,
                onOpenProject = { showOpenProjectDialog = true },
                onNavigateUp = { projectFilesViewModel.navigateToParent() },
                onToggleChat = { isChatOpen = !isChatOpen },
                onGitAutomation = {
                    chatViewModel.startGitAutomation(currentPath)
                },
                onToggleChatsPanel = { chatViewModel.toggleChatsPanel() }
            )

            // Отображение ошибок
            error?.let { errorMessage ->
                ErrorBanner(
                    message = errorMessage,
                    onDismiss = { projectFilesViewModel.clearError() }
                )
            }

            // Основной контент
            Row(
                modifier = Modifier.weight(1f)
            ) {
                // Файловый менеджер (левая панель)
                FileExplorer(
                    files = projectFiles,
                    currentPath = currentPath,
                    onFileClick = { projectFilesViewModel.selectFile(it) },
                    modifier = Modifier.weight(0.25f)
                )

                // Редактор кода или заглушка (правая панель)
                if (selectedFile != null && selectedFile!!.isCodeFile) {
                    CodeEditor(
                        fileName = selectedFile!!.name,
                        content = fileContent,
                        onContentChange = { projectFilesViewModel.saveFileContent(it) },
                        changedLines = projectFilesViewModel.changedLines.collectAsState().value,
                        modifier = Modifier.weight(0.6f)
                    )
                } else {
                    // Заглушка для не-код файлов или отсутствия выбора
                    Box(
                        modifier = Modifier
                            .weight(0.6f)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (selectedFile != null) "Файл не поддерживается для редактирования" else "Выберите файл для редактирования",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Выдвижная панель чата (справа)
        ChatPanel(
            viewModel = chatViewModel,
            isOpen = isChatOpen,
            onClose = { isChatOpen = false },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset(x = (chatPanelOffset * 400).dp)
                .zIndex(if (isChatOpen) 1f else 0f)
        )

        // Панель чатов (слева)
        ChatsPanel(
            chatViewModel = chatViewModel,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .zIndex(2f)
        )

        // Индикатор загрузки
        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
    }

    // Диалог открытия проекта
    if (showOpenProjectDialog) {
        OpenProjectDialog(
            projectPath = projectPathInput,
            onProjectPathChange = { projectPathInput = it },
            onConfirm = {
                projectFilesViewModel.openProject(projectPathInput)
                showOpenProjectDialog = false
                projectPathInput = ""
            },
            onDismiss = { showOpenProjectDialog = false }
        )
    }
}

@Composable
fun MainHeader(
    currentPath: String,
    onOpenProject: () -> Unit,
    onNavigateUp: () -> Unit,
    onToggleChat: () -> Unit,
    onGitAutomation: () -> Unit,
    onToggleChatsPanel: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onOpenProject) {
                Icon(Icons.Default.FolderOpen, contentDescription = "Открыть проект")
            }

            if (currentPath.isNotEmpty()) {
                IconButton(onClick = onNavigateUp) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Вверх")
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = File(currentPath).name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = currentPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // Кнопка автоматизации Git
            IconButton(
                onClick = onGitAutomation,
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Icon(
                    Icons.Default.Code,
                    contentDescription = "Автоматизация Git",
                    tint = MaterialTheme.colorScheme.secondary
                )
            }

            Text(
                text = "Git Auto",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(end = 16.dp)
            )

            // Кнопка панели чатов
            IconButton(
                onClick = onToggleChatsPanel,
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Chat,
                    contentDescription = "Панель чатов",
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }

            Text(
                text = "Чаты",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(end = 16.dp)
            )

            // Кнопка чата
            IconButton(onClick = onToggleChat) {
                Icon(
                    Icons.AutoMirrored.Filled.Chat,
                    contentDescription = "Открыть чат",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = "AI Агент",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@Composable
fun ChatPanel(
    viewModel: ChatViewModel,
    isOpen: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .width(400.dp)
            .fillMaxHeight()
            .padding(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 8.dp
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Заголовок чата
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "💬 Чат с ИИ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )

                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Закрыть чат")
                }
            }

            // Вкладки чата
            ChatTabs(viewModel = viewModel)

            // Содержимое чата
            ChatContent(
                viewModel = viewModel,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun ChatTabs(viewModel: ChatViewModel) {


    // Заголовок чата
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.SmartToy,
            contentDescription = "AI Агент",
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "🤖 Универсальный AI Агент",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun ChatContent(
    viewModel: ChatViewModel,
    modifier: Modifier = Modifier
) {
    val messages by viewModel.messages.collectAsState()
    val userInput by viewModel.userInput.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()



    Column(
        modifier = modifier
    ) {
        // Список сообщений
        MessagesList(
            messages = messages,
            modifier = Modifier.weight(1f)
        )

        // Поле ввода
        MessageInput(
            value = userInput,
            onValueChange = { viewModel.onUserInputChanged(it) },
            onSendClick = { viewModel.sendMessage() },
            isLoading = isLoading
        )
    }
}

@Composable
fun MessagesList(
    messages: List<MessageInfo>,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.padding(8.dp),
        reverseLayout = true
    ) {
        items(messages.reversed()) { message ->
            MessageBubble(message)
        }
    }
}

@Composable
fun MessageBubble(message: MessageInfo) {
    val isUser = message.role == Roles.VISIBLE_USER.role
    val defaultTextColor =
        if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    val bubbleColor =
        if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val alignment = if (isUser) Alignment.End else Alignment.Start

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp, horizontal = 8.dp),
    ) {
        // Показываем только пользовательские и ассистентские сообщения, скрываем системные
        if (message.isVisible && message.role != Roles.SYSTEM.role) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = bubbleColor
                ),
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .align(alignment)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    val annotatedText =
                        MarkdownText(markdown = message.text, defaultColor = defaultTextColor)
                    Text(
                        text = annotatedText,
                        softWrap = true,
                        lineHeight = 18.sp
                    )

                    // Показываем информацию о токенах только для сообщений ассистента
                    if (!isUser && message.tokenUsage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "📊 Токены: ${message.tokenUsage.inputTextTokens} + ${message.tokenUsage.completionTokens} = ${message.tokenUsage.totalTokens}",
                            fontSize = 11.sp,
                            color = defaultTextColor.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MessageInput(
    value: String,
    onValueChange: (String) -> Unit,
    onSendClick: () -> Unit,
    isLoading: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Введите сообщение...") },
            enabled = !isLoading
        )
        IconButton(
            onClick = onSendClick,
            enabled = value.isNotBlank() && !isLoading
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Отправить")
        }
    }
}

@Composable
fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Error,
                contentDescription = "Ошибка",
                tint = MaterialTheme.colorScheme.onErrorContainer
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )

            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Закрыть",
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
fun FileExplorer(
    files: List<ProjectFile>,
    currentPath: String,
    onFileClick: (ProjectFile) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.padding(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Text(
                text = "Файлы проекта",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(16.dp),
                fontWeight = FontWeight.Bold
            )

            LazyColumn(
                modifier = Modifier.weight(1f)
            ) {
                items(files) { file ->
                    FileItem(
                        file = file,
                        onClick = { onFileClick(file) }
                    )
                }
            }
        }
    }
}

@Composable
fun FileItem(
    file: ProjectFile,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (file.isDirectory) Icons.Default.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
            contentDescription = if (file.isDirectory) "Папка" else "Файл",
            tint = if (file.isDirectory) Color(0xFF1976D2) else Color(0xFF757575),
            modifier = Modifier.size(20.dp)
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = file.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (file.isDirectory) FontWeight.Bold else FontWeight.Normal
            )

            if (!file.isDirectory) {
                Text(
                    text = "${file.size} байт",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (file.isCodeFile) {
            Icon(
                imageVector = Icons.Default.Code,
                contentDescription = "Код",
                tint = Color(0xFF4CAF50),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun CodeEditor(
    fileName: String,
    content: String,
    onContentChange: (String) -> Unit,
    changedLines: Set<Int> = emptySet(),
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.padding(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Code,
                    contentDescription = "Код",
                    tint = Color(0xFF4CAF50)
                )

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = fileName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.weight(1f))

                Icon(
                    imageVector = Icons.Default.Save,
                    contentDescription = "Автосохранение",
                    tint = Color(0xFF4CAF50),
                    modifier = Modifier.size(16.dp)
                )
            }

            // Показываем содержимое файла с подсветкой измененных строк
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                val lines = content.lines()
                items(lines.size) { index ->
                    val lineNumber = index + 1
                    val lineContent = lines[index]
                    val isChanged = changedLines.contains(lineNumber)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (isChanged) Color(0xFFE8F5E8) else Color.Transparent,
                                shape = RoundedCornerShape(4.dp)
                            )
                            .padding(vertical = 2.dp, horizontal = 8.dp)
                    ) {
                        // Номер строки
                        Text(
                            text = "$lineNumber",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(40.dp),
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                        )

                        // Индикатор изменений
                        if (isChanged) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(
                                        Color(0xFF4CAF50),
                                        shape = androidx.compose.foundation.shape.CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                // Пустой контент для центрирования
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Spacer(modifier = Modifier.width(16.dp))
                        }

                        // Содержимое строки
                        Text(
                            text = lineContent,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Поле для редактирования (скрыто, но доступно для функциональности)
            OutlinedTextField(
                value = content,
                onValueChange = onContentChange,
                modifier = Modifier
                    .height(0.dp)
                    .fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                ),
                placeholder = { Text("Код файла...") }
            )
        }
    }
}

@Composable
fun OpenProjectDialog(
    projectPath: String,
    onProjectPathChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Открыть проект") },
        text = {
            OutlinedTextField(
                value = projectPath,
                onValueChange = onProjectPathChange,
                label = { Text("Путь к проекту") },
                placeholder = { Text("Введите путь к папке проекта") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = projectPath.isNotBlank()
            ) {
                Text("Открыть")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}
