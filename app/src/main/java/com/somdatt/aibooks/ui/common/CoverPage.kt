package com.somdatt.aibooks.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.somdatt.aibooks.data.model.CoverDetails

/**
 * The app's whole colour system, in one place.
 *
 * A book cover is a flat colour with text on it — no gradients, no patterns,
 * no artwork. The very same list is offered as the reader's page background
 * and is what the exported PDF draws, so a book looks the same everywhere.
 */
data class CoverDesign(
    val id: Int,
    val name: String,
    val background: Color,
    val textColor: Color,
)

object CoverStyles {

    val all: List<CoverDesign> = listOf(
        CoverDesign(0, "Sepia", Color(0xFFF5ECD9), Color(0xFF3A2E22)),
        CoverDesign(1, "Paper", Color(0xFFFFFFFF), Color(0xFF1B1730)),
        CoverDesign(2, "Night", Color(0xFF111318), Color(0xFFE4E4E4)),
        CoverDesign(3, "Mint", Color(0xFFE8F5EE), Color(0xFF1E3A2C)),
        CoverDesign(4, "Charcoal", Color(0xFF2B2B2B), Color(0xFFE8E8E8)),
        CoverDesign(5, "Cream", Color(0xFFFBF3E2), Color(0xFF4A3A28)),
        CoverDesign(6, "Forest", Color(0xFF0B3A29), Color(0xFFE6F7E9)),
        CoverDesign(7, "Rose", Color(0xFFFDE8EF), Color(0xFF6B2F4A)),
        CoverDesign(8, "Sky", Color(0xFFE3F2FD), Color(0xFF10314A)),
        CoverDesign(9, "Slate", Color(0xFF2A3242), Color(0xFFF1F4FA)),
        CoverDesign(10, "Mocha", Color(0xFF3A2A20), Color(0xFFF6E9D8)),
        CoverDesign(11, "Sand", Color(0xFFE7DCC8), Color(0xFF3A2A20)),
    )

    /** Older installs can hold any stored id, so every lookup is clamped. */
    fun idOf(style: Int): Int {
        if (all.isEmpty()) return 0
        val size = all.size
        return ((style % size) + size) % size
    }

    fun byId(style: Int): CoverDesign = all[idOf(style)]

    fun name(style: Int): String = byId(style).name

    fun textColor(style: Int): Color = byId(style).textColor

    fun background(style: Int): Color = byId(style).background
}

@Composable
fun BookCover(
    style: Int,
    title: String,
    details: CoverDetails = CoverDetails(),
    modifier: Modifier = Modifier,
    titleSize: Int = 20,
    compact: Boolean = false,
) {
    val design = CoverStyles.byId(style)
    val textColor = design.textColor
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(design.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = details.publisher.ifBlank { "AiBooks" }.uppercase(),
                color = textColor.copy(alpha = 0.8f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Column {
                Text(
                    text = title.ifBlank { "Untitled" },
                    color = textColor,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = titleSize.sp,
                        lineHeight = (titleSize + 5).sp,
                    ),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!compact) {
                    if (details.subtitle.isNotBlank()) {
                        Text(
                            text = details.subtitle,
                            color = textColor.copy(alpha = 0.9f),
                            fontFamily = FontFamily.Serif,
                            fontSize = (titleSize * 0.6f).sp,
                            lineHeight = (titleSize * 0.8f).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    if (details.author.isNotBlank()) {
                        Text(
                            text = details.author,
                            color = textColor.copy(alpha = 0.9f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    val tail = listOf(details.series, details.edition)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    if (tail.isNotEmpty()) {
                        Text(
                            text = tail,
                            color = textColor.copy(alpha = 0.7f),
                            fontSize = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CoverSwatch(design: CoverDesign, selected: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(design.background),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Text("✓", color = design.textColor, fontSize = 22.sp)
        }
    }
}
