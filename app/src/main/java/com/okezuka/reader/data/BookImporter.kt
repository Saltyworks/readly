package com.okezuka.reader.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.File
import java.io.InputStream
import java.nio.charset.Charset
import java.util.zip.ZipFile

data class ParsedBook(
    val title: String,
    val author: String,
    val lang: String,
    val text: String,
    val chapters: List<Chapter>,
    val cover: ByteArray? = null,
)

object BookImporter {

    suspend fun importUri(ctx: Context, uri: Uri): Book = withContext(Dispatchers.IO) {
        val name = displayName(ctx, uri) ?: "Book"
        val mime = ctx.contentResolver.getType(uri) ?: ""
        val tmp = File(ctx.cacheDir, "import_" + System.nanoTime())
        ctx.contentResolver.openInputStream(uri)!!.use { input -> tmp.outputStream().use { input.copyTo(it) } }
        try { importFile(tmp, name, mime) } finally { tmp.delete() }
    }

    suspend fun importFile(file: File, name: String, mime: String = "", coverUrl: String? = null, knownLang: String = ""): Book =
        withContext(Dispatchers.IO) {
            val lower = name.lowercase()
            val format = when {
                lower.endsWith(".epub") || mime.contains("epub") || isZip(file) -> "EPUB"
                lower.endsWith(".pdf") || mime.contains("pdf") || isPdf(file) -> "PDF"
                else -> "TXT"
            }
            val parsed = when (format) {
                "EPUB" -> parseEpub(file)
                "PDF" -> parsePdf(file)
                else -> parseTxt(file.readBytes())
            }
            val baseTitle = name.substringBeforeLast('.').replace('_', ' ').trim()
            val text = parsed.text.ifBlank { throw IllegalStateException("No readable text found in this file. Scanned PDFs (images) can't be read.") }
            val lang = knownLang.ifBlank { parsed.lang.ifBlank { detectLang(text) } }
            val id = Repo.newId()
            Repo.bookTextFile(id).writeText(text)
            var coverPath: String? = null
            parsed.cover?.let { Repo.coverFile(id).writeBytes(it); coverPath = Repo.coverFile(id).absolutePath }
            val book = Book(
                id = id,
                title = parsed.title.ifBlank { baseTitle },
                author = parsed.author,
                format = format,
                lang = lang.substringBefore('-').lowercase(),
                coverPath = coverPath,
                coverUrl = if (coverPath == null) coverUrl else null,
                totalChars = text.length,
                chapters = parsed.chapters.ifEmpty { listOf(Chapter(parsed.title.ifBlank { baseTitle }, 0)) },
            )
            Repo.addBook(book)
            book
        }

    private fun isZip(f: File) = f.inputStream().use { val b = ByteArray(2); it.read(b) == 2 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte() }
    private fun isPdf(f: File) = f.inputStream().use { val b = ByteArray(4); it.read(b) == 4 && String(b) == "%PDF" }

    private suspend fun detectLang(text: String): String = runCatching {
        val sample = text.substring((text.length / 3).coerceAtMost(text.length), (text.length / 3 + 1500).coerceAtMost(text.length))
        val l = LanguageIdentification.getClient().identifyLanguage(sample.ifBlank { text.take(1500) }).await()
        if (l == "und") "" else l
    }.getOrDefault("")

    // ---------------- TXT ----------------
    private val chapterRegex = Regex("""^\s*((?i:chapter|chap\.|part|book|bölüm|kapitel|capítulo|chapitre|capitolo|глава)\s+(\d+|[IVXLC]+|(?i:one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|first|second|third|bir|iki|üç))\b.*|[IVXLC]{1,7}\.|\d{1,3}\.?)\s*$""")

