package com.somdatt.aibooks.ui.common

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DesignServices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.somdatt.aibooks.R
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.BookSource
import com.somdatt.aibooks.data.model.CoverDetails
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.ui.common.ReaderThemes
import com.somdatt.aibooks.ui.lock.AppLock
import com.somdatt.aibooks.util.Documents
import com.somdatt.aibooks.util.PdfExporter
import kotlinx.coroutines.launch

/**
 * What a long-press on a book offers: open the book, open its full chat,
 * lock or unlock it with a PIN, or delete it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookActionsSheet(
    container: AppContainer,
    book: Book,
    locked: Boolean,
    onDismiss: () -> Unit,
    onOpenBook: () -> Unit,
    onOpenChat: () -> Unit,
) {
    val messages by container.books.observeChat(book.id).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var backupRequested by remember { mutableStateOf(false) }
    var pdfRequested by remember { mutableStateOf(false) }
    var settingPin by remember { mutableStateOf(false) }
    var editingCover by remember { mutableStateOf(false) }
    var editingTitle by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(CoverDetails()) }
    var openingLocked by remember { mutableStateOf(false) }
    var removingLock by remember { mutableStateOf(false) }
    var pinError by remember { mutableStateOf<String?>(null) }
    val wrongPin = stringResource(R.string.pin_wrong)

    LaunchedEffect(book.id) {
        details = container.settings.coverDetails(book.id)
    }

    val failed = messages.count { it.failed }
    val unsaved = messages.count { !it.isUser && !it.failed && !it.saved }

    // Kept outside the sheet body so a result is never delivered to a
    // composition that has already gone away.
    val jsonSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val wanted = backupRequested
        backupRequested = false
        if (uri != null && wanted) {
            scope.launch {
                val json = container.backup.exportBook(book.id)
                val saved = json != null && Documents.writeText(context, uri, json)
                Toast.makeText(
                    context,
                    context.getString(if (saved) R.string.book_backup_done else R.string.backup_failed),
                    Toast.LENGTH_SHORT,
                ).show()
                onDismiss()
            }
        }
    }

    val pdfSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        val wanted = pdfRequested
        pdfRequested = false
        if (uri != null && wanted) {
            scope.launch {
                val chapters = container.books.chapters(book.id)
                val theme = ReaderThemes.byId(container.settings.readerThemeOf(book.id))
                val saved = Documents.write(context, uri) {
                    PdfExporter.export(book, chapters, details, theme, it)
                }
                Toast.makeText(
                    context,
                    context.getString(if (saved) R.string.book_pdf_done else R.string.backup_failed),
                    Toast.LENGTH_SHORT,
                ).show()
                onDismiss()
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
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
                        details = details,
                        titleSize = 10,
                        compact = true,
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
                onClick = {
                    if (locked) {
                        openingLocked = true
                    } else {
                        onDismiss()
                        onOpenBook()
                    }
                },
            )
            SheetAction(
                icon = { Icon(Icons.Filled.ChatBubbleOutline, contentDescription = null) },
                label = stringResource(R.string.book_actions_chat),
                onClick = {
                    onDismiss()
                    onOpenChat()
                },
            )
            SheetAction(
                icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                label = stringResource(R.string.book_actions_edit_title),
                onClick = { editingTitle = true },
            )
            SheetAction(
                icon = {
                    Icon(
                        if (locked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                        contentDescription = null,
                    )
                },
                label = stringResource(
                    if (locked) R.string.book_actions_unlock else R.string.book_actions_lock,
                ),
                onClick = { if (locked) removingLock = true else settingPin = true },
            )
            SheetAction(
                icon = { Icon(Icons.Filled.DesignServices, contentDescription = null) },
                label = stringResource(R.string.book_actions_cover),
                onClick = { editingCover = true },
            )
            SheetAction(
                icon = { Icon(Icons.Filled.EditNote, contentDescription = null) },
                label = stringResource(R.string.book_actions_edit_details),
                onClick = { editingCover = true },
            )
            if (!book.inLibrary) {
                SheetAction(
                    icon = { Icon(Icons.Filled.BookmarkAdd, contentDescription = null) },
                    label = stringResource(R.string.book_actions_save_library),
                    onClick = {
                        scope.launch {
                            container.books.setInLibrary(book.id, true)
                            Toast.makeText(
                                context,
                                context.getString(R.string.saved_to_library),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                        onDismiss()
                    },
                )
            } else if (book.source == BookSource.AI) {
                // Only AI books can move back to Studio: the Studio list
                // shows AI-source books, so an imported (USER) book moved
                // there would vanish from both lists.
                SheetAction(
                    icon = { Icon(Icons.Filled.SwapHoriz, contentDescription = null) },
                    label = stringResource(R.string.book_actions_move_studio),
                    onClick = {
                        scope.launch {
                            container.books.setInLibrary(book.id, false)
                            Toast.makeText(
                                context,
                                context.getString(R.string.moved_to_studio),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                        onDismiss()
                    },
                )
            }
            SheetAction(
                icon = { Icon(Icons.Filled.FileUpload, contentDescription = null) },
                label = stringResource(R.string.book_actions_backup),
                onClick = {
                    AppLock.skipNextLock()
                    backupRequested = true
                    jsonSaver.launch("${book.title}.json")
                },
            )
            SheetAction(
                icon = { Icon(Icons.Filled.PictureAsPdf, contentDescription = null) },
                label = stringResource(R.string.book_actions_pdf),
                onClick = {
                    AppLock.skipNextLock()
                    pdfRequested = true
                    pdfSaver.launch("${book.title}.pdf")
                },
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
    }

    // Dialogs live outside the sheet so they are never clipped by it.
    if (editingCover) {
        CoverEditorDialog(
            bookTitle = book.title,
            initialStyle = book.coverStyle,
            initialDetails = details,
            onDismiss = { editingCover = false },
            onSave = { title, style, edited ->
                details = edited
                editingCover = false
                scope.launch {
                    if (title.isNotBlank()) container.books.renameBook(book.id, title)
                    container.books.setCoverStyle(book.id, style)
                    container.settings.setCoverDetails(book.id, edited)
                }
            },
        )
    }

    if (editingTitle) {
        var titleText by remember { mutableStateOf(book.title) }
        AlertDialog(
            onDismissRequest = { editingTitle = false },
            title = { Text(stringResource(R.string.book_actions_edit_title)) },
            text = {
                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    label = { Text(stringResource(R.string.book_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = titleText.trim()
                    editingTitle = false
                    if (clean.isNotBlank() && clean != book.title) {
                        scope.launch { container.books.renameBook(book.id, clean) }
                    }
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editingTitle = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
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
                    onDismiss()
                    // A process-wide scope, so closing the sheet cannot cancel it.
                    container.appScope.launch {
                        container.books.deleteBook(book.id)
                        container.settings.clearBookSettings(book.id)
                    }
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (settingPin) {
        PinSetDialog(
            onDismiss = { settingPin = false },
            onConfirm = { pin ->
                settingPin = false
                scope.launch { container.settings.setBookPin(book.id, pin) }
            },
        )
    }

    if (openingLocked) {
        PinPromptDialog(
            title = book.title,
            externalError = pinError,
            onDismiss = {
                openingLocked = false
                pinError = null
            },
            onSubmit = { pin ->
                scope.launch {
                    if (container.settings.verifyBookPin(book.id, pin)) {
                        openingLocked = false
                        pinError = null
                        onDismiss()
                        onOpenBook()
                    } else {
                        pinError = wrongPin
                    }
                }
            },
        )
    }

    if (removingLock) {
        PinPromptDialog(
            title = stringResource(R.string.book_actions_unlock),
            externalError = pinError,
            onDismiss = {
                removingLock = false
                pinError = null
            },
            onSubmit = { pin ->
                scope.launch {
                    if (container.settings.verifyBookPin(book.id, pin)) {
                        removingLock = false
                        pinError = null
                        container.settings.clearBookPin(book.id)
                    } else {
                        pinError = wrongPin
                    }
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
    labelColor: Color = MaterialTheme.colorScheme.onSurface,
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
