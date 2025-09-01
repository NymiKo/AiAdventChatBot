package com.example.aiadventchatbot.data

import com.example.aiadventchatbot.db.ChatDatabase

expect object DatabaseFactory {
    fun createDatabase(): ChatDatabase
}
