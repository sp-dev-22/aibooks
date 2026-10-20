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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.somdatt.aibooks.data.model.CoverDetails
import kotlin.math.cos
import kotlin.math.sin

/**
 * Cover pages are drawn entirely in code (no images), and the same designs
 * double as reader backgrounds. Each style is a deterministic composition of
 * gradients and shapes, so a cover looks identical every time it is drawn.
 */
data class CoverDesign(
    val id: Int,
    val name: String,
    val textColor: Color,
    /** ARGB colours for drawing the cover outside Compose, e.g. into a PDF. */
    val coverFrom: Long,
    val coverTo: Long,
    val coverTextColor: Long,
)

object CoverStyles {

    val all: List<CoverDesign> = listOf(
        CoverDesign(0, "Violet Dusk", Color.White, 0xFF8A63FF, 0xFF1B1035, 0xFFFFFFFF),
        CoverDesign(1, "Teal Tide", Color(0xFFEAFBF8), 0xFF0C6E68, 0xFF04302E, 0xFFEAFBF8),
        CoverDesign(2, "Amber Sun", Color(0xFF3B2408), 0xFFFFB85C, 0xFFE07A2B, 0xFF3B2408),
        CoverDesign(3, "Ink Press", Color(0xFFF3EDE1), 0xFF1A191D, 0xFF121114, 0xFFF3EDE1),
        CoverDesign(4, "Linen", Color(0xFF4A3A28), 0xFFFBF3E2, 0xFFE0CDAE, 0xFF4A3A28),
        CoverDesign(5, "Fern", Color(0xFFE6F7E9), 0xFF2E7D57, 0xFF0B3A29, 0xFFE6F7E9),
        CoverDesign(6, "Circuit", Color(0xFFA8FFE4), 0xFF0F1520, 0xFF080B12, 0xFFA8FFE4),
        CoverDesign(7, "Rose Quartz", Color.White, 0xFFFF8FC0, 0xFF6B2FA8, 0xFFFFFFFF),
        CoverDesign(8, "Deep Ocean", Color(0xFFDDF3FF), 0xFF0A5C8C, 0xFF02203A, 0xFFDDF3FF),
        CoverDesign(9, "Slate Geo", Color(0xFFF1F4FA), 0xFF414B60, 0xFF232A38, 0xFFF1F4FA),
        CoverDesign(10, "Mocha", Color(0xFFF6E9D8), 0xFF7A5A41, 0xFF3A2A20, 0xFFF6E9D8),
        CoverDesign(11, "Aurora", Color(0xFFD9FFF4), 0xFF123B4F, 0xFF2A1E4A, 0xFFD9FFF4),
    )

    fun name(id: Int): String = all.firstOrNull { it.id == id }?.name ?: all[0].name

    fun textColor(id: Int): Color = all.firstOrNull { it.id == id }?.textColor ?: Color.White

    fun byId(id: Int): CoverDesign = all.firstOrNull { it.id == id } ?: all[0]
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
    val textColor = CoverStyles.textColor(style)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black),
    ) {
        Canvas(Modifier.fillMaxSize()) { drawCoverDesign(style, size) }
        // A soft scrim keeps the title readable on the busier designs.
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.verticalGradient(
                    0.45f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.45f),
                ),
            )
        }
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

