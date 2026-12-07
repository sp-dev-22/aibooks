package com.somdatt.aibooks.data.repo

import com.google.gson.Gson
import com.somdatt.aibooks.data.local.AppDatabase
import com.somdatt.aibooks.data.local.BookEntity
import com.somdatt.aibooks.data.local.ChapterEntity
import com.somdatt.aibooks.data.local.ChatDraftEntity
import com.somdatt.aibooks.data.local.ChatMessageEntity
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.BookSource
import com.somdatt.aibooks.data.model.Chapter
import com.somdatt.aibooks.data.model.ChatTurn
import com.somdatt.aibooks.data.model.Preset
import com.somdatt.aibooks.data.remote.GContent
import com.somdatt.aibooks.data.remote.GPart
import com.somdatt.aibooks.data.remote.GenerateRequest
import com.somdatt.aibooks.data.remote.GenerateResponse
import com.somdatt.aibooks.data.remote.GenerationConfig
import com.somdatt.aibooks.data.remote.GeminiClient
import com.somdatt.aibooks.data.remote.GeminiErrors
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

    private companion object {
        /** Longest a single imported chapter may be before it is split. */
        const val MAX_IMPORT_CHAPTER_CHARS = 4000
    }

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

    /**
     * Adds a chapter, skipping it when an identical one is already in the book
     * so a double tap cannot save the same text twice.
     */
    suspend fun addChapter(bookId: Long, title: String, content: String): Long {
        val existing = chapterDao.byBook(bookId)
        val body = content.trim()
        existing.firstOrNull { it.content.trim() == body }?.let { return it.id }

        val position = (chapterDao.maxPosition(bookId) ?: -1) + 1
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
        val chapter = chapterDao.byId(chapterId) ?: return
        chapterDao.delete(chapter)
        // Close the gap: positions must stay 0..n-1 in order, otherwise the
        // next add (max + 1) would leave a hole and the Reader would skip.
        renumberChapters(chapter.bookId)
    }

    /** Rewrites a book's chapter positions to 0..n-1 in current order. */
    suspend fun renumberChapters(bookId: Long) {
        chapterDao.byBook(bookId).forEachIndexed { index, chapter ->
            if (chapter.position != index) chapterDao.setPosition(chapter.id, index)
        }
    }

    /**
     * Imports a whole book from plain text (EPUB / PDF / TXT, already
     * extracted by [com.somdatt.aibooks.util.BookImporter]). The text is
     * split into chapters on headings ("Chapter N" / "अध्याय" / "Part" /
     * "Section") or, without headings, every ~4000 characters at a blank
     * line. The book goes straight into the Library ([BookSource.USER]
     * books are `inLibrary` by [createBook] logic).
     */
    suspend fun importBook(
        title: String,
        content: String,
        language: String,
        source: BookSource = BookSource.USER,
    ): Long {
        val bookId = createBook(
            title = title,
            coverStyle = 0,
            language = language,
            source = source,
        )
        for ((chapterTitle, body) in splitIntoChapters(content)) {
            addChapter(bookId, chapterTitle, body)
        }
        return bookId
    }

    /** Splits imported text into (title, body) chapters, max ~4000 chars each. */
    private fun splitIntoChapters(content: String): List<Pair<String, String>> {
        val text = content.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (text.isEmpty()) return listOf("Chapter 1" to "")

        val heading = Regex(
            "^(अध्याय|खंड|भाग|chapter|part|section)\\b.*",
            RegexOption.IGNORE_CASE,
        )
        val numbered = Regex("^\\d+[.)]\\s+.*")

        // First pass: cut at headings.
        val sections = mutableListOf<String>()
        val current = StringBuilder()
        for (line in text.lines()) {
            val trimmed = line.trim()
            if ((heading.matches(trimmed) || numbered.matches(trimmed)) && current.isNotBlank()) {
                sections += current.toString().trim()
                current.clear()
            }
            current.appendLine(line)
        }
        if (current.isNotBlank()) sections += current.toString().trim()

        // Second pass: cut over-long sections at blank lines (~4000 chars).
        val chapters = mutableListOf<Pair<String, String>>()
        for (section in sections) {
            if (section.length <= MAX_IMPORT_CHAPTER_CHARS) {
                chapters += titleAndBody(section, chapters.size + 1)
            } else {
                var rest = section
                while (rest.length > MAX_IMPORT_CHAPTER_CHARS) {
                    val cut = rest.lastIndexOf("\n\n", MAX_IMPORT_CHAPTER_CHARS)
                        .takeIf { it > MAX_IMPORT_CHAPTER_CHARS / 2 }
                        ?: MAX_IMPORT_CHAPTER_CHARS
                    chapters += titleAndBody(rest.substring(0, cut).trim(), chapters.size + 1)
                    rest = rest.substring(cut).trim()
                }
                if (rest.isNotBlank()) chapters += titleAndBody(rest, chapters.size + 1)
            }
        }
        return chapters.ifEmpty { listOf("Chapter 1" to text) }
    }

    /** Lifts a heading line out of a chunk as its title, like ChapterText does. */
    private fun titleAndBody(chunk: String, number: Int): Pair<String, String> {
        val (title, body) = com.somdatt.aibooks.util.ChapterText.titleAndBody(chunk)
        return if (title == "Chapter" && body == chunk.trim()) {
            "Chapter $number" to chunk.trim()
        } else {
            title to body
        }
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

    /** Rewrites one message's text in place (the inline Edit button). */
    suspend fun editMessage(messageId: Long, text: String) =
        chatDao.updateText(messageId, text)

    /** Everything before one message, for regenerating a reply to it. */
    suspend fun historyBeforeMessage(bookId: Long, messageId: Long): List<ChatTurn> {
        val all = chatDao.byBook(bookId)
        val index = all.indexOfFirst { it.id == messageId }
        if (index <= 0) return emptyList()
        return all.subList(0, index).map(ChatMessageEntity::toModel)
    }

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

    /**
     * The request every Gemini call in this repo sends, streaming or not:
     * the last 12 turns, the new prompt, any attached book, and the preset's
     * system prompt.
     */
    private fun buildGenerateRequest(
        preset: Preset,
        history: List<ChatTurn>,
        prompt: String,
        attachedContext: String? = null,
    ): GenerateRequest {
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
            append(preset.systemPrompt)
            append("\n\nWrite the content in ")
            append(preset.contentLanguage)
            append(". The reader is in ")
            append(preset.region)
            append("; use local context, spelling and units where relevant.")
        }

        return GenerateRequest(
            contents = contents,
            systemInstruction = GContent(parts = listOf(GPart(text = systemText))),
            generationConfig = GenerationConfig(temperature = 0.9f, maxOutputTokens = 8192),
        )
    }

    /**
     * Generates a reply with one preset. A chat always names its own preset,
     * so nothing here falls back to a global default.
     */
    suspend fun generateText(
        preset: Preset,
        history: List<ChatTurn>,
        prompt: String,
        attachedContext: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(preset.apiKey.isNotBlank()) { "MISSING_API_KEY" }

            val response = service.generateContent(
                model = preset.textModel,
                apiKey = preset.apiKey,
                body = buildGenerateRequest(preset, history, prompt, attachedContext),
            )
            val text = response.candidates?.firstOrNull()?.content?.parts
                ?.mapNotNull { it.text }
                ?.joinToString("")
                ?.trim()
                .orEmpty()

            if (text.isBlank()) {
                val reason = response.promptFeedback?.blockReason
                error(
                    if (reason != null) {
                        "Gemini blocked this request ($reason). Try rephrasing the prompt."
                    } else {
                        "Gemini returned an empty reply. Try again or change the model in Settings."
                    },
                )
            }
            text
        }.fold(
            onSuccess = { Result.success(it) },
            onFailure = { failure ->
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                Result.failure(IllegalStateException(GeminiErrors.describe(failure, preset.textModel)))
            },
        )
    }

    /**
     * The streaming twin of [generateText]: the same request body, but the
     * reply arrives chunk by chunk and [onPartial] is called with the whole
     * accumulated text after every chunk, so the chat can show it live.
     *
     * Any streaming failure — the endpoint, the SSE parse, an empty stream —
     * falls back to [generateText] and returns its result, so a failed
     * stream never loses the reply.
     */
    suspend fun generateTextStream(
        preset: Preset,
        history: List<ChatTurn>,
        prompt: String,
        attachedContext: String? = null,
        onPartial: (String) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        val streamed = runCatching {
            require(preset.apiKey.isNotBlank()) { "MISSING_API_KEY" }
            val gson = Gson()
            val accumulated = StringBuilder()
            service.streamGenerateContent(
                model = preset.textModel,
                apiKey = preset.apiKey,
                body = buildGenerateRequest(preset, history, prompt, attachedContext),
            ).use { body ->
                body.byteStream().bufferedReader().useLines { lines ->
                    for (raw in lines) {
                        val line = raw.trim()
                        if (!line.startsWith("data:")) continue
                        val json = line.removePrefix("data:").trim()
                        if (json.isEmpty() || json == "[DONE]") continue
                        val chunk = runCatching {
                            gson.fromJson(json, GenerateResponse::class.java)
                                .candidates?.firstOrNull()?.content?.parts
                                ?.mapNotNull { it.text }
                                ?.joinToString("")
                        }.getOrNull().orEmpty()
                        if (chunk.isNotEmpty()) {
                            accumulated.append(chunk)
                            onPartial(accumulated.toString())
                        }
                    }
                }
            }
            val text = accumulated.toString().trim()
            if (text.isBlank()) {
                error("Gemini returned an empty reply. Try again or change the model in Settings.")
            }
            text
        }
        if (streamed.isSuccess) return@withContext Result.success(streamed.getOrThrow())
        val failure = streamed.exceptionOrNull()
        if (failure is kotlinx.coroutines.CancellationException) throw failure
        generateText(preset, history, prompt, attachedContext)
    }
}

private fun BookEntity.toModel() = Book(
    id = id,
    title = title,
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
