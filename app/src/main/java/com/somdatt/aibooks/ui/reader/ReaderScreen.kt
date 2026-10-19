package com.somdatt.aibooks.ui.reader

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.somdatt.aibooks.R
import com.somdatt.aibooks.data.model.BookType
import com.somdatt.aibooks.data.model.Chapter
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.playback.AudioPlaybackService
import com.somdatt.aibooks.playback.TtsService
import kotlinx.coroutines.delay
import java.io.File

private data class ReaderPalette(val background: Color, val foreground: Color)

private val ReaderPalettes = listOf(
    ReaderPalette(Color(0xFFF5ECD9), Color(0xFF3A2E22)), // Sepia
    ReaderPalette(Color(0xFFFFFFFF), Color(0xFF1B1730)), // Paper
    ReaderPalette(Color(0xFF111318), Color(0xFFD6D6D6)), // Night
    ReaderPalette(Color(0xFFE8F5EE), Color(0xFF1E3A2C)), // Mint
    ReaderPalette(Color(0xFF2B2B2B), Color(0xFFE8E8E8)), // Charcoal
)

private val SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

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
    val preview by vm.preview.collectAsState()
    val busyChapterId by vm.busyChapterId.collectAsState()
    val error by vm.error.collectAsState()

    var index by rememberSaveable { mutableIntStateOf(0) }
    var listening by rememberSaveable { mutableStateOf(false) }
    var readingAloud by remember { mutableStateOf(false) }
    var showChapters by remember { mutableStateOf(false) }
    var showDisplay by remember { mutableStateOf(false) }

    val palette = ReaderPalettes[settings.readerTheme % ReaderPalettes.size]

    // ---- Preview mode: a chapter generated in chat, not yet saved ----
    preview?.let { payload ->
        Column(
            Modifier
                .fillMaxSize()
                .background(palette.background),
        ) {
            Surface(color = palette.background) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { vm.discardPreview(); onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = palette.foreground)
                    }
                    Text(
                        stringResource(R.string.reader_preview_mode),
                        color = palette.foreground,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { vm.savePreview { } }) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.foreground)
                        Text(stringResource(R.string.action_save_chapter), color = palette.foreground)
                    }
                }
            }
            HorizontalDivider()
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Text(
                    payload.title.ifBlank { "Chapter" },
                    color = palette.foreground,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = (settings.fontSize + 6).sp,
                )
                Text(
                    payload.content,
                    color = palette.foreground,
                    fontSize = settings.fontSize.sp,
                    lineHeight = (settings.fontSize * 1.6f).sp,
                    modifier = Modifier.padding(top = 14.dp),
                )
            }
        }
        return
    }

    val current: Chapter? = chapters.getOrNull(index.coerceIn(0, (chapters.size - 1).coerceAtLeast(0)))
    val audioMode = listening || book?.type == BookType.AUDIOBOOK

    Column(
        Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        ReaderHeader(
            title = book?.title ?: "",
            foreground = palette.foreground,
            onBack = onBack,
            onChapters = { showChapters = true },
            onDisplay = { showDisplay = true },
            audioMode = audioMode,
            onToggleMode = { listening = !audioMode },
        )

        error?.let { message ->
            Surface(color = MaterialTheme.colorScheme.errorContainer) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.error_generic, message),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { vm.clearError() }) {
                        Icon(Icons.Filled.Close, contentDescription = null)
                    }
                }
            }
        }

        if (chapters.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.reader_no_content),
                    color = palette.foreground,
                )
            }
        } else if (audioMode) {
            AudioBody(
                context = context,
                chapter = current,
                foreground = palette.foreground,
                busy = busyChapterId == current?.id,
                onGenerate = { current?.let { vm.generateAudio(it) } },
                modifier = Modifier.weight(1f),
            )
        } else {
            ChapterText(
                chapter = current,
                fontSize = settings.fontSize,
                foreground = palette.foreground,
                modifier = Modifier.weight(1f),
            )
        }

        HorizontalDivider()
        ReaderControls(
            index = index,
            count = chapters.size,
            foreground = palette.foreground,
            audioMode = audioMode,
            readingAloud = readingAloud,
            onPrev = { if (index > 0) index-- },
            onNext = { if (index < chapters.size - 1) index++ },
            onReadAloud = {
                current?.let {
                    if (readingAloud) {
                        TtsService.stop(context)
                        readingAloud = false
                    } else {
                        TtsService.speak(context, book?.title ?: "AiBooks", it.content, settings.contentLanguage)
                        readingAloud = true
                    }
                }
            },
        )
    }

    if (showChapters) {
        ModalBottomSheet(onDismissRequest = { showChapters = false }) {
            Text(
                stringResource(R.string.reader_chapters),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(chapters) { chapter ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                index = chapter.position
                                showChapters = false
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.reader_chapter_n, chapter.position + 1),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            chapter.title,
                            modifier = Modifier.padding(start = 12.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    if (showDisplay) {
        ModalBottomSheet(onDismissRequest = { showDisplay = false }) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(stringResource(R.string.reader_font_size), style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = settings.fontSize,
                    onValueChange = { vm.setFontSize(it) },
                    valueRange = 12f..34f,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.reader_theme),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReaderPalettes.forEachIndexed { i, p ->
                        Box(
                            Modifier
                                .size(44.dp)
                                .background(p.background, RoundedCornerShape(12.dp))
                                .clickable { vm.setReaderTheme(i) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (settings.readerTheme % ReaderPalettes.size == i) {
                                Text("✓", color = p.foreground)
                            }
                        }
                    }
                }
                Box(Modifier.padding(bottom = 28.dp))
            }
        }
    }
}

@Composable
private fun ReaderHeader(
    title: String,
    foreground: Color,
    onBack: () -> Unit,
    onChapters: () -> Unit,
    onDisplay: () -> Unit,
    audioMode: Boolean,
    onToggleMode: () -> Unit,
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
        IconButton(onClick = onToggleMode) {
            Icon(
                if (audioMode) Icons.AutoMirrored.Filled.MenuBook else Icons.Filled.Headphones,
                contentDescription = null,
                tint = foreground,
            )
        }
        IconButton(onClick = onChapters) {
            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = stringResource(R.string.reader_chapters), tint = foreground)
        }
        IconButton(onClick = onDisplay) {
            Icon(Icons.Filled.TextFields, contentDescription = stringResource(R.string.reader_font_size), tint = foreground)
        }
    }
}

