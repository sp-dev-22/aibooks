package com.somdatt.aibooks.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.somdatt.aibooks.data.repo.BookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import java.util.zip.ZipInputStream

/**
 * Imports a book file picked through the system file picker.
 *
 * Supported formats (feature 1):
 * - **TXT** — read as plain UTF-8 text.
 * - **EPUB** — a zip: `META-INF/container.xml` points at the OPF, whose
 *   spine lists the XHTML documents in reading order; tags are stripped
 *   to plain text.
 * - **PDF** — best-effort only. Android's `PdfRenderer` can draw pages but
 *   cannot extract text, and the app ships no PDF library, so the content
 *   streams are parsed directly for `Tj` / `TJ` text operators (FlateDecode
 *   streams are inflated first). Scanned/image PDFs and PDFs with custom
 *   font encodings will come out empty or garbled — that is a known
 *   limitation, not a crash: a file with no readable text fails cleanly.
 *
 * The extracted text is handed to [BookRepository.importBook], which splits
 * it into chapters. A bad or unsupported file never crashes the app: it
 * comes back as [Result.failure] with a human-readable message.
 */
object BookImporter {

    suspend fun importFile(context: Context, uri: Uri, repo: BookRepository): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileName = displayName(context, uri) ?: "Imported Book"
                val extension = fileName.substringAfterLast('.', "").lowercase()
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not open the file.")

                val text = when (extension) {
                    "txt" -> bytes.toString(Charsets.UTF_8)
                    "epub" -> extractEpub(bytes)
                    "pdf" -> extractPdf(bytes)
                    "" -> bytes.toString(Charsets.UTF_8)
                    else -> error(
                        "Unsupported file type: .$extension — " +
                            "only .epub, .pdf and .txt are supported.",
                    )
                }.trim()
                if (text.isEmpty()) error("No readable text found in this file.")

