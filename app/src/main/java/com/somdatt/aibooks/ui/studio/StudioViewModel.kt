package com.somdatt.aibooks.ui.studio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.ChatTurn
import com.somdatt.aibooks.data.model.CoverDetails
import com.somdatt.aibooks.data.model.Preset
import com.somdatt.aibooks.data.repo.BookRepository
import com.somdatt.aibooks.data.repo.PresetRepository
import com.somdatt.aibooks.data.repo.SettingsRepository
import com.somdatt.aibooks.util.ChapterText
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StudioViewModel(
    private val repo: BookRepository,
    private val settingsRepo: SettingsRepository,
    private val presetRepo: PresetRepository,
    private val bookId: Long,
) : ViewModel() {

    val book: StateFlow<Book?> = repo.observeBook(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val messages: StateFlow<List<ChatTurn>> = repo.observeChat(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<AppSettings> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val presets: StateFlow<List<Preset>> = presetRepo.presets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The preset chosen for this chat alone. Null means none has been picked. */
    val presetId: StateFlow<Long?> = settingsRepo.chatPreset(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val selectedPreset: StateFlow<Preset?> =
        combine(presets, presetId) { list, id -> list.firstOrNull { it.id == id } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * The presets the picker offers. When the user has made none yet, a
     * non-persisted template is offered instead, so the chat can still be
     * used the moment a key is added — it is never saved, and its key is
     * always empty until the user fills it in on the Settings page.
     */
    val pickerPresets: StateFlow<List<Preset>> = presets.map { list ->
        if (list.isEmpty()) listOf(TEMPLATE_PRESET) else list
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _useTemplate = MutableStateFlow(false)

    /** The preset a send actually uses: the chosen one, or the template. */
    val activePreset: StateFlow<Preset?> =
        combine(selectedPreset, _useTemplate, presets) { selected, useTemplate, list ->
            selected ?: if (useTemplate && list.isEmpty()) TEMPLATE_PRESET else null
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** True while the "Gemini API key needed" dialog should be shown. */
    private val _showApiKeyDialog = MutableStateFlow(false)
    val showApiKeyDialog: StateFlow<Boolean> = _showApiKeyDialog.asStateFlow()

    fun dismissApiKeyDialog() { _showApiKeyDialog.value = false }

    /**
     * A generated reply waiting in the read-only preview. Saving never
     * happens without it: the user confirms, edits, or cancels first.
     */
    data class PreviewChapter(val messageId: Long, val title: String, val body: String)

    private val _preview = MutableStateFlow<PreviewChapter?>(null)
    val preview: StateFlow<PreviewChapter?> = _preview.asStateFlow()

    fun openPreview(messageId: Long, text: String) {
        val (title, body) = ChapterText.titleAndBody(text)
        _preview.value = PreviewChapter(messageId, title, body)
    }

    fun closePreview() { _preview.value = null }

    fun confirmPreviewSave() {
        val pending = _preview.value ?: return
        _preview.value = null
        saveChapter(pending.messageId, pending.title + "\n\n" + pending.body)
    }

    /** The TTS voice gender for this book: "" (global voice), "male" or "female". */
    val voiceGender: StateFlow<String> = settingsRepo.ttsVoiceGenderFor(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    /**
     * Saves the voice choice for this book. "default" means no per-book
     * choice, so it is stored as "" (the key is removed).
     */
    fun setVoiceGender(gender: String) {
        val stored = if (gender == VOICE_DEFAULT) "" else gender
        viewModelScope.launch { settingsRepo.setTtsVoiceGender(bookId, stored) }
    }

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _attachedBookId = MutableStateFlow<Long?>(null)
    val attachedBookId: StateFlow<Long?> = _attachedBookId.asStateFlow()

    /** The prompt the user has typed but not sent; kept until it is cleared. */
    private val _draft = MutableStateFlow("")
    private val _coverDetails = MutableStateFlow(CoverDetails())
    val coverDetails: StateFlow<CoverDetails> = _coverDetails.asStateFlow()
    val draft: StateFlow<String> = _draft.asStateFlow()

    private var draftJob: Job? = null

    init {
        viewModelScope.launch { _draft.value = repo.draft(bookId) }
        viewModelScope.launch { _coverDetails.value = settingsRepo.coverDetails(bookId) }
    }

    fun attachBook(id: Long?) { _attachedBookId.value = id }

    /** Points this chat at one of the presets made on the settings page. */
    fun selectPreset(id: Long?) {
        if (id == TEMPLATE_PRESET_ID) {
            // The template is picked in memory only; it is never persisted.
            _useTemplate.value = true
            return
        }
        _useTemplate.value = false
        viewModelScope.launch { settingsRepo.setChatPreset(bookId, id) }
    }

    fun rename(title: String) = viewModelScope.launch { repo.renameBook(bookId, title) }

    fun setCover(style: Int) = viewModelScope.launch { repo.setCoverStyle(bookId, style) }

    fun setCoverDetails(details: CoverDetails) {
        _coverDetails.value = details
        viewModelScope.launch { settingsRepo.setCoverDetails(bookId, details) }
    }

    fun saveToLibrary() = viewModelScope.launch { repo.setInLibrary(bookId, true) }

    fun updateDraft(text: String) {
        _draft.value = text
        draftJob?.cancel()
        draftJob = viewModelScope.launch {
            delay(400)
            repo.saveDraft(bookId, text)
        }
    }

    /**
     * Saves a generated reply into the book, lifting its own heading out as
     * the chapter title so the reader does not show the same line twice.
     */
    fun saveChapter(messageId: Long, text: String) {
        viewModelScope.launch {
            val (title, body) = ChapterText.titleAndBody(text)
            repo.addChapter(bookId, title, body)
            repo.markMessageSaved(messageId)
        }
    }

    fun deleteMessage(messageId: Long) =
        viewModelScope.launch { repo.deleteMessage(messageId) }

    /** Edits one of the user's own messages in place (inline Edit button). */
    fun editMessage(messageId: Long, text: String) =
        viewModelScope.launch { repo.editMessage(messageId, text) }

    /**
     * Regenerates a reply to one specific user message (its inline
     * Regenerate button): the history before that message plus its text
     * go to Gemini, and the fresh reply is appended as a new bubble, so
     * later messages are never overwritten.
     */
    fun regenerateFrom(turn: ChatTurn) {
        if (_busy.value || !turn.isUser) return
        val preset = activePreset.value
        if (preset == null) {
            _showApiKeyDialog.value = true
            viewModelScope.launch {
                repo.appendMessage(bookId, ChatTurn.ROLE_AI, NO_PRESET, failed = true)
            }
            return
        }
        if (preset.apiKey.isBlank()) {
            _showApiKeyDialog.value = true
            viewModelScope.launch {
                repo.appendMessage(bookId, ChatTurn.ROLE_AI, "MISSING_API_KEY", failed = true)
            }
            return
        }
        viewModelScope.launch {
            _busy.value = true
            try {
                val history = repo.historyBeforeMessage(bookId, turn.id)
                val context = _attachedBookId.value?.let { repo.bookContext(it) }
                repo.generateText(preset, history, turn.text, context)
                    .onSuccess { repo.appendMessage(bookId, ChatTurn.ROLE_AI, it) }
                    .onFailure {
                        repo.appendMessage(
                            bookId = bookId,
                            role = ChatTurn.ROLE_AI,
                            text = it.message ?: it.toString(),
                            failed = true,
                        )
                    }
            } finally {
                _busy.value = false
            }
        }
    }

    /** Clears every message and the unsent draft for this book. */
    fun clearChat() = viewModelScope.launch {
        repo.clearChat(bookId)
        repo.clearDraft(bookId)
        _draft.value = ""
    }

    fun send(prompt: String) {
        if (prompt.isBlank() || _busy.value) return
        val preset = activePreset.value
        if (preset == null) {
            // Nothing is generated without a preset, and the draft is kept so
            // the prompt is still there once one is chosen.
            _showApiKeyDialog.value = true
            viewModelScope.launch {
                repo.appendMessage(bookId, ChatTurn.ROLE_AI, NO_PRESET, failed = true)
            }
            return
        }
        if (preset.apiKey.isBlank()) {
            // No key, no API call: the user must add their own key first.
            _showApiKeyDialog.value = true
            viewModelScope.launch {
                repo.appendMessage(bookId, ChatTurn.ROLE_AI, "MISSING_API_KEY", failed = true)
            }
            return
        }
        viewModelScope.launch {
            _busy.value = true
            _draft.value = ""
            repo.clearDraft(bookId)
            try {
                repo.appendMessage(bookId, ChatTurn.ROLE_USER, prompt)
                val history = repo.chatHistory(bookId).dropLast(1)
                val context = _attachedBookId.value?.let { repo.bookContext(it) }
                repo.generateTextStream(preset, history, prompt, context) { partial ->
                    // The stream writes the reply live, one bubble at a time.
                    viewModelScope.launch { repo.upsertLastAssistant(bookId, partial) }
                }
                    .onSuccess { repo.upsertLastAssistant(bookId, it) }
                    .onFailure {
                        repo.appendMessage(
                            bookId = bookId,
                            role = ChatTurn.ROLE_AI,
                            text = it.message ?: it.toString(),
                            failed = true,
                        )
                    }
            } finally {
                _busy.value = false
            }
        }
    }

    fun regenerate() {
        if (_busy.value) return
        val preset = activePreset.value
        if (preset == null) {
            _showApiKeyDialog.value = true
            viewModelScope.launch {
                repo.appendMessage(bookId, ChatTurn.ROLE_AI, NO_PRESET, failed = true)
            }
            return
        }
        if (preset.apiKey.isBlank()) {
            _showApiKeyDialog.value = true
            viewModelScope.launch {
                repo.appendMessage(bookId, ChatTurn.ROLE_AI, "MISSING_API_KEY", failed = true)
            }
            return
        }
        viewModelScope.launch {
            _busy.value = true
            try {
                val prompt = repo.lastUserPrompt(bookId) ?: return@launch
                val history = repo.historyBeforeLastPrompt(bookId)
                val context = _attachedBookId.value?.let { repo.bookContext(it) }
                repo.generateTextStream(preset, history, prompt, context) { partial ->
                    viewModelScope.launch { repo.upsertLastAssistant(bookId, partial) }
                }
                    .onSuccess { repo.upsertLastAssistant(bookId, it) }
                    .onFailure {
                        repo.appendMessage(
                            bookId = bookId,
                            role = ChatTurn.ROLE_AI,
                            text = it.message ?: it.toString(),
                            failed = true,
                        )
                    }
            } finally {
                _busy.value = false
            }
        }
    }

    companion object {
        /** Marks the bubble shown when a chat has no preset yet. */
        const val NO_PRESET = "NO_PRESET"

        /** The template preset's id. It is never stored in the database. */
        const val TEMPLATE_PRESET_ID = -1L

        const val VOICE_DEFAULT = "default"
        const val VOICE_MALE = "male"
        const val VOICE_FEMALE = "female"

        /**
         * The built-in preset template, offered when the user has made no
         * presets yet. Its key is empty on purpose: AiBooks ships no API
         * key, the user adds their own in Settings.
         */
        val TEMPLATE_PRESET = Preset(
            id = TEMPLATE_PRESET_ID,
            title = "My Gemini (add your key)",
            apiKey = "",
            textModel = "gemini-3.8-flash",
            systemPrompt = AppSettings.DEFAULT_SYSTEM_PROMPT,
            contentLanguage = "English",
            region = "India",
        )
    }
}