    fun parseTxt(bytes: ByteArray): ParsedBook {
        val raw = decode(bytes).replace("\r\n", "\n").replace('\r', '\n')
        var body = raw
        // strip Project Gutenberg header/footer if present
        val start = Regex("""\*\*\* ?START OF (THE|THIS) PROJECT GUTENBERG[^\n]*\n""").find(body)
        if (start != null) body = body.substring(start.range.last + 1)
        val end = Regex("""\*\*\* ?END OF (THE|THIS) PROJECT GUTENBERG""").find(body)
        if (end != null) body = body.substring(0, end.range.first)
        val lines = body.lines()
        val blank = lines.count { it.isBlank() }
        val paragraphs = if (blank >= lines.size / 8) {
            // classic hard-wrapped text: blank lines separate paragraphs
            body.split(Regex("""\n\s*\n""")).map { it.replace(Regex("""\s*\n\s*"""), " ").trim() }.filter { it.isNotEmpty() }
        } else lines.map { it.trim() }.filter { it.isNotEmpty() } // one paragraph per line
        return assemble(paragraphs.map { p -> p to (p.length < 80 && chapterRegex.matches(p)) }, "", "", "")
    }

    private fun decode(b: ByteArray): String {
        val utf8 = Charsets.UTF_8.newDecoder()
        return try { utf8.decode(java.nio.ByteBuffer.wrap(b)).toString().removePrefix("\uFEFF") }
        catch (e: Exception) { String(b, Charset.forName("windows-1254")) }
    }

    /** paragraphs: (text, isHeading) */
    private fun assemble(paragraphs: List<Pair<String, Boolean>>, title: String, author: String, lang: String, cover: ByteArray? = null): ParsedBook {
        val sb = StringBuilder(); val chapters = ArrayList<Chapter>()
        for ((p, heading) in paragraphs) {
            if (sb.isNotEmpty()) sb.append('\n')
            if (heading) chapters.add(Chapter(p.take(80), sb.length))
            sb.append(p)
        }
        return ParsedBook(title, author, lang, sb.toString(), chapters, cover)
    }

    // ---------------- PDF ----------------
    private fun parsePdf(file: File): ParsedBook {
        PDDocument.load(file, com.tom_roush.pdfbox.io.MemoryUsageSetting.setupTempFileOnly()).use { doc ->
            val info = doc.documentInformation
            val stripper = PDFTextStripper()
            val paragraphs = ArrayList<Pair<String, Boolean>>()
            val chapters = ArrayList<Pair<String, Int>>()
            for (page in 1..doc.numberOfPages) {
                stripper.startPage = page; stripper.endPage = page
                val t = runCatching { stripper.getText(doc) }.getOrDefault("")
                paragraphs.addAll(reflow(t))
            }
            // outline (bookmarks) as chapter names are not mapped to offsets; use heading heuristic
            return assemble(paragraphs, info?.title.orEmpty(), info?.author.orEmpty(), "")
        }
    }

    /** Joins hard-wrapped PDF lines back into paragraphs. */
    private fun reflow(pageText: String): List<Pair<String, Boolean>> {
        val lines = pageText.lines().map { it.trimEnd() }
        val nonEmpty = lines.filter { it.isNotBlank() }
        if (nonEmpty.isEmpty()) return emptyList()
        val avg = nonEmpty.map { it.length }.sorted()[nonEmpty.size * 3 / 4].coerceAtLeast(20)
        val out = ArrayList<Pair<String, Boolean>>(); val cur = StringBuilder()
        fun flush() { val s = cur.toString().trim(); if (s.isNotEmpty() && !s.matches(Regex("""\d{1,4}"""))) out.add(s to (s.length < 60 && chapterRegex.matches(s))); cur.clear() }
        for (l in lines) {
            val line = l.trim()
            if (line.isEmpty()) { flush(); continue }
            if (cur.endsWith("-") && line.firstOrNull()?.isLowerCase() == true) { cur.setLength(cur.length - 1); cur.append(line) }
            else { if (cur.isNotEmpty()) cur.append(' '); cur.append(line) }
            val endsSentence = line.last() in ".!?:\"”’»)"
            if (endsSentence && line.length < avg * 0.75) flush()
            else if (line.length < 60 && chapterRegex.matches(line)) flush()
        }
        flush(); return out
    }

