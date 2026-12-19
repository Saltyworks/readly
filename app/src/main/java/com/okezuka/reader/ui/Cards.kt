package com.okezuka.reader.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okezuka.reader.data.Card
import com.okezuka.reader.data.Repo
import com.okezuka.reader.translate.Speech

fun decksOf(cards: List<Card>) = cards.sortedBy { it.createdAt }.chunked(20)
fun deckName(i: Int) = "Card %02d".format(i + 1)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardsScreen(startReview: (Int) -> Unit) {
    val cards by Repo.cards.collectAsState()
    val settings by Repo.settings.collectAsState()
    val reviewed by Repo.reviewedToday.collectAsState()
    val decks = decksOf(cards)
    var deck by rememberSaveable { mutableIntStateOf(-1) } // -1 = all
    var menu by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Card?>(null) }
    val shown = if (deck in decks.indices) decks[deck] else cards.sortedBy { it.createdAt }
    // fill in meanings for words saved while offline
    androidx.compose.runtime.LaunchedEffect(cards.count { it.meaning.isBlank() }) {
        cards.filter { it.meaning.isBlank() }.forEach { c ->
            runCatching { com.okezuka.reader.translate.TranslationService.lookup(c.word, c.sentence, c.srcLang, c.tgtLang, settings.preferOnDevice) }
                .onSuccess { l -> Repo.updateCard(c.id) { it.copy(meaning = l.meaning, pos = l.pos, sentenceTranslation = l.sentenceTranslation) } }
        }
    }
    val due = shown.count { !it.known || it.nextReview <= System.currentTimeMillis() }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp), modifier = Modifier.fillMaxSize().background(Ok.Bg).statusBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Cards", fontFamily = Serif, fontSize = 30.sp, color = Ok.Text, modifier = Modifier.weight(1f))
                    Box {
                        Row(Modifier.clip(RoundedCornerShape(50)).background(Ok.Surface).border(1.dp, Ok.Border, RoundedCornerShape(50))
                            .clickable { menu = true }.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (deck in decks.indices) deckName(deck) else "All cards", color = Ok.Text, fontSize = 14.sp)
                            Icon(Icons.Outlined.ExpandMore, null, tint = Ok.TextDim, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(menu, { menu = false }, containerColor = Ok.SurfaceHi) {
                            DropdownMenuItem(text = { Text("All cards (${cards.size})") }, onClick = { deck = -1; menu = false })
                            decks.forEachIndexed { i, d -> DropdownMenuItem(text = { Text("${deckName(i)} (${d.size})") }, onClick = { deck = i; menu = false }) }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                // daily goal
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ok.Surface).padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.LocalFireDepartment, null, tint = Ok.Accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Daily goal: ${settings.dailyGoal} cards", color = Ok.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text("${reviewed.coerceAtMost(settings.dailyGoal)}/${settings.dailyGoal}", color = Ok.TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { (reviewed.toFloat() / settings.dailyGoal).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)), color = Ok.Accent, trackColor = Ok.Border, drawStopIndicator = {})
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(Ok.Known); Text("  ${shown.count { it.known }} known", color = Ok.TextDim, fontSize = 12.sp)
                        Spacer(Modifier.width(14.dp))
                        Dot(Ok.Accent); Text("  ${shown.count { !it.known }} learning", color = Ok.TextDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Button(onClick = { startReview(deck) }, enabled = shown.isNotEmpty(), shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = Ok.Accent, contentColor = Ok.BgDeep)) {
                            Icon(Icons.Outlined.PlayArrow, null, Modifier.size(18.dp)); Text(" Review" + if (due > 0) " ($due)" else "", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        if (cards.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.Style, null, tint = Ok.TextFaint, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(10.dp))
                Text("No cards yet", color = Ok.Text, fontFamily = Serif, fontSize = 20.sp)
                Text("Tap a word while reading and choose “Add to Cards”.", color = Ok.TextFaint, textAlign = TextAlign.Center)
            }
        }
        items(shown, key = { it.id }) { c ->
            Text(c.word, color = if (c.known) Ok.Known else Ok.Text, fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                    .background(if (c.known) Ok.KnownDim else Ok.Surface)
                    .border(1.dp, if (c.known) Ok.Known.copy(alpha = 0.4f) else Ok.Border, RoundedCornerShape(50))
                    .clickable { open = c }.padding(vertical = 10.dp, horizontal = 8.dp))
        }
    }

    open?.let { c ->
        ModalBottomSheet(onDismissRequest = { open = null }, containerColor = Ok.Surface) {
            Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 28.dp)) {
                CardFace(c, showBack = true)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { Repo.updateCard(c.id) { it.copy(known = !it.known, box = if (it.known) 0 else 3) }; open = null }, modifier = Modifier.weight(1f)) {
                        Text(if (c.known) "Mark as learning" else "Mark as known", color = Ok.Text)
                    }
                    TextButton(onClick = { Repo.deleteCard(c.id); open = null }) { Text("Delete", color = Ok.Error) }
                }
            }
        }
    }
}

