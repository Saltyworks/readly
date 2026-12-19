package com.okezuka.reader.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.BrightnessLow
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.okezuka.reader.data.Repo
import com.okezuka.reader.data.ReaderFont
import com.okezuka.reader.data.ReaderTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val wordRegex = Regex("""[\p{L}\p{M}\p{N}]+(?:['’\-][\p{L}\p{M}]+)*""")

data class WordTap(val word: String, val globalStart: Int, val globalEnd: Int, val sentence: String, val rect: Rect)

@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun ReaderScreen(bookId: String, onBack: () -> Unit) {
    val books by Repo.books.collectAsState()
    val book = books.firstOrNull { it.id == bookId } ?: run { LaunchedEffect(Unit) { onBack() }; return }
    val settings by Repo.settings.collectAsState()
    val cards by Repo.cards.collectAsState()
    val pal = settings.readerTheme.palette()

    // live (unsaved while dragging) reader settings
    var size by remember { mutableFloatStateOf(settings.textSize) }
    var font by remember { mutableStateOf(settings.readerFont) }
    var lineH by remember { mutableFloatStateOf(settings.lineHeight) }

    val text by androidx.compose.runtime.produceState<String?>(null, bookId) { value = withContext(Dispatchers.IO) { Repo.readBookText(bookId) } }
    val chapterStarts = remember(book.chapters) { book.chapters.map { it.start }.toIntArray() }
    val chapterSet = remember(chapterStarts) { chapterStarts.toHashSet() }

    var pages by remember { mutableStateOf(IntArray(0)) }
    var done by remember { mutableStateOf(false) }
    var anchor by remember { mutableIntStateOf(book.position) }
    var curPage by remember { mutableIntStateOf(0) }
    var perView by remember { mutableIntStateOf(1) }
    var tap by remember { mutableStateOf<WordTap?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var rootPos by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()

    val view = LocalView.current
    val activity = LocalContext.current as? Activity
    DisposableEffect(pal.light) {
        val c = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        c?.isAppearanceLightStatusBars = pal.light; c?.isAppearanceLightNavigationBars = pal.light
        onDispose { c?.isAppearanceLightStatusBars = false; c?.isAppearanceLightNavigationBars = false }
    }
    DisposableEffect(settings.brightness) {
        activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = settings.brightness } }
        onDispose { activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = -1f } } }
    }
    LaunchedEffect(bookId) { withContext(Dispatchers.IO) { Repo.updateBook(bookId) { it.copy(lastOpened = System.currentTimeMillis()) } } }

    val savedWords = remember(cards) { cards.map { it.word.lowercase() }.toHashSet() }
    val style = readerTextStyle(font, size, lineH, pal.text)

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(pal.bg).onGloballyPositioned { rootPos = it.positionInRoot() }) {
        val maxWidthDp = maxWidth.value
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // ---------- top bar ----------
            val chapterName = book.chapters.lastOrNull { it.start <= anchor }?.title ?: book.title
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = pal.dim) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(book.title, color = pal.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(chapterName, color = pal.dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { showSettings = true }) { Icon(Icons.Outlined.TextFields, "Reading settings", tint = pal.dim) }
                IconButton(onClick = { showToc = true }) { Icon(Icons.AutoMirrored.Outlined.List, "Chapters", tint = pal.dim) }
            }
            // ---------- pages ----------
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = if (maxWidthDp >= 600) 40.dp else 22.dp, vertical = 6.dp)) {
                val density = LocalDensity.current
                // tablets in landscape get a two-page book spread; wide portrait screens get a comfortable column
                val spread = maxWidth >= 840.dp && maxWidth > maxHeight
                val per = if (spread) 2 else 1
                val gapPx = with(density) { 56.dp.roundToPx() }
                val colPx = if (spread) (constraints.maxWidth - gapPx) / 2 else minOf(constraints.maxWidth, with(density) { 640.dp.roundToPx() })
                val wPx = colPx; val hPx = constraints.maxHeight
                val resolver = LocalFontFamilyResolver.current
                val dir = LocalLayoutDirection.current
                val layoutKey = "$wPx|$hPx|$size|$font|$lineH|$per"
                LaunchedEffect(text, layoutKey) {
                    val t = text ?: return@LaunchedEffect
                    pages = IntArray(0); done = false; perView = per
                    withContext(Dispatchers.Default) {
                        val measurer = TextMeasurer(resolver, density, dir, cacheSize = 0)
                        paginate(t, chapterStarts, measurer, style, size, wPx, hPx) { p, d ->
                            withContext(Dispatchers.Main) { pages = p; done = d }
                        }
                    }
                }
                val t = text
                val ready = t != null && pages.isNotEmpty() && (done || pages.last() > anchor)
                if (!ready || t == null) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Ok.Accent)
                        Spacer(Modifier.height(10.dp)); Text("Preparing pages…", color = pal.dim, fontSize = 13.sp)
                    }
                } else key(layoutKey) {
                    val spreads = (pages.size + per - 1) / per
                    val pagerState = rememberPagerState(initialPage = pageForOffset(pages, anchor) / per) { spreads }
                    // save position
                    LaunchedEffect(pagerState) {
                        snapshotFlow { pagerState.currentPage }.collect { sp -> val p = sp * per; curPage = p; if (p < pages.size) anchor = pages[p] }
                    }
                    LaunchedEffect(pagerState) {
                        snapshotFlow { pagerState.settledPage }.debounce(400).collect { sp ->
                            val p = (sp * per).coerceAtMost(pages.size - 1)
                            val pos = pages.getOrElse(p) { 0 }
                            val count = if (done) pages.size else 0
                            withContext(Dispatchers.IO) {
                                Repo.updateBook(bookId) { b -> b.copy(position = pos, page = p, pageCount = if (count > 0) count else b.pageCount,
                                    finished = b.finished || (done && p + per >= pages.size), lastOpened = System.currentTimeMillis()) }
                            }
                        }
                    }
                    // remote page jumps (slider, chapters, arrows)
                    LaunchedEffect(Unit) {
                        jumpRequests.collect { req ->
                            val target = when (req) { is Jump.Page -> req.index / per; is Jump.Offset -> pageForOffset(pages, req.offset) / per; is Jump.Delta -> pagerState.currentPage + req.d }
                            if (target in 0 until spreads) pagerState.animateScrollToPage(target)
                        }
                    }
                    val pageColumn: @Composable (Int, Int, Modifier) -> Unit = { pi, col, mod ->
                        if (pi >= pages.size) Box(mod) else {
                        val start = pages[pi]
                        val end = if (pi + 1 < pages.size) pages[pi + 1] else t.length
                        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                        var textPos by remember { mutableStateOf(Offset.Zero) }
                        val annotated = remember(start, end, size) { buildPage(t, start, end, chapterSet, size) }
                        val pageStr = annotated.text
                        val savedRanges = remember(pageStr, savedWords, settings.highlightSaved) {
                            if (!settings.highlightSaved) emptyList() else wordRegex.findAll(pageStr).filter { it.value.lowercase() in savedWords }.map { it.range }.toList()
                        }
                        val sel = tap
                        Box(mod) {
                            Text(
                                annotated, style = style,
                                onTextLayout = { layout = it },
                                modifier = Modifier.width(with(density) { colPx.toDp() })
                                    .onGloballyPositioned { textPos = it.positionInRoot() }
                                    .drawBehind {
                                        val l = layout ?: return@drawBehind
                                        savedRanges.forEach { r ->
                                            if (r.last < l.layoutInput.text.length) drawPath(l.getPathForRange(r.first, r.last + 1), pal.highlight)
                                        }
                                        if (sel != null && sel.globalStart >= start && sel.globalEnd <= end) {
                                            drawPath(l.getPathForRange(sel.globalStart - start, sel.globalEnd - start), Ok.Accent.copy(alpha = 0.45f))
                                        }
                                    }
                                    .pointerInput(start, end) {
                                        detectTapGestures { pos ->
                                            val l = layout ?: return@detectTapGestures
                                            if (tap != null) { tap = null; return@detectTapGestures }
                                            val line = l.getLineForVerticalPosition(pos.y)
                                            val inside = pos.y <= l.getLineBottom(line) && pos.x >= l.getLineLeft(line) - 8 && pos.x <= l.getLineRight(line) + 8
                                            val o = l.getOffsetForPosition(pos)
                                            val w = if (inside) wordAt(pageStr, o) else null
                                            if (w == null) {
                                                // edge taps turn pages
                                                val dx = pos.x / this@pointerInput.size.width
                                                if (dx < 0.22f && col == 0) scope.launch { jumpRequests.emit(Jump.Delta(-1)) }
                                                else if (dx > 0.78f && col == per - 1) scope.launch { jumpRequests.emit(Jump.Delta(1)) }
                                                return@detectTapGestures
                                            }
                                            val r1 = l.getBoundingBox(w.first); val r2 = l.getBoundingBox(w.last)
                                            val rect = Rect(r1.left, r1.top, if (r2.top == r1.top) r2.right else l.getLineRight(l.getLineForOffset(w.first)), r1.bottom)
                                                .translate(textPos - rootPos)
                                            val gs = start + w.first; val ge = start + w.last + 1
                                            val sr = sentenceAt(t, gs, book.lang)
                                            tap = WordTap(pageStr.substring(w.first, w.last + 1), gs, ge, t.substring(sr.first, sr.last + 1).trim(), rect)
                                        }
                                    },
                            )
                        }
                        }
                    }
                    HorizontalPager(pagerState, Modifier.fillMaxSize(), beyondViewportPageCount = 1, userScrollEnabled = tap == null, key = { pages[it * per] }) { sp ->
                        if (per == 1) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { pageColumn(sp, 0, Modifier.fillMaxHeight()) }
                        else Row(Modifier.fillMaxSize()) {
                            pageColumn(sp * 2, 0, Modifier.fillMaxHeight())
                            Box(Modifier.width(with(density) { gapPx.toDp() }).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                Box(Modifier.width(1.dp).fillMaxHeight(0.92f).background(pal.dim.copy(alpha = 0.18f)))
                            }
                            pageColumn(sp * 2 + 1, 1, Modifier.fillMaxHeight())
                        }
                    }
                }
            }
            // ---------- bottom bar ----------
            BottomPager(curPage, pages.size, done, pal, perView)
        }

        tap?.let { w ->
            WordPopup(
                tap = w, srcLang = book.lang.ifBlank { "" }, settings = settings, bookTitle = book.title,
                saved = w.word.lowercase() in savedWords, rootOffset = Offset.Zero,
                onDismiss = { tap = null },
            )
        }
    }

    if (showSettings) ModalBottomSheet(onDismissRequest = { showSettings = false }, containerColor = Ok.Surface) {
        ReaderSettingsSheet(
            page = pageForOffset(pages, anchor), pageCount = pages.size, done = done,
            size = size, font = font, lineH = lineH, theme = settings.readerTheme, brightness = settings.brightness,
            onPage = { scope.launch { jumpRequests.emit(Jump.Page(it)) } },
            onSize = { size = it }, onSizeDone = { Repo.updateSettings { s -> s.copy(textSize = size) } },
            onLineH = { lineH = it }, onLineHDone = { Repo.updateSettings { s -> s.copy(lineHeight = lineH) } },
            onFont = { font = it; Repo.updateSettings { s -> s.copy(readerFont = it) } },
            onTheme = { th -> Repo.updateSettings { s -> s.copy(readerTheme = th) } },
            onBrightness = { b -> Repo.updateSettings { s -> s.copy(brightness = b) } },
        )
    }
    if (showToc) ModalBottomSheet(onDismissRequest = { showToc = false }, containerColor = Ok.Surface) {
        Text("Contents", fontFamily = Serif, fontSize = 22.sp, color = Ok.Text, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(8.dp))
        val currentCh = book.chapters.indexOfLast { it.start <= anchor }
        LazyColumn(Modifier.padding(bottom = 24.dp)) {
            itemsIndexed(book.chapters) { i, ch ->
                Row(Modifier.fillMaxWidth().clickable {
                    showToc = false; anchor = ch.start; scope.launch { jumpRequests.emit(Jump.Offset(ch.start)) }
                }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ch.title, color = if (i == currentCh) Ok.Accent else Ok.Text, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (pages.isNotEmpty()) Text("${pageForOffset(pages, ch.start) + 1}", color = Ok.TextFaint, fontSize = 12.sp)
                }
            }
        }
    }
}

