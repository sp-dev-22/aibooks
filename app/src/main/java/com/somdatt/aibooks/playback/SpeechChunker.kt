package com.somdatt.aibooks.playback

import com.somdatt.aibooks.util.ChapterText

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

    fun paragraphs(text: String): List<Chunk> {
        // Legacy ```draw picture blocks (feature removed in v1.8.1.1) are
        // stripped first, so their shape code is never shown or read aloud.
        val clean = ChapterText.stripDrawBlocks(text)
        val result = mutableListOf<Chunk>()
        var index = 0
        paragraphsOfText(clean).forEach { piece ->
            if (piece.isNotBlank()) result += Chunk(index++, piece)
        }
        return result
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
