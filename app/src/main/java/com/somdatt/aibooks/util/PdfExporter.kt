package com.somdatt.aibooks.util

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.Chapter
import com.somdatt.aibooks.data.model.CoverDetails
import com.somdatt.aibooks.ui.common.CoverStyles
import com.somdatt.aibooks.ui.common.ReaderTheme
import java.io.OutputStream

/**
 * Writes a book to a PDF: a cover page in the book's cover colour, then every
 * chapter on pages tinted with the book's own reading colour — the same flat
 * colours the app uses, never a designed background.
 *
 * Text goes into the PDF as real text, and the bold / italic / underline and
 * colours set in the editor survive, so the file matches the reader.
 */
object PdfExporter {

    private const val PAGE_WIDTH = 595   // A4 at 72 dpi
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 56f

    fun export(
        book: Book,
        chapters: List<Chapter>,
        details: CoverDetails,
        pageTheme: ReaderTheme,
        out: OutputStream,
    ) {
        val document = PdfDocument()
        val contentWidth = (PAGE_WIDTH - MARGIN * 2).toInt()

        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pageTheme.foreground.toArgb()
            textSize = 19f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pageTheme.foreground.toArgb()
            textSize = 12f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }

        var pageNumber = 1
        var page = document.startPage(newPageInfo(pageNumber++))
        drawCover(page.canvas, book, details)
        document.finishPage(page)

        page = newPage(document, pageNumber++, pageTheme)
        var y = MARGIN

        chapters.forEachIndexed { index, chapter ->
            if (y > PAGE_HEIGHT - MARGIN - 70f) {
                document.finishPage(page)
                page = newPage(document, pageNumber++, pageTheme)
                y = MARGIN
            }

            val heading = RichText.plain(chapter.title).ifBlank { "Chapter ${index + 1}" }
            page.canvas.drawText(heading, MARGIN, y, headingPaint)
            y += 26f

            // Text and ```draw blocks are laid out in order, so a picture
            // sits where the author put it in the chapter.
            for (part in DrawBlock.splitContent(chapter.content)) {
                when (part) {
                    is DrawBlock.ContentPart.Drawing -> {
                        val boxHeight = contentWidth * 0.6f
                        if (y + boxHeight > PAGE_HEIGHT - MARGIN) {
                            document.finishPage(page)
                            page = newPage(document, pageNumber++, pageTheme)
                            y = MARGIN
                        }
                        val box = RectF(MARGIN, y, MARGIN + contentWidth, y + boxHeight)
                        page.canvas.drawRect(
                            box,
                            Paint().apply {
                                color = pageTheme.foreground.toArgb()
                                style = Paint.Style.STROKE
                                strokeWidth = 1f
                                alpha = 90
                            },
                        )
                        val inner = RectF(box).apply { inset(10f, 10f) }
                        drawShapesOnPdf(page.canvas, part.block.shapes, inner)
                        y += boxHeight + 10f
                    }
                    is DrawBlock.ContentPart.Text -> {
                        val parsed = RichText.parse(part.text)
                        val styled = RichText.spannable(parsed)

                        for (range in paragraphRanges(parsed.plain)) {
                            val layout = StaticLayout.Builder
                                .obtain(styled, range.first, range.last + 1, bodyPaint, contentWidth)
                                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                                .setLineSpacing(0f, 1.25f)
                                .setIncludePad(false)
                                .build()

                            if (y + layout.height > PAGE_HEIGHT - MARGIN) {
                                document.finishPage(page)
                                page = newPage(document, pageNumber++, pageTheme)
                                y = MARGIN
                            }

                            page.canvas.save()
                            page.canvas.translate(MARGIN, y)
                            layout.draw(page.canvas)
                            page.canvas.restore()
                            y += layout.height + 10f
                        }
                    }
                }
            }

            y += 18f
        }

        document.finishPage(page)
        document.writeTo(out)
        document.close()
    }

    private fun newPageInfo(pageNumber: Int) =
        PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()

    /** A content page, filled with the colour this book is read in. */
    private fun newPage(
        document: PdfDocument,
        pageNumber: Int,
        theme: ReaderTheme,
    ): PdfDocument.Page {
        val page = document.startPage(newPageInfo(pageNumber))
        page.canvas.drawRect(
            0f,
            0f,
            PAGE_WIDTH.toFloat(),
            PAGE_HEIGHT.toFloat(),
            Paint().apply { color = theme.background.toArgb() },
        )
        return page
    }

    /** Splits on blank lines and single newlines, the way the reader does. */
    private fun paragraphRanges(text: String): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        var start = -1
        for (i in text.indices) {
            val char = text[i]
            if (char == '\n') {
                if (start >= 0 && i > start) ranges += start until i
                start = -1
            } else if (!char.isWhitespace() && start < 0) {
                start = i
            }
        }
        if (start >= 0 && start < text.length) ranges += start until text.length
        return ranges
    }

    private fun drawCover(canvas: Canvas, book: Book, details: CoverDetails) {
        val design = CoverStyles.byId(book.coverStyle)
        val textColor = design.textColor.toArgb()

        // One flat colour, exactly the one the cover shows in the app.
        canvas.drawRect(
            0f,
            0f,
            PAGE_WIDTH.toFloat(),
            PAGE_HEIGHT.toFloat(),
            Paint().apply { color = design.background.toArgb() },
        )

        // The cover design, not just its text: a frame in the cover's text
        // colour and an accent bar under the publisher line, using the same
        // flat colours the app cover is built from.
        canvas.drawRect(
            28f,
            28f,
            PAGE_WIDTH - 28f,
            PAGE_HEIGHT - 28f,
            Paint().apply {
                color = textColor
                style = Paint.Style.STROKE
                strokeWidth = 2f
                alpha = 110
            },
        )
        canvas.drawRect(
            MARGIN,
            MARGIN + 22f,
            MARGIN + 72f,
            MARGIN + 26f,
            Paint().apply { color = textColor },
        )

        canvas.drawText(
            details.publisher.ifBlank { "AiBooks" }.uppercase(),
            MARGIN,
            MARGIN + 6f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = 10f
                letterSpacing = 0.3f
            },
        )

        // The title block, stacked up from the bottom margin.
        val blocks = mutableListOf<Pair<StaticLayout, Float>>()
        fun add(text: String, size: Float, bold: Boolean, serif: Boolean, gap: Float) {
            if (text.isBlank()) return
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = size
                typeface = Typeface.create(
                    if (serif) Typeface.SERIF else Typeface.SANS_SERIF,
                    if (bold) Typeface.BOLD else Typeface.NORMAL,
                )
            }
            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, paint, (PAGE_WIDTH - MARGIN * 2).toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.15f)
                .build()
            blocks += layout to gap
        }

        add(book.title.ifBlank { "Untitled" }, 34f, true, true, 12f)
        add(details.subtitle, 18f, false, true, 10f)
        add(details.author, 13f, false, false, 8f)
        add(
            listOf(details.series, details.edition).filter { it.isNotBlank() }.joinToString(" · "),
            10f,
            false,
            false,
            0f,
        )

        var total = 0f
        for (block in blocks) total += block.first.height + block.second

        var y = PAGE_HEIGHT - MARGIN - total
        for (block in blocks) {
            canvas.save()
            canvas.translate(MARGIN, y)
            block.first.draw(canvas)
            canvas.restore()
            y += block.first.height + block.second
        }
    }
}
