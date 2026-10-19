package com.somdatt.aibooks.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val author: String,
    val description: String,
    /**
     * Legacy column. The Audio-Book type was removed together with AI TTS,
     * so every book is an E-Book now. The column is kept so existing
     * installs do not need a table rebuild.
     */
    val type: String = "EBOOK",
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
    /** Legacy column: AI-generated audio was removed. */
    val audioPath: String? = null,
    val createdAt: Long,
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val role: String,
    val text: String,
    val createdAt: Long,
    /** True when this bubble is a failed API call rather than a reply. */
    val failed: Boolean = false,
    /** True once the reply has been saved into the book as a chapter. */
    val saved: Boolean = false,
)

/** The prompt the user typed but has not sent yet, kept per book. */
@Entity(tableName = "chat_drafts")
data class ChatDraftEntity(
    @PrimaryKey val bookId: Long,
    val text: String,
)

@Entity(tableName = "presets")
data class PresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val apiKey: String,
    val textModel: String,
    val systemPrompt: String,
    val contentLanguage: String,
    val region: String,
    val createdAt: Long,
)
