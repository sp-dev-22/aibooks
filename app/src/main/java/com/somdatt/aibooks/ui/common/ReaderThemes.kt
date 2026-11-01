package com.somdatt.aibooks.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * A reader background is one flat colour with the text colour that belongs to
 * it. The list is the book-cover palette, so a page and a cover always agree.
 *
 * Which colour a book uses is remembered per book, not globally.
 */
data class ReaderTheme(
    val id: Int,
    val name: String,
    val background: Color,
    val foreground: Color,
)

object ReaderThemes {

    val all: List<ReaderTheme> = CoverStyles.all.map { design ->
        ReaderTheme(
            id = design.id,
            name = design.name,
            background = design.background,
            foreground = design.textColor,
        )
    }

    fun byId(id: Int): ReaderTheme = all[CoverStyles.idOf(id)]
}

@Composable
fun ReaderSurface(
    theme: ReaderTheme,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.background(theme.background), content = content)
}
