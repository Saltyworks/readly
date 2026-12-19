package com.okezuka.reader.translate

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

enum class Engine(val label: String) { ON_DEVICE("On-device"), GOOGLE("Google Translate") }

data class Definition(val pos: String, val gloss: String, val example: String = "")

data class Lookup(
    val word: String,
    val meaning: String,              // best meaning for this sentence
    val pos: String,
    val alternatives: List<String>,
    val definitions: List<Definition>,
    val sentence: String,
    val sentenceTranslation: String,
    val srcLang: String,
    val engine: Engine,
)

/**
 * Translation without paid APIs:
 *  1. On-device: Google ML Kit offline models already on the phone (used when present).
 *  2. Online: the free Google Translate web endpoint (no API key, no billing).
 */
object TranslationService {
    private val modelManager by lazy { RemoteModelManager.getInstance() }
    private val translators = HashMap<String, Translator>()
    private val cache = object : LinkedHashMap<String, Lookup>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Lookup>?) = size > 200
    }

    // ---------------- offline models ----------------
    suspend fun downloadedModels(): Set<String> = runCatching {
        modelManager.getDownloadedModels(TranslateRemoteModel::class.java).await().map { it.language }.toSet()
    }.getOrDefault(emptySet())

    suspend fun downloadModel(googleCode: String, wifiOnly: Boolean) {
        val code = Languages.toMlKit(googleCode) ?: throw IllegalArgumentException("No offline pack for this language")
        val cond = DownloadConditions.Builder().apply { if (wifiOnly) requireWifi() }.build()
        modelManager.download(TranslateRemoteModel.Builder(code).build(), cond).await()
    }

    suspend fun deleteModel(googleCode: String) {
        val code = Languages.toMlKit(googleCode) ?: return
        if (code == TranslateLanguage.ENGLISH) return
        modelManager.deleteDownloadedModel(TranslateRemoteModel.Builder(code).build()).await()
    }

    /** True when both languages have offline packs on this phone. */
    suspend fun onDeviceReady(src: String, tgt: String): Boolean {
        val s = Languages.toMlKit(src) ?: return false
        val t = Languages.toMlKit(tgt) ?: return false
        if (s == t) return false
        val have = downloadedModels() + TranslateLanguage.ENGLISH
        return s in have && t in have
    }

    suspend fun detect(text: String): String = runCatching {
        val l = LanguageIdentification.getClient().identifyLanguage(text).await()
        if (l == "und") "" else Languages.toGoogle(l)
    }.getOrDefault("")

    // ---------------- public API ----------------
    suspend fun lookup(word: String, sentence: String, srcIn: String, tgt: String, preferOnDevice: Boolean): Lookup {
        val key = "$srcIn|$tgt|${word.lowercase()}|$sentence|$preferOnDevice"
        synchronized(cache) { cache[key] }?.let { return it }
        var src = srcIn
        if (src.isBlank()) src = detect(sentence.ifBlank { word })
        val result = if (preferOnDevice && src.isNotBlank() && onDeviceReady(src, tgt)) {
            runCatching { onDeviceLookup(word, sentence, src, tgt) }.getOrElse { googleLookup(word, sentence, src, tgt) }
        } else {
            try { googleLookup(word, sentence, src, tgt) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                if (src.isNotBlank() && onDeviceReady(src, tgt)) onDeviceLookup(word, sentence, src, tgt)
                else throw IllegalStateException("Couldn't reach Google Translate (${e.message ?: e.javaClass.simpleName}). You can still add the word to Cards, or download offline packs for ${Languages.name(src)} and ${Languages.name(tgt)} in Settings to translate without internet.")
            }
        }
        synchronized(cache) { cache[key] = result }
        return result
    }

    suspend fun translate(text: String, srcIn: String, tgt: String, preferOnDevice: Boolean): Pair<String, Engine> {
        var src = srcIn
        if (src.isBlank()) src = detect(text)
        if (preferOnDevice && src.isNotBlank() && onDeviceReady(src, tgt))
            runCatching { return onDevice(text, src, tgt) to Engine.ON_DEVICE }
        return try {
            val o = google(text, src, tgt, dict = false)
            joinSentences(o) to Engine.GOOGLE
        } catch (e: Exception) {
            if (src.isNotBlank() && onDeviceReady(src, tgt)) onDevice(text, src, tgt) to Engine.ON_DEVICE else throw e
        }
    }

    // ---------------- on-device ----------------
    private suspend fun onDevice(text: String, src: String, tgt: String): String {
        val s = Languages.toMlKit(src)!!; val t = Languages.toMlKit(tgt)!!
        val tr = synchronized(translators) {
            translators.getOrPut("$s>$t") { Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(s).setTargetLanguage(t).build()) }
        }
        return tr.translate(text).await()
    }

    private suspend fun onDeviceLookup(word: String, sentence: String, src: String, tgt: String): Lookup {
        val w = onDevice(word, src, tgt)
        val st = if (sentence.isNotBlank()) onDevice(sentence, src, tgt) else ""
        return Lookup(word, w, "", emptyList(), emptyList(), sentence, st, src, Engine.ON_DEVICE)
    }

    // ---------------- free Google Translate ----------------
    private suspend fun google(text: String, src: String, tgt: String, dict: Boolean): JSONObject =
        try { gtx(text, src, tgt, dict) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            // second free endpoint (the one used by Google's Chrome dictionary extension)
            runCatching { dictExt(text, src, tgt) }.getOrElse { throw e }
        }

    private suspend fun dictExt(text: String, src: String, tgt: String): JSONObject = withContext(Dispatchers.IO) {
        val url = "https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=${src.ifBlank { "auto" }}&tl=$tgt&q=" + URLEncoder.encode(text, "UTF-8")
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131 Mobile Safari/537.36")
        try {
            if (c.responseCode != 200) throw IllegalStateException("Google Translate error ${c.responseCode}")
            val arr = org.json.JSONArray(c.inputStream.bufferedReader().readText())
            val first = arr.get(0)
            val (trans, detected) = if (first is org.json.JSONArray) first.getString(0) to first.optString(1, src) else first.toString() to src
            JSONObject().put("sentences", org.json.JSONArray().put(JSONObject().put("trans", trans).put("orig", text))).put("src", detected)
        } finally { c.disconnect() }
    }

    private suspend fun gtx(text: String, src: String, tgt: String, dict: Boolean): JSONObject = withContext(Dispatchers.IO) {
        val url = buildString {
            append("https://translate.googleapis.com/translate_a/single?client=gtx&dj=1")
            append("&sl=").append(src.ifBlank { "auto" }).append("&tl=").append(tgt).append("&hl=").append(tgt)
            append("&dt=t")
            if (dict) append("&dt=bd&dt=md&dt=ex")
            append("&q=").append(URLEncoder.encode(text, "UTF-8"))
        }
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131 Mobile Safari/537.36")
        try {
            if (c.responseCode != 200) throw IllegalStateException("Google Translate error ${c.responseCode}")
            JSONObject(c.inputStream.bufferedReader().readText())
        } finally { c.disconnect() }
    }

    private fun joinSentences(o: JSONObject): String {
        val s = o.optJSONArray("sentences") ?: return ""
        return (0 until s.length()).joinToString("") { s.getJSONObject(it).optString("trans") }
    }

    private suspend fun googleLookup(word: String, sentence: String, src: String, tgt: String): Lookup {
        val w = google(word, src, tgt, dict = true)
        val detected = w.optString("src").ifBlank { src }
        val primary = joinSentences(w).trim()
        val alts = ArrayList<Pair<String, String>>() // (term, pos)
        w.optJSONArray("dict")?.let { d ->
            for (i in 0 until d.length()) {
                val e = d.getJSONObject(i); val pos = e.optString("pos")
                val terms = e.optJSONArray("terms") ?: continue
                for (j in 0 until terms.length()) alts.add(terms.getString(j) to pos)
            }
        }
        val defs = ArrayList<Definition>()
        w.optJSONArray("definitions")?.let { d ->
            for (i in 0 until d.length()) {
                val e = d.getJSONObject(i); val pos = e.optString("pos")
                val entries = e.optJSONArray("entry") ?: continue
                for (j in 0 until minOf(entries.length(), 3)) {
                    val en = entries.getJSONObject(j)
                    defs.add(Definition(pos, en.optString("gloss"), en.optString("example")))
                }
            }
        }
        val sentenceTr = if (sentence.isNotBlank() && sentence.trim() != word.trim()) runCatching { joinSentences(google(sentence, detected, tgt, false)) }.getOrDefault("") else ""

        // pick the meaning that this sentence actually uses
        val (meaning, pos) = pickContextual(primary, alts, sentenceTr)
        return Lookup(
            word = word,
            meaning = meaning,
            pos = pos.ifBlank { alts.firstOrNull()?.second.orEmpty() },
            alternatives = alts.map { it.first }.filter { !it.equals(meaning, true) }.distinct().take(8),
            definitions = defs.take(4),
            sentence = sentence,
            sentenceTranslation = sentenceTr,
            srcLang = detected,
            engine = Engine.GOOGLE,
        )
    }

    private fun pickContextual(primary: String, alts: List<Pair<String, String>>, sentenceTr: String): Pair<String, String> {
        if (sentenceTr.isBlank() || alts.isEmpty()) return primary to ""
        val words = sentenceTr.lowercase().split(Regex("[^\\p{L}\\p{M}']+")).filter { it.isNotEmpty() }
        var best: Pair<String, String>? = null; var bestScore = 0
        val candidates = listOf(primary to "") + alts
        for ((term, pos) in candidates) {
            val t = term.lowercase()
            val tWords = t.split(' ').filter { it.isNotEmpty() }
            if (tWords.isEmpty()) continue
            val head = tWords.first()
            for (sw in words) {
                val p = commonPrefix(head, sw)
                val need = minOf(head.length, 4).coerceAtLeast(2)
                if (p >= need) {
                    val score = p * 10 + (if (sw == head) 5 else 0) - (tWords.size - 1)
                    if (score > bestScore) { bestScore = score; best = term to pos }
                }
            }
        }
        return best ?: (primary to "")
    }

    private fun commonPrefix(a: String, b: String): Int { var i = 0; while (i < a.length && i < b.length && a[i] == b[i]) i++; return i }
}
