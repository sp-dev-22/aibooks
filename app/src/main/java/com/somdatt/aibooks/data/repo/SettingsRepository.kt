package com.somdatt.aibooks.data.repo

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.somdatt.aibooks.data.model.AppSettings
import com.google.gson.Gson
import com.somdatt.aibooks.data.model.Bookmark
import com.somdatt.aibooks.data.model.CoverDetails
import com.somdatt.aibooks.data.model.Preset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.settingsStore by preferencesDataStore(name = "aibooks_settings")

class SettingsRepository(private val context: Context) {

    private companion object {
        const val BOOKMARK_PREFIX = "bookmark_"
        const val COVER_PREFIX = "cover_"
        const val LOCK_PREFIX = "book_lock_"
        /** Values written by an older build, mapped to their replacement. */
        val LEGACY_MODELS = mapOf(
            "gemini-2.5-flash" to "gemini-3.8-flash",
        )
    }

    private val appLockKey = booleanPreferencesKey("app_lock")
    private val gson = Gson()

    private object Keys {
        val apiKey = stringPreferencesKey("api_key")
        val textModel = stringPreferencesKey("text_model")
        val systemPrompt = stringPreferencesKey("system_prompt")
        val contentLanguage = stringPreferencesKey("content_language")
        val region = stringPreferencesKey("region")
        val uiLanguage = stringPreferencesKey("ui_language")
        val fontSize = floatPreferencesKey("font_size")
        val readerTheme = intPreferencesKey("reader_theme")
        val ttsVoice = stringPreferencesKey("tts_voice")
    }

    val settings: Flow<AppSettings> = context.settingsStore.data.map { it.toSettings() }

    suspend fun setApiKey(value: String) = edit { it[Keys.apiKey] = value }
    suspend fun setTextModel(value: String) = edit { it[Keys.textModel] = value }
    suspend fun setSystemPrompt(value: String) = edit { it[Keys.systemPrompt] = value }
    suspend fun setContentLanguage(value: String) = edit { it[Keys.contentLanguage] = value }
    suspend fun setRegion(value: String) = edit { it[Keys.region] = value }
    suspend fun setUiLanguage(value: String) = edit { it[Keys.uiLanguage] = value }
    suspend fun setFontSize(value: Float) = edit { it[Keys.fontSize] = value }
    suspend fun setReaderTheme(value: Int) = edit { it[Keys.readerTheme] = value }
    suspend fun setTtsVoice(value: String) = edit { it[Keys.ttsVoice] = value }

    // ------------------------------------------------------- continue marks

    /** Remembers the page a book should be picked up from. */
    suspend fun setBookmark(bookId: Long, chapterId: Long, chunkIndex: Int) = edit {
        it[bookmarkKey(bookId)] = "$chapterId:$chunkIndex"
    }

    suspend fun clearBookmark(bookId: Long) = edit { it.remove(bookmarkKey(bookId)) }

