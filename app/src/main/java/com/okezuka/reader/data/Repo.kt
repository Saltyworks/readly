package com.okezuka.reader.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object Repo {
    private lateinit var dir: File
    private lateinit var prefs: SharedPreferences
    private lateinit var appContext: Context

    private val _books = MutableStateFlow<List<Book>>(emptyList())
    val books: StateFlow<List<Book>> = _books
    private val _cards = MutableStateFlow<List<Card>>(emptyList())
    val cards: StateFlow<List<Card>> = _cards
    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = _settings
    private val _reviewedToday = MutableStateFlow(0)
    val reviewedToday: StateFlow<Int> = _reviewedToday

    val context: Context get() = appContext

    fun refreshDay() {
        _reviewedToday.value = if (prefs.getString("reviewDay", "") == today()) prefs.getInt("reviewCount", 0) else 0
    }

    fun init(ctx: Context) {
        appContext = ctx.applicationContext
        dir = File(ctx.filesDir, "library").apply { mkdirs() }
        File(dir, "books").mkdirs(); File(dir, "covers").mkdirs()
        prefs = ctx.getSharedPreferences("okezuka", Context.MODE_PRIVATE)
        _books.value = readList(File(dir, "books.json")) { Book.fromJson(it) }
        _cards.value = readList(File(dir, "cards.json")) { Card.fromJson(it) }
        _settings.value = loadSettings()
        val today = today()
        _reviewedToday.value = if (prefs.getString("reviewDay", "") == today) prefs.getInt("reviewCount", 0) else 0
    }

    fun newId(): String = UUID.randomUUID().toString().take(12)
    fun bookTextFile(id: String) = File(dir, "books/$id.txt")
    fun coverFile(id: String) = File(dir, "covers/$id.img")
    fun readBookText(id: String): String = bookTextFile(id).takeIf { it.exists() }?.readText() ?: ""

    // ---------- books ----------
    @Synchronized fun addBook(book: Book) { _books.update { listOf(book) + it.filter { b -> b.id != book.id } }; saveBooks() }
    @Synchronized fun updateBook(id: String, f: (Book) -> Book) { _books.update { l -> l.map { if (it.id == id) f(it) else it } }; saveBooks() }
    @Synchronized fun deleteBook(id: String) {
        _books.update { l -> l.filter { it.id != id } }
        bookTextFile(id).delete(); coverFile(id).delete(); saveBooks()
    }
    fun book(id: String) = _books.value.firstOrNull { it.id == id }

    // ---------- cards ----------
    @Synchronized fun addCard(card: Card) {
        _cards.update { l ->
            val old = l.firstOrNull { it.word.equals(card.word, true) && it.srcLang == card.srcLang }
            val c = if (old != null) card.copy(id = old.id, box = old.box, known = old.known, nextReview = old.nextReview, createdAt = old.createdAt) else card
            l.filter { it !== old } + c
        }
        saveCards()
    }
    @Synchronized fun updateCard(id: String, f: (Card) -> Card) { _cards.update { l -> l.map { if (it.id == id) f(it) else it } }; saveCards() }
    @Synchronized fun deleteCard(id: String) { _cards.update { l -> l.filter { it.id != id } }; saveCards() }
    fun hasCard(word: String) = _cards.value.any { it.word.equals(word, true) }

    /** Leitner spaced repetition. */
    fun review(id: String, knewIt: Boolean) {
        val days = longArrayOf(0, 1, 2, 4, 8, 16)
        updateCard(id) { c ->
            val box = if (knewIt) (c.box + 1).coerceAtMost(5) else 0
            c.copy(box = box, known = box >= 3, nextReview = System.currentTimeMillis() + days[box] * 86_400_000L)
        }
        val t = today()
        val n = (if (prefs.getString("reviewDay", "") == t) prefs.getInt("reviewCount", 0) else 0) + 1
        prefs.edit().putString("reviewDay", t).putInt("reviewCount", n).apply()
        _reviewedToday.value = n
    }

    // ---------- settings ----------
    fun updateSettings(f: (Settings) -> Settings) {
        _settings.update(f)
        val s = _settings.value
        prefs.edit()
            .putBoolean("onboarded", s.onboarded).putString("bookLang", s.bookLang).putString("meaningLang", s.meaningLang)
            .putBoolean("preferOnDevice", s.preferOnDevice).putString("readerTheme", s.readerTheme.name)
            .putString("readerFont", s.readerFont.name).putFloat("textSize", s.textSize).putFloat("lineHeight", s.lineHeight)
            .putFloat("brightness", s.brightness).putInt("dailyGoal", s.dailyGoal)
            .putBoolean("highlightSaved", s.highlightSaved).putBoolean("autoSpeak", s.autoSpeak).apply()
    }

    private fun loadSettings(): Settings {
        val d = Settings()
        return Settings(
            onboarded = prefs.getBoolean("onboarded", false),
            bookLang = prefs.getString("bookLang", d.bookLang)!!,
            meaningLang = prefs.getString("meaningLang", defaultMeaningLang())!!,
            preferOnDevice = prefs.getBoolean("preferOnDevice", true),
            readerTheme = runCatching { ReaderTheme.valueOf(prefs.getString("readerTheme", d.readerTheme.name)!!) }.getOrDefault(d.readerTheme),
            readerFont = runCatching { ReaderFont.valueOf(prefs.getString("readerFont", d.readerFont.name)!!) }.getOrDefault(d.readerFont),
            textSize = prefs.getFloat("textSize", d.textSize),
            lineHeight = prefs.getFloat("lineHeight", d.lineHeight),
            brightness = prefs.getFloat("brightness", -1f),
            dailyGoal = prefs.getInt("dailyGoal", d.dailyGoal),
            highlightSaved = prefs.getBoolean("highlightSaved", true),
            autoSpeak = prefs.getBoolean("autoSpeak", false),
        )
    }

    private fun defaultMeaningLang(): String {
        val l = Locale.getDefault().language
        return if (l.isNullOrBlank() || l == "en") "tr" else l
    }

    // widget state
    var widgetIndex: Int
        get() = prefs.getInt("widgetIndex", 0)
        set(v) { prefs.edit().putInt("widgetIndex", v).apply() }

    private fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun saveBooks() { val a = JSONArray(); _books.value.forEach { a.put(it.toJson()) }; atomicWrite(File(dir, "books.json"), a.toString()) }
    private fun saveCards() { val a = JSONArray(); _cards.value.forEach { a.put(it.toJson()) }; atomicWrite(File(dir, "cards.json"), a.toString()) }

    private fun atomicWrite(f: File, s: String) {
        val tmp = File(f.parentFile, f.name + ".tmp"); tmp.writeText(s); tmp.renameTo(f)
    }

    private fun <T> readList(f: File, map: (org.json.JSONObject) -> T): List<T> = runCatching {
        if (!f.exists()) return emptyList()
        val a = JSONArray(f.readText()); (0 until a.length()).mapNotNull { runCatching { map(a.getJSONObject(it)) }.getOrNull() }
    }.getOrDefault(emptyList())

    /** Reads cards straight from disk (used by the widget process). */
    fun cardsFromDisk(ctx: Context): List<Card> {
        val f = File(File(ctx.filesDir, "library"), "cards.json")
        return readList(f) { Card.fromJson(it) }
    }
}
