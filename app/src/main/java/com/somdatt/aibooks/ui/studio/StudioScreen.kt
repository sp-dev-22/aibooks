package com.somdatt.aibooks.ui.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.somdatt.aibooks.R
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.ChatTurn
import com.somdatt.aibooks.data.model.PreviewPayload
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.ui.common.CoverStyles
import com.somdatt.aibooks.ui.common.CoverSwatch
import com.somdatt.aibooks.ui.reader.ReaderHandoff

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    container: AppContainer,
    bookId: Long,
    onBack: () -> Unit,
    onPreview: () -> Unit,
) {
    val vm: StudioViewModel = viewModel {
        StudioViewModel(container.books, container.settings, bookId)
    }
    val book by vm.book.collectAsState()
    val messages by vm.messages.collectAsState()
    val busy by vm.busy.collectAsState()
    val attachedId by vm.attachedBookId.collectAsState()
    val draft by vm.draft.collectAsState()
    val allBooks by container.books.observeAllBooks().collectAsState(initial = emptyList())

    var showAttach by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showCover by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
    ) {
        StudioHeader(
            title = book?.title ?: "",
            inLibrary = book?.inLibrary == true,
            onBack = onBack,
            onRename = { showRename = true },
            onCover = { showCover = true },
            onSaveLibrary = { vm.saveToLibrary() },
            onClearChat = { confirmClear = true },
        )

        if (messages.isEmpty()) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.studio_empty_chat),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(28.dp),
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(messages, key = { it.id }) { turn ->
                    ChatBubble(
                        turn = turn,
                        onPreview = {
                            ReaderHandoff.put(
                                PreviewPayload(
                                    bookId = bookId,
                                    title = book?.title ?: "",
                                    content = turn.text,
                                ),
                            )
                            onPreview()
                        },
                        onSave = { vm.saveChapter(turn.id, chapterTitle(turn.text), turn.text) },
                        onRegenerate = { vm.regenerate() },
                        onDelete = { vm.deleteMessage(turn.id) },
                    )
                }
            }
        }

        if (busy) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    stringResource(R.string.studio_generating),
                    modifier = Modifier.padding(start = 10.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        attachedId?.let { id ->
            val attachedTitle = allBooks.firstOrNull { it.id == id }?.title ?: ""
            InputChip(
                selected = true,
                onClick = { vm.attachBook(null) },
                label = {
                    Text(
                        stringResource(R.string.studio_attached_book, attachedTitle),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                trailingIcon = { Icon(Icons.Filled.Close, contentDescription = null) },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        HorizontalDivider()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            IconButton(onClick = { showAttach = true }) {
                Icon(
                    Icons.Filled.AttachFile,
                    contentDescription = stringResource(R.string.action_attach_book),
                )
            }
            OutlinedTextField(
                value = draft,
                onValueChange = { vm.updateDraft(it) },
                placeholder = { Text(stringResource(R.string.studio_input_hint)) },
                maxLines = 5,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { vm.send(draft) },
                enabled = draft.isNotBlank() && !busy,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.action_send),
                )
            }
        }
    }

    if (showAttach) {
        ModalBottomSheet(onDismissRequest = { showAttach = false }) {
            Text(
                stringResource(R.string.studio_attach_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            val candidates = allBooks.filter { it.id != bookId }
            if (candidates.isEmpty()) {
                Text(
                    stringResource(R.string.studio_no_books_to_attach),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    items(candidates, key = { it.id }) { candidate ->
                        AttachRow(candidate) {
                            vm.attachBook(candidate.id)
                            showAttach = false
                        }
                    }
                }
            }
        }
    }

    if (showRename) {
        var text by remember { mutableStateOf(book?.title ?: "") }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text(stringResource(R.string.studio_book_title)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.rename(text.ifBlank { "Untitled" })
                    showRename = false
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.studio_clear_chat)) },
            text = { Text(stringResource(R.string.chat_history_clear_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    vm.clearChat()
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showCover) {
        AlertDialog(
            onDismissRequest = { showCover = false },
            title = { Text(stringResource(R.string.cover_style)) },
            text = {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 260.dp),
                ) {
                    items(CoverStyles.all, key = { it.id }) { design ->
                        Box(
                            modifier = Modifier
                                .aspectRatio(0.72f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { vm.setCover(design.id) },
                        ) {
                            CoverSwatch(
                                design = design,
                                selected = book?.coverStyle == design.id,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.72f),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCover = false }) {
                    Text(stringResource(R.string.action_done))
                }
            },
        )
    }
}

@Composable
private fun StudioHeader(
    title: String,
    inLibrary: Boolean,
    onBack: () -> Unit,
    onRename: () -> Unit,
    onCover: () -> Unit,
    onSaveLibrary: () -> Unit,
    onClearChat: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.background) {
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
                text = title.ifBlank { "…" },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onRename() }
                    .padding(horizontal = 4.dp),
            )
            IconButton(onClick = onCover) {
                Icon(Icons.Filled.Palette, contentDescription = stringResource(R.string.cover_style))
            }
            IconButton(onClick = onSaveLibrary) {
                Icon(
                    if (inLibrary) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                    contentDescription = stringResource(R.string.action_save),
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.studio_menu))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.studio_clear_chat)) },
                        onClick = {
                            menuOpen = false
                            onClearChat()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AttachRow(book: Book, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 40.dp, height = 56.dp)
                .clip(RoundedCornerShape(8.dp)),
        ) {
            CoverSwatch(
                design = CoverStyles.all.first { it.id == book.coverStyle % CoverStyles.all.size },
                selected = false,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text(book.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                CoverStyles.name(book.coverStyle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ChatBubble(
    turn: ChatTurn,
    onPreview: () -> Unit,
    onSave: () -> Unit,
    onRegenerate: () -> Unit,
    onDelete: () -> Unit,
) {
    val isUser = turn.isUser
    val isFailed = turn.failed

    val container = when {
        isUser -> MaterialTheme.colorScheme.primaryContainer
        isFailed -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val onContainer = when {
        isUser -> MaterialTheme.colorScheme.onPrimaryContainer
        isFailed -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isFailed) {
                Icon(
                    Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier
                        .size(14.dp)
                        .padding(end = 0.dp),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                text = when {
                    isFailed -> stringResource(R.string.studio_failed_call)
                    isUser -> stringResource(R.string.studio_you)
                    else -> stringResource(R.string.studio_ai)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
            if (!isUser && !isFailed && turn.saved) {
                Text(
                    text = "• ${stringResource(R.string.studio_saved_badge)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Surface(
            color = container,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(0.94f),
        ) {
            Text(
                text = if (isFailed) failedText(turn.text) else turn.text,
                modifier = Modifier.padding(14.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = onContainer,
            )
        }
        Row(modifier = Modifier.padding(top = 4.dp)) {
            if (isFailed) {
                TextButton(onClick = onRegenerate) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        stringResource(R.string.action_regenerate),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            } else if (!isUser) {
                TextButton(onClick = onPreview) {
                    Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        stringResource(R.string.action_preview),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                TextButton(onClick = onSave, enabled = !turn.saved) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        stringResource(
                            if (turn.saved) R.string.reader_saved_toast else R.string.action_save_chapter,
                        ),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                TextButton(onClick = onRegenerate) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        stringResource(R.string.action_regenerate),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = stringResource(R.string.chat_delete_message),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun failedText(raw: String): String =
    if (raw == "MISSING_API_KEY") {
        stringResource(R.string.error_no_api_key)
    } else {
        stringResource(R.string.error_generic, raw)
    }

private fun chapterTitle(text: String): String {
    val firstLine = text.trim().lineSequence().firstOrNull()?.trim().orEmpty()
    return when {
        firstLine.isEmpty() -> "Chapter"
        firstLine.length <= 60 && !firstLine.endsWith(".") -> firstLine
        else -> "Chapter"
    }
}
