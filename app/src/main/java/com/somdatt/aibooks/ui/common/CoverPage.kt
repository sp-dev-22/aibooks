package com.somdatt.aibooks.ui.common

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin

/**
 * Cover pages are drawn entirely in code (no images). Each style is a
 * deterministic gradient + shape composition; only the title comes from AI.
 */
data class CoverDesign(val id: Int, val name: String, val textColor: Color)

object CoverStyles {
    val all: List<CoverDesign> = listOf(
        CoverDesign(0, "Violet Dusk", Color.White),
        CoverDesign(1, "Teal Waves", Color.White),
        CoverDesign(2, "Amber Sunrise", Color(0xFF2B1B00)),
        CoverDesign(3, "Ink Minimal", Color(0xFFF2EDE4)),
        CoverDesign(4, "Paper Classic", Color(0xFF3A2E22)),
        CoverDesign(5, "Forest", Color(0xFFEAF7EA)),
        CoverDesign(6, "Neon Grid", Color(0xFF9CFFE6)),
        CoverDesign(7, "Rose Glass", Color.White),
        CoverDesign(8, "Deep Ocean", Color(0xFFE4F4FF)),
        CoverDesign(9, "Slate Geo", Color(0xFFF0F2F7)),
    )

    fun name(id: Int): String = all.firstOrNull { it.id == id }?.name ?: all[0].name

    fun textColor(id: Int): Color = all.firstOrNull { it.id == id }?.textColor ?: Color.White
}

@Composable
fun BookCover(
    style: Int,
    title: String,
    author: String,
    modifier: Modifier = Modifier,
    titleSize: Int = 20,
    showAuthor: Boolean = true,
) {
    val textColor = CoverStyles.textColor(style)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black),
    ) {
        Canvas(Modifier.fillMaxSize()) { drawCoverDesign(style, size) }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "AiBooks",
                color = textColor.copy(alpha = 0.75f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.sp,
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
                if (showAuthor && author.isNotBlank()) {
                    Text(
                        text = author,
                        color = textColor.copy(alpha = 0.8f),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 6.dp),
                        textAlign = TextAlign.Start,
                    )
                }
            }
        }
    }
}

