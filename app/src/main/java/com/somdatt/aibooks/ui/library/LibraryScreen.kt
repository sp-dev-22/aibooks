package com.somdatt.aibooks.ui.library

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.somdatt.aibooks.R
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.CoverDetails
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.playback.SpeechChunker
import com.somdatt.aibooks.ui.common.Badge
import com.somdatt.aibooks.ui.common.BookActionsSheet
import com.somdatt.aibooks.ui.common.BookCover
import com.somdatt.aibooks.ui.common.CoverStyles
import com.somdatt.aibooks.ui.common.EmptyState
import com.somdatt.aibooks.ui.common.PinPromptDialog
import com.somdatt.aibooks.ui.common.ScreenHeader
import com.somdatt.aibooks.util.BookImporter
import com.somdatt.aibooks.util.RichText
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class LibrarySort { TITLE, NEWEST, OLDEST, PROGRESS }

/** How far a book has been read, from its continue mark. */
data class ReadingProgress(val fraction: Float, val totalChunks: Int) {
    val readChunks: Int get() = (fraction * totalChunks).roundToInt()
    val isFinished: Boolean get() = fraction >= 0.999f
}

/**
 * Loads every book's progress from its bookmark and chapters. No new tables:
 * progress is derived, never stored. A book with no continue mark is 0%;
 * a mark on the last chunk of the last chapter is 100%.
 */
@Composable
fun rememberBookProgress(
    container: AppContainer,
    books: List<Book>,
): Map<Long, ReadingProgress> {
    var progress by remember { mutableStateOf<Map<Long, ReadingProgress>>(emptyMap()) }
    LaunchedEffect(books) {
        val result = mutableMapOf<Long, ReadingProgress>()
        for (book in books) {
            result[book.id] = runCatching { readingProgressOf(container, book.id) }
                .getOrDefault(ReadingProgress(0f, 0))
        }
        progress = result
    }
    return progress
}

private suspend fun readingProgressOf(
    container: AppContainer,
    bookId: Long,
): ReadingProgress {
    val chapters = container.books.chapters(bookId)
    if (chapters.isEmpty()) return ReadingProgress(0f, 0)
    val totalChunks = chapters.sumOf { chapter ->
        SpeechChunker.paragraphs(RichText.plain(chapter.content)).size
    }
    val mark = container.settings.bookmark(bookId)
        ?: return ReadingProgress(0f, totalChunks)
    val chapterPos = chapters.indexOfFirst { it.id == mark.chapterId }
        .takeIf { it >= 0 } ?: return ReadingProgress(0f, totalChunks)
    val chapterChunks = SpeechChunker.paragraphs(
        RichText.plain(chapters[chapterPos].content),
    ).size.coerceAtLeast(1)
    val within = (mark.chunkIndex + 1).coerceIn(0, chapterChunks) / chapterChunks.toFloat()
    val fraction = ((chapterPos + within) / chapters.size).coerceIn(0f, 1f)
    return ReadingProgress(fraction, totalChunks)
}

