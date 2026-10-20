package com.somdatt.aibooks.data.repo

import com.google.gson.GsonBuilder
import com.somdatt.aibooks.data.local.AppDatabase
import com.somdatt.aibooks.data.local.BookEntity
import com.somdatt.aibooks.data.local.ChapterEntity
import com.somdatt.aibooks.data.local.ChatMessageEntity
import com.somdatt.aibooks.data.local.PresetEntity
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.data.model.BookSource
import com.somdatt.aibooks.data.model.CoverDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * A whole-app backup, or a single book, as plain JSON.
 *
 * Books are always restored as new books, so importing twice gives two
 * copies rather than overwriting anything that is already there.
 */
data class BackupBundle(
    val app: String = "AiBooks",
    val formatVersion: Int = 1,
    val exportedAt: Long = 0L,
    val settings: BackupSettings? = null,
    val presets: List<BackupPreset> = emptyList(),
    val books: List<BackupBook> = emptyList(),
)

data class BackupSettings(
    val apiKey: String = "",
    val textModel: String = "",
    val systemPrompt: String = "",
    val contentLanguage: String = "",
    val region: String = "",
    val uiLanguage: String = "en",
    val fontSize: Float = 18f,
    val readerTheme: Int = 0,
    val ttsVoice: String = "",
)

data class BackupPreset(
    val title: String = "",
    val apiKey: String = "",
    val textModel: String = "",
    val systemPrompt: String = "",
    val contentLanguage: String = "",
    val region: String = "",
)

data class BackupBook(
    val title: String = "",
    val cover: BackupCover? = null,
    val description: String = "",
    val coverStyle: Int = 0,
    val language: String = "",
    val inLibrary: Boolean = false,
    val createdAt: Long = 0L,
    val chapters: List<BackupChapter> = emptyList(),
    val chat: List<BackupChat> = emptyList(),
)

data class BackupCover(
    val subtitle: String = "",
    val author: String = "",
    val publisher: String = "",
    val series: String = "",
    val edition: String = "",
)

data class BackupChapter(
    val position: Int = 0,
    val title: String = "",
    val content: String = "",
    val createdAt: Long = 0L,
)

data class BackupChat(
    val role: String = "user",
    val text: String = "",
    val createdAt: Long = 0L,
    val failed: Boolean = false,
    val saved: Boolean = false,
)

data class ImportSummary(
    val books: Int,
    val chapters: Int,
    val messages: Int,
    val presets: Int,
    val settingsApplied: Boolean,
)

