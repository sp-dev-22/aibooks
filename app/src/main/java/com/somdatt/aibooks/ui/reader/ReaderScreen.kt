package com.somdatt.aibooks.ui.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.somdatt.aibooks.R
import com.somdatt.aibooks.data.model.Chapter
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.playback.SpeechChunker
import com.somdatt.aibooks.playback.TtsController
import com.somdatt.aibooks.playback.TtsEngine
import com.somdatt.aibooks.playback.TtsService
import com.somdatt.aibooks.ui.common.ReaderSurface
import com.somdatt.aibooks.ui.common.ReaderTheme
import com.somdatt.aibooks.ui.common.ReaderThemes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    container: AppContainer,
    bookId: Long,
    onBack: () -> Unit,
) {
    val vm: ReaderViewModel = viewModel {
        ReaderViewModel(container.books, container.settings, bookId)
    }
    val context = LocalContext.current
    val book by vm.book.collectAsState()
    val chapters by vm.chapters.collectAsState()
    val settings by vm.settings.collectAsState()
    val edit by vm.edit.collectAsState()
    val bookmark by vm.bookmark.collectAsState()
    val ttsState by TtsController.state.collectAsState()
    val ttsError by TtsController.error.collectAsState()

    var chapterIndex by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var restored by rememberSaveable { mutableStateOf(false) }
    var showChapters by remember { mutableStateOf(false) }
    var showDisplay by remember { mutableStateOf(false) }
    var pendingChapterDelete by remember { mutableStateOf<Chapter?>(null) }

    val theme = ReaderThemes.byId(settings.readerTheme)
    val density = LocalDensity.current
    val swipeThreshold = remember(density) { with(density) { 64.dp.toPx() } }

    // Bind to the speech engine while the reader is open, so the first tap
    // on Read aloud starts speaking straight away.
    LaunchedEffect(Unit) { TtsEngine.warmUp(context) }

    // Any chapter handed over from the chat is consumed once and never again.
    DisposableEffect(Unit) {
        onDispose { ReaderHandoff.clear() }
    }

    // ------------------------------------------------------------ edit mode
    edit?.let { payload ->
        EditChapterScreen(
            payloadTitle = payload.title,
            payloadBody = payload.content,
            theme = theme,
            fontSize = settings.fontSize,
            onDiscard = { vm.discardEdit(); onBack() },
            onSave = { title, body -> vm.saveEdit(title, body) { onBack() } },
        )
        return
    }

    val chapter: Chapter? = chapters.getOrNull(chapterIndex)

    val chunks = remember(chapter?.id, chapter?.content) {
        chapter?.let { SpeechChunker.paragraphs(it.content) }.orEmpty()
    }
    val pageCount = SpeechChunker.pageCount(chunks.size)
    val safePage = page.coerceIn(0, pageCount - 1)

    val live = ttsState?.takeIf { it.bookId == bookId && it.chapterId == chapter?.id }
    val activeChunk = live?.takeIf { it.playing }?.chunkIndex

    // Follow the read-aloud: the page turns by itself as paragraphs advance.
    LaunchedEffect(activeChunk, chapter?.id) {
        if (activeChunk != null) {
            page = SpeechChunker.pageOf(activeChunk).coerceIn(0, pageCount - 1)
        }
    }

    // Jump to the marked page the first time the book is opened.
    LaunchedEffect(bookmark, chapters) {
        val mark = bookmark
        if (!restored && mark != null && chapters.isNotEmpty()) {
            val index = chapters.indexOfFirst { it.id == mark.chapterId }
            if (index >= 0) {
                chapterIndex = index
                page = SpeechChunker.pageOf(mark.chunkIndex)
            }
            restored = true
        }
    }

    val pageChunks = remember(chunks, safePage) { SpeechChunker.onPage(chunks, safePage) }
    val playingThisChapter = live?.playing == true

    fun startReading(fromChunk: Int) {
        val current = chapter ?: return
        TtsService.speak(
            context = context,
            bookId = bookId,
            chapterId = current.id,
            title = book?.title ?: "AiBooks",
            text = current.content,
            startChunkIndex = fromChunk,
            language = settings.contentLanguage,
            voice = settings.ttsVoice.ifBlank { null },
        )
    }

    ReaderSurface(theme = theme, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ReaderHeader(
                title = book?.title ?: "",
                foreground = theme.foreground,
                onBack = onBack,
                onChapters = { showChapters = true },
                onDisplay = { showDisplay = true },
                marked = bookmark != null,
                onToggleMark = {
                    chapter?.let { current ->
                        vm.toggleBookmark(current.id, pageChunks.firstOrNull()?.index ?: 0)
                    }
                },
            )

            if (ttsError != null) {
                Surface(color = MaterialTheme.colorScheme.errorContainer) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            ttsError.orEmpty(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (chapter == null || chunks.isEmpty()) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.reader_no_content), color = theme.foreground)
                }
            } else {
                var dragTotal by remember { mutableFloatStateOf(0f) }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(safePage, pageCount) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (dragTotal <= -swipeThreshold && safePage < pageCount - 1) {
                                        page = safePage + 1
                                    } else if (dragTotal >= swipeThreshold && safePage > 0) {
                                        page = safePage - 1
                                    }
                                    dragTotal = 0f
                                },
                                onDragCancel = { dragTotal = 0f },
                                onHorizontalDrag = { _, amount -> dragTotal += amount },
                            )
                        },
                ) {
                    AnimatedContent(
                        targetState = safePage,
                        transitionSpec = {
                            val forward = targetState >= initialState
                            (slideInHorizontally { width -> if (forward) width else -width } + fadeIn())
                                .togetherWith(
                                    slideOutHorizontally { width -> if (forward) -width else width } + fadeOut(),
                                )
                        },
                        label = "page",
                        modifier = Modifier.fillMaxSize(),
                    ) { shownPage ->
                        val pageScroll = remember(shownPage) { ScrollState(0) }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(pageScroll)
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                        ) {
                            val body = chapter.content.trimStart()
                            if (chapter.title.isNotBlank() && !body.startsWith(chapter.title.trim())) {
                                Text(
                                    text = chapter.title,
                                    color = theme.foreground,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (settings.fontSize + 6).sp,
                                    modifier = Modifier.padding(bottom = 12.dp),
                                )
                            }
                            SpeechChunker.onPage(chunks, shownPage).forEach { chunk ->
                                val isActive = chunk.index == activeChunk
                                Text(
                                    text = chunk.text,
                                    color = theme.foreground,
                                    fontSize = settings.fontSize.sp,
                                    lineHeight = (settings.fontSize * 1.55f).sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (isActive) theme.foreground.copy(alpha = 0.16f)
                                            else Color.Transparent,
                                        )
                                        .clickable { startReading(chunk.index) }
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 10.dp, top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (chapters.isEmpty()) {
                        stringResource(R.string.reader_no_content)
                    } else {
                        stringResource(
                            R.string.reader_page_indicator,
                            chapterIndex + 1,
                            safePage + 1,
                            pageCount,
                        )
                    },
                    color = theme.foreground,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                AssistChip(
                    onClick = {
                        if (playingThisChapter) {
                            TtsService.stop(context)
                        } else {
                            val resume = live
                                ?.takeIf { SpeechChunker.pageOf(it.chunkIndex) == safePage }
                                ?.chunkIndex
                            startReading(resume ?: pageChunks.firstOrNull()?.index ?: 0)
                        }
                    },
                    enabled = chunks.isNotEmpty(),
                    label = {
                        Text(
                            stringResource(
                                if (playingThisChapter) R.string.reader_stop else R.string.reader_read_aloud,
                            ),
                        )
                    },
                    leadingIcon = {
                        Icon(
                            if (playingThisChapter) Icons.Filled.Stop else Icons.Filled.RecordVoiceOver,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
            }
        }
    }

    if (showChapters) {
        ModalBottomSheet(onDismissRequest = { showChapters = false }) {
            Text(
                stringResource(R.string.reader_chapters),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(chapters, key = { it.id }) { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                chapterIndex = chapters.indexOfFirst { it.id == item.id }
                                page = 0
                                showChapters = false
                            }
                            .padding(start = 20.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.reader_chapter_n, item.position + 1),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { pendingChapterDelete = item }) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.chapter_delete),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    pendingChapterDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingChapterDelete = null },
            title = { Text(stringResource(R.string.chapter_delete)) },
            text = { Text(stringResource(R.string.chapter_delete_confirm, target.title)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteChapter(target)
                    pendingChapterDelete = null
                    chapterIndex = 0
                    page = 0
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingChapterDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showDisplay) {
        DisplaySheet(
            fontSize = settings.fontSize,
            themeId = settings.readerTheme,
            onFontSize = { vm.setFontSize(it) },
            onTheme = { vm.setReaderTheme(it) },
            onDismiss = { showDisplay = false },
        )
    }
}

/** Edit mode: the chapter sent over from the chat, editable before saving. */
@Composable
private fun EditChapterScreen(
    payloadTitle: String,
    payloadBody: String,
    theme: ReaderTheme,
    fontSize: Float,
    onDiscard: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var title by remember { mutableStateOf(payloadTitle.ifBlank { "Chapter" }) }
    var body by remember { mutableStateOf(payloadBody) }

    ReaderSurface(theme = theme, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDiscard) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = theme.foreground,
                    )
                }
                Text(
                    stringResource(R.string.reader_edit_mode),
                    color = theme.foreground,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onSave(title, body) }) {
                    Icon(
                        Icons.Filled.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = theme.foreground,
                    )
                    Text(
                        stringResource(R.string.action_save_chapter),
                        color = theme.foreground,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }

            HorizontalDivider()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.reader_edit_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(Modifier.padding(top = 14.dp)) {
                    if (body.isEmpty()) {
                        Text(
                            stringResource(R.string.reader_edit_body_hint),
                            color = theme.foreground.copy(alpha = 0.5f),
                            fontSize = fontSize.sp,
                        )
                    }
                    BasicTextField(
                        value = body,
                        onValueChange = { body = it },
                        textStyle = TextStyle(
                            color = theme.foreground,
                            fontSize = fontSize.sp,
                            lineHeight = (fontSize * 1.55f).sp,
                        ),
                        cursorBrush = SolidColor(theme.foreground),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 220.dp),
                    )
                }
            }

            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDiscard) {
                    Text(stringResource(R.string.action_cancel), color = theme.foreground)
                }
            }
        }
    }
}