sealed class Jump { data class Page(val index: Int) : Jump(); data class Offset(val offset: Int) : Jump(); data class Delta(val d: Int) : Jump() }
private val jumpRequests = kotlinx.coroutines.flow.MutableSharedFlow<Jump>(extraBufferCapacity = 4)

@Composable
private fun BottomPager(page: Int, count: Int, done: Boolean, pal: ReaderPalette, per: Int = 1) {
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { scope.launch { jumpRequests.emit(Jump.Delta(-1)) } }) { Icon(Icons.Outlined.ChevronLeft, "Previous page", tint = pal.dim) }
            var drag by remember(page) { mutableFloatStateOf(page.toFloat()) }
            Slider(
                value = drag.coerceIn(0f, (count - 1).coerceAtLeast(1).toFloat()), onValueChange = { drag = it },
                onValueChangeFinished = { scope.launch { jumpRequests.emit(Jump.Page(drag.toInt())) } },
                valueRange = 0f..(count - 1).coerceAtLeast(1).toFloat(), modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = Ok.Accent, activeTrackColor = Ok.Accent, inactiveTrackColor = pal.dim.copy(alpha = 0.3f)),
            )
            IconButton(onClick = { scope.launch { jumpRequests.emit(Jump.Delta(1)) } }) { Icon(Icons.Outlined.ChevronRight, "Next page", tint = pal.dim) }
        }
        Text(if (count == 0) "" else (if (per == 2 && page + 1 < count) "${page + 1}–${page + 2}" else "${page + 1}") + " / $count${if (done) "" else "+"}", color = pal.dim, fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp))
    }
}

