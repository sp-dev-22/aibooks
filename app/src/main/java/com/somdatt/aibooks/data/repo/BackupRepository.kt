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
import java.io.File

/**
 * A whole-app backup, or a single book, as plain JSON.
 *
 * Restoring never destroys anything by accident: [RestoreMode.MERGE] only
 * ever adds, and [RestoreMode.REPLACE] writes a snapshot of everything on
 * the device first, so the previous state can be brought back with
 * [undoLastRestore]. Backups written by older versions are still readable.
 */
data class BackupBundle(
    val app: String = "AiBooks",
    val formatVersion: Int = BackupRepository.FORMAT_VERSION,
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
    /** The book's own page colour. -1 means the backup predates it. */
    val readerTheme: Int = -1,
    /** Title of the preset this book's chat used, matched back on restore. */
    val presetTitle: String = "",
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

/** How an incoming backup is applied. */
enum class RestoreMode {
    /** Add everything as new copies; nothing already on the device changes. */
    MERGE,

    /** Clear the current books first, after keeping a snapshot of them. */
    REPLACE,
}

class BackupRepository(
    private val db: AppDatabase,
    private val settingsRepo: SettingsRepository,
    filesDir: File,
) {
    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val snapshotFile = File(filesDir, SNAPSHOT_NAME)

    private val bookDao = db.bookDao()
    private val chapterDao = db.chapterDao()
    private val chatDao = db.chatDao()
    private val draftDao = db.chatDraftDao()
    private val presetDao = db.presetDao()

    // ---------------------------------------------------------------- export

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

    // --------------------------------------------------------------- restore

    suspend fun restore(json: String, mode: RestoreMode = RestoreMode.MERGE): ImportSummary =
        withContext(Dispatchers.IO) {
            val bundle = read(json)

            if (mode == RestoreMode.REPLACE) {
                // Whatever is on the device now is copied aside first, so a
                // restore chosen by mistake can always be undone.
                runCatching { snapshotFile.writeText(exportEverything()) }
                clearEverything()
            }

            importBundle(bundle, mode)
        }

    /** True when a replace-restore has left a copy of the previous data. */
    fun hasSnapshot(): Boolean = snapshotFile.exists()

    /** Puts the data that was on the device before the last restore back. */
    suspend fun undoLastRestore(): ImportSummary? = withContext(Dispatchers.IO) {
        if (!snapshotFile.exists()) return@withContext null
        val bundle = runCatching { read(snapshotFile.readText()) }.getOrNull()
            ?: return@withContext null
        clearEverything()
        importBundle(bundle, RestoreMode.REPLACE)
    }

    private fun read(json: String): BackupBundle {
        val bundle = runCatching { gson.fromJson(json, BackupBundle::class.java) }.getOrNull()
            ?: error("That file could not be read as an AiBooks backup.")
        require(bundle.formatVersion <= FORMAT_VERSION) {
            "This backup was written by a newer version of AiBooks."
        }
        return bundle
    }

    private suspend fun importBundle(bundle: BackupBundle, mode: RestoreMode): ImportSummary {
        var chapterCount = 0
        var messageCount = 0

        // Presets first, so books can point at the preset their chat used.
        val presetIds = mutableMapOf<String, Long>()
        for (preset in presetDao.observeAll().first()) presetIds[preset.title] = preset.id

        var presetCount = 0
        for (preset in bundle.presets) {
            if (preset.title.isBlank()) continue
            if (mode == RestoreMode.MERGE && presetIds.containsKey(preset.title)) continue
            val id = presetDao.insert(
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
            presetIds[preset.title] = id
            presetCount++
        }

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

            if (backup.readerTheme >= 0) {
                settingsRepo.setReaderThemeFor(newBookId, backup.readerTheme)
            }
            if (backup.presetTitle.isNotBlank()) {
                presetIds[backup.presetTitle]?.let { settingsRepo.setChatPreset(newBookId, it) }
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

        // A merge leaves the device's own settings alone unless nothing has
        // been set up yet; a replace is a deliberate "make it like the backup".
        var settingsApplied = false
        val restored = bundle.settings
        if (restored != null) {
            val current = settingsRepo.settings.first()
            val untouched = current.apiKey.isBlank() && current.textModel.isBlank()
            if (mode == RestoreMode.REPLACE || untouched) {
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
        }

        return ImportSummary(
            books = bundle.books.size,
            chapters = chapterCount,
            messages = messageCount,
            presets = presetCount,
            settingsApplied = settingsApplied,
        )
    }

    private suspend fun clearEverything() {
        for (book in bookDao.observeAll().first()) {
            chapterDao.deleteForBook(book.id)
            chatDao.deleteForBook(book.id)
            draftDao.clear(book.id)
            bookDao.delete(book)
            settingsRepo.clearBookSettings(book.id)
        }
        for (preset in presetDao.observeAll().first()) presetDao.delete(preset)
    }

    // ------------------------------------------------------------------ util

    private suspend fun backupOf(book: BookEntity): BackupBook {
        val chapters = mutableListOf<BackupChapter>()
        for (chapter in chapterDao.byBook(book.id)) chapters += chapter.toBackup()

        val chat = mutableListOf<BackupChat>()
        for (message in chatDao.byBook(book.id)) chat += message.toBackup()

        val details = settingsRepo.coverDetails(book.id)
        val presetTitle = settingsRepo.chatPresetOf(book.id)
            ?.let { id -> presetDao.byId(id)?.title }
            .orEmpty()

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
            readerTheme = settingsRepo.readerThemeOf(book.id),
            presetTitle = presetTitle,
            chapters = chapters,
            chat = chat,
        )
    }

    companion object {
        /** Bumped when the file format gains fields; older files still load. */
        const val FORMAT_VERSION = 2

        private const val SNAPSHOT_NAME = "restore-snapshot.json"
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
