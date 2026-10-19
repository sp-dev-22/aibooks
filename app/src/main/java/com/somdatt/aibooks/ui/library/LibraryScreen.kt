package com.somdatt.aibooks.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.somdatt.aibooks.R
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.ui.common.BookActionsSheet
import com.somdatt.aibooks.ui.common.BookGrid
import com.somdatt.aibooks.ui.common.EmptyState
import com.somdatt.aibooks.ui.common.ScreenHeader

@Composable
fun LibraryScreen(
    container: AppContainer,
    onOpenBook: (Long) -> Unit,
    onOpenChat: (Long) -> Unit,
) {
    val books by container.books.observeLibraryBooks().collectAsState(initial = emptyList())
    var selected by remember { mutableStateOf<Book?>(null) }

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
                    onOpen = { onOpenBook(it.id) },
                    onLongPress = { selected = it },
                )
            }
        }
    }

    selected?.let { book ->
        BookActionsSheet(
            container = container,
            book = book,
            onDismiss = { selected = null },
            onOpenBook = { onOpenBook(book.id) },
            onOpenChat = { onOpenChat(book.id) },
        )
    }
}
