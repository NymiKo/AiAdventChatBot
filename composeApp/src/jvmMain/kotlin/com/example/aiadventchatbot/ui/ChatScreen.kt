package com.example.aiadventchatbot.ui

import androidx.compose.runtime.Composable

// Этот файл больше не используется, так как чат интегрирован в MainScreen
// Оставляем заглушку для совместимости
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onOpenProjectFiles: () -> Unit
) {
    // Заглушка - теперь используется MainScreen
}

// Все функции чата теперь находятся в MainScreen.kt