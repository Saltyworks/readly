package com.okezuka.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.okezuka.reader.data.Repo
import com.okezuka.reader.data.StoreApi
import com.okezuka.reader.data.StoreBook
import com.okezuka.reader.translate.Languages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val topics = listOf("" to "Popular", "fiction" to "Fiction", "adventure" to "Adventure", "love" to "Romance", "detective" to "Mystery",
    "science fiction" to "Sci-fi", "children" to "Children", "fairy tales" to "Fairy tales", "poetry" to "Poetry", "history" to "History", "philosophy" to "Philosophy")
private val storeLangs = listOf("en", "fr", "de", "es", "it", "pt", "nl", "fi", "ru", "zh", "sv", "la", "el", "hu", "da", "pl", "tr", "ja", "eo")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen(openBook: (String) -> Unit, showMessage: (String) -> Unit) {
    val settings by Repo.settings.collectAsState()
    val library by Repo.books.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var topic by rememberSaveable { mutableStateOf("") }
    var lang by rememberSaveable { mutableStateOf(settings.bookLang.substringBefore('-').let { if (it in storeLangs) it else "en" }) }
    val items = remember { mutableStateListOf<StoreBook>() }
    var next by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<StoreBook?>(null) }
    val downloading = remember { mutableStateListOf<Int>() }
    val scope = rememberCoroutineScope()
    var reload by remember { mutableStateOf(0) }

    LaunchedEffect(query, topic, lang, reload) {
        delay(if (query.isBlank()) 0 else 450)
        loading = true; error = null
        try { val p = StoreApi.search(query, lang, topic); items.clear(); items.addAll(p.books); next = p.next }
        catch (e: CancellationException) { throw e } catch (e: Exception) { error = "Couldn't reach the store. Check your internet connection." }
        loading = false
    }
    fun loadMore() {
        val n = next ?: return
        if (loading) return
        loading = true
        scope.launch {
            runCatching { StoreApi.search(query, lang, topic, n) }.onSuccess { items.addAll(it.books); next = it.next }
            loading = false
        }
    }
    fun add(b: StoreBook) {
        if (b.id in downloading) return
        downloading.add(b.id)
        scope.launch {
            runCatching { StoreApi.download(b, lang) }
                .onSuccess { showMessage("\"${it.title}\" added to your library"); detail = null }
                .onFailure { showMessage(it.message ?: "Download failed") }
            downloading.remove(b.id)
        }
    }
    val inLibrary = library.map { it.title.lowercase() }.toSet()

    LazyVerticalGrid(
        columns = GridCells.Adaptive(110.dp), modifier = Modifier.fillMaxSize().background(Ok.Bg).statusBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text("Book Store", fontFamily = Serif, fontSize = 30.sp, color = Ok.Text)
                Text("Free public-domain books from Project Gutenberg", color = Ok.TextFaint, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                SearchField(query, { query = it }, "Search title or author")
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(storeLangs) { l -> Chip("${Languages.flag(Languages.toGoogle(l))} ${Languages.name(Languages.toGoogle(l))}", l == lang) { lang = l } }
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(topics) { (k, label) -> Chip(label, k == topic) { topic = k } }
                }
            }
        }
        error?.let { e -> item(span = { GridItemSpan(maxLineSpan) }) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                Text(e, color = Ok.TextDim); TextButton(onClick = { reload++ }) { Text("Try again", color = Ok.Accent) }
            }
        } }
        itemsIndexed(items, key = { _, b -> b.id }) { i, b ->
            if (i >= items.size - 6) LaunchedEffect(i) { loadMore() }
            Column(Modifier.clickable { detail = b }) {
                StoreCover(b, Modifier.fillMaxWidth().aspectRatio(0.68f))
                Spacer(Modifier.height(6.dp))
                Text(b.title, color = Ok.Text, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
                Text(b.author, color = Ok.TextFaint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (loading) item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Ok.Accent) }
        }
    }

    detail?.let { b ->
        ModalBottomSheet(onDismissRequest = { detail = null }, containerColor = Ok.Surface) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Row {
                    StoreCover(b, Modifier.width(110.dp).aspectRatio(0.68f))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(b.title, fontFamily = Serif, fontSize = 20.sp, color = Ok.Text, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        Text(b.author, color = Ok.TextDim, fontSize = 14.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(b.languages.joinToString { Languages.name(Languages.toGoogle(it)) } + " · " + (if (b.epub != null) "EPUB" else "TXT"), color = Ok.TextFaint, fontSize = 12.sp)
                        Text("%,d downloads".format(b.downloads), color = Ok.TextFaint, fontSize = 12.sp)
                    }
                }
                if (b.subjects.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(b.subjects.take(4).joinToString(" · ") { it.substringBefore(" -- ") }, color = Ok.TextDim, fontSize = 12.sp)
                }
                Spacer(Modifier.height(16.dp))
                val owned = b.title.lowercase() in inLibrary
                Button(
                    onClick = { if (owned) library.firstOrNull { it.title.equals(b.title, true) }?.let { detail = null; openBook(it.id) } else add(b) },
                    modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp), enabled = b.id !in downloading,
                    colors = ButtonDefaults.buttonColors(containerColor = Ok.Accent, contentColor = Ok.BgDeep),
                ) {
                    if (b.id in downloading) { CircularProgressIndicator(Modifier.size(18.dp), color = Ok.BgDeep, strokeWidth = 2.dp); Text("  Adding…") }
                    else Text(if (owned) "Read now" else "Add to library", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun StoreCover(b: StoreBook, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Ok.Surface)) {
        GeneratedCover(b.title, b.author, Modifier.fillMaxSize())
        if (b.cover != null) AsyncImage(b.cover, b.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(label, color = if (selected) Ok.BgDeep else Ok.TextDim, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) Ok.Accent else Ok.Surface)
            .border(1.dp, if (selected) Ok.Accent else Ok.Border, RoundedCornerShape(50)).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp))
}