fun DrawScope.drawCoverDesign(style: Int, size: Size) {
    val w = size.width
    val h = size.height
    val diag = Offset(w, h)

    when (style % 12) {
        // ---------------------------------------------------- Violet Dusk
        0 -> {
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFF8A63FF), Color(0xFF4A2E9E), Color(0xFF1B1035)),
                    start = Offset.Zero,
                    end = diag,
                ),
            )
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0x66C9B8FF), Color(0x00C9B8FF)),
                    center = Offset(w * 0.82f, h * 0.16f),
                    radius = w * 0.7f,
                ),
                radius = w * 0.7f,
                center = Offset(w * 0.82f, h * 0.16f),
            )
            drawCircle(Color(0x22FFFFFF), radius = w * 0.4f, center = Offset(w * 0.08f, h * 0.92f))
            drawLine(
                color = Color(0x55FFD79A),
                start = Offset(w * 0.12f, h * 0.3f),
                end = Offset(w * 0.52f, h * 0.3f),
                strokeWidth = 2f,
            )
        }

        // ------------------------------------------------------ Teal Tide
        1 -> {
            drawRect(
                Brush.verticalGradient(
                    listOf(Color(0xFF04302E), Color(0xFF0C6E68), Color(0xFF3FC6B0)),
                ),
            )
            for (i in 0..5) {
                val path = Path()
                val baseY = h * (0.42f + i * 0.1f)
                path.moveTo(0f, baseY)
                var x = 0f
                while (x <= w) {
                    path.lineTo(x, baseY + sin((x / w) * 6.5f + i * 0.9f) * (h * 0.022f))
                    x += w / 44f
                }
                drawPath(path, Color(0x33FFFFFF), style = Stroke(width = 2.5f))
            }
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0x55E9FFFB), Color(0x00E9FFFB)),
                    center = Offset(w * 0.25f, h * 0.2f),
                    radius = w * 0.55f,
                ),
                radius = w * 0.55f,
                center = Offset(w * 0.25f, h * 0.2f),
            )
        }

        // ------------------------------------------------------ Amber Sun
        2 -> {
            drawRect(
                Brush.verticalGradient(
                    listOf(Color(0xFFFFE7B0), Color(0xFFFFB85C), Color(0xFFE07A2B)),
                ),
            )
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFFFFF8E0), Color(0x66FFD79A), Color(0x00FFD79A)),
                    center = Offset(w * 0.72f, h * 0.3f),
                    radius = w * 0.5f,
                ),
                radius = w * 0.5f,
                center = Offset(w * 0.72f, h * 0.3f),
            )
            drawCircle(Color(0xFFFFF6DC), radius = w * 0.2f, center = Offset(w * 0.72f, h * 0.3f))
            for (i in 0..3) {
                drawRect(
                    color = Color(0x22FFFFFF),
                    topLeft = Offset(0f, h * (0.52f + i * 0.11f)),
                    size = Size(w, h * 0.035f),
                )
            }
        }

        // ------------------------------------------------------ Ink Press
        3 -> {
            drawRect(Color(0xFF121114))
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0x33FFFFFF), Color(0x00FFFFFF)),
                    center = Offset(w * 0.3f, h * 0.15f),
                    radius = w * 0.8f,
                ),
            )
            drawRect(
                color = Color(0x66E8DCC6),
                topLeft = Offset(w * 0.09f, h * 0.09f),
                size = Size(w * 0.82f, h * 0.82f),
                style = Stroke(width = 2f),
            )
            drawRect(
                color = Color(0x33E8DCC6),
                topLeft = Offset(w * 0.135f, h * 0.135f),
                size = Size(w * 0.73f, h * 0.73f),
                style = Stroke(width = 1f),
            )
            drawCircle(Color(0xFFB23A34), radius = w * 0.07f, center = Offset(w * 0.5f, h * 0.5f))
            drawLine(
                color = Color(0x44E8DCC6),
                start = Offset(w * 0.5f, h * 0.09f),
                end = Offset(w * 0.5f, h * 0.91f),
                strokeWidth = 1f,
            )
        }

        // ---------------------------------------------------------- Linen
        4 -> {
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFFFBF3E2), Color(0xFFEFE1C7), Color(0xFFE0CDAE)),
                    start = Offset.Zero,
                    end = diag,
                ),
            )
            var y = h * 0.06f
            while (y < h) {
                drawLine(
                    color = Color(0x14000000),
                    start = Offset(0f, y),
                    end = Offset(w, y + h * 0.012f),
                    strokeWidth = 1f,
                )
                y += h * 0.055f
            }
            drawRect(
                color = Color(0xFF9A7A52),
                topLeft = Offset(w * 0.07f, h * 0.07f),
                size = Size(w * 0.86f, h * 0.86f),
                style = Stroke(width = 3f),
            )
            drawRect(
                color = Color(0x559A7A52),
                topLeft = Offset(w * 0.115f, h * 0.115f),
                size = Size(w * 0.77f, h * 0.77f),
                style = Stroke(width = 1f),
            )
        }

        // ----------------------------------------------------------- Fern
        5 -> {
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFF0B3A29), Color(0xFF2E7D57), Color(0xFF7FC98A)),
                    start = Offset(0f, 0f),
                    end = Offset(w * 0.4f, h),
                ),
            )
            for (i in 0..4) {
                val cx = w * (0.18f + i * 0.2f)
                val cy = h * (0.78f - i * 0.13f)
                val r = w * (0.16f + i * 0.09f)
                drawCircle(Color(0x1AFFFFFF), radius = r, center = Offset(cx, cy))
                drawCircle(
                    color = Color(0x33CFF3D6),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.5f),
                )
            }
            drawLine(
                color = Color(0x33DFFFE6),
                start = Offset(0f, h * 0.2f),
                end = Offset(w * 0.55f, h * 0.42f),
                strokeWidth = 2f,
            )
        }

        // -------------------------------------------------------- Circuit
        6 -> {
            drawRect(Color(0xFF080B12))
            val stepX = w / 7f
            val stepY = h / 10f
            var x = 0f
            while (x <= w) {
                drawLine(Color(0x339CFFE6), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                x += stepX
            }
            var y = 0f
            while (y <= h) {
                drawLine(Color(0x227C5CFF), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                y += stepY
            }
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0x449CFFE6), Color(0x009CFFE6)),
                    center = Offset(w * 0.7f, h * 0.32f),
                    radius = w * 0.6f,
                ),
                radius = w * 0.6f,
                center = Offset(w * 0.7f, h * 0.32f),
            )
            listOf(0.2f to 0.3f, 0.55f to 0.62f, 0.8f to 0.45f, 0.35f to 0.82f).forEach { (fx, fy) ->
                drawCircle(Color(0xFF9CFFE6), radius = 4f, center = Offset(w * fx, h * fy))
                drawCircle(Color(0x559CFFE6), radius = 11f, center = Offset(w * fx, h * fy))
            }
        }

        // ---------------------------------------------------- Rose Quartz
        7 -> {
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFFFF8FC0), Color(0xFFC752D6), Color(0xFF6B2FA8)),
                    start = Offset(0f, 0f),
                    end = diag,
                ),
            )
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0x66FFFFFF), Color(0x00FFFFFF)),
                    center = Offset(w * 0.2f, h * 0.22f),
                    radius = w * 0.6f,
                ),
                radius = w * 0.6f,
                center = Offset(w * 0.2f, h * 0.22f),
            )
            drawCircle(Color(0x33FFFFFF), radius = w * 0.42f, center = Offset(w * 0.92f, h * 0.86f))
            drawCircle(
                color = Color(0x44FFFFFF),
                radius = w * 0.42f,
                center = Offset(w * 0.92f, h * 0.86f),
                style = Stroke(width = 1.5f),
            )
        }

        // ---------------------------------------------------- Deep Ocean
        8 -> {
            drawRect(
                Brush.verticalGradient(
                    listOf(Color(0xFF02203A), Color(0xFF0A5C8C), Color(0xFF37A9D6)),
                ),
            )
            for (i in 0..4) {
                val path = Path()
                path.moveTo(w * (0.12f + i * 0.16f), 0f)
                path.lineTo(w * (0.28f + i * 0.16f), 0f)
                path.lineTo(w * (0.62f + i * 0.16f), h)
                path.lineTo(w * (0.46f + i * 0.16f), h)
                path.close()
                drawPath(path, Color(0x14FFFFFF))
            }
            listOf(0.25f to 0.6f, 0.6f to 0.42f, 0.78f to 0.72f, 0.42f to 0.8f, 0.88f to 0.3f)
                .forEach { (fx, fy) ->
                    drawCircle(
                        color = Color(0x44E6F7FF),
                        radius = w * 0.018f,
                        center = Offset(w * fx, h * fy),
                        style = Stroke(width = 1.5f),
                    )
                }
        }

        // ------------------------------------------------------ Slate Geo
        9 -> {
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFF232A38), Color(0xFF414B60), Color(0xFF2A3242)),
                    start = Offset.Zero,
                    end = diag,
                ),
            )
            val p1 = Path().apply {
                moveTo(0f, h)
                lineTo(w * 0.42f, h * 0.3f)
                lineTo(w * 0.86f, h)
                close()
            }
            drawPath(p1, Color(0x1FFFFFFF))
            val p2 = Path().apply {
                moveTo(w * 0.3f, h)
                lineTo(w * 0.72f, h * 0.5f)
                lineTo(w, h)
                close()
            }
            drawPath(p2, Color(0x2200E0C6))
            val p3 = Path().apply {
                moveTo(w * 0.55f, 0f)
                lineTo(w, 0f)
                lineTo(w, h * 0.42f)
                close()
            }
            drawPath(p3, Color(0x14FFFFFF))
            drawLine(
                color = Color(0x33FFFFFF),
                start = Offset(0f, h * 0.62f),
                end = Offset(w, h * 0.62f),
                strokeWidth = 1f,
            )
        }

        // ---------------------------------------------------------- Mocha
        10 -> {
            drawRect(Color(0xFF3A2A20))
            drawRect(
                Brush.horizontalGradient(
                    listOf(Color(0xFF4A3527), Color(0xFF7A5A41), Color(0xFF3A2A20)),
                ),
            )
            for (i in 0..2) {
                drawRect(
                    color = Color(0x22F6E9D8),
                    topLeft = Offset(w * (0.14f + i * 0.28f), 0f),
                    size = Size(w * 0.07f, h),
                )
            }
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0x44F6E9D8), Color(0x00F6E9D8)),
                    center = Offset(w * 0.5f, h * 0.34f),
                    radius = w * 0.7f,
                ),
                radius = w * 0.7f,
                center = Offset(w * 0.5f, h * 0.34f),
            )
            drawLine(
                color = Color(0x88E7C89B),
                start = Offset(w * 0.16f, h * 0.5f),
                end = Offset(w * 0.84f, h * 0.5f),
                strokeWidth = 2f,
            )
        }

        // --------------------------------------------------------- Aurora
        else -> {
            drawRect(
                Brush.verticalGradient(
                    listOf(Color(0xFF07202B), Color(0xFF123B4F), Color(0xFF2A1E4A)),
                ),
            )
            for (i in 0..4) {
                val path = Path()
                val y0 = h * (0.12f + i * 0.14f)
                path.moveTo(0f, y0)
                var x = 0f
                while (x <= w) {
                    val t = x / w
                    path.lineTo(x, y0 + sin(t * 5.2f + i * 1.4f) * h * 0.06f + cos(t * 2.1f) * h * 0.02f)
                    x += w / 40f
                }
                val tint = when (i % 3) {
                    0 -> Color(0x4466FFD9)
                    1 -> Color(0x447C9BFF)
                    else -> Color(0x44B76BFF)
                }
                drawPath(path, tint, style = Stroke(width = h * 0.045f))
            }
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0x33D9FFF4), Color(0x00D9FFF4)),
                    center = Offset(w * 0.5f, h * 0.3f),
                    radius = w * 0.8f,
                ),
                radius = w * 0.8f,
                center = Offset(w * 0.5f, h * 0.3f),
            )
        }
    }
}
