package com.okezuka.reader.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.okezuka.reader.data.ReaderFont
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

fun readerTextStyle(font: ReaderFont, size: Float, lineHeight: Float, color: androidx.compose.ui.graphics.Color) = TextStyle(
    fontFamily = font.family(), fontSize = size.sp, lineHeight = (size * lineHeight).sp, color = color,
    textIndent = TextIndent(firstLine = 1.4.em),
    lineBreak = LineBreak.Simple, hyphens = Hyphens.None,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/**
 * Builds the styled text for text[start, end). Never adds or removes characters,
 * so a local offset + start is always the offset in the whole book.
 */
fun buildPage(text: String, start: Int, end: Int, chapterStarts: Set<Int>, size: Float): AnnotatedString {
    val s = text.substring(start, end)
    return buildAnnotatedString {
        append(s)
        var p = 0
        while (p < s.length) {
            val nl = s.indexOf('\n', p).let { if (it < 0) s.length else it }
            val pe = minOf(nl + 1, s.length) // include the newline so it doesn't become an empty paragraph
            val global = start + p
            val trueStart = global == 0 || text[global - 1] == '\n'
            if (trueStart && global in chapterStarts) {
                addStyle(ParagraphStyle(textAlign = TextAlign.Center, textIndent = TextIndent(), lineHeight = (size * 1.35f * 1.5f).sp), p, pe)
                addStyle(SpanStyle(fontWeight = FontWeight.SemiBold, fontSize = (size * 1.35f).sp), p, nl)
            } else if (!trueStart) {
                addStyle(ParagraphStyle(textIndent = TextIndent()), p, pe)
            }
            p = nl + 1
        }
    }
}

/**
 * Splits the book into pages that exactly fit width x height pixels.
 * Chapters always start on a new page. [emit] receives page start offsets as they are found.
 */
suspend fun paginate(
    text: String, chapters: IntArray, measurer: TextMeasurer, style: TextStyle, size: Float,
    width: Int, height: Int, emit: suspend (IntArray, Boolean) -> Unit,
) {
    val chapterSet = chapters.toHashSet()
    val sortedCh = chapters.sorted()
    val pages = ArrayList<Int>(512)
    var start = 0
    var chunk = 3000
    var lastEmit = 0
    while (start < text.length) {
        coroutineContext.ensureActive()
        pages.add(start)
        val nextChapter = sortedCh.firstOrNull { it > start } ?: text.length
        var end: Int
        while (true) {
            val limit = minOf(start + chunk, nextChapter)
            val hard = limit == nextChapter
            val layout = measurer.measure(buildPage(text, start, limit, chapterSet, size), style, constraints = Constraints(maxWidth = width))
            var last = -1
            for (l in 0 until layout.lineCount) { if (layout.getLineBottom(l) <= height) last = l else break }
            if (last == layout.lineCount - 1 && !hard) { chunk *= 2; continue } // everything fit: measure more text
            if (last < 0) last = 0
            // last line of a chunk cut mid-paragraph may be incomplete
            if (!hard && last == layout.lineCount - 1 && last > 0) last--
            end = if (hard && last == layout.lineCount - 1) limit else start + layout.getLineEnd(last)
            if (end <= start) end = minOf(limit, start + 1)
            chunk = maxOf(1500, ((end - start) * 1.6).toInt())
            break
        }
        // skip the newline that ends the page
        while (end < text.length && text[end] == '\n' && end !in chapterSet) end++
        start = end
        if (pages.size - lastEmit >= 15) { lastEmit = pages.size; emit(pages.toIntArray(), false) }
    }
    if (pages.isEmpty()) pages.add(0)
    emit(pages.toIntArray(), true)
}

fun pageForOffset(pages: IntArray, offset: Int): Int {
    var lo = 0; var hi = pages.size - 1; var ans = 0
    while (lo <= hi) { val m = (lo + hi) / 2; if (pages[m] <= offset) { ans = m; lo = m + 1 } else hi = m - 1 }
    return ans
}

fun isWordChar(c: Char) = c.isLetterOrDigit() || Character.getType(c) == Character.NON_SPACING_MARK.toInt() || Character.getType(c) == Character.COMBINING_SPACING_MARK.toInt()

/** Expands [o] in [s] to the surrounding word, keeping inner apostrophes and hyphens. */
fun wordAt(s: CharSequence, o: Int): IntRange? {
    if (o < 0 || o >= s.length) return null
    var i = o
    if (!isWordChar(s[i])) { if (i > 0 && isWordChar(s[i - 1])) i-- else return null }
    var a = i; var b = i
    fun joiner(c: Char) = c == '\'' || c == '’' || c == '-'
    while (a > 0 && (isWordChar(s[a - 1]) || (joiner(s[a - 1]) && a - 2 >= 0 && isWordChar(s[a - 2])))) a--
    while (b < s.length - 1 && (isWordChar(s[b + 1]) || (joiner(s[b + 1]) && b + 2 < s.length && isWordChar(s[b + 2])))) b++
    if ((a..b).none { s[it].isLetter() }) return null
    return a..b
}

/** Sentence around [offset] in the whole book text. */
fun sentenceAt(text: String, offset: Int, lang: String): IntRange {
    val ps = text.lastIndexOf('\n', (offset - 1).coerceAtLeast(0)).let { if (it < 0 || offset == 0) 0 else it + 1 }
    val pe = text.indexOf('\n', offset).let { if (it < 0) text.length else it }
    val para = text.substring(ps, pe)
    val bi = java.text.BreakIterator.getSentenceInstance(java.util.Locale.forLanguageTag(lang.ifBlank { "en" }))
    bi.setText(para)
    val local = (offset - ps).coerceIn(0, para.length)
    var e = bi.following(local.coerceAtMost((para.length - 1).coerceAtLeast(0))); if (e == java.text.BreakIterator.DONE) e = para.length
    var s = bi.preceding(e); if (s == java.text.BreakIterator.DONE) s = 0
    if (local < s) { e = s; s = bi.preceding(e).let { if (it == java.text.BreakIterator.DONE) 0 else it } }
    // keep it readable
    if (e - s > 350) { s = maxOf(s, local - 170); e = minOf(e, local + 170) }
    return (ps + s) until (ps + e)
}
