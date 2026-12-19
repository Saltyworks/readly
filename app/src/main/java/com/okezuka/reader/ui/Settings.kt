package com.okezuka.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okezuka.reader.data.ReaderTheme
import com.okezuka.reader.data.Repo
import com.okezuka.reader.translate.Languages
import com.okezuka.reader.translate.TranslationService
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(showMessage: (String) -> Unit) {
    val s by Repo.settings.collectAsState()
    val cards by Repo.cards.collectAsState()
    val books by Repo.books.collectAsState()
    var pick by remember { mutableStateOf<String?>(null) } // "book" | "meaning"
    var packs by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<com.okezuka.reader.data.UpdateInfo?>(null) }
    val scope = rememberCoroutineScope()
    var downloaded by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(packs) { downloaded = TranslationService.downloadedModels() }
    val bookPack = Languages.toMlKit(s.bookLang); val meaningPack = Languages.toMlKit(s.meaningLang)
    val offlineReady = bookPack != null && meaningPack != null && (bookPack in downloaded || bookPack == "en") && (meaningPack in downloaded || meaningPack == "en")

    Column(Modifier.fillMaxSize().background(Ok.Bg).statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
            item { Text("Settings", fontFamily = Serif, fontSize = 30.sp, color = Ok.Text); Spacer(Modifier.height(14.dp)) }
            item {
                Group("LANGUAGES") {
                    Row2("Book language", "${Languages.flag(s.bookLang)}  ${Languages.name(s.bookLang)}") { pick = "book" }
                    HorizontalDivider(color = Ok.Border)
                    Row2("Meaning language", "${Languages.flag(s.meaningLang)}  ${Languages.name(s.meaningLang)}") { pick = "meaning" }
                }
            }
            item {
                Group("TRANSLATION") {
                    Toggle("Use translations on this phone", "When offline packs are on your phone, words are translated on-device. Otherwise free Google Translate is used.", s.preferOnDevice) { v -> Repo.updateSettings { it.copy(preferOnDevice = v) } }
                    HorizontalDivider(color = Ok.Border)
                    Row2("Offline language packs", if (offlineReady) "Ready for ${Languages.name(s.bookLang)} → ${Languages.name(s.meaningLang)}" else "${downloaded.size} on this phone") { packs = true }
                    HorizontalDivider(color = Ok.Border)
                    Toggle("Speak word on tap", "Read the word aloud with your phone's voice when you tap it.", s.autoSpeak) { v -> Repo.updateSettings { it.copy(autoSpeak = v) } }
                }
            }
            item {
                Group("READING") {
                    Toggle("Highlight saved words", "Mark words you've added to cards while reading.", s.highlightSaved) { v -> Repo.updateSettings { it.copy(highlightSaved = v) } }
                    HorizontalDivider(color = Ok.Border)
                    Column(Modifier.padding(14.dp)) {
                        Text("Default theme", color = Ok.Text)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReaderTheme.entries.forEach { th -> Chip(th.label, th == s.readerTheme) { Repo.updateSettings { it.copy(readerTheme = th) } } }
                        }
                    }
                }
            }
            item {
                Group("CARDS") {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text("Daily goal", color = Ok.Text); Text("Cards to review each day", color = Ok.TextFaint, fontSize = 12.sp) }
                        IconButton(onClick = { Repo.updateSettings { it.copy(dailyGoal = (it.dailyGoal - 5).coerceAtLeast(5)) } }) { Icon(Icons.Outlined.Remove, "Less", tint = Ok.TextDim) }
                        Text("${s.dailyGoal}", color = Ok.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        IconButton(onClick = { Repo.updateSettings { it.copy(dailyGoal = (it.dailyGoal + 5).coerceAtMost(200)) } }) { Icon(Icons.Outlined.Add, "More", tint = Ok.TextDim) }
                    }
                }
            }
            item {
                Group("ABOUT") {
                    Row2("Check for updates", if (checking) "Checking…" else "You have version ${com.okezuka.reader.BuildConfig.VERSION_NAME}") {
                        if (!checking) { checking = true; scope.launch {
                            runCatching { com.okezuka.reader.data.Updater.check() }
                                .onSuccess { if (it == null) showMessage("Readly is up to date") else update = it }
                                .onFailure { showMessage("Couldn't check for updates. Check your connection.") }
                            checking = false
                        } }
                    }
                    HorizontalDivider(color = Ok.Border)
                    Column(Modifier.padding(14.dp)) {
                        Text("Readly ${com.okezuka.reader.BuildConfig.VERSION_NAME}", color = Ok.Text)
                        Text("${books.size} books · ${cards.size} cards. Everything is stored only on this phone. No account, no subscription.", color = Ok.TextFaint, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    pick?.let { which ->
        LanguagePickerDialog(
            title = if (which == "book") "Book language" else "Meaning language",
            current = if (which == "book") s.bookLang else s.meaningLang,
            onPick = { c -> Repo.updateSettings { if (which == "book") it.copy(bookLang = c) else it.copy(meaningLang = c) }; pick = null },
            onDismiss = { pick = null },
        )
    }
    update?.let { UpdateDialog(it) { update = null } }
    if (packs) OfflinePacksDialog(s.bookLang, s.meaningLang, showMessage) { packs = false }
}

@Composable
private fun OfflinePacksDialog(bookLang: String, meaningLang: String, showMessage: (String) -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var have by remember { mutableStateOf<Set<String>>(emptySet()) }
    val busy = remember { mutableStateListOf<String>() }
    var wifiOnly by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { have = TranslationService.downloadedModels() }
    val langs = remember {
        val withPacks = Languages.all.filter { it.onDeviceCode != null && it.code !in listOf("zh-TW", "pt-PT", "fr-CA", "yue", "nn") }
        val first = listOf(bookLang, meaningLang).mapNotNull { c -> withPacks.firstOrNull { it.code == c } }
        first + withPacks.filter { it !in first }
    }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Ok.Surface,
        title = { Text("Offline language packs", fontFamily = Serif) },
        text = {
            Column {
                Text("Packs are about 30 MB each and let you translate without internet, right on your phone. English is built in.", color = Ok.TextDim, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(wifiOnly, { wifiOnly = it }, colors = CheckboxDefaults.colors(checkedColor = Ok.Accent))
                    Text("Download on Wi-Fi only", color = Ok.TextDim, fontSize = 13.sp)
                }
                LazyColumn(Modifier.height(380.dp)) {
                    items(langs, key = { it.code }) { l ->
                        val code = l.onDeviceCode!!
                        val installed = code in have || code == "en"
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(l.flag, fontSize = 18.sp); Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(l.name, color = Ok.Text)
                                if (l.code == bookLang || l.code == meaningLang) Text(if (l.code == bookLang) "Book language" else "Meaning language", color = Ok.Accent, fontSize = 11.sp)
                            }
                            when {
                                l.code in busy -> CircularProgressIndicator(Modifier.size(20.dp), color = Ok.Accent, strokeWidth = 2.dp)
                                code == "en" -> Icon(Icons.Outlined.CheckCircle, "Built in", tint = Ok.Known)
                                installed -> IconButton(onClick = {
                                    busy.add(l.code); scope.launch { runCatching { TranslationService.deleteModel(l.code) }; have = TranslationService.downloadedModels(); busy.remove(l.code) }
                                }) { Icon(Icons.Outlined.Delete, "Delete", tint = Ok.TextDim) }
                                else -> IconButton(onClick = {
                                    busy.add(l.code); scope.launch {
                                        runCatching { TranslationService.downloadModel(l.code, wifiOnly) }
                                            .onSuccess { showMessage("${l.name} pack downloaded") }
                                            .onFailure { showMessage("Download failed: ${it.message ?: "check your connection"}") }
                                        have = TranslationService.downloadedModels(); busy.remove(l.code)
                                    }
                                }) { Icon(Icons.Outlined.Download, "Download", tint = Ok.Accent) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Done", color = Ok.Accent) } },
    )
}

@Composable
private fun Group(label: String, content: @Composable () -> Unit) {
    Text(label, style = SectionLabel, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ok.Surface)) { content() }
    Spacer(Modifier.height(18.dp))
}

@Composable
private fun Row2(title: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, color = Ok.Text); Text(value, color = Ok.TextFaint, fontSize = 13.sp) }
        Icon(Icons.Outlined.ChevronRight, null, tint = Ok.TextFaint)
    }
}

@Composable
private fun Toggle(title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, color = Ok.Text); Text(sub, color = Ok.TextFaint, fontSize = 12.sp) }
        Spacer(Modifier.width(10.dp))
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Ok.Accent, checkedThumbColor = Ok.BgDeep, uncheckedTrackColor = Ok.Bg, uncheckedBorderColor = Ok.Border, uncheckedThumbColor = Ok.TextFaint))
    }
}