class BackupRepository(
    private val db: AppDatabase,
    private val settingsRepo: SettingsRepository,
) {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    private val bookDao = db.bookDao()
    private val chapterDao = db.chapterDao()
    private val chatDao = db.chatDao()
    private val presetDao = db.presetDao()

    suspend fun exportEverything(): String = withContext(Dispatchers.IO) {
        val stored = settingsRepo.settings.first()

        val books = mutableListOf<BackupBook>()
        for (book in bookDao.observeAll().first()) books += backupOf(book)

        val presets = mutableListOf<BackupPreset>()
        for (preset in presetDao.observeAll().first()) presets += preset.toBackup()

        gson.toJson(
            BackupBundle(
                exportedAt = System.currentTimeMillis(),
                settings = stored.toBackup(),
                presets = presets,
                books = books,
            ),
        )
    }

    suspend fun exportBook(bookId: Long): String? = withContext(Dispatchers.IO) {
        val book = bookDao.byId(bookId) ?: return@withContext null
        gson.toJson(
            BackupBundle(
                exportedAt = System.currentTimeMillis(),
                books = listOf(backupOf(book)),
            ),
        )
    }

    suspend fun restore(json: String): ImportSummary = withContext(Dispatchers.IO) {
        val bundle = runCatching { gson.fromJson(json, BackupBundle::class.java) }.getOrNull()
            ?: error("That file could not be read as an AiBooks backup.")

        var chapterCount = 0
        var messageCount = 0

        for (backup in bundle.books) {
            val now = System.currentTimeMillis()
            val newBookId = bookDao.insert(
                BookEntity(
                    title = backup.title.ifBlank { "Untitled" },
                    // Legacy column: the author now lives in the cover details.
                    author = "",
                    description = backup.description,
                    source = BookSource.AI.name,
                    coverStyle = backup.coverStyle,
                    language = backup.language,
                    inLibrary = backup.inLibrary,
                    createdAt = if (backup.createdAt > 0L) backup.createdAt else now,
                    updatedAt = now,
                ),
            )

            backup.chapters.sortedBy { it.position }.forEachIndexed { index, chapter ->
                chapterDao.insert(
                    ChapterEntity(
                        bookId = newBookId,
                        position = index,
                        title = chapter.title.ifBlank { "Chapter ${index + 1}" },
                        content = chapter.content,
                        createdAt = if (chapter.createdAt > 0L) chapter.createdAt else now,
                    ),
                )
                chapterCount++
            }

            backup.cover?.let { cover ->
                settingsRepo.setCoverDetails(
                    newBookId,
                    CoverDetails(
                        subtitle = cover.subtitle,
                        author = cover.author,
                        publisher = cover.publisher,
                        series = cover.series,
                        edition = cover.edition,
                    ),
                )
            }

            for (message in backup.chat.sortedBy { it.createdAt }) {
                chatDao.insert(
                    ChatMessageEntity(
                        bookId = newBookId,
                        role = message.role,
                        text = message.text,
                        createdAt = if (message.createdAt > 0L) message.createdAt else now,
                        failed = message.failed,
                        saved = message.saved,
                    ),
                )
                messageCount++
            }
        }

        var presetCount = 0
        val knownTitles = mutableSetOf<String>()
        for (preset in presetDao.observeAll().first()) knownTitles += preset.title
        for (preset in bundle.presets) {
            if (preset.title.isNotBlank() && knownTitles.add(preset.title)) {
                presetDao.insert(
                    PresetEntity(
                        title = preset.title,
                        apiKey = preset.apiKey,
                        textModel = preset.textModel,
                        systemPrompt = preset.systemPrompt,
                        contentLanguage = preset.contentLanguage,
                        region = preset.region,
                        createdAt = System.currentTimeMillis(),
                    ),
                )
                presetCount++
            }
        }

        var settingsApplied = false
        bundle.settings?.let { restored ->
            settingsRepo.setApiKey(restored.apiKey)
            settingsRepo.setTextModel(restored.textModel)
            settingsRepo.setSystemPrompt(restored.systemPrompt)
            settingsRepo.setContentLanguage(restored.contentLanguage)
            settingsRepo.setRegion(restored.region)
            settingsRepo.setUiLanguage(restored.uiLanguage)
            settingsRepo.setFontSize(restored.fontSize)
            settingsRepo.setReaderTheme(restored.readerTheme)
            settingsRepo.setTtsVoice(restored.ttsVoice)
            settingsApplied = true
        }

        ImportSummary(
            books = bundle.books.size,
            chapters = chapterCount,
            messages = messageCount,
            presets = presetCount,
            settingsApplied = settingsApplied,
        )
    }

    private suspend fun backupOf(book: BookEntity): BackupBook {
        val chapters = mutableListOf<BackupChapter>()
        for (chapter in chapterDao.byBook(book.id)) chapters += chapter.toBackup()

        val chat = mutableListOf<BackupChat>()
        for (message in chatDao.byBook(book.id)) chat += message.toBackup()

        val details = settingsRepo.coverDetails(book.id)

        return BackupBook(
            title = book.title,
            cover = if (details.isEmpty) {
                null
            } else {
                BackupCover(
                    subtitle = details.subtitle,
                    author = details.author,
                    publisher = details.publisher,
                    series = details.series,
                    edition = details.edition,
                )
            },
            description = book.description,
            coverStyle = book.coverStyle,
            language = book.language,
            inLibrary = book.inLibrary,
            createdAt = book.createdAt,
            chapters = chapters,
            chat = chat,
        )
    }
}

private fun ChapterEntity.toBackup() = BackupChapter(
    position = position,
    title = title,
    content = content,
    createdAt = createdAt,
)

private fun ChatMessageEntity.toBackup() = BackupChat(
    role = role,
    text = text,
    createdAt = createdAt,
    failed = failed,
    saved = saved,
)

private fun PresetEntity.toBackup() = BackupPreset(
    title = title,
    apiKey = apiKey,
    textModel = textModel,
    systemPrompt = systemPrompt,
    contentLanguage = contentLanguage,
    region = region,
)

private fun AppSettings.toBackup() = BackupSettings(
    apiKey = apiKey,
    textModel = textModel,
    systemPrompt = systemPrompt,
    contentLanguage = contentLanguage,
    region = region,
    uiLanguage = uiLanguage,
    fontSize = fontSize,
    readerTheme = readerTheme,
    ttsVoice = ttsVoice,
)
