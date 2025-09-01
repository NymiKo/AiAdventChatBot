package com.example.aiadventchatbot.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.example.aiadventchatbot.db.ChatDatabase
import java.io.File

actual object DatabaseFactory {

    actual fun createDatabase(): ChatDatabase {
        val driver = createDriver()
        return ChatDatabase(driver)
    }

    private fun createDriver(): SqlDriver {
        val databasePath = getDatabasePath()
        val driver = JdbcSqliteDriver("jdbc:sqlite:$databasePath")

        // Проверяем, существует ли база данных
        val databaseFile = File(databasePath)
        if (!databaseFile.exists()) {
            // Создаем таблицы только если база данных не существует
            ChatDatabase.Schema.create(driver)
        } else {
            // Мигрируем старые чаты с режимом "chat" на "agent"
            migrateOldChats(driver)
        }

        return driver
    }

    private fun migrateOldChats(driver: SqlDriver) {
        try {
            // Обновляем все чаты с режимом "chat" на "agent"
            driver.execute(
                null,
                "UPDATE Chat SET mode = 'agent' WHERE mode = 'chat'",
                0
            )
        } catch (e: Exception) {
            // Игнорируем ошибки миграции
            println("Migration warning: ${e.message}")
        }
    }

    private fun getDatabasePath(): String {
        val userHome = System.getProperty("user.home")
        val appDir = File(userHome, ".aiadventchatbot")
        if (!appDir.exists()) {
            appDir.mkdirs()
        }
        return File(appDir, "chat_database.db").absolutePath
    }
}
