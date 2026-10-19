package com.somdatt.aibooks.ui.studio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.ChatTurn
import com.somdatt.aibooks.data.repo.BookRepository
import com.somdatt.aibooks.data.repo.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StudioViewModel(
    private val repo: BookRepository,
    settingsRepo: SettingsRepository,
    private val bookId: Long,
) : ViewModel() {

    val book: StateFlow<Book?> = repo.observeBook(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val messages: StateFlow<List<ChatTurn>> = repo.observeChat(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<AppSettings> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _attachedBookId = MutableStateFlow<Long?>(null)
    val attachedBookId: StateFlow<Long?> = _attachedBookId.asStateFlow()

    fun attachBook(id: Long?) { _attachedBookId.value = id }
    fun clearError() { _error.value = null }

    fun rename(title: String) = viewModelScope.launch { repo.renameBook(bookId, title) }

    fun setCover(style: Int) = viewModelScope.launch { repo.setCoverStyle(bookId, style) }

    fun saveToLibrary() = viewModelScope.launch { repo.setInLibrary(bookId, true) }

    fun saveChapter(title: String, content: String) = viewModelScope.launch {
        repo.addChapter(bookId, title, content)
    }

    fun send(prompt: String) {
        if (prompt.isBlank() || _busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.appendMessage(bookId, ROLE_USER, prompt)
                val history = repo.chatHistory(bookId).dropLast(1)
                val context = _attachedBookId.value?.let { repo.bookContext(it) }
                repo.generateText(settings.value, history, prompt, context)
                    .onSuccess { repo.appendMessage(bookId, ROLE_AI, it) }
                    .onFailure { _error.value = friendly(it) }
            } finally {
                _busy.value = false
            }
        }
    }

    fun regenerate() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                val prompt = repo.lastUserPrompt(bookId) ?: return@launch
                val history = repo.historyBeforeLastPrompt(bookId)
                val context = _attachedBookId.value?.let { repo.bookContext(it) }
                repo.generateText(settings.value, history, prompt, context)
                    .onSuccess { repo.replaceLastAssistant(bookId, it) }
                    .onFailure { _error.value = friendly(it) }
            } finally {
                _busy.value = false
            }
        }
    }

    private fun friendly(t: Throwable): String =
        if (t.message == "MISSING_API_KEY") "MISSING_API_KEY" else (t.message ?: t.toString())

    companion object {
        const val ROLE_USER = "user"
        const val ROLE_AI = "assistant"
    }
}