@Composable
fun LibraryScreen(
    container: AppContainer,
    onOpenBook: (Long) -> Unit,
    onOpenChat: (Long) -> Unit,
) {
    val books by container.books.observeLibraryBooks().collectAsState(initial = emptyList())
    val markedIds by container.settings.bookmarkedIds.collectAsState(initial = emptySet())
    val lockedIds by container.settings.lockedIds.collectAsState(initial = emptySet())
    val coverDetails by container.settings.allCoverDetails.collectAsState(initial = emptyMap())
    val progress = rememberBookProgress(container, books)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var query by rememberSaveable { mutableStateOf("") }
    var sort by remember { mutableStateOf(LibrarySort.NEWEST) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Book?>(null) }
    var pinTarget by remember { mutableStateOf<Book?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }
    val wrongPin = stringResource(R.string.pin_wrong)

    // v1.8.1.0 feature 1: pick an EPUB, PDF or TXT file to import.
    // Imported books go straight to the Library (source USER).
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = BookImporter.importFile(context, uri, container.books)
                Toast.makeText(
                    context,
                    context.getString(
                        if (result.isSuccess) R.string.import_done else R.string.import_failed,
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val filtered = remember(books, query, coverDetails) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) {
            books
        } else {
            books.filter { book ->
                val author = coverDetails[book.id]?.author.orEmpty()
                book.title.lowercase().contains(needle) ||
                    book.description.lowercase().contains(needle) ||
                    author.lowercase().contains(needle)
            }
        }
    }
    val shown = remember(filtered, sort, progress) {
        when (sort) {
            LibrarySort.TITLE -> filtered.sortedBy { it.title.lowercase() }
            LibrarySort.NEWEST -> filtered.sortedByDescending { it.createdAt }
            LibrarySort.OLDEST -> filtered.sortedBy { it.createdAt }
            LibrarySort.PROGRESS -> filtered.sortedByDescending { progress[it.id]?.fraction ?: 0f }
        }
    }

    val finished = progress.values.count { it.isFinished }
    val inProgress = progress.values.count { it.fraction > 0f && !it.isFinished }
    val pagesRead = progress.values.sumOf { it.readChunks } /
        SpeechChunker.PARAGRAPHS_PER_PAGE

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(
                title = stringResource(R.string.tab_library),
                subtitle = stringResource(R.string.library_subtitle),
                trailing = {
                    TextButton(onClick = {
                        importLauncher.launch(
                            arrayOf("application/epub+zip", "application/pdf", "text/plain"),
                        )
                    }) {
                        Icon(
                            Icons.Filled.FileUpload,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 4.dp),
                        )
                        Text(stringResource(R.string.import_book))
                    }
                },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.library_search_hint)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    IconButton(onClick = { sortMenuOpen = true }) {
                        Icon(
                            Icons.Filled.Sort,
                            contentDescription = stringResource(R.string.library_sort),
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.sort_title)) },
                            onClick = { sort = LibrarySort.TITLE; sortMenuOpen = false },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.sort_newest)) },
                            onClick = { sort = LibrarySort.NEWEST; sortMenuOpen = false },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.sort_oldest)) },
                            onClick = { sort = LibrarySort.OLDEST; sortMenuOpen = false },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.sort_progress)) },
                            onClick = { sort = LibrarySort.PROGRESS; sortMenuOpen = false },
                        )
                    }
                }
            }
            if (books.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.library_stats,
                        books.size,
                        finished,
                        inProgress,
                        pagesRead,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
                )
            }
            if (books.isEmpty()) {
                EmptyState(stringResource(R.string.empty_library))
            } else if (shown.isEmpty()) {
                EmptyState(stringResource(R.string.empty_library))
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 140.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(shown, key = { it.id }) { book ->
                        LibraryBookCard(
                            book = book,
                            details = coverDetails[book.id] ?: CoverDetails(),
                            progress = progress[book.id],
                            marked = book.id in markedIds,
                            locked = book.id in lockedIds,
                            onClick = {
                                if (book.id in lockedIds) pinTarget = book else onOpenBook(book.id)
                            },
                            onLongClick = { selected = book },
                        )
                    }
                }
            }
        }
    }

    selected?.let { book ->
        BookActionsSheet(
            container = container,
            book = book,
            locked = book.id in lockedIds,
            onDismiss = { selected = null },
            onOpenBook = { onOpenBook(book.id) },
            onOpenChat = { onOpenChat(book.id) },
        )
    }

    pinTarget?.let { book ->
        PinPromptDialog(
            title = book.title,
            externalError = pinError,
            onDismiss = {
                pinTarget = null
                pinError = null
            },
            onSubmit = { pin ->
                scope.launch {
                    if (container.settings.verifyBookPin(book.id, pin)) {
                        pinTarget = null
                        pinError = null
                        onOpenBook(book.id)
                    } else {
                        pinError = wrongPin
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryBookCard(
    book: Book,
    details: CoverDetails,
    progress: ReadingProgress?,
    marked: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        BookCover(
            style = book.coverStyle,
            title = book.title,
            details = details,
            titleSize = 18,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f),
        )
        Text(
            text = book.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
        )
        Text(
            text = details.author.ifBlank { CoverStyles.name(book.coverStyle) },
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp, top = 2.dp),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(start = 2.dp, top = 4.dp),
        ) {
            Badge(text = stringResource(R.string.chip_in_library))
            if (marked) {
                Badge(text = stringResource(R.string.reader_marked_chip))
            }
            if (locked) {
                Badge(text = stringResource(R.string.reader_locked_chip))
            }
        }
        if (progress != null && progress.totalChunks > 0) {
            LinearProgressIndicator(
                progress = { progress.fraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 2.dp, top = 8.dp),
            )
            Text(
                text = stringResource(
                    R.string.library_progress,
                    (progress.fraction * 100).roundToInt(),
                ),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp, top = 2.dp),
            )
        }
    }
}
