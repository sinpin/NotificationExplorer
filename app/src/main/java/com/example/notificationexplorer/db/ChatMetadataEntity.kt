package com.example.notificationexplorer.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_metadata")
data class ChatMetadataEntity(
    @PrimaryKey val conversationTitle: String,
    val description: String? = null,
    val adminName: String? = null
)
