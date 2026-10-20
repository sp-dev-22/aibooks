package com.somdatt.aibooks.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.somdatt.aibooks.data.model.Book
import com.somdatt.aibooks.data.model.Chapter
import com.somdatt.aibooks.data.model.CoverDetails
import com.somdatt.aibooks.ui.common.CoverStyles
import java.io.OutputStream

/**
 * Writes a book to a PDF: a drawn cover page, then every chapter, paginated.
 * Text goes into the PDF as real text, so it stays sharp at any zoom.
 */
object PdfExporter {

    private const val PAGE_WIDTH = 595   // A4 at 72 dpi
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 56f

    fun export(
        book: Book,
        chapters: List<Chapter>,
        details: CoverDetails,
        out: OutputStream,
    ) {
        val document = PdfDocument()
        val contentWidth = (PAGE_WIDTH - MARGIN * 2).toInt()

        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 17, 17)
            textSize = 19f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(34, 34, 34)
            textSize = 12f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }

        var pageNumber = 1
        var page = document.startPage(newPageInfo(pageNumber++))
        drawCover(page.canvas, book, details)
        document.finishPage(page)

        page = document.startPage(newPageInfo(pageNumber++))
        var y = MARGIN

        chapters.forEachIndexed { index, chapter ->
            if (y > PAGE_HEIGHT - MARGIN - 70f) {
                document.finishPage(page)
                page = document.startPage(newPageInfo(pageNumber++))
                y = MARGIN
            }

            val heading = chapter.title.ifBlank { "Chapter ${index + 1}" }
            page.canvas.drawText(heading, MARGIN, y, headingPaint)
            y += 26f

            val paragraphs = chapter.content
                .split(Regex("\n\\s*\n|\n"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            for (paragraph in paragraphs) {
                val layout = StaticLayout.Builder
                    .obtain(paragraph, 0, paragraph.length, bodyPaint, contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, 1.25f)
                    .setIncludePad(false)
                    .build()

                if (y + layout.height > PAGE_HEIGHT - MARGIN) {
                    document.finishPage(page)
                    page = document.startPage(newPageInfo(pageNumber++))
                    y = MARGIN
                }

                page.canvas.save()
                page.canvas.translate(MARGIN, y)
                layout.draw(page.canvas)
                page.canvas.restore()
                y += layout.height + 10f
            }

            y += 18f
        }

        document.finishPage(page)
        document.writeTo(out)
        document.close()
    }

    private fun newPageInfo(pageNumber: Int) =
        PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()

    private fun drawCover(canvas: Canvas, book: Book, details: CoverDetails) {
        val design = CoverStyles.byId(book.coverStyle)
        val textColor = design.coverTextColor.toInt()

        canvas.drawRect(
            0f,
            0f,
            PAGE_WIDTH.toFloat(),
            PAGE_HEIGHT.toFloat(),
            Paint().apply {
                shader = LinearGradient(
                    0f, 0f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(),
                    design.coverFrom.toInt(), design.coverTo.toInt(), Shader.TileMode.CLAMP,
                )
            },
        )
        canvas.drawRect(
            0f,
            0f,
            PAGE_WIDTH.toFloat(),
            PAGE_HEIGHT.toFloat(),
            Paint().apply {
                shader = LinearGradient(
                    0f, PAGE_HEIGHT * 0.5f, 0f, PAGE_HEIGHT.toFloat(),
                    Color.TRANSPARENT, 0x66000000.toInt(), Shader.TileMode.CLAMP,
                )
            },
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
