package com.okezuka.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import com.github.takahirom.roborazzi.captureRoboImage
import com.okezuka.reader.data.BookImporter
import com.okezuka.reader.data.Card
import com.okezuka.reader.data.Repo
import com.okezuka.reader.translate.Engine
import com.okezuka.reader.translate.Lookup
import com.okezuka.reader.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi", application = App::class)
open class ScreensTest {
    @get:Rule val rule = createComposeRule()
    open val out = "build/shots"

    private val story = buildString {
        append("Chapter 1\nA New Beginning\n")
        repeat(30) { i ->
            append("Morning light fell across the windowsill. Deniz opened the book and found the page where he had left off. He couldn't believe what he had just seen. As the sounds outside slowly faded, a new journey began. ")
            append("The streets filled with people, the city that never slept finally woke up. There was a narrow path between the old houses. ($i)\n")
        }
        append("Chapter 2\nThe Old Map\n")
        repeat(20) { append("He looked out the window once more. Then he smiled and turned the page. Sometimes, all it took was opening the cover of a book to travel far away.\n") }
    }

    private fun seed(): String {
        val f = File.createTempFile("story", ".txt"); f.writeText(story)
        val b = runBlocking { BookImporter.importFile(f, "Beyond the Mountains.txt", knownLang = "en") }
        Repo.updateBook(b.id) { it.copy(author = "A. Demir", lastOpened = System.currentTimeMillis(), position = 4000, page = 6, pageCount = 42) }
        listOf("believe" to "inanmak", "journey" to "yolculuk", "remember" to "hatırlamak", "whisper" to "fısıldamak", "curious" to "meraklı", "bright" to "parlak",
            "dream" to "rüya", "smile" to "gülümseme", "learn" to "öğrenmek", "beyond" to "ötesinde", "discover" to "keşfetmek", "wonder" to "merak etmek",
            "imagine" to "hayal etmek", "courage" to "cesaret", "gentle" to "nazik", "peaceful" to "huzurlu").forEachIndexed { i, (w, m) ->
            Repo.addCard(Card(Repo.newId(), w, m, "verb", "He couldn't $w what he had just seen.", "Az önce gördüğü şeye inanamadı.", "en", "tr", "Beyond the Mountains", box = if (i % 3 == 0) 3 else 0, known = i % 3 == 0, createdAt = i.toLong()))
        }
        Repo.updateSettings { it.copy(onboarded = true, bookLang = "en", meaningLang = "tr") }
        return b.id
    }

    @Test fun importers() {
        // TXT chapters
        val id = seed()
        val book = Repo.book(id)!!
        assertEquals(2, book.chapters.size)
        assertTrue(Repo.readBookText(id).startsWith("Chapter 1"))
        // EPUB
        val epub = File.createTempFile("book", ".epub")
        ZipOutputStream(epub.outputStream()).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", """<?xml version="1.0"?><container><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""")
            put("OEBPS/content.opf", """<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/"><metadata><dc:title>Test Book</dc:title><dc:creator>Jane Roe</dc:creator><dc:language>en</dc:language></metadata><manifest><item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/><item id="c2" href="ch%202.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="c1"/><itemref idref="c2"/></spine></package>""")
            put("OEBPS/ch1.xhtml", """<?xml version="1.0"?><html xmlns="http://www.w3.org/1999/xhtml"><head><title/></head><body><h1>The Start</h1><p>First paragraph of the story is here.</p><div><p>Second one.</p></div></body></html>""")
            put("OEBPS/ch 2.xhtml", """<html><body><h2>The End</h2><p>Last paragraph, the end of all things.</p></body></html>""")
        }
        val e = runBlocking { BookImporter.importFile(epub, "x.epub") }
        assertEquals("Test Book", e.title); assertEquals("Jane Roe", e.author); assertEquals(listOf("The Start", "The End"), e.chapters.map { it.title })
        val t = Repo.readBookText(e.id)
        assertEquals("The Start\nFirst paragraph of the story is here.\nSecond one.\nThe End\nLast paragraph, the end of all things.", t)
    }

    @Test fun tabs() { seed(); rule.setContent { OkezukaTheme { MainTabs(androidx.navigation.compose.rememberNavController(), kotlinx.coroutines.flow.MutableStateFlow(null)) } }; rule.waitForIdle(); rule.onRoot().captureRoboImage("$out/1_tabs.png") }
    @Test fun library() { seed(); rule.setContent { OkezukaTheme { LibraryScreen({}, {}, {}) } }; rule.waitForIdle(); rule.onRoot().captureRoboImage("$out/1_library.png") }
    @Test fun cards() { seed(); rule.setContent { OkezukaTheme { CardsScreen {} } }; rule.onRoot().captureRoboImage("$out/3_cards.png") }
    @Test fun review() { seed(); rule.setContent { OkezukaTheme { ReviewScreen(-1) {} } }; rule.onRoot().captureRoboImage("$out/4_review.png") }
    @Test fun settings() { seed(); rule.setContent { OkezukaTheme { SettingsScreen {} } }; rule.onRoot().captureRoboImage("$out/6_settings.png") }
    @Test fun onboarding() { rule.setContent { OkezukaTheme { OnboardingScreen {} } }; rule.onRoot().captureRoboImage("$out/0_onboarding.png") }

    @Test fun reader() {
        val id = seed()
        Repo.updateBook(id) { it.copy(position = 0) }
        rule.setContent { OkezukaTheme { ReaderScreen(id) {} } }
        rule.waitUntil(20_000) { rule.onAllNodes(androidx.compose.ui.test.hasText("Preparing pages…")).fetchSemanticsNodes().isEmpty() }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/2_reader.png")
        // tap a word in the middle of the page -> popup opens with that word
        rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.15f, height * 0.30f)) }
        rule.waitForIdle(); Thread.sleep(500); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/2d_after_click.png")
        rule.waitUntil(15_000) { rule.onAllNodes(androidx.compose.ui.test.hasText("Try again") or androidx.compose.ui.test.hasText("Add to Cards")).fetchSemanticsNodes().isNotEmpty() }
        rule.onRoot().captureRoboImage("$out/2c_reader_tap.png")
    }

    @Test fun popup() {
        seed()
        val tap = WordTap("believe", 0, 7, "He couldn't believe what he had just seen.", Rect(500f, 1300f, 720f, 1370f))
        val lk = Lookup("believe", "inanmak", "verb", listOf("güvenmek", "sanmak", "zannetmek"), emptyList(),
            tap.sentence, "Az önce gördüğü şeye inanamadı.", "en", Engine.GOOGLE)
        rule.setContent { OkezukaTheme { Box(Modifier.fillMaxSize().background(Ok.Bg)) {
            WordPopup(tap, "en", Repo.settings.value, "Beyond", false, androidx.compose.ui.geometry.Offset.Zero, {}, preset = lk)
        } } }
        rule.onRoot().captureRoboImage("$out/2b_popup.png")
    }
}

@Config(qualifiers = "w1280dp-h800dp-land-hdpi", application = App::class)
class TabletLandscapeTest : ScreensTest() { override val out = "build/shots/tab_land" }

@Config(qualifiers = "w800dp-h1280dp-port-hdpi", application = App::class)
class TabletPortraitTest : ScreensTest() { override val out = "build/shots/tab_port" }
