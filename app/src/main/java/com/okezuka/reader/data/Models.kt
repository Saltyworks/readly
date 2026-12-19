package com.okezuka.reader.data

import org.json.JSONArray
import org.json.JSONObject

data class Chapter(val title: String, val start: Int)

data class Book(
    val id: String,
    val title: String,
    val author: String,
    val format: String,            // PDF, EPUB, TXT
    val lang: String,              // book language code, "" = unknown
    val coverPath: String? = null, // local file
    val coverUrl: String? = null,  // remote (store)
    val totalChars: Int = 0,
    val position: Int = 0,         // char offset the reader is at
    val page: Int = 0,
    val pageCount: Int = 0,
    val addedAt: Long = System.currentTimeMillis(),
    val lastOpened: Long = 0,
    val finished: Boolean = false,
    val chapters: List<Chapter> = emptyList(),
) {
    val progress: Float get() = if (totalChars <= 0) 0f else (position.toFloat() / totalChars).coerceIn(0f, 1f)

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("title", title); put("author", author); put("format", format)
        put("lang", lang); put("coverPath", coverPath ?: ""); put("coverUrl", coverUrl ?: "")
        put("totalChars", totalChars); put("position", position); put("page", page); put("pageCount", pageCount); put("addedAt", addedAt)
        put("lastOpened", lastOpened); put("finished", finished)
        put("chapters", JSONArray().apply {
            chapters.forEach { put(JSONObject().put("t", it.title).put("s", it.start)) }
        })
    }

    companion object {
        fun fromJson(o: JSONObject): Book {
            val ch = o.optJSONArray("chapters") ?: JSONArray()
            return Book(
                id = o.getString("id"), title = o.optString("title"), author = o.optString("author"),
                format = o.optString("format"), lang = o.optString("lang"),
                coverPath = o.optString("coverPath").ifBlank { null },
                coverUrl = o.optString("coverUrl").ifBlank { null },
                totalChars = o.optInt("totalChars"), position = o.optInt("position"), page = o.optInt("page"), pageCount = o.optInt("pageCount"),
                addedAt = o.optLong("addedAt"), lastOpened = o.optLong("lastOpened"),
                finished = o.optBoolean("finished"),
                chapters = (0 until ch.length()).map { val c = ch.getJSONObject(it); Chapter(c.optString("t"), c.optInt("s")) },
            )
        }
    }
}

data class Card(
    val id: String,
    val word: String,
    val meaning: String,
    val pos: String = "",
    val sentence: String = "",
    val sentenceTranslation: String = "",
    val srcLang: String = "",
    val tgtLang: String = "",
    val bookTitle: String = "",
    val box: Int = 0,               // Leitner box 0..5
    val known: Boolean = false,
    val nextReview: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("word", word); put("meaning", meaning); put("pos", pos)
        put("sentence", sentence); put("sentenceTranslation", sentenceTranslation)
        put("srcLang", srcLang); put("tgtLang", tgtLang); put("bookTitle", bookTitle)
        put("box", box); put("known", known); put("nextReview", nextReview); put("createdAt", createdAt)
    }

    companion object {
        fun fromJson(o: JSONObject) = Card(
            id = o.getString("id"), word = o.optString("word"), meaning = o.optString("meaning"),
            pos = o.optString("pos"), sentence = o.optString("sentence"),
            sentenceTranslation = o.optString("sentenceTranslation"),
            srcLang = o.optString("srcLang"), tgtLang = o.optString("tgtLang"),
            bookTitle = o.optString("bookTitle"), box = o.optInt("box"), known = o.optBoolean("known"),
            nextReview = o.optLong("nextReview"), createdAt = o.optLong("createdAt"),
        )
    }
}

enum class ReaderTheme(val label: String) { PAPER("Paper"), FOG("Fog"), LEAF("Leaf"), NIGHT("Night"), BLACK("Black") }
enum class ReaderFont(val label: String) { CLASSIC("Classic"), MODERN("Modern"), MONO("Mono") }

data class Settings(
    val onboarded: Boolean = false,
    val bookLang: String = "en",       // language you are learning / reading
    val meaningLang: String = "tr",    // language meanings are shown in
    val preferOnDevice: Boolean = true,
    val readerTheme: ReaderTheme = ReaderTheme.NIGHT,
    val readerFont: ReaderFont = ReaderFont.CLASSIC,
    val textSize: Float = 19f,
    val lineHeight: Float = 1.55f,
    val brightness: Float = -1f,       // -1 = system
    val dailyGoal: Int = 10,
    val highlightSaved: Boolean = true,
    val autoSpeak: Boolean = false,
)
