package com.somdatt.aibooks.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.somdatt.aibooks.data.repo.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Editable copy of the stored settings.
 *
 * The previous version of this screen seeded its text fields from
 * `AppSettings()` (the defaults) on first composition, because DataStore
 * emits asynchronously. That meant the saved values were never shown and
 * tapping Save wrote the blanks back over them. Here the state is null
 * until the *stored* values have actually arrived, so nothing is seeded
 * from defaults and nothing can be clobbered.
 */
data class SettingsForm(
    val apiKey: String = "",
    val textModel: String = "",
    val audioModel: String = "",
    val systemPrompt: String = "",
    val contentLanguage: String = "",
    val region: String = "",
    val ttsVoice: String = "",
    val fontSize: Float = 18f,
    val uiLanguage: String = "en",
)

class SettingsViewModel(private val repo: SettingsRepository) : ViewModel() {

    private val _form = MutableStateFlow<SettingsForm?>(null)
    val form: StateFlow<SettingsForm?> = _form.asStateFlow()

    private val _savedTick = MutableStateFlow(0)
    val savedTick: StateFlow<Int> = _savedTick.asStateFlow()

    init {
        viewModelScope.launch {
            val stored = repo.settings.first()
            _form.value = SettingsForm(
                apiKey = stored.apiKey,
                textModel = stored.textModel,
                audioModel = stored.audioModel,
                systemPrompt = stored.systemPrompt,
                contentLanguage = stored.contentLanguage,
                region = stored.region,
                ttsVoice = stored.ttsVoice,
                fontSize = stored.fontSize,
                uiLanguage = stored.uiLanguage,
            )
        }
    }

    fun edit(block: (SettingsForm) -> SettingsForm) {
        _form.update { current -> current?.let(block) }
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
            repo.setAudioModel(form.audioModel.trim())
            repo.setSystemPrompt(form.systemPrompt)
            repo.setContentLanguage(form.contentLanguage.trim())
            repo.setRegion(form.region.trim())
            repo.setTtsVoice(form.ttsVoice.trim())
            repo.setFontSize(form.fontSize)
            repo.setUiLanguage(form.uiLanguage)
            _savedTick.value += 1
        }
    }
}