    // ---------------- EPUB ----------------
    private fun parseEpub(file: File): ParsedBook {
        ZipFile(file).use { zip ->
            fun read(path: String): String? = zip.getEntry(path)?.let { e -> zip.getInputStream(e).use { String(it.readBytes(), Charsets.UTF_8) } }
            fun readBytes(path: String): ByteArray? = zip.getEntry(path)?.let { e -> zip.getInputStream(e).use(InputStream::readBytes) }
            val container = read("META-INF/container.xml") ?: throw IllegalStateException("Invalid EPUB")
            val opfPath = Jsoup.parse(container, "", Parser.xmlParser()).selectFirst("rootfile")?.attr("full-path") ?: throw IllegalStateException("Invalid EPUB")
            val base = opfPath.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
            val opf = Jsoup.parse(read(opfPath) ?: "", "", Parser.xmlParser())
            val title = opf.select("metadata > *").firstOrNull { it.tagName().endsWith("title") }?.text().orEmpty()
            val author = opf.select("metadata > *").firstOrNull { it.tagName().endsWith("creator") }?.text().orEmpty()
            val lang = opf.select("metadata > *").firstOrNull { it.tagName().endsWith("language") }?.text().orEmpty()
            val manifest = opf.select("manifest > item").associate { it.attr("id") to it }
            fun resolve(href: String) = normalize(base + java.net.URLDecoder.decode(href.replace("+", "%2B"), "UTF-8"))

            // cover
            val coverId = opf.select("meta[name=cover]").attr("content")
            val coverItem = manifest[coverId] ?: manifest.values.firstOrNull { it.attr("properties").contains("cover-image") }
                ?: manifest.values.firstOrNull { it.attr("media-type").startsWith("image") && it.attr("href").contains("cover", true) }
            val cover = coverItem?.let { readBytes(resolve(it.attr("href"))) }

            val paragraphs = ArrayList<Pair<String, Boolean>>()
            var n = 0
            for (ref in opf.select("spine > itemref")) {
                val item = manifest[ref.attr("idref")] ?: continue
                val html = read(resolve(item.attr("href"))) ?: continue
                var doc = Jsoup.parse(html)
                if (doc.body().text().isBlank()) doc = Jsoup.parse(html, "", Parser.xmlParser()).let { x -> Jsoup.parse(x.selectFirst("body")?.outerHtml() ?: x.outerHtml()) }
                val body = doc.body()
                val blocks = blockTexts(body)
                if (blocks.sumOf { it.first.length } < 30) continue
                n++
                val heading = body.selectFirst("h1, h2, h3")?.text()?.trim().orEmpty()
                val chapterTitle = heading.ifBlank { doc.title().trim() }.ifBlank { "Chapter $n" }.take(80)
                if (blocks.firstOrNull()?.first == chapterTitle) {
                    paragraphs.add(chapterTitle to true); paragraphs.addAll(blocks.drop(1))
                } else {
                    paragraphs.add(chapterTitle to true); paragraphs.addAll(blocks)
                }
            }
            return assemble(paragraphs, title, author, lang, cover)
        }
    }

    private val blockTags = setOf("p", "h1", "h2", "h3", "h4", "h5", "h6", "li", "blockquote", "pre", "div", "section", "article", "dd", "dt", "td", "tr", "table", "ul", "ol", "header", "footer", "figure", "figcaption")

    private fun blockTexts(root: Element): List<Pair<String, Boolean>> {
        val out = ArrayList<Pair<String, Boolean>>()
        fun walk(e: Element) {
            val hasBlockChild = e.children().any { it.tagName() in blockTags }
            if (!hasBlockChild) {
                val t = e.text().trim()
                if (t.isNotEmpty()) out.add(t to false)
            } else {
                // text directly inside a container next to block children
                val own = e.ownText().trim()
                if (own.isNotEmpty()) out.add(own to false)
                e.children().forEach { walk(it) }
            }
        }
        root.children().forEach { walk(it) }
        if (out.isEmpty()) root.text().trim().takeIf { it.isNotEmpty() }?.let { out.add(it to false) }
        return out
    }

    private fun normalize(path: String): String {
        val parts = ArrayList<String>()
        path.split('/').forEach { when (it) { "", "." -> {}; ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1); else -> parts.add(it) } }
        return parts.joinToString("/")
    }

    private fun displayName(ctx: Context, uri: Uri): String? = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment
}
