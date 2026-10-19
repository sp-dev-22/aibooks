package com.somdatt.aibooks.data.repo

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.data.model.Preset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "aibooks_settings")

class SettingsRepository(private val context: Context) {

    private companion object {
        /** Values written by an older build, mapped to their replacement. */
        val LEGACY_MODELS = mapOf(
            "gemini-2.5-flash" to "gemini-3.8-flash",
        )
    }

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
        val speechSpeed = floatPreferencesKey("speech_speed")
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
    suspend fun setSpeechSpeed(value: Float) = edit { it[Keys.speechSpeed] = value }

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
            speechSpeed = this[Keys.speechSpeed] ?: defaults.speechSpeed,
        )
    }
}
