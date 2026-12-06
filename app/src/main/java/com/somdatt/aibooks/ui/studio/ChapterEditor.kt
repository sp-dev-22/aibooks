package com.somdatt.aibooks.ui.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.somdatt.aibooks.R
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.ui.common.CoverStyles
import com.somdatt.aibooks.ui.common.ReaderThemes
import com.somdatt.aibooks.util.DrawBlock
import com.somdatt.aibooks.util.RichText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Carries a freshly generated reply from the chat into the editor.
 *
 * [take] is one-shot, so an old reply can never reopen the editor on a
 * later visit.
 */
object EditorHandoff {

    private var title: String = ""
    private var body: String = ""

    @Volatile
    private var armed: Boolean = false

    fun put(title: String, body: String) {
        this.title = title
        this.body = body
        armed = true
    }

    fun take(): Pair<String, String>? {
        if (!armed) return null
        armed = false
        return title to body
    }

    fun clear() {
        armed = false
        title = ""
        body = ""
    }
}

/**
 * The chapter editor. It is part of the Studio flow only — the chat opens it
 * for a reply it just wrote, and the reader opens it for a chapter already in
 * the book.
 *
 * Text is stored with the small markup [RichText] understands. The field
 * hides the tags and draws the styling instead, so what you see is what the
 * reader and the PDF will show.
 */
@Composable
fun ChapterEditorScreen(
    container: AppContainer,
    bookId: Long,
    chapterId: Long?,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val settings by container.settings.settings.collectAsState(initial = AppSettings())

    var title by remember { mutableStateOf("") }
    var value by remember { mutableStateOf(TextFieldValue("")) }
    var loaded by remember { mutableStateOf(false) }
    var pageThemeId by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf<String?>(null) }

    val pageTheme = ReaderThemes.byId(pageThemeId)
    val nothingSelected = stringResource(R.string.editor_select_hint)

    LaunchedEffect(chapterId, bookId) {
        if (loaded) return@LaunchedEffect
        if (chapterId != null && chapterId > 0L) {
            val chapter = container.books.chapters(bookId).firstOrNull { it.id == chapterId }
            title = chapter?.title.orEmpty()
            value = TextFieldValue(chapter?.content.orEmpty())
        } else {
            val handed = EditorHandoff.take()
            title = handed?.first.orEmpty()
            value = TextFieldValue(handed?.second.orEmpty())
        }
        pageThemeId = container.settings.readerThemeOf(bookId)
        loaded = true
    }

    LaunchedEffect(hint) {
        if (hint != null) {
            delay(2_200)
            hint = null
        }
    }

    fun apply(edit: RichText.Edit?) {
        if (edit == null) {
            hint = nothingSelected
            return
        }
        val start = edit.selection.first.coerceIn(0, edit.text.length)
        val end = (edit.selection.last + 1).coerceIn(start, edit.text.length)
        value = TextFieldValue(edit.text, TextRange(start, end))
    }

    val selection = value.selection

    fun save() {
        val cleanTitle = RichText.plain(title).trim().ifBlank { "Chapter" }
        val body = value.text
        scope.launch {
            if (chapterId != null && chapterId > 0L) {
                container.books.updateChapter(chapterId, cleanTitle, body)
            } else {
                container.books.addChapter(bookId, cleanTitle, body)
                container.books.setInLibrary(bookId, true)
            }
            EditorHandoff.clear()
            onDone()
        }
    }

    /** Inserts a sample ```draw block at the cursor (or the end). */
    fun insertDrawBlock() {
        val pos = value.selection.min.coerceIn(0, value.text.length)
        val sample = DrawBlock.SAMPLE
        val newText = value.text.substring(0, pos) + sample + value.text.substring(pos)
        value = TextFieldValue(newText, TextRange(pos + sample.length))
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(pageTheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDone) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = pageTheme.foreground,
                )
            }
            Text(
                stringResource(R.string.editor_title),
                color = pageTheme.foreground,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { save() }) {
                Icon(
                    Icons.Filled.Save,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = pageTheme.foreground,
                )
                Text(
                    stringResource(R.string.action_save_chapter),
                    color = pageTheme.foreground,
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
                if (value.text.isEmpty()) {
                    Text(
                        stringResource(R.string.reader_edit_body_hint),
                        color = pageTheme.foreground.copy(alpha = 0.5f),
                        fontSize = settings.fontSize.sp,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = { value = it },
                    textStyle = TextStyle(
                        color = pageTheme.foreground,
                        fontSize = settings.fontSize.sp,
                        lineHeight = (settings.fontSize * 1.55f).sp,
                        fontFamily = FontFamily.Serif,
                    ),
                    cursorBrush = SolidColor(pageTheme.foreground),
                    visualTransformation = MarkupTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 260.dp),
                )
            }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { insertDrawBlock() }) {
                Text(stringResource(R.string.insert_draw_block))
            }
            Text(
                stringResource(R.string.draw_block_help),
                color = pageTheme.foreground.copy(alpha = 0.75f),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 4.dp),
            )
        }

        FormatToolbar(
            foreground = pageTheme.foreground,
            pageThemeId = pageThemeId,
            hint = hint,
            onPageTheme = { id ->
                pageThemeId = id
                scope.launch { container.settings.setReaderThemeFor(bookId, id) }
            },
            onBold = { apply(RichText.bold(value.text, selection.toRange())) },
            onItalic = { apply(RichText.italic(value.text, selection.toRange())) },
            onUnderline = { apply(RichText.underline(value.text, selection.toRange())) },
            onPlain = { apply(RichText.strip(value.text, selection.toRange())) },
            onTextColour = { argb ->
                apply(RichText.textColour(value.text, selection.toRange(), argb))
            },
            onHighlight = { argb ->
                apply(RichText.highlight(value.text, selection.toRange(), argb))
            },
        )
    }
}

