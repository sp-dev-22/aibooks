package com.somdatt.aibooks.data.repo

import com.somdatt.aibooks.data.local.AppDatabase
import com.somdatt.aibooks.data.local.BookEntity
import com.somdatt.aibooks.data.local.ChapterEntity
import com.somdatt.aibooks.data.local.ChatDraftEntity
import com.somdatt.aibooks.data.local.ChatMessageEntity
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.BookSource
import com.somdatt.aibooks.data.model.Chapter
import com.somdatt.aibooks.data.model.ChatTurn
import com.somdatt.aibooks.data.remote.GContent
import com.somdatt.aibooks.data.remote.GPart
import com.somdatt.aibooks.data.remote.GenerateRequest
import com.somdatt.aibooks.data.remote.GenerationConfig
import com.somdatt.aibooks.data.remote.GeminiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class BookRepository(private val db: AppDatabase) {
    private val bookDao = db.bookDao()
    private val chapterDao = db.chapterDao()
    private val chatDao = db.chatDao()
    private val draftDao = db.chatDraftDao()
    private val service = GeminiClient.service

    // ---------------------------------------------------------------- queries

    fun observeStudioBooks(): Flow<List<Book>> =
        bookDao.observeBySource(BookSource.AI.name).map { it.map(BookEntity::toModel) }

    fun observeLibraryBooks(): Flow<List<Book>> =
        bookDao.observeLibrary().map { it.map(BookEntity::toModel) }

    fun observeAllBooks(): Flow<List<Book>> =
        bookDao.observeAll().map { it.map(BookEntity::toModel) }

    fun observeBook(id: Long): Flow<Book?> =
        bookDao.observe(id).map { it?.toModel() }

    fun observeChapters(bookId: Long): Flow<List<Chapter>> =
        chapterDao.observeByBook(bookId).map { it.map(ChapterEntity::toModel) }

    suspend fun book(id: Long): Book? = bookDao.byId(id)?.toModel()

    suspend fun chapters(bookId: Long): List<Chapter> =
        chapterDao.byBook(bookId).map(ChapterEntity::toModel)

    // --------------------------------------------------------------- mutations

    suspend fun createBook(
        title: String,
        coverStyle: Int,
        language: String,
        source: BookSource = BookSource.AI,
    ): Long {
        val now = System.currentTimeMillis()
        return bookDao.insert(
            BookEntity(
                title = title.ifBlank { "Untitled" },
                author = "",
                description = "",
                source = source.name,
                coverStyle = coverStyle,
                language = language,
                inLibrary = source == BookSource.USER,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    suspend fun renameBook(id: Long, title: String) {
        val book = bookDao.byId(id) ?: return
        bookDao.update(book.copy(title = title, updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateDescription(id: Long, description: String) {
        val book = bookDao.byId(id) ?: return
        bookDao.update(book.copy(description = description, updatedAt = System.currentTimeMillis()))
    }

    suspend fun setCoverStyle(id: Long, style: Int) {
        val book = bookDao.byId(id) ?: return
        bookDao.update(book.copy(coverStyle = style, updatedAt = System.currentTimeMillis()))
    }

    suspend fun setInLibrary(id: Long, value: Boolean) {
        val book = bookDao.byId(id) ?: return
        bookDao.update(book.copy(inLibrary = value, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteBook(id: Long) {
        chapterDao.deleteForBook(id)
        chatDao.deleteForBook(id)
        draftDao.clear(id)
        bookDao.byId(id)?.let { bookDao.delete(it) }
    }

    suspend fun addChapter(bookId: Long, title: String, content: String): Long {
        val position = chapterDao.countForBook(bookId)
        val id = chapterDao.insert(
            ChapterEntity(
                bookId = bookId,
                position = position,
                title = title,
                content = content,
                createdAt = System.currentTimeMillis(),
            ),
        )
        bookDao.byId(bookId)?.let {
            bookDao.update(it.copy(updatedAt = System.currentTimeMillis()))
        }
        return id
    }

    suspend fun updateChapter(chapterId: Long, title: String, content: String) {
        val chapter = chapterDao.byId(chapterId) ?: return
        chapterDao.update(chapter.copy(title = title, content = content))
    }

    suspend fun deleteChapter(chapterId: Long) {
        chapterDao.byId(chapterId)?.let { chapterDao.delete(it) }
    }

    // ------------------------------------------------------------------- chat

    fun observeChat(bookId: Long): Flow<List<ChatTurn>> =
        chatDao.observeByBook(bookId).map { list -> list.map(ChatMessageEntity::toModel) }

    suspend fun chatHistory(bookId: Long): List<ChatTurn> =
        chatDao.byBook(bookId).map(ChatMessageEntity::toModel)

    suspend fun appendMessage(
        bookId: Long,
        role: String,
        text: String,
        failed: Boolean = false,
    ): Long = chatDao.insert(
        ChatMessageEntity(
            bookId = bookId,
            role = role,
            text = text,
            createdAt = System.currentTimeMillis(),
            failed = failed,
            saved = false,
        ),
    )

    suspend fun markMessageSaved(messageId: Long) = chatDao.markSaved(messageId)

    suspend fun deleteMessage(messageId: Long) = chatDao.deleteById(messageId)

    suspend fun clearChat(bookId: Long) = chatDao.deleteForBook(bookId)

    /** The most recent user prompt, used when regenerating a reply. */
    suspend fun lastUserPrompt(bookId: Long): String? =
        chatDao.byBook(bookId).lastOrNull { it.role == ChatTurn.ROLE_USER }?.text

    /** Everything before the last user prompt, so a regenerate does not duplicate it. */
    suspend fun historyBeforeLastPrompt(bookId: Long): List<ChatTurn> {
        val all = chatDao.byBook(bookId)
        val index = all.indexOfLast { it.role == ChatTurn.ROLE_USER }
        if (index <= 0) return emptyList()
        return all.subList(0, index).map(ChatMessageEntity::toModel)
    }

    /**
     * Replaces the newest reply with a fresh one. If the previous attempt
     * failed, its error bubble is turned back into a normal reply.
     */
    suspend fun upsertLastAssistant(bookId: Long, text: String) {
        val last = chatDao.lastAssistant(bookId)
        if (last == null) {
            appendMessage(bookId, ChatTurn.ROLE_AI, text)
        } else {
            chatDao.updateText(last.id, text)
        }
    }

    // ----------------------------------------------------------------- drafts

    suspend fun draft(bookId: Long): String = draftDao.draft(bookId).orEmpty()

    suspend fun saveDraft(bookId: Long, text: String) {
        if (text.isEmpty()) draftDao.clear(bookId) else draftDao.upsert(ChatDraftEntity(bookId, text))
    }

    suspend fun clearDraft(bookId: Long) = draftDao.clear(bookId)

    /** Flattens a saved book's chapters into a context block for the model. */
    suspend fun bookContext(bookId: Long, limit: Int = 12_000): String {
        val book = bookDao.byId(bookId) ?: return ""
        val chapters = chapterDao.byBook(bookId)
        val body = buildString {
            append("Title: ").append(book.title).append('\n')
            chapters.forEach { chapter ->
                append("\n## ").append(chapter.title).append('\n')
                append(chapter.content)
                append('\n')
            }
        }
        return if (body.length > limit) body.take(limit) + "\n…(truncated)" else body
    }

    // --------------------------------------------------------------- Gemini IO

    suspend fun generateText(
        settings: AppSettings,
        history: List<ChatTurn>,
        prompt: String,
        attachedContext: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(settings.apiKey.isNotBlank()) { "MISSING_API_KEY" }

            val contents = mutableListOf<GContent>()
            history.takeLast(12).forEach { turn ->
                val role = if (turn.role == ChatTurn.ROLE_AI) "model" else "user"
                contents += GContent(role = role, parts = listOf(GPart(text = turn.text)))
            }

            val userText = buildString {
                append(prompt)
                if (!attachedContext.isNullOrBlank()) {
                    append("\n\n--- Attached book context ---\n")
                    append(attachedContext)
                }
            }
            contents += GContent(role = "user", parts = listOf(GPart(text = userText)))

            val systemText = buildString {
                append(settings.systemPrompt)
                append("\n\nWrite the content in ")
                append(settings.contentLanguage)
                append(". The reader is in ")
                append(settings.region)
                append("; use local context, spelling and units where relevant.")
            }

            val response = service.generateContent(
                model = settings.textModel,
                apiKey = settings.apiKey,
                body = GenerateRequest(
                    contents = contents,
                    systemInstruction = GContent(parts = listOf(GPart(text = systemText))),
                    generationConfig = GenerationConfig(temperature = 0.9f, maxOutputTokens = 8192),
                ),
            )
            val text = response.candidates?.firstOrNull()?.content?.parts
                ?.mapNotNull { it.text }
                ?.joinToString("")
                ?.trim()
                .orEmpty()

            if (text.isBlank()) {
                val reason = response.promptFeedback?.blockReason
                error(if (reason != null) "Blocked: $reason" else "Empty response from Gemini")
            }
            text
        }
    }

    suspend fun generateTitle(settings: AppSettings, prompt: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(settings.apiKey.isNotBlank()) { "MISSING_API_KEY" }
                val response = service.generateContent(
                    model = settings.textModel,
                    apiKey = settings.apiKey,
                    body = GenerateRequest(
                        contents = listOf(
                            GContent(
                                parts = listOf(
                                    GPart(
                                        text = "Give one short, catchy book title (max 6 words) " +
                                            "for this idea. Reply with the title only, no quotes: $prompt",
                                    ),
                                ),
                            ),
                        ),
                        generationConfig = GenerationConfig(temperature = 1.0f, maxOutputTokens = 40),
                    ),
                )
                response.candidates?.firstOrNull()?.content?.parts
                    ?.mapNotNull { it.text }?.joinToString("")?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: error("Empty response from Gemini")
            }
        }
}

private fun BookEntity.toModel() = Book(
    id = id,
    title = title,
    author = author,
    description = description,
    source = runCatching { BookSource.valueOf(source) }.getOrDefault(BookSource.AI),
    coverStyle = coverStyle,
    language = language,
    inLibrary = inLibrary,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

private fun ChapterEntity.toModel() = Chapter(
    id = id,
    bookId = bookId,
    position = position,
    title = title,
    content = content,
    createdAt = createdAt,
)

private fun ChatMessageEntity.toModel() = ChatTurn(
    id = id,
    role = role,
    text = text,
    failed = failed,
    saved = saved,
    createdAt = createdAt,
)
