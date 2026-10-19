package com.somdatt.aibooks.data.repo

import android.content.Context
import android.util.Base64
import com.somdatt.aibooks.data.audio.WavWriter
import com.somdatt.aibooks.data.local.AppDatabase
import com.somdatt.aibooks.data.local.BookEntity
import com.somdatt.aibooks.data.local.ChapterEntity
import com.somdatt.aibooks.data.local.ChatMessageEntity
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.BookSource
import com.somdatt.aibooks.data.model.BookType
import com.somdatt.aibooks.data.model.Chapter
import com.somdatt.aibooks.data.model.ChatTurn
import com.somdatt.aibooks.data.remote.GContent
import com.somdatt.aibooks.data.remote.GPart
import com.somdatt.aibooks.data.remote.GenerateRequest
import com.somdatt.aibooks.data.remote.GenerationConfig
import com.somdatt.aibooks.data.remote.GeminiClient
import com.somdatt.aibooks.data.remote.PrebuiltVoiceConfig
import com.somdatt.aibooks.data.remote.SpeechConfig
import com.somdatt.aibooks.data.remote.VoiceConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

class BookRepository(
    private val context: Context,
    private val db: AppDatabase,
) {
    private val bookDao = db.bookDao()
    private val chapterDao = db.chapterDao()
    private val chatDao = db.chatDao()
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
        type: BookType,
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
                type = type.name,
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

    suspend fun setType(id: Long, type: BookType) {
        val book = bookDao.byId(id) ?: return
        bookDao.update(book.copy(type = type.name, updatedAt = System.currentTimeMillis()))
    }

    suspend fun setInLibrary(id: Long, value: Boolean) {
        val book = bookDao.byId(id) ?: return
        bookDao.update(book.copy(inLibrary = value, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteBook(id: Long) {
        chapters(id).forEach { it.audioPath?.let(::deleteFileQuietly) }
        chapterDao.deleteForBook(id)
        chatDao.deleteForBook(id)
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
                audioPath = null,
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
        chapter.audioPath?.let(::deleteFileQuietly)
        chapterDao.delete(chapter)
    }

    suspend fun setChapterAudio(chapterId: Long, path: String) {
        val chapter = chapterDao.byId(chapterId) ?: return
        chapterDao.update(chapter.copy(audioPath = path))
    }

    // ------------------------------------------------------------------- chat

    fun observeChat(bookId: Long): Flow<List<ChatTurn>> =
        chatDao.observeByBook(bookId).map { list -> list.map { ChatTurn(it.role, it.text) } }

    suspend fun chatHistory(bookId: Long): List<ChatTurn> =
        chatDao.byBook(bookId).map { ChatTurn(it.role, it.text) }

    /** The most recent user prompt, used when regenerating a reply. */
    suspend fun lastUserPrompt(bookId: Long): String? =
        chatDao.byBook(bookId).lastOrNull { it.role == "user" }?.text

    /** Everything before the last user prompt, so a regenerate does not duplicate it. */
    suspend fun historyBeforeLastPrompt(bookId: Long): List<ChatTurn> {
        val all = chatDao.byBook(bookId)
        val index = all.indexOfLast { it.role == "user" }
        if (index <= 0) return emptyList()
        return all.subList(0, index).map { ChatTurn(it.role, it.text) }
    }

    suspend fun replaceLastAssistant(bookId: Long, text: String) {
        chatDao.lastAssistant(bookId)?.let { chatDao.updateText(it.id, text) }
    }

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

    suspend fun appendMessage(bookId: Long, role: String, text: String) {
        chatDao.insert(
            ChatMessageEntity(
                bookId = bookId,
                role = role,
                text = text,
                createdAt = System.currentTimeMillis(),
            ),
        )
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
                val role = if (turn.role == "assistant") "model" else "user"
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

    suspend fun generateAudio(
        settings: AppSettings,
        text: String,
        voiceName: String?,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(settings.apiKey.isNotBlank()) { "MISSING_API_KEY" }
            require(text.isNotBlank()) { "There is no text to narrate" }

            val voice = voiceName ?: "Kore"
            val pieces = splitForSpeech(text)
            val pcm = ByteArrayOutputStream()
            var sampleRate = 24_000

            pieces.forEach { piece ->
                val response = service.generateContent(
                    model = settings.audioModel,
                    apiKey = settings.apiKey,
                    body = GenerateRequest(
                        contents = listOf(GContent(parts = listOf(GPart(text = piece)))),
                        generationConfig = GenerationConfig(
                            responseModalities = listOf("AUDIO"),
                            speechConfig = SpeechConfig(
                                voiceConfig = VoiceConfig(
                                    prebuiltVoiceConfig = PrebuiltVoiceConfig(voiceName = voice),
                                ),
                            ),
                        ),
                    ),
                )
                val inline = response.candidates?.firstOrNull()?.content?.parts
                    ?.firstNotNullOfOrNull { it.inlineData }
                    ?: error("No audio returned by Gemini")
                sampleRate = WavWriter.sampleRateFromMime(inline.mimeType)
                pcm.write(Base64.decode(inline.data, Base64.DEFAULT))
            }

            val dir = File(context.filesDir, "audio").apply { mkdirs() }
            val file = File(dir, "chapter_${UUID.randomUUID()}.wav")
            WavWriter.writePcmAsWav(file, pcm.toByteArray(), sampleRate)
            file.absolutePath
        }
    }

    /**
     * TTS models accept at most 8192 input tokens, so a long chapter is
     * narrated in sentence-sized pieces and the returned audio is joined
     * into a single WAV.
     */
    private fun splitForSpeech(text: String, maxChars: Int = 2_800): List<String> {
        val normalized = text.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return emptyList()
        if (normalized.length <= maxChars) return listOf(normalized)

        val chunks = mutableListOf<String>()
        val current = StringBuilder()

        fun flush() {
            if (current.isNotBlank()) chunks += current.toString().trim()
            current.setLength(0)
        }

        normalized.split(Regex("(?<=[.!?।])\\s+")).forEach { sentence ->
            when {
                sentence.length > maxChars -> {
                    flush()
                    sentence.chunked(maxChars).forEach { piece -> chunks += piece.trim() }
                }
                current.length + sentence.length + 1 > maxChars -> {
                    flush()
                    current.append(sentence)
                }
                else -> {
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(sentence)
                }
            }
        }
        flush()
        return chunks.filter { it.isNotBlank() }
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

    private fun deleteFileQuietly(path: String) {
        runCatching { File(path).takeIf { it.exists() }?.delete() }
    }
}

private fun BookEntity.toModel() = Book(
    id = id,
    title = title,
    author = author,
    description = description,
    type = runCatching { BookType.valueOf(type) }.getOrDefault(BookType.EBOOK),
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
    audioPath = audioPath,
    createdAt = createdAt,
)