@Composable
fun CardFace(c: Card, showBack: Boolean) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.word, fontFamily = Serif, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = Ok.Text, modifier = Modifier.weight(1f))
            IconButton(onClick = { Speech.speak(c.word, c.srcLang) }) { Icon(Icons.AutoMirrored.Outlined.VolumeUp, "Listen", tint = Ok.Accent) }
        }
        if (showBack) {
            if (c.pos.isNotBlank()) Text("(${c.pos})", color = Ok.TextFaint, fontStyle = FontStyle.Italic, fontSize = 13.sp)
            Text(c.meaning, color = Ok.Accent, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            if (c.sentence.isNotBlank()) {
                Spacer(Modifier.height(14.dp)); HorizontalDivider(color = Ok.Border); Spacer(Modifier.height(10.dp))
                Text("EXAMPLE SENTENCE", style = SectionLabel)
                Spacer(Modifier.height(4.dp))
                Text(c.sentence, color = Ok.Text, fontFamily = Serif, fontSize = 15.sp, lineHeight = 22.sp)
                if (c.sentenceTranslation.isNotBlank()) { Spacer(Modifier.height(4.dp)); Text(c.sentenceTranslation, color = Ok.TextDim, fontSize = 14.sp, lineHeight = 20.sp) }
            }
            if (c.bookTitle.isNotBlank()) { Spacer(Modifier.height(10.dp)); Text("From “${c.bookTitle}”", color = Ok.TextFaint, fontSize = 12.sp) }
        }
    }
}

@Composable
fun ReviewScreen(deck: Int, onBack: () -> Unit) {
    val all = remember { Repo.cards.value }
    val decks = decksOf(all)
    val pool = if (deck in decks.indices) decks[deck] else all
    val queue = remember {
        val now = System.currentTimeMillis()
        val due = pool.filter { it.nextReview <= now }.sortedBy { it.box }
        (due.ifEmpty { pool.filter { !it.known } }.ifEmpty { pool }).shuffled().sortedBy { it.box }
    }
    var index by remember { mutableIntStateOf(0) }
    var flipped by remember { mutableStateOf(false) }
    var knew by remember { mutableIntStateOf(0) }
    val reviewed by Repo.reviewedToday.collectAsState()
    val settings by Repo.settings.collectAsState()

    Box(Modifier.fillMaxSize().background(Ok.Bg), contentAlignment = Alignment.TopCenter) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Ok.TextDim) }
            Text(if (deck >= 0) deckName(deck) else "All cards", color = Ok.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text("${(index + 1).coerceAtMost(queue.size)} / ${queue.size}", color = Ok.TextDim)
        }
        LinearProgressIndicator(progress = { (reviewed.toFloat() / settings.dailyGoal).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).height(4.dp).clip(RoundedCornerShape(50)), color = Ok.Accent, trackColor = Ok.Border, drawStopIndicator = {})
        if (index >= queue.size) {
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Session complete", fontFamily = Serif, fontSize = 28.sp, color = Ok.Text)
                Spacer(Modifier.height(8.dp))
                Text("You knew $knew of ${queue.size} cards.", color = Ok.TextDim)
                Text("Today: $reviewed / ${settings.dailyGoal} cards", color = Ok.TextFaint)
                Spacer(Modifier.height(20.dp))
                Button(onClick = onBack, colors = ButtonDefaults.buttonColors(containerColor = Ok.Accent, contentColor = Ok.BgDeep)) { Text("Done") }
            }
            return@Column
        }
        val c = queue[index]
        val rot by animateFloatAsState(if (flipped) 180f else 0f, tween(350), label = "flip")
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxWidth().graphicsLayer { rotationY = rot; cameraDistance = 14 * density }
                    .clip(RoundedCornerShape(24.dp)).background(if (rot > 90f) Ok.SurfaceHi else Ok.Surface)
                    .border(1.dp, Ok.Border, RoundedCornerShape(24.dp)).clickable { flipped = !flipped }.padding(24.dp),
            ) {
                Box(Modifier.graphicsLayer { rotationY = if (rot > 90f) 180f else 0f }) {
                    if (rot <= 90f) Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Pill(if (c.box == 0) "NEW CARD" else "LEVEL ${c.box}", Ok.Accent, Ok.AccentDim)
                        Spacer(Modifier.height(14.dp))
                        Text(c.word, fontFamily = Serif, fontSize = 38.sp, fontWeight = FontWeight.SemiBold, color = Ok.Text, textAlign = TextAlign.Center)
                        IconButton(onClick = { Speech.speak(c.word, c.srcLang) }) { Icon(Icons.AutoMirrored.Outlined.VolumeUp, "Listen", tint = Ok.Accent) }
                        Spacer(Modifier.height(18.dp))
                        Text("Tap to see the meaning", color = Ok.TextFaint, fontSize = 13.sp)
                    } else CardFace(c, showBack = true)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { Repo.review(c.id, false); flipped = false; index++ }, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Still learning", color = Ok.Text)
            }
            Button(onClick = { Repo.review(c.id, true); knew++; flipped = false; index++ }, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Ok.Known, contentColor = Ok.BgDeep)) {
                Text("I know it", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
}
