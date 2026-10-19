package com.somdatt.aibooks.playback

/**
 * Splits a chapter into small word-bounded pieces for read-aloud.
 *
 * Only one piece is ever handed to the text-to-speech engine at a time, so
 * the engine never has to hold a whole chapter, and the piece currently
 * being spoken can be highlighted. Pieces are grouped into pages, which is
 * what the reader shows and what advances automatically while reading aloud.
 */
object SpeechChunker {

    const val WORDS_PER_CHUNK = 18
    const val CHUNKS_PER_PAGE = 8

    data class Chunk(
        val index: Int,
        val start: Int,
        val end: Int,
        val text: String,
    )

    fun chunks(text: String, wordsPerChunk: Int = WORDS_PER_CHUNK): List<Chunk> {
        val result = mutableListOf<Chunk>()
        val length = text.length
        var cursor = 0
        var index = 0

        while (cursor < length) {
            while (cursor < length && text[cursor].isWhitespace()) cursor++
            if (cursor >= length) break

            val start = cursor
            var words = 0
            while (cursor < length && words < wordsPerChunk) {
                while (cursor < length && !text[cursor].isWhitespace()) cursor++
                words++
                while (cursor < length && text[cursor].isWhitespace()) cursor++
            }
            val end = cursor
            val piece = text.substring(start, end).trim()
            if (piece.isNotEmpty()) {
                result += Chunk(index = index, start = start, end = end, text = piece)
                index++
            }
        }
        return result
    }

    fun pageCount(chunkCount: Int): Int =
        if (chunkCount <= 0) 1 else (chunkCount + CHUNKS_PER_PAGE - 1) / CHUNKS_PER_PAGE

    fun pageOf(chunkIndex: Int): Int = chunkIndex / CHUNKS_PER_PAGE

    fun onPage(chunks: List<Chunk>, page: Int): List<Chunk> =
        chunks.filter { pageOf(it.index) == page }
}
