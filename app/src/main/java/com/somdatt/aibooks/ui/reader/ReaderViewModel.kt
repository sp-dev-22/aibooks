package com.somdatt.aibooks.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.Bookmark
import com.somdatt.aibooks.data.model.Chapter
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

    /** The page colour of this book alone, remembered across visits. */
    val background: StateFlow<Int> = settingsRepo.readerThemeFor(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings().readerTheme)

    private val _bookmark = MutableStateFlow<Bookmark?>(null)
    val bookmark: StateFlow<Bookmark?> = _bookmark.asStateFlow()

    init {
        viewModelScope.launch { _bookmark.value = settingsRepo.bookmark(bookId) }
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

    /** Stored per book, so each book keeps its own background. */
    fun setBackground(value: Int) = viewModelScope.launch {
        settingsRepo.setReaderThemeFor(bookId, value)
    }

    fun deleteChapter(chapter: Chapter) = viewModelScope.launch { repo.deleteChapter(chapter.id) }
}
