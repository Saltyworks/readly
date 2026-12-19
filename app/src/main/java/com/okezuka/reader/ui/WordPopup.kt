package com.okezuka.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okezuka.reader.data.Card
import com.okezuka.reader.data.Repo
import com.okezuka.reader.data.Settings
import com.okezuka.reader.translate.Engine
import com.okezuka.reader.translate.Lookup
import com.okezuka.reader.translate.Speech
import com.okezuka.reader.translate.TranslationService
import com.okezuka.reader.widget.WordWidget
import kotlinx.coroutines.CancellationException

@Composable
fun WordPopup(
    tap: WordTap, srcLang: String, settings: Settings, bookTitle: String, saved: Boolean,
    rootOffset: Offset, onDismiss: () -> Unit, preset: Lookup? = null,
) {
    var result by remember(tap) { mutableStateOf(preset) }
    var error by remember(tap) { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(tap, retry) {
        if (preset != null) return@LaunchedEffect
        error = null
        if (settings.autoSpeak) Speech.speak(tap.word, srcLang.ifBlank { settings.bookLang })
        try {
            result = TranslationService.lookup(tap.word, tap.sentence, srcLang, settings.meaningLang, settings.preferOnDevice)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Lookup failed" }
    }
    val speakLang = result?.srcLang?.ifBlank { null } ?: srcLang.ifBlank { settings.bookLang }

    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { onDismiss() }) {
        Layout(
            content = {
                // bubble
                Column(
                    Modifier.shadow(18.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)).background(Ok.Surface)
                        .border(1.dp, Ok.Border, RoundedCornerShape(18.dp))
                        .clickable(remember { MutableInteractionSource() }, null) {}
                        .heightIn(max = 380.dp).verticalScroll(rememberScrollState()).padding(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { Speech.speak(tap.word, speakLang) }, modifier = Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(Ok.SurfaceHi)) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, "Listen", tint = Ok.Accent, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tap.word, fontFamily = Serif, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = Ok.Text)
                            val r = result
                            if (r != null) Text(r.meaning, color = Ok.Accent, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        }
                        result?.pos?.takeIf { it.isNotBlank() }?.let { Pill(it, Ok.TextDim, Ok.SurfaceHi) }
                    }
                    // "Add to Cards" sits right under the word so it is always visible
                    result?.let { r ->
                        Spacer(Modifier.height(10.dp))
                        Row {
                            var added by remember(tap) { mutableStateOf(saved) }
                            Button(
                                onClick = {
                                    Repo.addCard(Card(Repo.newId(), r.word, r.meaning, r.pos, tap.sentence, r.sentenceTranslation, r.srcLang, settings.meaningLang, bookTitle))
                                    added = true
                                    WordWidget.refresh(ctx)
                                },
                                enabled = !added, shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = Ok.Accent, contentColor = Ok.BgDeep, disabledContainerColor = Ok.KnownDim, disabledContentColor = Ok.Known),
                            ) {
                                Icon(if (added) Icons.Outlined.Check else Icons.Outlined.Add, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp)); Text(if (added) "In Cards" else "Add to Cards", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    val r = result
                    when {
                        error != null -> {
                            Spacer(Modifier.height(10.dp))
                            Text(error!!, color = Ok.Error, fontSize = 13.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { retry++ }) { Text("Try again", color = Ok.Accent) }
                                Spacer(Modifier.weight(1f))
                                var addedOffline by remember(tap) { mutableStateOf(saved) }
                                // save the word anyway; its meaning is filled in when the phone is online again
                                TextButton(enabled = !addedOffline, onClick = {
                                    Repo.addCard(Card(Repo.newId(), tap.word, "", "", tap.sentence, "", srcLang.ifBlank { settings.bookLang }, settings.meaningLang, bookTitle))
                                    addedOffline = true; WordWidget.refresh(ctx)
                                }) { Text(if (addedOffline) "In Cards" else "Add to Cards", color = Ok.Accent) }
                            }
                        }
                        r == null -> Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = Ok.Accent, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp)); Text("Looking it up in this sentence…", color = Ok.TextFaint, fontSize = 13.sp)
                        }
                        else -> {
                            if (r.alternatives.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text("also: " + r.alternatives.take(5).joinToString(", "), color = Ok.TextFaint, fontSize = 12.sp)
                            }
                            r.definitions.firstOrNull()?.let { d ->
                                Spacer(Modifier.height(6.dp))
                                Text(d.gloss, color = Ok.TextDim, fontSize = 13.sp, fontStyle = FontStyle.Italic)
                            }
                            if (tap.sentence.isNotBlank()) {
                                Spacer(Modifier.height(10.dp)); HorizontalDivider(color = Ok.Border); Spacer(Modifier.height(10.dp))
                                Text(highlight(tap.sentence, tap.word), color = Ok.Text, fontFamily = Serif, fontSize = 14.sp, lineHeight = 20.sp)
                                if (r.sentenceTranslation.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(highlight(r.sentenceTranslation, r.meaning), color = Ok.TextDim, fontSize = 14.sp, lineHeight = 20.sp)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (r.engine == Engine.ON_DEVICE) Icons.Outlined.OfflineBolt else Icons.Outlined.Translate, null, tint = Ok.TextFaint, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(r.engine.label, color = Ok.TextFaint, fontSize = 11.sp, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                // caret
                Box(Modifier.size(14.dp).rotate(45f).background(Ok.Surface))
            },
        ) { measurables, c ->
            val margin = 12.dp.roundToPx()
            val maxW = minOf(c.maxWidth - margin * 2, (if (c.maxWidth > 900.dp.roundToPx()) 440 else 380).dp.roundToPx())
            val bubble = measurables[0].measure(c.copy(minWidth = maxW, maxWidth = maxW, minHeight = 0))
            val caret = measurables[1].measure(c.copy(minWidth = 0, minHeight = 0))
            val gap = 10.dp.roundToPx()
            val r = tap.rect.translate(rootOffset)
            val topInset = 40.dp.roundToPx()
            val above = r.top - bubble.height - gap >= topInset
            val y = if (above) (r.top - bubble.height - gap).toInt() else (r.bottom + gap).toInt().coerceAtMost(c.maxHeight - bubble.height - margin)
            val cx = r.center.x.toInt()
            val x = (cx - bubble.width / 2).coerceIn(margin, c.maxWidth - margin - bubble.width)
            layout(c.maxWidth, c.maxHeight) {
                bubble.place(x, y)
                val caretX = (cx - caret.width / 2).coerceIn(x + 16, x + bubble.width - 16 - caret.width)
                val caretY = if (above) y + bubble.height - caret.height / 2 else y - caret.height / 2
                caret.place(caretX, caretY, zIndex = if (above) -1f else 1f)
            }
        }
    }
}

private fun highlight(s: String, w: String) = buildAnnotatedString {
    append(s)
    if (w.isNotBlank()) {
        val head = w.split(' ').first().lowercase().let { if (it.length > 4) it.take(it.length - 1) else it }
        val idx = s.lowercase().indexOf(head)
        if (idx >= 0) {
            var e = idx + head.length; while (e < s.length && s[e].isLetter()) e++
            addStyle(SpanStyle(background = Ok.AccentDim, color = Ok.Text, fontWeight = FontWeight.SemiBold), idx, e)
        }
    }
}

