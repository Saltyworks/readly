package com.okezuka.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okezuka.reader.data.Repo
import com.okezuka.reader.translate.Languages

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val s by Repo.settings.collectAsState()
    var step by remember { mutableStateOf(0) }
    var meaning by remember { mutableStateOf(s.meaningLang) }
    var learning by remember { mutableStateOf(s.bookLang) }
    var q by remember { mutableStateOf("") }
    val selected = if (step == 0) learning else meaning
    val list = remember(q) {
        if (q.isBlank()) Languages.popular.map { Languages.byCode(it) } + Languages.all.filter { it.code !in Languages.popular }
        else Languages.all.filter { it.name.contains(q, true) || it.native.contains(q, true) }
    }
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(Ok.Bg), contentAlignment = Alignment.TopCenter) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp)) {
        Pill(if (step == 0) "STEP 1 OF 2" else "STEP 2 OF 2", Ok.Accent, Ok.AccentDim)
        Spacer(Modifier.height(10.dp))
        Text(if (step == 0) "Choose the language you read" else "Choose your meaning language",
            fontFamily = Serif, fontSize = 28.sp, color = Ok.Text, lineHeight = 34.sp)
        Spacer(Modifier.height(6.dp))
        Text(if (step == 0) "The language of the books you want to learn from." else "Tap a word in a book and see what it means in this language.",
            color = Ok.TextDim, fontSize = 14.sp)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ok.Surface).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AutoAwesome, null, tint = Ok.Accent)
            Spacer(Modifier.padding(4.dp))
            Column {
                Text("Free translation in ${Languages.all.size}+ languages", color = Ok.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text("Uses offline packs on your phone when available, otherwise Google Translate.", color = Ok.TextFaint, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        SearchField(q, { q = it }, "Search languages")
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(list, key = { it.code }) { l ->
                LanguageRow(l, l.code == selected, badge = if (l.code == "en" && step == 0) "Popular" else null) {
                    if (step == 0) learning = l.code else meaning = l.code
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                if (step == 0) { step = 1; q = "" }
                else { Repo.updateSettings { it.copy(bookLang = learning, meaningLang = meaning, onboarded = true) }; onDone() }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Ok.Accent, contentColor = Ok.BgDeep),
        ) { Text("Continue", fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
        if (step == 1) TextButton(onClick = { step = 0 }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Back", color = Ok.TextDim) }
    }
}
}
