package com.somdatt.aibooks.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.Bookmark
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

    /** A chapter sent over from the chat to be edited before it is saved. */
    private val _edit = MutableStateFlow(ReaderHandoff.take())
    val edit: StateFlow<PreviewPayload?> = _edit.asStateFlow()

    private val _bookmark = MutableStateFlow<Bookmark?>(null)
    val bookmark: StateFlow<Bookmark?> = _bookmark.asStateFlow()

    init {
        viewModelScope.launch { _bookmark.value = settingsRepo.bookmark(bookId) }
    }

    fun discardEdit() {
        ReaderHandoff.clear()
        _edit.value = null
    }

    /** Saves the edited chapter into the book and leaves edit mode. */
    fun saveEdit(title: String, body: String, onSaved: (Long) -> Unit) {
        viewModelScope.launch {
            val chapterId = repo.addChapter(bookId, title.ifBlank { "Chapter" }, body)
            repo.setInLibrary(bookId, true)
            ReaderHandoff.clear()
            _edit.value = null
            onSaved(chapterId)
        }
    }

    fun toggleBookmark(chapterId: Long, chunkIndex: Int) {
        viewModelScope.launch {
            if (_bookmark.value != null) {
                settingsRepo.clearBookmark(bookId)
                _bookmark.value = null
            } else {
                settingsRepo.setBookmark(bookId, chapterId, chunkIndex)
                _bookmark.value = Bookmark(chapterId, chunkIndex)
            }
        }
    }

    fun setFontSize(value: Float) = viewModelScope.launch { settingsRepo.setFontSize(value) }

    fun setReaderTheme(value: Int) = viewModelScope.launch { settingsRepo.setReaderTheme(value) }

    fun deleteChapter(chapter: Chapter) = viewModelScope.launch { repo.deleteChapter(chapter.id) }
}