@Composable
private fun ReaderSettingsSheet(
    page: Int, pageCount: Int, done: Boolean, size: Float, font: ReaderFont, lineH: Float, theme: ReaderTheme, brightness: Float,
    onPage: (Int) -> Unit, onSize: (Float) -> Unit, onSizeDone: () -> Unit, onLineH: (Float) -> Unit, onLineHDone: () -> Unit,
    onFont: (ReaderFont) -> Unit, onTheme: (ReaderTheme) -> Unit, onBrightness: (Float) -> Unit,
) {
    val sliderColors = SliderDefaults.colors(thumbColor = Ok.Accent, activeTrackColor = Ok.Accent, inactiveTrackColor = Ok.Border)
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
        Text("PAGE", style = SectionLabel)
        Text("${page + 1} / $pageCount${if (done) "" else "+"}", color = Ok.Text, fontSize = 18.sp)
        var p by remember(page) { mutableFloatStateOf(page.toFloat()) }
        Slider(p, { p = it }, onValueChangeFinished = { onPage(p.toInt()) }, valueRange = 0f..(pageCount - 1).coerceAtLeast(1).toFloat(), colors = sliderColors)
        HorizontalDivider(color = Ok.Border); Spacer(Modifier.height(10.dp))

        Text("TEXT SIZE", style = SectionLabel)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("A", color = Ok.TextDim, fontSize = 14.sp)
            Slider(size, onSize, onValueChangeFinished = onSizeDone, valueRange = 13f..32f, modifier = Modifier.weight(1f).padding(horizontal = 10.dp), colors = sliderColors)
            Text("A", color = Ok.TextDim, fontSize = 24.sp)
        }
        Text("LINE SPACING", style = SectionLabel)
        Slider(lineH, onLineH, onValueChangeFinished = onLineHDone, valueRange = 1.2f..2.1f, colors = sliderColors)

        Text("FONT", style = SectionLabel); Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ReaderFont.entries.forEach { f ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (f == font) Ok.AccentDim else Ok.Bg)
                    .border(1.dp, if (f == font) Ok.Accent else Ok.Border, RoundedCornerShape(12.dp))
                    .clickable { onFont(f) }.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Aa", fontFamily = f.family(), fontSize = 22.sp, color = Ok.Text)
                    Text(f.label, fontSize = 11.sp, color = Ok.TextDim)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("THEME", style = SectionLabel); Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ReaderTheme.entries.forEach { th ->
                val tp = th.palette()
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).clickable { onTheme(th) }) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(tp.bg)
                        .border(if (th == theme) 2.dp else 1.dp, if (th == theme) Ok.Accent else Ok.Border, CircleShape), contentAlignment = Alignment.Center) {
                        Text("A", color = tp.text, fontFamily = Serif)
                    }
                    Text(th.label, fontSize = 11.sp, color = if (th == theme) Ok.Accent else Ok.TextDim)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("BRIGHTNESS", style = SectionLabel, modifier = Modifier.weight(1f))
            TextButton(onClick = { onBrightness(-1f) }) { Text(if (brightness < 0) "System ✓" else "Use system", color = Ok.Accent, fontSize = 12.sp) }
        }
        var b by remember(brightness) { mutableFloatStateOf(if (brightness < 0) 0.6f else brightness) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.BrightnessLow, null, tint = Ok.TextDim)
            Slider(b, { b = it; onBrightness(it.coerceAtLeast(0.02f)) }, valueRange = 0f..1f, modifier = Modifier.weight(1f).padding(horizontal = 8.dp), colors = sliderColors)
            Icon(Icons.Outlined.BrightnessHigh, null, tint = Ok.TextDim)
        }
    }
}

