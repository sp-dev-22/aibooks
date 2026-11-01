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
    fun selectPreset(id: Long?) = viewModelScope.launch { settingsRepo.setChatPreset(bookId, id) }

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

    /** Clears every message and the unsent draft for this book. */
    fun clearChat() = viewModelScope.launch {
        repo.clearChat(bookId)
        repo.clearDraft(bookId)
        _draft.value = ""
    }

    fun send(prompt: String) {
        if (prompt.isBlank() || _busy.value) return
        val preset = selectedPreset.value
        if (preset == null) {
            // Nothing is generated without a preset, and the draft is kept so
            // the prompt is still there once one is chosen.
            viewModelScope.launch {
                repo.appendMessage(bookId, ChatTurn.ROLE_AI, NO_PRESET, failed = true)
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
                repo.generateText(preset, history, prompt, context)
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

    fun regenerate() {
        if (_busy.value) return
        val preset = selectedPreset.value
        if (preset == null) {
            viewModelScope.launch {
                repo.appendMessage(bookId, ChatTurn.ROLE_AI, NO_PRESET, failed = true)
            }
            return
        }
        viewModelScope.launch {
            _busy.value = true
            try {
                val prompt = repo.lastUserPrompt(bookId) ?: return@launch
                val history = repo.historyBeforeLastPrompt(bookId)
                val context = _attachedBookId.value?.let { repo.bookContext(it) }
                repo.generateText(preset, history, prompt, context)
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
    }
}