@Composable
private fun ReaderHeader(
    title: String,
    foreground: Color,
    onBack: () -> Unit,
    onChapters: (() -> Unit)?,
    onDisplay: (() -> Unit)?,
    marked: Boolean = false,
    onToggleMark: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = foreground)
        }
        Text(
            title,
            color = foreground,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onToggleMark != null) {
            IconButton(onClick = onToggleMark) {
                Icon(
                    if (marked) Icons.Filled.Bookmark else Icons.Filled.BookmarkAdd,
                    contentDescription = stringResource(
                        if (marked) R.string.reader_clear_mark else R.string.reader_mark_page,
                    ),
                    tint = foreground,
                )
            }
        }
        if (onChapters != null) {
            IconButton(onClick = onChapters) {
                Icon(
                    Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = stringResource(R.string.reader_chapters),
                    tint = foreground,
                )
            }
        }
        if (onDisplay != null) {
            IconButton(onClick = onDisplay) {
                Icon(
                    Icons.Filled.TextFields,
                    contentDescription = stringResource(R.string.reader_font_size),
                    tint = foreground,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DisplaySheet(
    fontSize: Float,
    themeId: Int,
    onFontSize: (Float) -> Unit,
    onTheme: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.reader_font_size), style = MaterialTheme.typography.titleMedium)
            Slider(
                value = fontSize,
                onValueChange = onFontSize,
                valueRange = 12f..34f,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                stringResource(R.string.reader_theme_plain),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ReaderThemes.solids.forEach { item ->
                    ThemeSwatch(
                        theme = item,
                        selected = themeId == item.id,
                        onClick = { onTheme(item.id) },
                    )
                }
            }

            Text(
                stringResource(R.string.reader_theme_covers),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
            )
            Text(
                stringResource(R.string.reader_theme_covers_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyHorizontalGrid(
                rows = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 210.dp)
                    .padding(top = 8.dp),
            ) {
                items(ReaderThemes.covers, key = { it.id }) { item ->
                    ThemeSwatch(
                        theme = item,
                        selected = themeId == item.id,
                        onClick = { onTheme(item.id) },
                        width = 62.dp,
                        height = 82.dp,
                    )
                }
            }
            Box(Modifier.padding(bottom = 28.dp))
        }
    }
}

@Composable
private fun ThemeSwatch(
    theme: ReaderTheme,
    selected: Boolean,
    onClick: () -> Unit,
    width: androidx.compose.ui.unit.Dp = 44.dp,
    height: androidx.compose.ui.unit.Dp = 44.dp,
) {
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (selected) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                } else {
                    Modifier
                },
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        ReaderSurface(theme = theme, modifier = Modifier.fillMaxSize()) {
            if (selected) Text("✓", color = theme.foreground)
        }
    }
}
