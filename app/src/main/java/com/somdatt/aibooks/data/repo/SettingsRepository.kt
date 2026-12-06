package com.somdatt.aibooks.data.repo

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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
        const val READER_BG_PREFIX = "reader_bg_"
        const val CHAT_PRESET_PREFIX = "chat_preset_"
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
        val ttsRate = floatPreferencesKey("tts_rate")
        val ttsPitch = floatPreferencesKey("tts_pitch")
        val lastSeenVersion = stringPreferencesKey("last_seen_version")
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

    // -------------------------------------------------- per-book appearance

    /**
     * The page colour of one book. Books remember their own background, so
     * two books can be read side by side in different colours; the global
     * setting is only the starting point for a book that has never been set.
     */
    fun readerThemeFor(bookId: Long): Flow<Int> = context.settingsStore.data.map { prefs ->
        prefs[readerBgKey(bookId)] ?: prefs[Keys.readerTheme] ?: AppSettings().readerTheme
    }

    suspend fun readerThemeOf(bookId: Long): Int = readerThemeFor(bookId).first()

    suspend fun setReaderThemeFor(bookId: Long, value: Int) =
        edit { it[readerBgKey(bookId)] = value }

    // ----------------------------------------------------- per-chat preset

    /**
     * Which AI preset a book's generator chat uses. There is no default: a
     * chat with nothing chosen has no preset until the user picks one.
     */
    fun chatPreset(bookId: Long): Flow<Long?> = context.settingsStore.data.map { prefs ->
        prefs[presetKey(bookId)]
    }

    suspend fun chatPresetOf(bookId: Long): Long? =
        context.settingsStore.data.first()[presetKey(bookId)]

    suspend fun setChatPreset(bookId: Long, presetId: Long?) = edit { prefs ->
        if (presetId == null) prefs.remove(presetKey(bookId)) else prefs[presetKey(bookId)] = presetId
    }

    /** Forgets everything stored for a book that is being deleted. */
    suspend fun clearBookSettings(bookId: Long) = edit { prefs ->
        prefs.remove(bookmarkKey(bookId))
        prefs.remove(coverKey(bookId))
        prefs.remove(lockKey(bookId))
        prefs.remove(readerBgKey(bookId))
        prefs.remove(presetKey(bookId))
        prefs.remove(ttsVoiceGenderKey(bookId))
        prefs.remove(ttsVoiceNameKey(bookId))
        prefs.remove(ttsRateKey(bookId))
        prefs.remove(ttsPitchKey(bookId))
    }
    suspend fun setTtsVoice(value: String) = edit { it[Keys.ttsVoice] = value }

    suspend fun setTtsRate(value: Float) = edit { it[Keys.ttsRate] = value }

    suspend fun setTtsPitch(value: Float) = edit { it[Keys.ttsPitch] = value }

    // ------------------------------------------------------- last seen version

    /** App version the What's New popup was last shown for. */
    val lastSeenVersion: Flow<String> = context.settingsStore.data.map { prefs ->
        prefs[Keys.lastSeenVersion] ?: ""
    }

    suspend fun setLastSeenVersion(value: String) = edit { it[Keys.lastSeenVersion] = value }

    // ------------------------------------------------------- per-book TTS voice

    /**
     * Which voice gender a book reads aloud in ("male" / "female" / "").
     * Empty means no per-book choice: the global voice is used.
     */
    fun ttsVoiceGenderFor(bookId: Long): Flow<String> = context.settingsStore.data.map { prefs ->
        prefs[ttsVoiceGenderKey(bookId)] ?: ""
    }

    suspend fun setTtsVoiceGender(bookId: Long, value: String) = edit { prefs ->
        if (value.isBlank()) prefs.remove(ttsVoiceGenderKey(bookId))
        else prefs[ttsVoiceGenderKey(bookId)] = value
    }

    /** A specific voice name picked for one book, or "" for the global voice. */
    fun ttsVoiceNameFor(bookId: Long): Flow<String> = context.settingsStore.data.map { prefs ->
        prefs[ttsVoiceNameKey(bookId)] ?: ""
    }

    suspend fun setTtsVoiceName(bookId: Long, value: String) = edit { prefs ->
        if (value.isBlank()) prefs.remove(ttsVoiceNameKey(bookId))
        else prefs[ttsVoiceNameKey(bookId)] = value
    }

    // ------------------------------------------------- per-book TTS rate/pitch

    /**
     * Reading speed for one book. Falls back to the global [AppSettings.ttsRate]
     * when the book has no override of its own.
     */
    fun ttsRateFor(bookId: Long): Flow<Float> = context.settingsStore.data.map { prefs ->
        prefs[ttsRateKey(bookId)] ?: prefs[Keys.ttsRate] ?: AppSettings().ttsRate
    }

    suspend fun setTtsRateFor(bookId: Long, value: Float) = edit { it[ttsRateKey(bookId)] = value }

    /** Reading pitch for one book, falling back to the global [AppSettings.ttsPitch]. */
    fun ttsPitchFor(bookId: Long): Flow<Float> = context.settingsStore.data.map { prefs ->
        prefs[ttsPitchKey(bookId)] ?: prefs[Keys.ttsPitch] ?: AppSettings().ttsPitch
    }

    suspend fun setTtsPitchFor(bookId: Long, value: Float) =
        edit { it[ttsPitchKey(bookId)] = value }

    /** Remove the per-book overrides so the book follows the global rate/pitch again. */
    suspend fun clearTtsRateFor(bookId: Long) = edit { it.remove(ttsRateKey(bookId)) }

    suspend fun clearTtsPitchFor(bookId: Long) = edit { it.remove(ttsPitchKey(bookId)) }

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
    private fun readerBgKey(bookId: Long) = intPreferencesKey(READER_BG_PREFIX + bookId)
    private fun presetKey(bookId: Long) = longPreferencesKey(CHAT_PRESET_PREFIX + bookId)
    private fun ttsVoiceGenderKey(bookId: Long) = stringPreferencesKey("tts_voice_gender_$bookId")
    private fun ttsVoiceNameKey(bookId: Long) = stringPreferencesKey("tts_voice_name_$bookId")
    private fun ttsRateKey(bookId: Long) = floatPreferencesKey("tts_rate_$bookId")
    private fun ttsPitchKey(bookId: Long) = floatPreferencesKey("tts_pitch_$bookId")

    /** A convenience lock, not encryption: the PIN is never stored in clear. */
    private fun hash(pin: String, bookId: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("aibooks:$bookId:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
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
            ttsRate = this[Keys.ttsRate] ?: defaults.ttsRate,
            ttsPitch = this[Keys.ttsPitch] ?: defaults.ttsPitch,
            appLock = this[appLockKey] ?: defaults.appLock,
        )
    }
}
