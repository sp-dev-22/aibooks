package com.somdatt.aibooks.util

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.Modifier

/**
 * The ```draw block DSL: a tiny picture language inside chapter text.
 *
 * A block looks like this:
 *
 *     ```draw
 *     circle cx=50 cy=40 r=25 fill=#FF5722
 *     rect x=15 y=65 w=70 h=20 fill=#2196F3
 *     text x=50 y=80 "Hello" size=14 fill=#FFFFFF
 *     ```
 *
 * Coordinates live in a 0..100 viewBox and are scaled to whatever the
 * drawing is shown in. Every line is parsed defensively: a bad line is
 * skipped, never thrown, so a typo can never crash the reader, the editor
 * or a PDF export.
 */
object DrawBlock {

    /** One shape inside a draw block. Coordinates are in the 0..100 viewBox. */
    sealed interface Shape {
        data class Circle(val cx: Float, val cy: Float, val r: Float, val fill: Int) : Shape
        data class Rect(val x: Float, val y: Float, val w: Float, val h: Float, val fill: Int) : Shape
        data class Ellipse(val cx: Float, val cy: Float, val rx: Float, val ry: Float, val fill: Int) : Shape
        data class Line(
            val x1: Float,
            val y1: Float,
            val x2: Float,
            val y2: Float,
            val stroke: Int,
            val width: Float,
        ) : Shape

        data class Text(val x: Float, val y: Float, val label: String, val size: Float, val fill: Int) : Shape
        data class Poly(val points: List<Pair<Float, Float>>, val fill: Int) : Shape
    }

    /** One fenced block: its shapes, plus the raw lines it was parsed from. */
    data class Block(val shapes: List<Shape>, val raw: String)

    /** A piece of chapter content: plain text, or one drawing. */
    sealed interface ContentPart {
        data class Text(val text: String) : ContentPart
        data class Drawing(val block: Block) : ContentPart
    }

    private val ARG = Regex("""(\w+)=("[^"]*"|\S+)""")
    private val QUOTED = Regex("\"([^\"]*)\"")

    const val DEFAULT_FILL: Int = 0xFF000000.toInt()

    /**
     * The instructions appended to the system prompt sent to Gemini, so the
     * model knows it may draw pictures with this format.
     */
    const val SYSTEM_PROMPT: String =
        "You can include a simple picture in a chapter with a ```draw block. " +
            "Inside the block, one shape per line, coordinates 0-100: " +
            "circle cx=50 cy=50 r=30 fill=#FF5722, " +
            "rect x=10 y=10 w=80 h=40 fill=#2196F3, " +
            "ellipse cx=50 cy=50 rx=30 ry=20 fill=#4CAF50, " +
            "line x1=10 y1=10 x2=90 y2=90 stroke=#000000 width=2, " +
            "text x=10 y=20 \"Label\" size=16 fill=#000000, " +
            "poly points=\"10,10 50,90 90,10\" fill=#FFC107. " +
            "Use draw blocks sparingly, only when a picture helps the reader."

    /** The sample block the editor inserts, with one of each common shape. */
    const val SAMPLE: String =
        "\n```draw\n" +
            "circle cx=50 cy=40 r=25 fill=#FF5722\n" +
            "rect x=15 y=65 w=70 h=20 fill=#2196F3\n" +
            "text x=50 y=80 \"Hello\" size=14 fill=#FFFFFF\n" +
            "```\n"

    /** Every draw block in [text], in order. Never throws. */
    fun parseDrawBlocks(text: String): List<Block> =
        splitContent(text).filterIsInstance<ContentPart.Drawing>().map { it.block }

    /**
     * Splits chapter text into text and drawing parts. An unterminated
     * ```draw fence is left as plain text, so nothing is ever lost.
     */
    fun splitContent(text: String): List<ContentPart> {
        val parts = mutableListOf<ContentPart>()
        val lines = text.lines()
        val buf = StringBuilder()
        var i = 0

        fun flushText() {
            val chunk = buf.toString().trim('\n')
            if (chunk.isNotBlank()) parts += ContentPart.Text(chunk)
            buf.clear()
        }

        while (i < lines.size) {
            val line = lines[i]
            if (line.trim().startsWith("```draw")) {
                flushText()
                val blockLines = mutableListOf<String>()
                i++
                var closed = false
                while (i < lines.size) {
                    if (lines[i].trim() == "```") {
                        closed = true
                        break
                    }
                    blockLines += lines[i]
                    i++
                }
                if (closed) {
                    val shapes = blockLines.mapNotNull { parseShape(it) }
                    parts += ContentPart.Drawing(Block(shapes, blockLines.joinToString("\n")))
                    i++ // Skip the closing fence.
                } else {
                    // Unterminated fence: keep everything as plain text.
                    buf.append("```draw\n")
                    blockLines.forEach { buf.append(it).append('\n') }
                }
            } else {
                buf.append(line).append('\n')
                i++
            }
        }
        flushText()
        return parts
    }