fun DrawScope.drawCoverDesign(style: Int, size: Size) {
    val w = size.width
    val h = size.height
    when (style % 10) {
        0 -> {
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFF7C5CFF), Color(0xFF2B1B6B)),
                    start = Offset(0f, 0f),
                    end = Offset(w, h),
                ),
            )
            drawCircle(Color(0x33FFFFFF), radius = w * 0.55f, center = Offset(w * 0.9f, h * 0.1f))
            drawCircle(Color(0x1AFFFFFF), radius = w * 0.35f, center = Offset(w * 0.05f, h * 0.9f))
        }

        1 -> {
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFF0E6E68), Color(0xFF00A99B), Color(0xFFB8F2E6))),
            )
            for (i in 0..4) {
                val path = Path()
                val baseY = h * (0.55f + i * 0.09f)
                path.moveTo(0f, baseY)
                var x = 0f
                while (x <= w) {
                    path.lineTo(x, baseY + sin((x / w) * 6f + i) * (h * 0.02f))
                    x += w / 40f
                }
                drawPath(path, Color(0x44FFFFFF), style = Stroke(width = 3f))
            }
        }

        2 -> {
            drawRect(Brush.linearGradient(listOf(Color(0xFFFFD27A), Color(0xFFF28C28), Color(0xFFB34700))))
            drawCircle(Color(0xFFFFF2C9), radius = w * 0.22f, center = Offset(w * 0.78f, h * 0.24f))
            drawCircle(Color(0x33FFFFFF), radius = w * 0.3f, center = Offset(w * 0.78f, h * 0.24f))
        }

        3 -> {
            drawRect(Color(0xFF121212))
            drawRect(
                color = Color(0x55FFFFFF),
                topLeft = Offset(w * 0.08f, h * 0.08f),
                size = Size(w * 0.84f, h * 0.84f),
                style = Stroke(width = 2f),
            )
            drawLine(
                color = Color(0x33FFFFFF),
                start = Offset(w * 0.5f, h * 0.08f),
                end = Offset(w * 0.5f, h * 0.92f),
                strokeWidth = 1.5f,
            )
        }

        4 -> {
            drawRect(Brush.linearGradient(listOf(Color(0xFFF7EFDF), Color(0xFFE7D7BC))))
            drawRect(
                color = Color(0xFF8A6A45),
                topLeft = Offset(w * 0.06f, h * 0.06f),
                size = Size(w * 0.88f, h * 0.88f),
                style = Stroke(width = 3f),
            )
            drawRect(
                color = Color(0x338A6A45),
                topLeft = Offset(w * 0.11f, h * 0.11f),
                size = Size(w * 0.78f, h * 0.78f),
                style = Stroke(width = 1f),
            )
        }

        5 -> {
            drawRect(Brush.linearGradient(listOf(Color(0xFF0F3D2E), Color(0xFF2E7D57), Color(0xFF8FD694))))
            for (i in 0..3) {
                drawCircle(
                    color = Color(0x22FFFFFF),
                    radius = w * (0.18f + i * 0.12f),
                    center = Offset(w * 0.2f, h * (0.75f - i * 0.12f)),
                )
            }
        }

        6 -> {
            drawRect(Color(0xFF0A0E14))
            val step = w / 6f
            var x = 0f
            while (x <= w) {
                drawLine(Color(0x559CFFE6), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                x += step
            }
            var y = 0f
            while (y <= h) {
                drawLine(Color(0x337C5CFF), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                y += step
            }
            drawCircle(Color(0x229CFFE6), radius = w * 0.4f, center = Offset(w * 0.7f, h * 0.3f))
        }

        7 -> {
            drawRect(Brush.linearGradient(listOf(Color(0xFFFF7EB6), Color(0xFF9C4DF6))))
            drawCircle(Color(0x33FFFFFF), radius = w * 0.42f, center = Offset(w * 0.15f, h * 0.2f))
            drawCircle(Color(0x22FFFFFF), radius = w * 0.5f, center = Offset(w * 0.95f, h * 0.85f))
        }

        8 -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF032B44), Color(0xFF0A6E9C), Color(0xFF57C7E3))))
            for (i in 0..3) {
                val path = Path()
                val baseY = h * (0.6f + i * 0.1f)
                path.moveTo(0f, baseY)
                var x = 0f
                while (x <= w) {
                    path.lineTo(x, baseY + sin((x / w) * 8f + i * 1.3f) * (h * 0.015f))
                    x += w / 36f
                }
                drawPath(path, Color(0x33FFFFFF), style = Stroke(width = 2f))
            }
        }

        else -> {
            drawRect(Brush.linearGradient(listOf(Color(0xFF2E3440), Color(0xFF4C566A))))
            val p1 = Path().apply {
                moveTo(0f, h)
                lineTo(w * 0.45f, h * 0.35f)
                lineTo(w * 0.9f, h)
                close()
            }
            drawPath(p1, Color(0x33FFFFFF))
            val p2 = Path().apply {
                moveTo(w * 0.35f, h)
                lineTo(w * 0.75f, h * 0.55f)
                lineTo(w, h)
                close()
            }
            drawPath(p2, Color(0x2200E0C6))
        }
    }
}

/** Small square swatch used in the cover picker. */
@Composable
fun CoverSwatch(design: CoverDesign, selected: Boolean, modifier: Modifier = Modifier) {
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) { drawCoverDesign(design.id, size) }
        if (selected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x33000000)),
                contentAlignment = Alignment.Center,
            ) {
                Text("✓", color = Color.White, fontSize = 22.sp)
            }
        }
    }
}
