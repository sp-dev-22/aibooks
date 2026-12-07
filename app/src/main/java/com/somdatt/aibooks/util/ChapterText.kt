package com.somdatt.aibooks.util

/**
 * Works out a chapter's title and body from a freshly generated reply.
 *
 * Models like to open with a heading, and sometimes echo the book title on
 * the line before it. Both would otherwise be repeated in the reader, so the
 * heading is lifted out of the body.
 */
object ChapterText {

    /**
     * Removes legacy ```draw picture blocks from chapter text. The draw
     * picture feature was removed in v1.8.1.1 (it did not work reliably),
     * so any block an older chapter still contains is hidden from the
     * reader, read-aloud and PDF instead of showing raw shape code.
     */
    fun stripDrawBlocks(text: String): String {
        if (!text.contains("```draw")) return text
        val out = StringBuilder()
        var inDraw = false
        for (line in text.replace("\r\n", "\n").replace('\r', '\n').lines()) {
            val trimmed = line.trim()
            when {
                !inDraw && trimmed.startsWith("```draw") -> inDraw = true
                inDraw && trimmed == "```" -> inDraw = false
                !inDraw -> out.append(line).append('\n')
            }
        }
        return out.toString().trim()
    }

    private val HEADING_START = Regex(
        "^(अध्याय|खंड|भाग|chapter|part|section)\\b.*",
        RegexOption.IGNORE_CASE,
    )
    private val NUMBERED = Regex("^\\d+[.)]\\s+.*")

    fun titleAndBody(text: String): Pair<String, String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return "Chapter" to ""

        val lines = trimmed.lines()
        val firstIndex = lines.indexOfFirst { it.isNotBlank() }
        if (firstIndex < 0) return "Chapter" to trimmed

        val first = lines[firstIndex].trim()
        val secondIndex = lines.withIndex()
            .drop(firstIndex + 1)
            .firstOrNull { it.value.isNotBlank() }
            ?.index
        val second = secondIndex?.let { lines[it].trim() }

        val headingIndex = when {
            looksLikeHeading(first) -> firstIndex
            second != null && looksLikeHeading(second) -> secondIndex!!
            isShortHeading(first) -> firstIndex
            else -> -1
        }

        if (headingIndex < 0) return "Chapter" to trimmed

        val title = lines[headingIndex].trim()
        val body = lines.drop(headingIndex + 1).joinToString("\n").trim()
        return title to body.ifBlank { trimmed }
    }

    private fun looksLikeHeading(line: String): Boolean =
        HEADING_START.matches(line) || NUMBERED.matches(line)

    private fun isShortHeading(line: String): Boolean {
        val words = line.split(Regex("\\s+")).size
        val endsLikeProse = line.lastOrNull() in listOf('.', '!', '?', '।', ',', ';', ':')
        return line.length <= 60 && words <= 8 && !endsLikeProse
    }
}
