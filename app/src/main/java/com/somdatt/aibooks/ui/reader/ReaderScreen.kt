package com.somdatt.aibooks.ui.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.RecordVoiceOver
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.lifecycle.viewmodel.compose.viewModel
import com.somdatt.aibooks.R
import com.somdatt.aibooks.data.model.BookSource
import com.somdatt.aibooks.data.model.Chapter
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.playback.SpeechChunker
import com.somdatt.aibooks.playback.TtsController
import com.somdatt.aibooks.playback.TtsEngine
import com.somdatt.aibooks.playback.TtsService
import com.somdatt.aibooks.ui.common.CoverEditorDialog
import com.somdatt.aibooks.ui.common.ReaderSurface
import com.somdatt.aibooks.ui.common.ReaderTheme
import com.somdatt.aibooks.ui.common.ReaderThemes
import com.somdatt.aibooks.util.DrawBlock
import com.somdatt.aibooks.util.DrawBlockCanvas
import com.somdatt.aibooks.util.RichText
import android.graphics.Paint

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    container: AppContainer,
    bookId: Long,
    onBack: () -> Unit,
    onEditChapter: (Long) -> Unit = {},
) {
    val vm: ReaderViewModel = viewModel {
        ReaderViewModel(container.books, container.settings, bookId)
    }
    val context = LocalContext.current
    val book by vm.book.collectAsState()
    val chapters by vm.chapters.collectAsState()
    val settings by vm.settings.collectAsState()
    val background by vm.background.collectAsState()
    val bookmark by vm.bookmark.collectAsState()
    val ttsState by TtsController.state.collectAsState()
    val ttsError by TtsController.error.collectAsState()
    // Effective read-aloud values for this book: the per-book override
    // when one is set, otherwise the global values (the flows already
    // resolve that fallback — see ReaderViewModel).
    val bookTtsRate by vm.ttsRate.collectAsState()
    val bookTtsPitch by vm.ttsPitch.collectAsState()
    val bookTtsGender by vm.ttsGender.collectAsState()
    val bookTtsVoiceName by vm.ttsVoiceName.collectAsState()
    val coverDetails by vm.coverDetails.collectAsState()

    var chapterIndex by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var restored by rememberSaveable { mutableStateOf(false) }
    var showChapters by remember { mutableStateOf(false) }
    var showDisplay by remember { mutableStateOf(false) }
    var editingDetails by remember { mutableStateOf(false) }
    var pendingChapterDelete by remember { mutableStateOf<Chapter?>(null) }

    val theme = ReaderThemes.byId(background)
    val density = LocalDensity.current
    val swipeThreshold = remember(density) { with(density) { 64.dp.toPx() } }

    // Bind to the speech engine while the reader is open, so the first tap
    // on Read aloud starts speaking straight away.
    LaunchedEffect(Unit) { TtsEngine.warmUp(context) }

    val chapter: Chapter? = chapters.getOrNull(chapterIndex)

    val chunks = remember(chapter?.id, chapter?.content) {
        chapter?.let { SpeechChunker.paragraphs(RichText.plain(it.content)) }.orEmpty()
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

    // The chapter text carries its own formatting; this is where it is read.
    val parsed = remember(chapter?.id, chapter?.content) {
        RichText.parse(chapter?.content.orEmpty())
    }
    val pageChunks = remember(chunks, safePage) { SpeechChunker.onPage(chunks, safePage) }
    // Where each chunk sits in the plain chapter text, so its styling can be
    // lifted out of the same parse.
    val pageChunkStarts = remember(pageChunks, parsed) {
        var cursor = 0
        pageChunks.map { chunk ->
            val at = parsed.plain.indexOf(chunk.text, cursor)
            if (at >= 0) cursor = at + chunk.text.length
            chunk to at
        }
    }
    val playingThisChapter = live?.playing == true

    fun startReading(fromChunk: Int) {
        val current = chapter ?: return
        TtsService.speak(
            context = context,
            bookId = bookId,
            chapterId = current.id,
            title = book?.title ?: "AiBooks",
            text = RichText.plain(current.content),
            startChunkIndex = fromChunk,
            language = settings.contentLanguage,
            // Per-book voice name first, then the global voice, then the
            // engine default. Gender comes from the voice chosen when the
            // book was created; the engine falls back silently when no
            // installed voice matches it.
            voice = bookTtsVoiceName.ifBlank { settings.ttsVoice.ifBlank { null } },
            rate = bookTtsRate,
            pitch = bookTtsPitch,
            gender = bookTtsGender.ifBlank { null },
        )
    }

    // Read aloud is only offered when there is prose to speak: a chapter
    // holding nothing but a drawing has nothing to read.
    val hasSpeakable = chunks.any { !SpeechChunker.isDrawBlock(it.text) }

    ReaderSurface(theme = theme, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ReaderHeader(
                title = book?.title ?: "",
                foreground = theme.foreground,
                onBack = onBack,
                onChapters = { showChapters = true },
                onDisplay = { showDisplay = true },
                onEdit = if (book?.source == BookSource.AI && chapter != null) {
                    { chapter?.let { onEditChapter(it.id) } }
                } else {
                    null
                },
                onEditDetails = { editingDetails = true },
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
                            val chapterTitle = RichText.plain(chapter.title)
                            if (chapterTitle.isNotBlank() &&
                                !body.startsWith(RichText.plain(chapter.title).trim())
                            ) {
                                Text(
                                    text = chapterTitle,
                                    color = theme.foreground,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (settings.fontSize + 6).sp,
                                    modifier = Modifier.padding(bottom = 12.dp),
                                )
                            }
                            pageChunkStarts.forEach { (chunk, start) ->
                                if (SpeechChunker.isDrawBlock(chunk.text)) {
                                    // A draw block is a picture, not prose:
                                    // it is drawn, never highlighted or
                                    // tapped to read from.
                                    DrawBlockBox(
                                        block = chunk.text,
                                        foreground = theme.foreground,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                    )
                                    return@forEach
                                }
                                val isActive = chunk.index == activeChunk
                                val styled: AnnotatedString = if (start >= 0) {
                                    RichText.annotatedRange(parsed, start, start + chunk.text.length)
                                } else {
                                    AnnotatedString(chunk.text)
                                }
                                Text(
                                    text = styled,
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
                    enabled = hasSpeakable,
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
                            Text(
                                RichText.plain(item.title),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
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

    if (editingDetails) {
        CoverEditorDialog(
            bookTitle = book?.title.orEmpty(),
            initialStyle = book?.coverStyle ?: 0,
            initialDetails = coverDetails,
            onDismiss = { editingDetails = false },
            onSave = { style, edited ->
                vm.saveCoverDetails(style, edited)
                editingDetails = false
            },
        )
    }

    if (showDisplay) {
        DisplaySheet(
            fontSize = settings.fontSize,
            backgroundId = background,
            onFontSize = { vm.setFontSize(it) },
            onBackground = { vm.setBackground(it) },
            ttsRate = bookTtsRate,
            ttsPitch = bookTtsPitch,
            onTtsRate = { vm.setTtsRateFor(it) },
            onTtsPitch = { vm.setTtsPitchFor(it) },
            onUseGlobalTts = { vm.useGlobalTts() },
            onDismiss = { showDisplay = false },
        )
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
    onEdit: (() -> Unit)? = null,
    onEditDetails: (() -> Unit)? = null,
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
        if (onEdit != null) {
            IconButton(onClick = onEdit) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.action_edit),
                    tint = foreground,
                )
            }
        }
        if (onEditDetails != null) {
            IconButton(onClick = onEditDetails) {
                Icon(
                    Icons.Filled.EditNote,
                    contentDescription = stringResource(R.string.book_actions_edit_details),
                    tint = foreground,
                )
            }
        }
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
    backgroundId: Int,
    onFontSize: (Float) -> Unit,
    onBackground: (Int) -> Unit,
    ttsRate: Float,
    ttsPitch: Float,
    onTtsRate: (Float) -> Unit,
    onTtsPitch: (Float) -> Unit,
    onUseGlobalTts: () -> Unit,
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
                stringResource(R.string.reader_tts_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 12.dp),
            )
            Text(
                "${stringResource(R.string.reader_speed)}: ${"%.2f".format(ttsRate)}×",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 6.dp),
            )
            Slider(
                value = ttsRate,
                onValueChange = onTtsRate,
                valueRange = TtsEngine.MIN_RATE..TtsEngine.MAX_RATE,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "${stringResource(R.string.reader_pitch)}: ${"%.2f".format(ttsPitch)}×",
                style = MaterialTheme.typography.labelLarge,
            )
            Slider(
                value = ttsPitch,
                onValueChange = onTtsPitch,
                valueRange = TtsEngine.MIN_PITCH..TtsEngine.MAX_PITCH,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = onUseGlobalTts) {
                Text(stringResource(R.string.tts_use_global))
            }

            Text(
                stringResource(R.string.reader_background),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
            )
            Text(
                stringResource(R.string.reader_background_book),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            ReaderThemes.all.chunked(6).forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    row.forEach { item ->
                        ThemeSwatch(
                            theme = item,
                            selected = backgroundId == item.id,
                            onClick = { onBackground(item.id) },
                        )
                    }
                    repeat(6 - row.size) { Box(Modifier.size(44.dp)) }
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
) {
    Box(
        modifier = Modifier
            .size(44.dp)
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

// Draw blocks (v1.8.1.0, feature 20) are rendered with the shared
// util/DrawBlock.kt parser/renderer, so the reader and the PDF
// exporter draw exactly the same picture.

/** A fenced draw block, drawn as a bordered picture inside the chapter. */
@Composable
private fun DrawBlockBox(
    block: String,
    foreground: Color,
    modifier: Modifier = Modifier,
) {
    val shapes = remember(block) {
        DrawBlock.parseDrawBlocks(block).firstOrNull()?.shapes.orEmpty()
    }
    Column(modifier) {
        Text(
            text = stringResource(R.string.reader_draw_label),
            color = foreground,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        DrawBlockCanvas(
            shapes = shapes,
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .border(1.dp, foreground.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp)),
        )
    }
}
