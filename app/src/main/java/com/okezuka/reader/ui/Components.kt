package com.okezuka.reader.ui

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.okezuka.reader.data.Book
import com.okezuka.reader.translate.Language
import com.okezuka.reader.translate.Languages
import java.io.File
import kotlin.math.abs

private val coverPalettes = listOf(
    Color(0xFF5B4636) to Color(0xFF2E241C), Color(0xFF3F5A4A) to Color(0xFF1F2E26), Color(0xFF4A4A6A) to Color(0xFF24243A),
    Color(0xFF7A4B3A) to Color(0xFF3A221A), Color(0xFF3D5566) to Color(0xFF1C2A33), Color(0xFF6B5A3A) to Color(0xFF332A1A),
)

@Composable
fun BookCover(book: Book, modifier: Modifier = Modifier) {
    val model: Any? = book.coverPath?.let { File(it) } ?: book.coverUrl
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Ok.Surface)) {
        GeneratedCover(book.title, book.author, Modifier.fillMaxSize())
        if (model != null) AsyncImage(model = model, contentDescription = book.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

@Composable
fun GeneratedCover(title: String, author: String, modifier: Modifier = Modifier) {
    val (a, b) = coverPalettes[abs(title.hashCode()) % coverPalettes.size]
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.background(Brush.verticalGradient(listOf(a, b))).padding(maxOf(4f, 10f).dp)) {
        val scale = (maxWidth.value / 140f).coerceIn(0.3f, 1.3f)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(6.dp))
            Text(title, color = Color(0xFFF5F0E6), fontFamily = Serif, fontSize = (15 * scale).sp, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis, lineHeight = (18 * scale).sp)
            Text(author.uppercase(), color = Color(0xB3F5F0E6), fontSize = (8 * scale).sp, letterSpacing = 1.sp, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

@Composable
fun LanguageRow(lang: Language, selected: Boolean, badge: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (selected) Ok.AccentDim else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick, colors = RadioButtonDefaults.colors(selectedColor = Ok.Accent, unselectedColor = Ok.TextFaint))
        Text(lang.flag, fontSize = 20.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(lang.name, color = Ok.Text, fontSize = 15.sp)
            if (lang.native.isNotBlank() && lang.native != lang.name) Text(lang.native, color = Ok.TextFaint, fontSize = 12.sp)
        }
        if (badge != null) Text(badge, color = Ok.TextFaint, fontSize = 11.sp,
            modifier = Modifier.border(1.dp, Ok.Border, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth().heightIn(min = 48.dp), singleLine = true,
        placeholder = { Text(hint, color = Ok.TextFaint) },
        leadingIcon = { Icon(Icons.Outlined.Search, null, tint = Ok.TextFaint) },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Ok.Accent, unfocusedBorderColor = Ok.Border,
            focusedContainerColor = Ok.Surface, unfocusedContainerColor = Ok.Surface, cursorColor = Ok.Accent,
        ),
    )
}

@Composable
fun LanguagePickerDialog(title: String, current: String, allowAuto: Boolean = false, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val list = remember(q) {
        val all = Languages.all
        if (q.isBlank()) Languages.popular.map { Languages.byCode(it) } + all.filter { it.code !in Languages.popular }
        else all.filter { it.name.contains(q, true) || it.native.contains(q, true) || it.code.equals(q, true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Ok.Surface,
        title = { Text(title, fontFamily = Serif) },
        text = {
            Column {
                SearchField(q, { q = it }, "Search ${Languages.all.size} languages")
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.height(420.dp)) {
                    if (allowAuto && q.isBlank()) item {
                        LanguageRow(Language("", "Auto-detect"), current.isBlank()) { onPick("") }
                    }
                    items(list, key = { it.code }) { l -> LanguageRow(l, l.code == current) { onPick(l.code) } }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close", color = Ok.Accent) } },
    )
}

@Composable
fun Pill(text: String, color: Color = Ok.TextDim, bg: Color = Ok.Surface, modifier: Modifier = Modifier) {
    Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp,
        modifier = modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 7.dp, vertical = 2.dp))
}

@Composable
fun Dot(color: Color) = Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(color))
