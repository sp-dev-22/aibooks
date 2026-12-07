package com.somdatt.aibooks.util

import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import android.graphics.Typeface

/**
 * Formatting for chapter text, stored inside the text itself so a chapter
 * keeps its look through backup, restore and the exported PDF.
 *
 * The markup is small and readable:
 *
 *     {b}bold{/b}   {i}italic{/i}   {u}underline{/u}
 *     {c:FF0000}red text{/c}   {h:FFF3B0}highlighted{/h}
 *
 * [parse] strips the tags and reports where each style applies, so the
 * reader, the editor and the PDF writer all draw the same thing from one
 * piece of stored text.
 */
object RichText {

    /** One stretch of styled text, in offsets of the *plain* (tag-free) text. */
    data class Style(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val color: Int? = null,
        val highlight: Int? = null,
    ) {
        val isPlain: Boolean
            get() = !bold && !italic && !underline && color == null && highlight == null
    }

    data class Run(val start: Int, val end: Int, val style: Style)

    data class Parsed(val plain: String, val runs: List<Run>) {
        val isPlain: Boolean get() = runs.isEmpty()
    }

    /** A finished edit: the new text and where the selection should sit. */
    data class Edit(val text: String, val selection: IntRange)

    private val TAG = Regex("\\{(/)?(b|i|u|c|h)(?::([0-9A-Fa-f]{6,8}))?}")

    // ------------------------------------------------------------------ parse

    fun parse(raw: String): Parsed {
        if (raw.isEmpty()) return Parsed("", emptyList())

        val plain = StringBuilder(raw.length)
        val runs = mutableListOf<Run>()
        val stack = ArrayDeque<Style>()
        var current = Style()
        var runStart = 0
        var i = 0

        fun closeRun() {
            val end = plain.length
            if (end > runStart && !current.isPlain) runs += Run(runStart, end, current)
            runStart = end
        }

        while (i < raw.length) {
            val match = TAG.find(raw, i)
            if (match == null) {
                plain.append(raw.substring(i))
                i = raw.length
                break
            }
            if (match.range.first != i) {
                plain.append(raw.substring(i, match.range.first))
                i = match.range.first
                continue
            }

            val closing = match.groupValues[1] == "/"
            val kind = match.groupValues[2]
            val argb = colour(match.groupValues[3])

            closeRun()
            if (closing) {
                // An unbalanced close is ignored rather than thrown away.
                if (stack.isNotEmpty()) current = stack.removeLast()
            } else {
                stack.addLast(current)
                current = when (kind) {
                    "b" -> current.copy(bold = true)
                    "i" -> current.copy(italic = true)
                    "u" -> current.copy(underline = true)
                    "c" -> current.copy(color = argb)
                    "h" -> current.copy(highlight = argb)
                    else -> current
                }
            }
            i = match.range.last + 1
        }

        closeRun()
        return Parsed(plain.toString(), runs)
    }

    fun plain(raw: String): String = if (raw.indexOf('{') < 0) raw else parse(raw).plain

    /**
     * The parsed text plus the maps the editor needs to hide the tags: the
     * field shows the plain text, so every cursor position has to be
     * translated back to where it sits in the stored text.
     */
    data class Mapped(
        val parsed: Parsed,
        /** raw index -> visible index */
        val rawToPlain: IntArray,
        /** visible index -> raw index */
        val plainToRaw: IntArray,
    )

    fun parseMapped(raw: String): Mapped {
        val plain = StringBuilder(raw.length)
        val runs = mutableListOf<Run>()
        val rawToPlain = IntArray(raw.length + 1)
        val stack = ArrayDeque<Style>()
        var current = Style()
        var runStart = 0
        var i = 0

        fun closeRun() {
            val end = plain.length
            if (end > runStart && !current.isPlain) runs += Run(runStart, end, current)
            runStart = end
        }

        while (i < raw.length) {
            rawToPlain[i] = plain.length
            val match = TAG.find(raw, i)
            if (match == null) {
                for (k in i until raw.length) rawToPlain[k] = plain.length + (k - i)
                plain.append(raw.substring(i))
                i = raw.length
                break
            }
            if (match.range.first != i) {
                for (k in i until match.range.first) {
                    rawToPlain[k] = plain.length + (k - i)
                }
                plain.append(raw.substring(i, match.range.first))
                i = match.range.first
                continue
            }

            val closing = match.groupValues[1] == "/"
            val kind = match.groupValues[2]
            val argb = colour(match.groupValues[3])

            closeRun()
            if (closing) {
                if (stack.isNotEmpty()) current = stack.removeLast()
            } else {
                stack.addLast(current)
                current = when (kind) {
                    "b" -> current.copy(bold = true)
                    "i" -> current.copy(italic = true)
                    "u" -> current.copy(underline = true)
                    "c" -> current.copy(color = argb)
                    "h" -> current.copy(highlight = argb)
                    else -> current
                }
            }
            // Every character of a tag sits at the same visible position.
            for (k in match.range) rawToPlain[k] = plain.length
            i = match.range.last + 1
        }

        rawToPlain[raw.length] = plain.length
        closeRun()

        val plainToRaw = IntArray(plain.length + 1)
        for (index in raw.length downTo 0) plainToRaw[rawToPlain[index]] = index
        return Mapped(Parsed(plain.toString(), runs), rawToPlain, plainToRaw)
    }