    /** Parses one shape line. Returns null for a blank, unknown or bad line. */
    fun parseShape(line: String): Shape? = runCatching {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//")) return null
        val name = trimmed.substringBefore(' ').lowercase()
        val args = argsOf(trimmed)
        when (name) {
            "circle" -> Shape.Circle(
                cx = num(args, "cx", 50f).coerceIn(0f, 100f),
                cy = num(args, "cy", 50f).coerceIn(0f, 100f),
                r = num(args, "r", 10f).coerceIn(0f, 100f),
                fill = colour(args["fill"]),
            )
            "rect" -> Shape.Rect(
                x = num(args, "x", 0f).coerceIn(0f, 100f),
                y = num(args, "y", 0f).coerceIn(0f, 100f),
                w = num(args, "w", 10f).coerceIn(0f, 100f),
                h = num(args, "h", 10f).coerceIn(0f, 100f),
                fill = colour(args["fill"]),
            )
            "ellipse" -> Shape.Ellipse(
                cx = num(args, "cx", 50f).coerceIn(0f, 100f),
                cy = num(args, "cy", 50f).coerceIn(0f, 100f),
                rx = num(args, "rx", 10f).coerceIn(0f, 100f),
                ry = num(args, "ry", 10f).coerceIn(0f, 100f),
                fill = colour(args["fill"]),
            )
            "line" -> Shape.Line(
                x1 = num(args, "x1", 0f).coerceIn(0f, 100f),
                y1 = num(args, "y1", 0f).coerceIn(0f, 100f),
                x2 = num(args, "x2", 100f).coerceIn(0f, 100f),
                y2 = num(args, "y2", 100f).coerceIn(0f, 100f),
                stroke = colour(args["stroke"]),
                width = num(args, "width", 2f).coerceIn(0.5f, 20f),
            )
            "text" -> Shape.Text(
                x = num(args, "x", 0f).coerceIn(0f, 100f),
                y = num(args, "y", 50f).coerceIn(0f, 100f),
                label = QUOTED.find(trimmed)?.groupValues?.getOrNull(1).orEmpty(),
                size = num(args, "size", 16f).coerceIn(6f, 72f),
                fill = colour(args["fill"]),
            )
            "poly" -> {
                val points = args["points"].orEmpty()
                    .split(Regex("\\s+"))
                    .mapNotNull { pair ->
                        val xy = pair.split(',')
                        val px = xy.getOrNull(0)?.toFloatOrNull() ?: return@mapNotNull null
                        val py = xy.getOrNull(1)?.toFloatOrNull() ?: return@mapNotNull null
                        px.coerceIn(0f, 100f) to py.coerceIn(0f, 100f)
                    }
                if (points.size < 3) null else Shape.Poly(points, colour(args["fill"]))
            }
            else -> null
        }
    }.getOrNull()

    private fun argsOf(line: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (match in ARG.findAll(line)) {
            map[match.groupValues[1].lowercase()] =
                match.groupValues[2].removeSurrounding("\"")
        }
        return map
    }

    private fun num(args: Map<String, String>, key: String, default: Float): Float =
        args[key]?.toFloatOrNull() ?: default

    /** Accepts #RRGGBB and #AARRGGBB; anything else becomes black. */
    private fun colour(raw: String?): Int {
        if (raw.isNullOrBlank()) return DEFAULT_FILL
        val hex = raw.trim().removePrefix("#")
        return runCatching {
            when (hex.length) {
                6 -> (0xFF000000L or hex.toLong(16)).toInt()
                8 -> hex.toLong(16).toInt()
                else -> DEFAULT_FILL
            }
        }.getOrDefault(DEFAULT_FILL)
    }
}

