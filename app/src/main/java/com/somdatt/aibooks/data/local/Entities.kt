package com.somdatt.aibooks.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val author: String,
    val description: String,
    val type: String,
    val source: String,
    val coverStyle: Int,
    val language: String,
    val inLibrary: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "chapters")
data class ChapterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val position: Int,
    val title: String,
    val content: String,
    val audioPath: String?,
    val createdAt: Long,
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val role: String,
    val text: String,
    val createdAt: Long,
)