    // ------------------------------------------------------------------ draw

    fun annotated(parsed: Parsed): AnnotatedString = annotatedRange(parsed, 0, parsed.plain.length)

    /** The styled slice [from] until [to] of the parsed text. */
    fun annotatedRange(parsed: Parsed, from: Int, to: Int): AnnotatedString {
        val start = from.coerceIn(0, parsed.plain.length)
        val end = to.coerceIn(start, parsed.plain.length)
        if (start == end) return AnnotatedString("")

        return buildAnnotatedString {
            var cursor = start
            for (run in parsed.runs) {
                val runStart = run.start.coerceAtLeast(start)
                val runEnd = run.end.coerceAtMost(end)
                if (runEnd <= runStart) continue
                if (runStart > cursor) append(parsed.plain.substring(cursor, runStart))
                withStyle(run.style.toSpanStyle()) {
                    append(parsed.plain.substring(runStart, runEnd))
                }
                cursor = runEnd
            }
            if (cursor < end) append(parsed.plain.substring(cursor, end))
        }
    }

    /** The same styling as Android spans, which is what the PDF lays out. */
    fun spannable(parsed: Parsed): SpannableString {
        val text = SpannableString(parsed.plain)
        for (run in parsed.runs) {
            val style = run.style
            if (style.bold) {
                text.setSpan(
                    StyleSpan(Typeface.BOLD), run.start, run.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
            if (style.italic) {
                text.setSpan(
                    StyleSpan(Typeface.ITALIC), run.start, run.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
            if (style.underline) {
                text.setSpan(
                    UnderlineSpan(), run.start, run.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
            style.color?.let {
                text.setSpan(
                    ForegroundColorSpan(it), run.start, run.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
            style.highlight?.let {
                text.setSpan(
                    BackgroundColorSpan(it), run.start, run.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
        }
        return text
    }

    // ------------------------------------------------------------------ edit

    /** Wraps the selection in [open]/[close], or unwraps it when it already is. */
    private fun toggle(raw: String, range: IntRange, open: String, close: String): Edit? {
        val start = range.first.coerceIn(0, raw.length)
        val end = range.last.coerceIn(-1, raw.length - 1)
        if (end < start) return null

        val selected = raw.substring(start, end + 1)
        if (selected.startsWith(open) && selected.endsWith(close) && selected.length >= open.length + close.length) {
            val inner = selected.substring(open.length, selected.length - close.length)
            return Edit(
                text = raw.substring(0, start) + inner + raw.substring(end + 1),
                selection = start until (start + inner.length),
            )
        }
        val wrapped = open + selected + close
        return Edit(
            text = raw.substring(0, start) + wrapped + raw.substring(end + 1),
            selection = (start + open.length) until (start + open.length + selected.length),
        )
    }

    fun bold(raw: String, range: IntRange): Edit? = toggle(raw, range, "{b}", "{/b}")

    fun italic(raw: String, range: IntRange): Edit? = toggle(raw, range, "{i}", "{/i}")

    fun underline(raw: String, range: IntRange): Edit? = toggle(raw, range, "{u}", "{/u}")

    fun textColour(raw: String, range: IntRange, argb: Int): Edit? =
        toggle(raw, range, "{c:${hex(argb)}}", "{/c}")

    fun highlight(raw: String, range: IntRange, argb: Int): Edit? =
        toggle(raw, range, "{h:${hex(argb)}}", "{/h}")

    /** Drops every tag that starts inside the selection: back to plain text. */
    fun strip(raw: String, range: IntRange): Edit? {
        val start = range.first.coerceIn(0, raw.length)
        val end = range.last.coerceIn(-1, raw.length - 1)
        if (end < start) return null

        val head = raw.substring(0, start)
        val selected = raw.substring(start, end + 1)
        val tail = raw.substring(end + 1)
        val cleaned = TAG.replace(selected, "")
        if (cleaned == selected) return null
        return Edit(
            text = head + cleaned + tail,
            selection = start until (start + cleaned.length),
        )
    }

    // ------------------------------------------------------------------ util

    fun hex(argb: Int): String = String.format("%06X", argb and 0xFFFFFF)

    private fun colour(hex: String?): Int? {
        if (hex.isNullOrBlank()) return null
        return runCatching {
            val value = hex.toLong(16)
            if (hex.length <= 6) (0xFF000000L or value).toInt() else value.toInt()
        }.getOrNull()
    }

    private fun Style.toSpanStyle(): SpanStyle = SpanStyle(
        fontWeight = if (bold) FontWeight.Bold else null,
        fontStyle = if (italic) FontStyle.Italic else null,
        textDecoration = if (underline) TextDecoration.Underline else null,
        color = color?.let { Color(it) } ?: Color.Unspecified,
        background = highlight?.let { Color(it) } ?: Color.Unspecified,
    )
}
