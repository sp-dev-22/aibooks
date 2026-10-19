package com.somdatt.aibooks.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * A reader background is either a flat colour or one of the book-cover
 * designs, reused as a page background. Cover-based themes are stored with
 * [ReaderThemes.COVER_OFFSET] added to the cover style id.
 */
data class ReaderTheme(
    val id: Int,
    val name: String,
    val background: Color,
    val foreground: Color,
    val coverStyle: Int?,
)

object ReaderThemes {

    const val COVER_OFFSET = 100

    val solids: List<ReaderTheme> = listOf(
        ReaderTheme(0, "Sepia", Color(0xFFF5ECD9), Color(0xFF3A2E22), null),
        ReaderTheme(1, "Paper", Color(0xFFFFFFFF), Color(0xFF1B1730), null),
        ReaderTheme(2, "Night", Color(0xFF111318), Color(0xFFD6D6D6), null),
        ReaderTheme(3, "Mint", Color(0xFFE8F5EE), Color(0xFF1E3A2C), null),
        ReaderTheme(4, "Charcoal", Color(0xFF2B2B2B), Color(0xFFE8E8E8), null),
    )

    /** Every book-cover design, offered as a page background too. */
    val covers: List<ReaderTheme> = CoverStyles.all.map { design ->
        ReaderTheme(
            id = COVER_OFFSET + design.id,
            name = design.name,
            background = Color.Black,
            foreground = design.textColor,
            coverStyle = design.id,
        )
    }

    val all: List<ReaderTheme> = solids + covers

    fun byId(id: Int): ReaderTheme = all.firstOrNull { it.id == id } ?: solids[0]
}

@Composable
fun ReaderSurface(
    theme: ReaderTheme,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.background(theme.background)) {
        theme.coverStyle?.let { style ->
            Canvas(Modifier.fillMaxSize()) { drawCoverDesign(style, size) }
        }
        content()
    }
}