/**
 * Draws [shapes] in a Compose canvas. The caller sizes the canvas; the
 * 0..100 viewBox is scaled to fit it, keeping circles round.
 */
@Composable
fun DrawBlockCanvas(shapes: List<DrawBlock.Shape>, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sx = size.width / 100f
        val sy = size.height / 100f
        val s = minOf(sx, sy)
        for (shape in shapes) {
            when (shape) {
                is DrawBlock.Shape.Circle -> drawCircle(
                    color = Color(shape.fill),
                    radius = shape.r * s,
                    center = Offset(shape.cx * sx, shape.cy * sy),
                )
                is DrawBlock.Shape.Rect -> drawRect(
                    color = Color(shape.fill),
                    topLeft = Offset(shape.x * sx, shape.y * sy),
                    size = Size(shape.w * sx, shape.h * sy),
                )
                is DrawBlock.Shape.Ellipse -> drawOval(
                    color = Color(shape.fill),
                    topLeft = Offset((shape.cx - shape.rx) * sx, (shape.cy - shape.ry) * sy),
                    size = Size(shape.rx * 2f * sx, shape.ry * 2f * sy),
                )
                is DrawBlock.Shape.Line -> drawLine(
                    color = Color(shape.stroke),
                    start = Offset(shape.x1 * sx, shape.y1 * sy),
                    end = Offset(shape.x2 * sx, shape.y2 * sy),
                    strokeWidth = shape.width * s,
                    cap = StrokeCap.Round,
                )
                is DrawBlock.Shape.Text -> {
                    val paint = android.graphics.Paint().apply {
                        color = shape.fill
                        textSize = shape.size * s
                        isAntiAlias = true
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        shape.label,
                        shape.x * sx,
                        shape.y * sy,
                        paint,
                    )
                }
                is DrawBlock.Shape.Poly -> {
                    val path = Path().apply {
                        shape.points.forEachIndexed { index, (px, py) ->
                            if (index == 0) moveTo(px * sx, py * sy) else lineTo(px * sx, py * sy)
                        }
                        close()
                    }
                    drawPath(path, Color(shape.fill))
                }
            }
        }
    }
}

/** The same shapes on an Android canvas, for the PDF exporter. */
fun drawShapesOnPdf(canvas: Canvas, shapes: List<DrawBlock.Shape>, rect: RectF) {
    val sx = rect.width() / 100f
    val sy = rect.height() / 100f
    val s = minOf(sx, sy)
    fun fillPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }
    for (shape in shapes) {
        when (shape) {
            is DrawBlock.Shape.Circle -> canvas.drawCircle(
                rect.left + shape.cx * sx,
                rect.top + shape.cy * sy,
                shape.r * s,
                fillPaint(shape.fill),
            )
            is DrawBlock.Shape.Rect -> canvas.drawRect(
                rect.left + shape.x * sx,
                rect.top + shape.y * sy,
                rect.left + (shape.x + shape.w) * sx,
                rect.top + (shape.y + shape.h) * sy,
                fillPaint(shape.fill),
            )
            is DrawBlock.Shape.Ellipse -> canvas.drawOval(
                RectF(
                    rect.left + (shape.cx - shape.rx) * sx,
                    rect.top + (shape.cy - shape.ry) * sy,
                    rect.left + (shape.cx + shape.rx) * sx,
                    rect.top + (shape.cy + shape.ry) * sy,
                ),
                fillPaint(shape.fill),
            )
            is DrawBlock.Shape.Line -> canvas.drawLine(
                rect.left + shape.x1 * sx,
                rect.top + shape.y1 * sy,
                rect.left + shape.x2 * sx,
                rect.top + shape.y2 * sy,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = shape.stroke
                    strokeWidth = shape.width * s
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                },
            )
            is DrawBlock.Shape.Text -> canvas.drawText(
                shape.label,
                rect.left + shape.x * sx,
                rect.top + shape.y * sy,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = shape.fill
                    textSize = shape.size * s
                },
            )
            is DrawBlock.Shape.Poly -> {
                val path = android.graphics.Path()
                shape.points.forEachIndexed { index, (px, py) ->
                    val x = rect.left + px * sx
                    val y = rect.top + py * sy
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                canvas.drawPath(path, fillPaint(shape.fill))
            }
        }
    }
}