    suspend fun bookmark(bookId: Long): Bookmark? {
        val raw = context.settingsStore.data.first()[bookmarkKey(bookId)] ?: return null
        val parts = raw.split(':')
        val chapterId = parts.getOrNull(0)?.toLongOrNull() ?: return null
        return Bookmark(chapterId, parts.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    /** Book ids the user marked to continue later. */
    val bookmarkedIds: Flow<Set<Long>> = context.settingsStore.data.map { prefs ->
        prefs.asMap().keys
            .map { it.name }
            .filter { it.startsWith(BOOKMARK_PREFIX) }
            .mapNotNull { it.removePrefix(BOOKMARK_PREFIX).toLongOrNull() }
            .toSet()
    }

    // ------------------------------------------------------------ book lock

    suspend fun setBookPin(bookId: Long, pin: String) = edit {
        it[lockKey(bookId)] = hash(pin, bookId)
    }

    suspend fun clearBookPin(bookId: Long) = edit { it.remove(lockKey(bookId)) }

    suspend fun verifyBookPin(bookId: Long, pin: String): Boolean {
        val stored = context.settingsStore.data.first()[lockKey(bookId)] ?: return true
        return stored == hash(pin, bookId)
    }

    /** Book ids protected by a PIN. */
    val lockedIds: Flow<Set<Long>> = context.settingsStore.data.map { prefs ->
        prefs.asMap().keys
            .map { it.name }
            .filter { it.startsWith(LOCK_PREFIX) }
            .mapNotNull { it.removePrefix(LOCK_PREFIX).toLongOrNull() }
            .toSet()
    }

    // --------------------------------------------------------- cover details

    suspend fun coverDetails(bookId: Long): CoverDetails {
        val raw = context.settingsStore.data.first()[coverKey(bookId)] ?: return CoverDetails()
        return runCatching { gson.fromJson(raw, CoverDetails::class.java) }.getOrNull() ?: CoverDetails()
    }

    suspend fun setCoverDetails(bookId: Long, details: CoverDetails) = edit {
        if (details.isEmpty) it.remove(coverKey(bookId)) else it[coverKey(bookId)] = gson.toJson(details)
    }

    suspend fun clearCoverDetails(bookId: Long) = edit { it.remove(coverKey(bookId)) }

    /** Cover text for every book that has any, keyed by book id. */
    val allCoverDetails: Flow<Map<Long, CoverDetails>> = context.settingsStore.data.map { prefs ->
        val result = mutableMapOf<Long, CoverDetails>()
        for ((key, value) in prefs.asMap()) {
            if (!key.name.startsWith(COVER_PREFIX)) continue
            val id = key.name.removePrefix(COVER_PREFIX).toLongOrNull() ?: continue
            val json = value as? String ?: continue
            val details = runCatching { gson.fromJson(json, CoverDetails::class.java) }.getOrNull()
            if (details != null) result[id] = details
        }
        result
    }

    // -------------------------------------------------------------- app lock

    suspend fun setAppLockEnabled(value: Boolean) = edit { it[appLockKey] = value }

    private fun bookmarkKey(bookId: Long) = stringPreferencesKey(BOOKMARK_PREFIX + bookId)
    private fun coverKey(bookId: Long) = stringPreferencesKey(COVER_PREFIX + bookId)
    private fun lockKey(bookId: Long) = stringPreferencesKey(LOCK_PREFIX + bookId)

    /** A convenience lock, not encryption: the PIN is never stored in clear. */
    private fun hash(pin: String, bookId: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("aibooks:$bookId:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /** Writes every field a preset covers, in one go. */
    suspend fun applyPreset(preset: Preset) = edit {
        it[Keys.apiKey] = preset.apiKey
        it[Keys.textModel] = preset.textModel
        it[Keys.systemPrompt] = preset.systemPrompt
        it[Keys.contentLanguage] = preset.contentLanguage
        it[Keys.region] = preset.region
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.settingsStore.edit { block(it) }
    }

    private fun migrateModel(stored: String?, fallback: String): String {
        if (stored.isNullOrBlank()) return fallback
        return LEGACY_MODELS[stored] ?: stored
    }

    private fun Preferences.toSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            apiKey = this[Keys.apiKey] ?: defaults.apiKey,
            textModel = migrateModel(this[Keys.textModel], defaults.textModel),
            systemPrompt = this[Keys.systemPrompt] ?: defaults.systemPrompt,
            contentLanguage = this[Keys.contentLanguage] ?: defaults.contentLanguage,
            region = this[Keys.region] ?: defaults.region,
            uiLanguage = this[Keys.uiLanguage] ?: defaults.uiLanguage,
            fontSize = this[Keys.fontSize] ?: defaults.fontSize,
            readerTheme = this[Keys.readerTheme] ?: defaults.readerTheme,
            ttsVoice = this[Keys.ttsVoice] ?: defaults.ttsVoice,
            appLock = this[appLockKey] ?: defaults.appLock,
        )
    }
}
