package com.somdatt.aibooks.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.somdatt.aibooks.R
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.ui.common.BookActionsSheet
import com.somdatt.aibooks.ui.common.BookGrid
import com.somdatt.aibooks.ui.common.EmptyState
import com.somdatt.aibooks.ui.common.PinPromptDialog
import com.somdatt.aibooks.ui.common.ScreenHeader
import kotlinx.coroutines.launch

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
    val scope = rememberCoroutineScope()

    var selected by remember { mutableStateOf<Book?>(null) }
    var pinTarget by remember { mutableStateOf<Book?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }
    val wrongPin = stringResource(R.string.pin_wrong)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(
                title = stringResource(R.string.tab_library),
                subtitle = stringResource(R.string.library_subtitle),
            )
            if (books.isEmpty()) {
                EmptyState(stringResource(R.string.empty_library))
            } else {
                BookGrid(
                    books = books,
                    onOpen = { book ->
                        if (book.id in lockedIds) pinTarget = book else onOpenBook(book.id)
                    },
                    onLongPress = { selected = it },
                    markedIds = markedIds,
                    lockedIds = lockedIds,
                    coverDetails = coverDetails,
                )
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
