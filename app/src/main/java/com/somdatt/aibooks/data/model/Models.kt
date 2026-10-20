package com.somdatt.aibooks.data.model

enum class BookSource { AI, USER }

data class Book(
    val id: Long,
    val title: String,
    val description: String,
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
    val createdAt: Long,
)

/**
 * One bubble in the Studio chat. A turn can be a failed API call, and an
 * assistant turn can be either already saved as a chapter or still unsaved.
 */
data class ChatTurn(
    val id: Long,
    val role: String,
    val text: String,
    val failed: Boolean,
    val saved: Boolean,
    val createdAt: Long,
) {
    val isUser: Boolean get() = role == ROLE_USER

    companion object {
        const val ROLE_USER = "user"
        const val ROLE_AI = "assistant"
    }
}

data class PreviewPayload(
    val bookId: Long,
    val title: String,
    val content: String,
)

/**
 * The lines the user can put on a book's cover, on top of the design. The
 * same text is drawn on the exported PDF's cover page.
 */
data class CoverDetails(
    val subtitle: String = "",
    val author: String = "",
    val publisher: String = "",
    val series: String = "",
    val edition: String = "",
) {
    val isEmpty: Boolean
        get() = subtitle.isBlank() && author.isBlank() && publisher.isBlank() &&
            series.isBlank() && edition.isBlank()
}

/** Where the user asked to pick a book up again. */
data class Bookmark(val chapterId: Long, val chunkIndex: Int)

data class Preset(
    val id: Long,
    val title: String,
    val apiKey: String,
    val textModel: String,
    val systemPrompt: String,
    val contentLanguage: String,
    val region: String,
)