/** The selection as an inclusive range; collapsed selections become empty. */
private fun TextRange.toRange(): IntRange =
    if (min >= max) min..(min - 1) else min..(max - 1)

@Composable
private fun FormatToolbar(
    foreground: Color,
    pageThemeId: Int,
    hint: String?,
    onPageTheme: (Int) -> Unit,
    onBold: () -> Unit,
    onItalic: () -> Unit,
    onUnderline: () -> Unit,
    onPlain: () -> Unit,
    onTextColour: (Int) -> Unit,
    onHighlight: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (hint != null) {
            Text(
                hint,
                color = foreground.copy(alpha = 0.75f),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            StyleButton(Icons.Filled.FormatBold, stringResource(R.string.editor_bold), foreground, onBold)
            StyleButton(Icons.Filled.FormatItalic, stringResource(R.string.editor_italic), foreground, onItalic)
            StyleButton(
                Icons.Filled.FormatUnderlined,
                stringResource(R.string.editor_underline),
                foreground,
                onUnderline,
            )
            StyleButton(Icons.Filled.FormatClear, stringResource(R.string.editor_plain), foreground, onPlain)
        }

        Text(
            stringResource(R.string.editor_text_colour),
            color = foreground.copy(alpha = 0.8f),
            style = MaterialTheme.typography.labelSmall,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CoverStyles.all.map { it.textColor }.distinct().forEach { colour ->
                ColourDot(
                    colour = colour,
                    selected = false,
                    border = foreground,
                    onClick = { onTextColour(colour.toArgbInt()) },
                )
            }
        }

        Text(
            stringResource(R.string.editor_highlight),
            color = foreground.copy(alpha = 0.8f),
            style = MaterialTheme.typography.labelSmall,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CoverStyles.all.forEach { design ->
                ColourDot(
                    colour = design.background,
                    selected = false,
                    border = foreground,
                    onClick = { onHighlight(design.background.toArgbInt()) },
                )
            }
        }

        Text(
            stringResource(R.string.editor_page_colour),
            color = foreground.copy(alpha = 0.8f),
            style = MaterialTheme.typography.labelSmall,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CoverStyles.all.forEach { design ->
                ColourDot(
                    colour = design.background,
                    selected = pageThemeId == design.id,
                    border = foreground,
                    onClick = { onPageTheme(design.id) },
                )
            }
        }
    }
}

@Composable
private fun StyleButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = label, tint = tint)
    }
}

@Composable
private fun ColourDot(
    colour: Color,
    selected: Boolean,
    border: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(colour)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) border else border.copy(alpha = 0.35f),
                shape = CircleShape,
            )
            .clickable { onClick() },
    )
}

private fun Color.toArgbInt(): Int = toArgb()

/**
 * Draws the stored markup as styling and hides the tags, keeping a mapping
 * between the visible text and the stored text so the cursor and the
 * selection stay where the user put them.
 */
private class MarkupTransformation : VisualTransformation {

    override fun filter(text: androidx.compose.ui.text.AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) return TransformedText(text, OffsetMapping.Identity)

        val mapped = RichText.parseMapped(raw)
        val styled = RichText.annotated(mapped.parsed)
        val rawToPlain = mapped.rawToPlain
        val plainToRaw = mapped.plainToRaw

        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int =
                rawToPlain[offset.coerceIn(0, rawToPlain.size - 1)]

            override fun transformedToOriginal(offset: Int): Int =
                plainToRaw[offset.coerceIn(0, plainToRaw.size - 1)]
        }
        return TransformedText(styled, mapping)
    }
}
