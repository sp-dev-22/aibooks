package com.somdatt.aibooks.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.Bookmark
import com.somdatt.aibooks.data.model.Chapter
import com.somdatt.aibooks.data.model.CoverDetails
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

    /**
     * Per-book read-aloud settings. Each falls back to the matching global
     * value when the book has no override of its own; the reader shows the
     * effective value either way. These flows are part of the v1.8.1.0
     * shared contract (SettingsRepository.ttsRateFor / ttsPitchFor /
     * ttsVoiceGenderFor / ttsVoiceNameFor).
     */
    val ttsRate: StateFlow<Float> = settingsRepo.ttsRateFor(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1.0f)
    val ttsPitch: StateFlow<Float> = settingsRepo.ttsPitchFor(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1.0f)
    val ttsGender: StateFlow<String> = settingsRepo.ttsVoiceGenderFor(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")
    val ttsVoiceName: StateFlow<String> = settingsRepo.ttsVoiceNameFor(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    /** The cover lines for this book, so the reader can edit them in place. */
    private val _coverDetails = MutableStateFlow(CoverDetails())
    val coverDetails: StateFlow<CoverDetails> = _coverDetails.asStateFlow()

    init {
        viewModelScope.launch { _coverDetails.value = settingsRepo.coverDetails(bookId) }
    }

    fun setTtsRateFor(value: Float) = viewModelScope.launch {
        settingsRepo.setTtsRateFor(bookId, value)
    }

    fun setTtsPitchFor(value: Float) = viewModelScope.launch {
        settingsRepo.setTtsPitchFor(bookId, value)
    }

    /**
     * "Use global": remove the per-book overrides, so this book follows
     * the global speed and pitch (including future changes to them).
     */
    fun useGlobalTts() = viewModelScope.launch {
        settingsRepo.clearTtsRateFor(bookId)
        settingsRepo.clearTtsPitchFor(bookId)
    }

    fun saveCoverDetails(style: Int, details: CoverDetails) = viewModelScope.launch {
        repo.setCoverStyle(bookId, style)
        settingsRepo.setCoverDetails(bookId, details)
        _coverDetails.value = details
    }

    /** Title + cover style + cover lines, from the edit-details dialog. */
    fun saveBookDetails(title: String, style: Int, details: CoverDetails) =
        viewModelScope.launch {
            if (title.isNotBlank()) repo.renameBook(bookId, title.trim())
            repo.setCoverStyle(bookId, style)
            settingsRepo.setCoverDetails(bookId, details)
            _coverDetails.value = details
        }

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
