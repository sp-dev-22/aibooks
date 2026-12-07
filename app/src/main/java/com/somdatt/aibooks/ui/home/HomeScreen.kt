package com.somdatt.aibooks.ui.home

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.CoverDetails
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.util.BookImporter
import com.somdatt.aibooks.ui.common.Badge
import com.somdatt.aibooks.ui.common.BookActionsSheet
import com.somdatt.aibooks.ui.common.BookCover
import com.somdatt.aibooks.ui.common.CoverStyles
import com.somdatt.aibooks.ui.common.EmptyState
import com.somdatt.aibooks.ui.common.PinPromptDialog
import com.somdatt.aibooks.ui.common.ScreenHeader
import com.somdatt.aibooks.ui.library.ReadingProgress
import com.somdatt.aibooks.ui.library.rememberBookProgress
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    container: AppContainer,
    onOpenBook: (Long) -> Unit,
    onOpenChat: (Long) -> Unit,
    onNewBook: (Long) -> Unit,
) {
    val books by container.books.observeStudioBooks().collectAsState(initial = emptyList())
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val markedIds by container.settings.bookmarkedIds.collectAsState(initial = emptySet())
    val lockedIds by container.settings.lockedIds.collectAsState(initial = emptySet())
    val coverDetails by container.settings.allCoverDetails.collectAsState(initial = emptyMap())
    val progress = rememberBookProgress(container, books)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var showNew by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Book?>(null) }
    var pinTarget by remember { mutableStateOf<Book?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }
    val wrongPin = stringResource(R.string.pin_wrong)
    val savedToast = stringResource(R.string.saved_to_library)

    // v1.8.1.0 feature 1: same import entry as the Library — imported
    // books go straight to the Library (source USER).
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

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(
                title = stringResource(R.string.tab_home),
                subtitle = stringResource(R.string.home_subtitle),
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
            if (books.isEmpty()) {
                EmptyState(stringResource(R.string.empty_home))
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 140.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(books, key = { it.id }) { book ->
                        StudioBookCard(
                            book = book,
                            details = coverDetails[book.id] ?: CoverDetails(),
                            progress = progress[book.id],
                            marked = book.id in markedIds,
                            locked = book.id in lockedIds,
                            onClick = {
                                if (book.id in lockedIds) pinTarget = book else onOpenBook(book.id)
                            },
                            onLongClick = { selected = book },
                            onSaveToLibrary = {
                                scope.launch {
                                    container.books.setInLibrary(book.id, true)
                                    Toast.makeText(context, savedToast, Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { showNew = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_new_book))
        }
    }

    if (showNew) {
        NewBookDialog(
            onDismiss = { showNew = false },
            onConfirm = { title, style, voiceGender ->
                showNew = false
                scope.launch {
                    val id = container.books.createBook(
                        title = title,
                        coverStyle = style,
                        language = settings.contentLanguage,
                    )
                    // The voice picked here is this book's read-aloud voice.
                    if (voiceGender.isNotBlank()) {
                        container.settings.setTtsVoiceGender(id, voiceGender)
                    }
                    onNewBook(id)
                }
            },
        )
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
private fun StudioBookCard(
    book: Book,
    details: CoverDetails,
    progress: ReadingProgress?,
    marked: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSaveToLibrary: () -> Unit,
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
            Badge(text = stringResource(R.string.chip_in_studio))
            if (book.inLibrary) {
                Badge(text = stringResource(R.string.chip_in_library))
            }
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
        if (!book.inLibrary) {
            OutlinedButton(
                onClick = onSaveToLibrary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                Icon(
                    Icons.Filled.BookmarkAdd,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 4.dp),
                )
                Text(stringResource(R.string.book_actions_save_library))
            }
        }
    }
}
