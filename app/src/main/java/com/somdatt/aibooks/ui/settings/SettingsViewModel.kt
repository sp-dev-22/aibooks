package com.somdatt.aibooks.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.somdatt.aibooks.data.model.Preset
import com.somdatt.aibooks.data.repo.PresetRepository
import com.somdatt.aibooks.data.repo.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Editable copy of the stored settings.
 *
 * The state stays null until the *stored* values have actually arrived, so
 * nothing is ever seeded from the defaults and a save cannot clobber what
 * was there before.
 */
data class SettingsForm(
    val apiKey: String = "",
    val textModel: String = "",
    val systemPrompt: String = "",
    val contentLanguage: String = "",
    val region: String = "",
    val ttsVoice: String = "",
    val ttsRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val fontSize: Float = 18f,
    val uiLanguage: String = "en",
    val appLock: Boolean = false,
)

class SettingsViewModel(
    private val repo: SettingsRepository,
    private val presetRepo: PresetRepository,
) : ViewModel() {

    private val _form = MutableStateFlow<SettingsForm?>(null)
    val form: StateFlow<SettingsForm?> = _form.asStateFlow()

    val presets: StateFlow<List<Preset>> = presetRepo.presets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** A string resource id to show as a one-off confirmation. */
    private val _toast = MutableStateFlow<Int?>(null)
    val toast: StateFlow<Int?> = _toast.asStateFlow()

    init {
        viewModelScope.launch {
            val stored = repo.settings.first()
            _form.value = SettingsForm(
                apiKey = stored.apiKey,
                textModel = stored.textModel,
                systemPrompt = stored.systemPrompt,
                contentLanguage = stored.contentLanguage,
                region = stored.region,
                ttsVoice = stored.ttsVoice,
                ttsRate = stored.ttsRate,
                ttsPitch = stored.ttsPitch,
                fontSize = stored.fontSize,
                uiLanguage = stored.uiLanguage,
                appLock = stored.appLock,
            )
        }
    }

    fun edit(block: (SettingsForm) -> SettingsForm) {
        _form.update { current -> current?.let(block) }
    }

    fun consumeToast() { _toast.value = null }

    /** Re-reads the stored settings, e.g. after a restore replaced them. */
    fun reload() {
        viewModelScope.launch {
            val stored = repo.settings.first()
            _form.value = SettingsForm(
                apiKey = stored.apiKey,
                textModel = stored.textModel,
                systemPrompt = stored.systemPrompt,
                contentLanguage = stored.contentLanguage,
                region = stored.region,
                ttsVoice = stored.ttsVoice,
                ttsRate = stored.ttsRate,
                ttsPitch = stored.ttsPitch,
                fontSize = stored.fontSize,
                uiLanguage = stored.uiLanguage,
                appLock = stored.appLock,
            )
        }
    }

    /**
     * Read-aloud speed and pitch apply at once, not on Save: they are the
     * values the next read-aloud actually uses, so a slider that waits for
     * Save would feel broken.
     */
    fun setTtsRate(value: Float) {
        edit { it.copy(ttsRate = value) }
        viewModelScope.launch { repo.setTtsRate(value) }
    }

    fun setTtsPitch(value: Float) {
        edit { it.copy(ttsPitch = value) }
        viewModelScope.launch { repo.setTtsPitch(value) }
    }

    /** Takes effect at once, so the user sees the lock on the next return. */
    fun setAppLock(enabled: Boolean) {
        edit { it.copy(appLock = enabled) }
        viewModelScope.launch { repo.setAppLockEnabled(enabled) }
    }

    /** App language applies immediately; everything else waits for Save. */
    fun chooseUiLanguage(tag: String) {
        edit { it.copy(uiLanguage = tag) }
        viewModelScope.launch { repo.setUiLanguage(tag) }
    }

    fun save() {
        val form = _form.value ?: return
        viewModelScope.launch {
            repo.setApiKey(form.apiKey.trim())
            repo.setTextModel(form.textModel.trim())
            repo.setSystemPrompt(form.systemPrompt)
            repo.setContentLanguage(form.contentLanguage.trim())
            repo.setRegion(form.region.trim())
            repo.setTtsVoice(form.ttsVoice.trim())
            repo.setTtsRate(form.ttsRate)
            repo.setTtsPitch(form.ttsPitch)
            repo.setFontSize(form.fontSize)
            repo.setUiLanguage(form.uiLanguage)
            repo.setAppLockEnabled(form.appLock)
            _toast.value = TOAST_SETTINGS_SAVED
        }
    }

    // --------------------------------------------------------------- presets

    fun savePreset(title: String) {
        val form = _form.value ?: return
        viewModelScope.launch {
            presetRepo.save(
                title = title,
                apiKey = form.apiKey.trim(),
                textModel = form.textModel.trim(),
                systemPrompt = form.systemPrompt,
                contentLanguage = form.contentLanguage.trim(),
                region = form.region.trim(),
            )
            _toast.value = TOAST_PRESET_SAVED
        }
    }

    /** Replaces every field of an existing preset. */
    fun updatePreset(
        id: Long,
        title: String,
        apiKey: String,
        textModel: String,
        systemPrompt: String,
        contentLanguage: String,
        region: String,
    ) {
        viewModelScope.launch {
            presetRepo.update(
                id = id,
                title = title,
                apiKey = apiKey.trim(),
                textModel = textModel.trim(),
                systemPrompt = systemPrompt,
                contentLanguage = contentLanguage.trim(),
                region = region.trim(),
            )
            _toast.value = TOAST_PRESET_SAVED
        }
    }

    fun deletePreset(id: Long) {
        viewModelScope.launch { presetRepo.delete(id) }
    }

    companion object {
        const val TOAST_SETTINGS_SAVED = 1
        const val TOAST_PRESET_SAVED = 2
    }
}
