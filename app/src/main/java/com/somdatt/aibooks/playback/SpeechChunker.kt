package com.somdatt.aibooks.playback

/**
 * Splits a chapter into paragraph-sized pieces for read-aloud.
 *
 * A piece is one paragraph, so the highlight covers a whole paragraph and the
 * engine is still never handed the entire chapter. Anything longer than
 * [MAX_CHARS] is broken further, because a text-to-speech engine refuses
 * input beyond a few thousand characters.
 */
object SpeechChunker {

    const val PARAGRAPHS_PER_PAGE = 3

    /** Lines shorter than this get joined with the next one. */
    private const val MERGE_UNDER_CHARS = 240

    /** Comfortably below TextToSpeech.getMaxSpeechInputLength(). */
    private const val MAX_CHARS = 3500

    data class Chunk(val index: Int, val text: String)

    /**
     * True when this chunk is a fenced ```draw block. Draw blocks are shown
     * as pictures in the reader and are never spoken aloud.
     */
    fun isDrawBlock(text: String): Boolean =
        text.trimStart().lowercase().startsWith("```draw")

    fun paragraphs(text: String): List<Chunk> {
        val result = mutableListOf<Chunk>()
        var index = 0
        splitDrawSegments(text).forEach { segment ->
            when (segment) {
                is Segment.Text -> paragraphsOfText(segment.text).forEach { piece ->
                    if (piece.isNotBlank()) result += Chunk(index++, piece)
                }
                // One draw block is one chunk, kept whole: its lines must
                // never be flattened or merged with the prose around it.
                is Segment.Draw -> result += Chunk(index++, segment.raw.trim())
            }
        }
        return result
    }

    private sealed interface Segment {
        data class Text(val text: String) : Segment
        data class Draw(val raw: String) : Segment
    }

    private val DRAW_FENCE = Regex("^```\\s*draw\\b.*", RegexOption.IGNORE_CASE)
    private val CLOSE_FENCE = Regex("^```\\s*$")

    /**
     * Cuts the chapter into prose stretches and fenced draw blocks. A fence
     * line starts a draw block; the next fence line ends it. An unterminated
     * block runs to the end of the chapter rather than being lost.
     */
    private fun splitDrawSegments(text: String): List<Segment> {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val segments = mutableListOf<Segment>()
        val prose = StringBuilder()
        val lines = normalized.lines()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (DRAW_FENCE.matches(line.trim())) {
                if (prose.isNotBlank()) {
                    segments += Segment.Text(prose.toString())
                    prose.setLength(0)
                }
                val block = StringBuilder(line).append('\n')
                i++
                while (i < lines.size && !CLOSE_FENCE.matches(lines[i].trim())) {
                    block.append(lines[i]).append('\n')
                    i++
                }
                if (i < lines.size) block.append(lines[i]).append('\n') // closing fence
                segments += Segment.Draw(block.toString())
            } else {
                prose.append(line).append('\n')
            }
            i++
        }
        if (prose.isNotBlank()) segments += Segment.Text(prose.toString())
        return segments
    }

    private fun paragraphsOfText(text: String): List<String> {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (normalized.isEmpty()) return emptyList()

        val blankSplit = normalized.split(Regex("\n[ \t]*\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val blocks = if (blankSplit.size > 1) {
            // Real paragraph breaks: flatten any hard wrapping inside each one.
            blankSplit.map { it.replace(Regex("[ \t]*\n[ \t]*"), " ").trim() }
        } else {
            // Only single newlines: join short lines back into paragraphs.
            mergeShortLines(normalized.split('\n').map { it.trim() }.filter { it.isNotEmpty() })
        }

        val result = mutableListOf<String>()
        blocks.forEach { block ->
            splitLong(block).forEach { piece ->
                if (piece.isNotBlank()) result += piece
            }
        }
        return result
    }

    fun pageCount(chunkCount: Int): Int =
        if (chunkCount <= 0) 1 else (chunkCount + PARAGRAPHS_PER_PAGE - 1) / PARAGRAPHS_PER_PAGE

    fun pageOf(chunkIndex: Int): Int = chunkIndex / PARAGRAPHS_PER_PAGE

    fun onPage(chunks: List<Chunk>, page: Int): List<Chunk> =
        chunks.filter { pageOf(it.index) == page }

    private fun mergeShortLines(lines: List<String>): List<String> {
        val out = mutableListOf<String>()
        val buffer = StringBuilder()
        lines.forEach { line ->
            when {
                buffer.isEmpty() -> buffer.append(line)
                buffer.length < MERGE_UNDER_CHARS -> buffer.append(' ').append(line)
                else -> {
                    out += buffer.toString()
                    buffer.setLength(0)
                    buffer.append(line)
                }
            }
        }
        if (buffer.isNotEmpty()) out += buffer.toString()
        return out
    }

    private fun splitLong(block: String): List<String> {
        if (block.length <= MAX_CHARS) return listOf(block)

        val out = mutableListOf<String>()
        val buffer = StringBuilder()
        block.split(Regex("(?<=[.!?।])\\s+")).forEach { sentence ->
            when {
                sentence.length > MAX_CHARS -> {
                    if (buffer.isNotEmpty()) {
                        out += buffer.toString().trim()
                        buffer.setLength(0)
                    }
                    sentence.chunked(MAX_CHARS).forEach { out += it.trim() }
                }

                buffer.length + sentence.length + 1 > MAX_CHARS -> {
                    out += buffer.toString().trim()
                    buffer.setLength(0)
                    buffer.append(sentence)
                }

                else -> {
                    if (buffer.isNotEmpty()) buffer.append(' ')
                    buffer.append(sentence)
                }
            }
        }
        if (buffer.isNotEmpty()) out += buffer.toString().trim()
        return out.filter { it.isNotBlank() }
    }
}
