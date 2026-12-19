package com.okezuka.reader.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Free public-domain book store backed by Project Gutenberg (via the Gutendex API). */
data class StoreBook(
    val id: Int,
    val title: String,
    val author: String,
    val languages: List<String>,
    val cover: String?,
    val epub: String?,
    val txt: String?,
    val downloads: Int,
    val subjects: List<String>,
)

data class StorePage(val books: List<StoreBook>, val next: String?)

object StoreApi {
    private const val BASE = "https://gutendex.com/books/"

    suspend fun search(query: String, lang: String, topic: String = "", pageUrl: String? = null): StorePage = withContext(Dispatchers.IO) {
        val url = pageUrl ?: buildString {
            append(BASE).append("?languages=").append(lang)
            if (query.isNotBlank()) append("&search=").append(URLEncoder.encode(query, "UTF-8"))
            if (topic.isNotBlank()) append("&topic=").append(URLEncoder.encode(topic, "UTF-8"))
        }
        val o = JSONObject(String(get(url)))
        val arr = o.getJSONArray("results")
        val list = (0 until arr.length()).map { i ->
            val b = arr.getJSONObject(i)
            val formats = b.getJSONObject("formats")
            val keys = formats.keys().asSequence().toList()
            val authors = b.optJSONArray("authors")
            val author = if (authors != null && authors.length() > 0) prettyName(authors.getJSONObject(0).optString("name")) else ""
            StoreBook(
                id = b.getInt("id"),
                title = b.optString("title"),
                author = author,
                languages = b.optJSONArray("languages")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
                cover = formats.optString("image/jpeg").ifBlank { null },
                epub = formats.optString("application/epub+zip").ifBlank { null },
                txt = keys.firstOrNull { it.startsWith("text/plain") && !formats.getString(it).endsWith(".zip") }?.let { formats.getString(it) },
                downloads = b.optInt("download_count"),
                subjects = b.optJSONArray("subjects")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            )
        }
        StorePage(list, o.optString("next").takeIf { it.isNotBlank() && it != "null" })
    }

    suspend fun download(book: StoreBook, lang: String): Book = withContext(Dispatchers.IO) {
        val (url, ext) = when {
            book.epub != null -> book.epub to ".epub"
            book.txt != null -> book.txt to ".txt"
            else -> throw IllegalStateException("This book has no downloadable text.")
        }
        val tmp = File(Repo.context.cacheDir, "store_${book.id}$ext")
        tmp.writeBytes(get(url))
        try {
            var b = BookImporter.importFile(tmp, book.title + ext, coverUrl = book.cover, knownLang = book.languages.firstOrNull() ?: lang)
            if (b.author.isBlank() && book.author.isNotBlank()) { Repo.updateBook(b.id) { it.copy(author = book.author) }; b = b.copy(author = book.author) }
            b
        } finally { tmp.delete() }
    }

    private fun prettyName(n: String): String {
        val p = n.split(", ")
        return if (p.size == 2) "${p[1]} ${p[0]}" else n
    }

    fun get(url: String, redirects: Int = 6): ByteArray {
        var u = url
        repeat(redirects) {
            val c = URL(u).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15000; c.readTimeout = 60000
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Readly/1.0")
            val code = c.responseCode
            if (code in 300..399) {
                u = URL(URL(u), c.getHeaderField("Location")).toString(); c.disconnect(); return@repeat
            }
            if (code != 200) throw IllegalStateException("Network error $code")
            return c.inputStream.use { it.readBytes() }
        }
        throw IllegalStateException("Too many redirects")
    }
}