@Composable
private fun ChapterText(
    chapter: Chapter?,
    fontSize: Float,
    foreground: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(
            text = chapter?.title ?: "",
            color = foreground,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = (fontSize + 6).sp,
        )
        Text(
            text = chapter?.content.orEmpty(),
            color = foreground,
            fontSize = fontSize.sp,
            lineHeight = (fontSize * 1.6f).sp,
            modifier = Modifier.padding(top = 14.dp),
        )
    }
}

@Composable
private fun AudioBody(
    context: Context,
    chapter: Chapter?,
    foreground: Color,
    busy: Boolean,
    onGenerate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val controller = rememberMediaController(context)
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var speed by remember { mutableStateOf(1.0f) }

    val audioPath = chapter?.audioPath

    LaunchedEffect(controller, audioPath) {
        val c = controller ?: return@LaunchedEffect
        if (audioPath != null && File(audioPath).exists()) {
            c.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(audioPath))))
            c.prepare()
        }
    }

    LaunchedEffect(controller) {
        while (true) {
            controller?.let {
                playing = it.isPlaying
                position = it.currentPosition.coerceAtLeast(0)
                duration = it.duration.coerceAtLeast(0)
            }
            delay(500)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Headphones, contentDescription = null, tint = foreground, modifier = Modifier.size(56.dp))
        Text(
            chapter?.title.orEmpty(),
            color = foreground,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 12.dp),
        )

        if (audioPath == null) {
            Text(
                stringResource(R.string.reader_audio_missing),
                color = foreground.copy(alpha = 0.75f),
                modifier = Modifier.padding(top = 10.dp),
            )
            Button(
                onClick = onGenerate,
                enabled = !busy && chapter != null,
                modifier = Modifier.padding(top = 16.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.reader_generating_audio), modifier = Modifier.padding(start = 8.dp))
                } else {
                    Text(stringResource(R.string.action_generate_audio))
                }
            }
        } else {
            Slider(
                value = if (duration > 0) position.toFloat() / duration else 0f,
                onValueChange = { fraction ->
                    controller?.let { c ->
                        if (duration > 0) c.seekTo((fraction * duration).toLong())
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
            )
            Text(
                text = "${formatTime(position)} / ${formatTime(duration)}",
                color = foreground.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodySmall,
            )
            FilledTonalButton(
                onClick = {
                    controller?.let { c ->
                        if (c.isPlaying) c.pause() else c.play()
                    }
                },
                modifier = Modifier.padding(top = 12.dp),
            ) {
                Icon(
                    if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                )
                Text(
                    stringResource(if (playing) R.string.reader_pause else R.string.reader_play),
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }

        Text(
            stringResource(R.string.reader_speed),
            color = foreground,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 20.dp, bottom = 6.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SPEEDS.forEach { value ->
                FilterChip(
                    selected = speed == value,
                    onClick = {
                        speed = value
                        controller?.playbackParameters = PlaybackParameters(value)
                    },
                    label = { Text("${value}x") },
                )
            }
        }
    }
}

@Composable
private fun ReaderControls(
    index: Int,
    count: Int,
    foreground: Color,
    audioMode: Boolean,
    readingAloud: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReadAloud: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onClick = onPrev, enabled = index > 0) { Text("‹") }
        Text(
            text = if (count > 0) "${index + 1} / $count" else "–",
            color = foreground,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        )
        if (!audioMode) {
            AssistChip(
                onClick = onReadAloud,
                label = {
                    Text(
                        stringResource(if (readingAloud) R.string.reader_stop else R.string.reader_read_aloud),
                    )
                },
                leadingIcon = {
                    Icon(
                        if (readingAloud) Icons.Filled.Stop else Icons.Filled.RecordVoiceOver,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
        }
        OutlinedButton(onClick = onNext, enabled = index < count - 1) { Text("›") }
    }
}

@Composable
private fun rememberMediaController(context: Context): MediaController? {
    var controller by remember { mutableStateOf<MediaController?>(null) }
    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, AudioPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            { runCatching { controller = future.get() } },
            MoreExecutors.directExecutor(),
        )
        onDispose { MediaController.releaseFuture(future) }
    }
    return controller
}

private fun formatTime(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
