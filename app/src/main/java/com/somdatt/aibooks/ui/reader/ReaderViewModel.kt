package com.somdatt.aibooks.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.Chapter
import com.somdatt.aibooks.data.model.PreviewPayload
import com.somdatt.aibooks.data.repo.BookRepository
import com.somdatt.aibooks.data.repo.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ReaderViewModel(
    private val repo: BookRepository,
    private val settingsRepo: SettingsRepository,
    private val bookId: Long,
) : ViewModel() {

    val book: StateFlow<Book?> = repo.observeBook(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val chapters: StateFlow<List<Chapter>> = repo.observeChapters(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<AppSettings> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _preview = MutableStateFlow(ReaderHandoff.take())
    val preview: StateFlow<PreviewPayload?> = _preview.asStateFlow()

    fun discardPreview() {
        ReaderHandoff.clear()
        _preview.value = null
    }

    /** Saves the previewed chapter into the book and returns to normal reading. */
    fun savePreview(onSaved: (Long) -> Unit) {
        val payload = _preview.value ?: return
        viewModelScope.launch {
            val chapterId = repo.addChapter(bookId, payload.title.ifBlank { "Chapter" }, payload.content)
            repo.setInLibrary(bookId, true)
            ReaderHandoff.clear()
            _preview.value = null
            onSaved(chapterId)
        }
    }

    fun setFontSize(value: Float) = viewModelScope.launch { settingsRepo.setFontSize(value) }

    fun setReaderTheme(value: Int) = viewModelScope.launch { settingsRepo.setReaderTheme(value) }

    fun deleteChapter(chapter: Chapter) = viewModelScope.launch { repo.deleteChapter(chapter.id) }
}
