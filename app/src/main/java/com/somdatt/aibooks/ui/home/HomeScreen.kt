package com.somdatt.aibooks.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.somdatt.aibooks.R
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.ui.common.BookGrid
import com.somdatt.aibooks.ui.common.EmptyState
import com.somdatt.aibooks.ui.common.ScreenHeader
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    container: AppContainer,
    onOpenBook: (Long) -> Unit,
    onNewBook: (Long) -> Unit,
) {
    val books by container.books.observeStudioBooks().collectAsState(initial = emptyList())
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val scope = rememberCoroutineScope()

    var showNew by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Book?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(
                title = stringResource(R.string.tab_home),
                subtitle = stringResource(R.string.home_subtitle),
            )
            if (books.isEmpty()) {
                EmptyState(stringResource(R.string.empty_home))
            } else {
                BookGrid(
                    books = books,
                    onOpen = { onOpenBook(it.id) },
                    onLongPress = { toDelete = it },
                )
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
            onConfirm = { title, style, type ->
                showNew = false
                scope.launch {
                    val id = container.books.createBook(
                        title = title,
                        type = type,
                        coverStyle = style,
                        language = settings.contentLanguage,
                    )
                    onNewBook(id)
                }
            },
        )
    }

    toDelete?.let { book ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_msg)) },
            confirmButton = {
                TextButton(onClick = {
                    val target = book
                    toDelete = null
                    scope.launch { container.books.deleteBook(target.id) }
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