                val title = fileName.substringBeforeLast('.', fileName).ifBlank { "Imported Book" }
                repo.importBook(title, text, detectLanguage(text))
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { failure ->
                    if (failure is kotlinx.coroutines.CancellationException) throw failure
                    Result.failure(
                        IllegalStateException(failure.message ?: "Could not import this file."),
                    )
                },
            )
        }

    // ------------------------------------------------------------------ names

    private fun displayName(context: Context, uri: Uri): String? =
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index) else null
                } else {
                    null
                }
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

    /** Hindi when the text is mostly Devanagari, English otherwise. */
    private fun detectLanguage(text: String): String {
        val sample = text.take(2000)
        val devanagari = sample.count { it in '\u0900'..'\u097F' }
        val letters = sample.count { it.isLetter() }
        return if (letters > 0 && devanagari * 2 > letters) "Hindi" else "English"
    }

    // ------------------------------------------------------------------ EPUB

    private fun extractEpub(bytes: ByteArray): String {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(bytes.inputStream()).use { zip ->
            var entry = zip.nextEntry
            var total = 0L
            while (entry != null) {
                if (!entry.isDirectory) {
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var read: Int
                    while (zip.read(buffer).also { read = it } != -1) {
                        total += read
                        if (total > MAX_EPUB_BYTES) error("This EPUB is too large to import.")
                        out.write(buffer, 0, read)
                    }
                    entries[entry.name] = out.toByteArray()
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        if (entries.isEmpty()) error("This EPUB has no readable content.")

        val container = entries["META-INF/container.xml"]?.toString(Charsets.UTF_8)
            ?: error("This EPUB has no container.xml.")
        val opfPath = Regex("""full-path="([^"]+)"""").find(container)?.groupValues?.get(1)
            ?: error("This EPUB does not say where its book file is.")
        val opfDir = opfPath.substringBeforeLast('/', "")
        val opf = entries[opfPath]?.toString(Charsets.UTF_8)
            ?: error("This EPUB's book file ($opfPath) is missing.")

        // Manifest: id -> (href, media-type). Attribute order varies, so each
        // <item ...> tag is parsed on its own instead of one big regex.
        val manifest = mutableMapOf<String, Pair<String, String>>()
        for (tag in Regex("""<item\b[^>]*/?>""").findAll(opf)) {
            val raw = tag.value
            val id = Regex("""\bid="([^"]+)"""").find(raw)?.groupValues?.get(1) ?: continue
            val href = Regex("""\bhref="([^"]+)"""").find(raw)?.groupValues?.get(1) ?: continue
            val type = Regex("""\bmedia-type="([^"]+)"""").find(raw)?.groupValues?.get(1) ?: ""
            manifest[id] = href to type
        }
        val spineIds = Regex("""<itemref\b[^>]*\bidref="([^"]+)"""")
            .findAll(opf).map { it.groupValues[1] }.toList()
        if (spineIds.isEmpty()) error("This EPUB has no chapters in its spine.")

        val text = StringBuilder()
        for (id in spineIds) {
            val (href, type) = manifest[id] ?: continue
            val isDocument = type == "application/xhtml+xml" ||
                href.endsWith(".xhtml", ignoreCase = true) ||
                href.endsWith(".html", ignoreCase = true) ||
                href.endsWith(".htm", ignoreCase = true)
            if (!isDocument) continue
            val path = resolveRelative(opfDir, href.substringBefore('#'))
            val doc = entries[path]?.toString(Charsets.UTF_8) ?: continue
            text.append(htmlToText(doc)).append("\n\n")
        }
        return text.toString()
    }

    private fun resolveRelative(dir: String, href: String): String {
        if (dir.isEmpty()) return href
        val parts = (dir.split('/') + href.split('/')).toMutableList()
        val resolved = mutableListOf<String>()
        for (part in parts) {
            when (part) {
                "", "." -> Unit
                ".." -> if (resolved.isNotEmpty()) resolved.removeAt(resolved.lastIndex)
                else -> resolved += part
            }
        }
        return resolved.joinToString("/")
    }

    /** Strips tags and decodes entities from one XHTML document. */
    private fun htmlToText(html: String): String {
        var text = html
        text = Regex("""<script[\s\S]*?</script>""", RegexOption.IGNORE_CASE).replace(text, " ")
        text = Regex("""<style[\s\S]*?</style>""", RegexOption.IGNORE_CASE).replace(text, " ")
        text = Regex("""</?(p|h[1-6]|div|li|tr|br|hr)[^>]*>""", RegexOption.IGNORE_CASE)
            .replace(text, "\n")
        text = Regex("""<[^>]+>""").replace(text, "")
        text = text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace(Regex("&#x([0-9a-fA-F]+);")) {
                it.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: ""
            }
            .replace(Regex("&#(\\d+);")) {
                it.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: ""
            }
        return text.lines().joinToString("\n") { it.trim() }
            .replace(Regex("\n{3,}"), "\n\n").trim()
    }

    // ------------------------------------------------------------------- PDF

    /**
     * Best-effort text extraction from PDF content streams. Finds every
     * `stream`/`endstream` block, inflates it when it is FlateDecode, then
     * reads the literal strings shown by `Tj` and `TJ` operators. Text is
     * grouped per `BT`/`ET` block (one line-ish run per block) and blocks
     * are joined with blank lines.
     */
    private fun extractPdf(bytes: ByteArray): String {
        val raw = bytes.toString(Charsets.ISO_8859_1)
        val streams = mutableListOf<String>()
        var searchFrom = 0
        while (true) {
            val start = raw.indexOf("stream", searchFrom).takeIf { it >= 0 } ?: break
            var dataStart = start + "stream".length
            if (raw.getOrNull(dataStart) == '\r') dataStart++
            if (raw.getOrNull(dataStart) == '\n') dataStart++
            val end = raw.indexOf("endstream", dataStart).takeIf { it >= 0 } ?: break
            var dataEnd = end
            if (raw.getOrNull(dataEnd - 1) == '\n') dataEnd--
            if (raw.getOrNull(dataEnd - 1) == '\r') dataEnd--
            val chunk = raw.substring(dataStart, dataEnd)
            streams += inflateOrRaw(chunk)
            searchFrom = end + "endstream".length
        }

        val text = StringBuilder()
        for (stream in streams) {
            for (block in stream.split(Regex("""\bBT\b"""))) {
                val etMatch = Regex("""\bET\b""").find(block)
                val body = if (etMatch != null) block.substring(0, etMatch.range.first) else block
                val shown = extractShownStrings(body)
                if (shown.isNotEmpty()) text.append(shown.joinToString(" ")).append('\n')
            }
        }
        return text.toString().replace(Regex("[ \t]+"), " ")
            .replace(Regex("\n{3,}"), "\n\n").trim()
    }

    /** Inflates a FlateDecode stream; returns the input unchanged if it is not one. */
    private fun inflateOrRaw(chunk: String): String {
        val input = chunk.toByteArray(Charsets.ISO_8859_1)
        for (nowrap in listOf(false, true)) {
            val result = runCatching {
                val inflater = Inflater(nowrap)
                inflater.setInput(input)
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (!inflater.finished()) {
                    val count = inflater.inflate(buffer)
                    if (count == 0) break
                    out.write(buffer, 0, count)
                }
                inflater.end()
                out.toString(Charsets.ISO_8859_1.name())
            }.getOrNull()
            if (result != null && result.isNotBlank()) return result
        }
        return chunk
    }

    /** All literal / hex strings that a `Tj` or `TJ` operator shows, decoded. */
    private fun extractShownStrings(block: String): List<String> {
        val shown = mutableListOf<String>()
        val tj = Regex("""\((?:[^()\\]|\\.)*\)\s*Tj""")
        val tjArray = Regex("""\[(?:[^\[\]\\]|\\.)*\]\s*TJ""")
        for (match in tj.findAll(block)) {
            decodePdfString(match.value.substringBeforeLast(')').removePrefix("("))
                .takeIf { it.isNotBlank() }?.let { shown += it }
        }
        for (match in tjArray.findAll(block)) {
            val inner = match.value.substringBeforeLast(']').removePrefix("[")
            for (part in Regex("""\((?:[^()\\]|\\.)*\)""").findAll(inner)) {
                decodePdfString(part.value.removeSurrounding("(", ")"))
                    .takeIf { it.isNotBlank() }?.let { shown += it }
            }
            for (part in Regex("""<([0-9a-fA-F\s]+)>""").findAll(inner)) {
                decodeHexString(part.groupValues[1])
                    .takeIf { it.isNotBlank() }?.let { shown += it }
            }
        }
        return shown
    }

    /** Decodes a PDF literal string: \( \) \\ \n \r \t and octal escapes. */
    private fun decodePdfString(raw: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c != '\\' || i + 1 >= raw.length) {
                out.append(c)
                i++
                continue
            }
            when (val next = raw[i + 1]) {
                'n' -> { out.append('\n'); i += 2 }
                'r' -> { out.append('\r'); i += 2 }
                't' -> { out.append('\t'); i += 2 }
                'b' -> { out.append('\b'); i += 2 }
                'f' -> { out.append('\u000C'); i += 2 }
                '(', ')', '\\' -> { out.append(next); i += 2 }
                in '0'..'7' -> {
                    var end = i + 1
                    while (end < raw.length && end < i + 4 && raw[end] in '0'..'7') end++
                    out.append(raw.substring(i + 1, end).toIntOrNull(8)?.toChar() ?: '?')
                    i = end
                }
                '\r' -> { i += if (raw.getOrNull(i + 2) == '\n') 3 else 2 }
                '\n' -> { i += 2 }
                else -> { out.append(next); i += 2 }
            }
        }
        return out.toString()
    }

    private fun decodeHexString(raw: String): String {
        val hex = raw.filterNot { it.isWhitespace() }
        val out = StringBuilder()
        var i = 0
        while (i + 1 < hex.length) {
            hex.substring(i, i + 2).toIntOrNull(16)?.toChar()?.let { out.append(it) }
            i += 2
        }
        return out.toString()
    }

    /** Largest EPUB (uncompressed total) accepted, to bound memory use. */
    private const val MAX_EPUB_BYTES = 50L * 1024 * 1024
}
