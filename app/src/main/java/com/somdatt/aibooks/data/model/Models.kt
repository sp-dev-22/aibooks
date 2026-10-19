package com.somdatt.aibooks.data.model

enum class BookType { EBOOK, AUDIOBOOK }

enum class BookSource { AI, USER }

data class Book(
    val id: Long,
    val title: String,
    val author: String,
    val description: String,
    val type: BookType,
    val source: BookSource,
    val coverStyle: Int,
    val language: String,
    val inLibrary: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

data class Chapter(
    val id: Long,
    val bookId: Long,
    val position: Int,
    val title: String,
    val content: String,
    val audioPath: String?,
    val createdAt: Long,
)

data class ChatTurn(
    val role: String,
    val text: String,
)

data class PreviewPayload(
    val bookId: Long,
    val title: String,
    val content: String,
)
