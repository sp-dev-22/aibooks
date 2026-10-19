package com.somdatt.aibooks.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.somdatt.aibooks.R
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.ChatTurn
import com.somdatt.aibooks.di.AppContainer
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The sheet shown when a book is long-pressed: open it, look at its whole
 * chat history (including a failed call, an unsent draft and unsaved
 * chapters), or delete it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookActionsSheet(
    container: AppContainer,
    book: Book,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
) {
    var showHistory by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        if (showHistory) {
            ChatHistoryContent(
                container = container,
                book = book,
                onBack = { showHistory = false },
            )
        } else {
            BookActionsContent(
                container = container,
                book = book,
                onOpen = {
                    onDismiss()
                    onOpen()
                },
                onHistory = { showHistory = true },
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
private fun BookActionsContent(
    container: AppContainer,
    book: Book,
    onOpen: () -> Unit,
    onHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    val messages by container.books.observeChat(book.id).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }

    val failed = messages.count { it.failed }
    val unsaved = messages.count { !it.isUser && !it.failed && !it.saved }

    Column(Modifier.padding(bottom = 24.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 46.dp, height = 64.dp)
                    .clip(RoundedCornerShape(10.dp)),
            ) {
                BookCover(
                    style = book.coverStyle,
                    title = book.title,
                    author = book.author,
                    titleSize = 10,
                    showAuthor = false,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Column(Modifier.padding(start = 14.dp)) {
                Text(
                    book.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(R.string.chat_history_summary, messages.size, failed, unsaved),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        SheetAction(
            icon = { Icon(Icons.Filled.OpenInNew, contentDescription = null) },
            label = stringResource(R.string.book_actions_open),
            onClick = onOpen,
        )
        SheetAction(
            icon = { Icon(Icons.Filled.ChatBubbleOutline, contentDescription = null) },
            label = stringResource(R.string.book_actions_chat),
            onClick = onHistory,
        )
        SheetAction(
            icon = {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            label = stringResource(R.string.book_actions_delete),
            labelColor = MaterialTheme.colorScheme.error,
            onClick = { confirmDelete = true },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_msg)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { container.books.deleteBook(book.id) }
                    onDismiss()
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SheetAction(
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit,
    labelColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Text(
            label,
            modifier = Modifier.padding(start = 16.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = labelColor,
        )
    }
}

@Composable
private fun ChatHistoryContent(
    container: AppContainer,
    book: Book,
    onBack: () -> Unit,
) {
    val messages by container.books.observeChat(book.id).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val timeFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    LaunchedEffect(book.id) {
        draft = container.books.draft(book.id)
    }

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            }
            Text(
                stringResource(R.string.chat_history_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (messages.isNotEmpty() || draft.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) {
                    Text(stringResource(R.string.chat_history_clear_all))
                }
            }
        }
        HorizontalDivider()

        if (messages.isEmpty() && draft.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.chat_history_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = 460.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (draft.isNotEmpty()) {
                    item(key = "draft") {
                        HistoryRow(
                            label = stringResource(R.string.chat_history_draft),
                            text = draft,
                            timestamp = null,
                            badge = null,
                            isFailed = false,
                            onDelete = {
                                scope.launch {
                                    container.books.clearDraft(book.id)
                                    draft = ""
                                }
                            },
                        )
                    }
                }
                items(messages, key = { it.id }) { turn ->
                    HistoryRow(
                        label = if (turn.isUser) {
                            stringResource(R.string.studio_you)
                        } else {
                            stringResource(R.string.studio_ai)
                        },
                        text = turn.text,
                        timestamp = timeFormat.format(Date(turn.createdAt)),
                        badge = when {
                            turn.failed -> stringResource(R.string.chat_history_failed)
                            turn.isUser -> null
                            turn.saved -> stringResource(R.string.chat_history_saved)
                            else -> stringResource(R.string.chat_history_unsaved)
                        },
                        isFailed = turn.failed,
                        onDelete = { scope.launch { container.books.deleteMessage(turn.id) } },
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.chat_history_clear_all)) },
            text = { Text(stringResource(R.string.chat_history_clear_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    scope.launch {
                        container.books.clearChat(book.id)
                        container.books.clearDraft(book.id)
                        draft = ""
                    }
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun HistoryRow(
    label: String,
    text: String,
    timestamp: String?,
    badge: String?,
    isFailed: Boolean,
    onDelete: () -> Unit,
) {
    Surface(
        color = if (isFailed) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isFailed) {
                        Icon(
                            Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = if (isFailed) 4.dp else 0.dp),
                    )
                    badge?.let {
                        Text(
                            text = " • $it",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isFailed) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                    timestamp?.let {
                        Text(
                            text = " • $it",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
