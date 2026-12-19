package com.okezuka.reader.ui

import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okezuka.reader.data.Book
import com.okezuka.reader.data.BookImporter
import com.okezuka.reader.data.Repo
import com.okezuka.reader.translate.Languages
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(openBook: (String) -> Unit, openStore: () -> Unit, showMessage: (String) -> Unit) {
    val books by Repo.books.collectAsState()
    var query by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Book?>(null) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            importing = true
            scope.launch {
                runCatching { BookImporter.importUri(ctx, uri) }
                    .onSuccess { showMessage("Added \"${it.title}\"") }
                    .onFailure { showMessage(it.message ?: "Could not import this file") }
                importing = false
            }
        }
    }
    val pick = { showAdd = false; picker.launch(arrayOf("application/pdf", "application/epub+zip", "text/plain", "application/octet-stream")) }

    val filtered = books.filter { query.isBlank() || it.title.contains(query, true) || it.author.contains(query, true) }
    val current = books.filter { it.lastOpened > 0 && !it.finished }.maxByOrNull { it.lastOpened }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        modifier = Modifier.fillMaxSize().background(Ok.Bg).statusBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("My Library", fontFamily = Serif, fontSize = 30.sp, color = Ok.Text, modifier = Modifier.weight(1f))
                    Button(onClick = { showAdd = true }, shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = Ok.Accent, contentColor = Ok.BgDeep)) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Add Book", fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(12.dp))
                SearchField(query, { query = it }, "Search books")
            }
        }
        if (current != null && query.isBlank()) item(span = { GridItemSpan(maxLineSpan) }) {
            ContinueCard(current) { openBook(current.id) }
        }
        if (books.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            EmptyLibrary(onUpload = pick, onStore = openStore)
        }
        items(filtered, key = { it.id }) { b ->
            BookTile(b, onOpen = { openBook(b.id) }, onDelete = { confirmDelete = b },
                onToggleFinished = { Repo.updateBook(b.id) { it.copy(finished = !it.finished) } })
        }
    }

    if (showAdd) ModalBottomSheet(onDismissRequest = { showAdd = false }, containerColor = Ok.Surface) {
        AddBookSheet(onUpload = pick, onStore = { showAdd = false; openStore() })
    }
    if (importing) AlertDialog(onDismissRequest = {}, confirmButton = {}, containerColor = Ok.Surface,
        title = { Text("Adding book…", fontFamily = Serif) },
        text = { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(color = Ok.Accent, modifier = Modifier.size(28.dp)); Spacer(Modifier.width(14.dp)); Text("Reading the file on your phone. Large PDFs can take a minute.", color = Ok.TextDim) } })
    confirmDelete?.let { b ->
        AlertDialog(onDismissRequest = { confirmDelete = null }, containerColor = Ok.Surface,
            title = { Text("Remove \"${b.title}\"?") }, text = { Text("The book is removed from your library. Your saved cards stay.", color = Ok.TextDim) },
            confirmButton = { TextButton({ Repo.deleteBook(b.id); confirmDelete = null }) { Text("Remove", color = Ok.Error) } },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("Cancel", color = Ok.TextDim) } })
    }
}

@Composable
private fun ContinueCard(b: Book, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ok.Surface).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        BookCover(b, Modifier.width(56.dp).aspectRatio(0.68f))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("CONTINUE READING", style = SectionLabel)
            Text(b.title, color = Ok.Text, fontFamily = Serif, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Last opened " + DateUtils.getRelativeTimeSpanString(b.lastOpened), color = Ok.TextFaint, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { b.progress }, modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)),
                color = Ok.Accent, trackColor = Ok.Border, drawStopIndicator = {})
            Spacer(Modifier.height(4.dp))
            Row {
                Text("${(b.progress * 100).toInt()}% done", color = Ok.TextDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                if (b.pageCount > 0) Text("${b.page + 1} / ${b.pageCount} pages", color = Ok.TextDim, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun BookTile(b: Book, onOpen: () -> Unit, onDelete: () -> Unit, onToggleFinished: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.clickable(onClick = onOpen)) {
        Box {
            BookCover(b, Modifier.fillMaxWidth().aspectRatio(0.68f))
            val (label, color) = when {
                b.finished -> "FINISHED" to Ok.Known
                b.lastOpened == 0L -> "TO READ" to Ok.TextDim
                else -> "${(b.progress * 100).toInt()}% READ" to Ok.Accent
            }
            Pill(label, color, Color(0xCC1F1E1D), Modifier.align(Alignment.TopStart).padding(8.dp))
            Box(Modifier.align(Alignment.TopEnd)) {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Outlined.MoreHoriz, "More", tint = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(2.dp))
                }
                DropdownMenu(menu, { menu = false }, containerColor = Ok.SurfaceHi) {
                    DropdownMenuItem(text = { Text(if (b.finished) "Mark as unread" else "Mark as finished") }, onClick = { menu = false; onToggleFinished() })
                    DropdownMenuItem(text = { Text("Remove", color = Ok.Error) }, onClick = { menu = false; onDelete() })
                }
            }
            if (b.lastOpened > 0 && !b.finished) LinearProgressIndicator(progress = { b.progress },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp).height(3.dp).clip(RoundedCornerShape(50)),
                color = Ok.Accent, trackColor = Color(0x66000000), drawStopIndicator = {})
        }
        Spacer(Modifier.height(6.dp))
        Text(b.title, color = Ok.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(listOf(b.author, b.format, Languages.name(b.lang).takeIf { b.lang.isNotBlank() }).filterNotNull().filter { it.isNotBlank() }.joinToString(" · "),
            color = Ok.TextFaint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun EmptyLibrary(onUpload: () -> Unit, onStore: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ok.Surface).padding(18.dp)) {
        AddBookSheet(onUpload, onStore, inline = true)
    }
}

@Composable
private fun AddBookSheet(onUpload: () -> Unit, onStore: () -> Unit, inline: Boolean = false) {
    Column(Modifier.padding(horizontal = if (inline) 0.dp else 20.dp).padding(bottom = if (inline) 0.dp else 28.dp)) {
        Pill("BOOKS FOR YOU", Ok.Accent, Ok.AccentDim)
        Spacer(Modifier.height(10.dp))
        Text("Add your own books, read anywhere", fontFamily = Serif, fontSize = 22.sp, color = Ok.Text)
        Text("Upload PDF, EPUB or TXT files to grow your library.", color = Ok.TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        SheetOption(Icons.Outlined.CloudUpload, "Upload from files", "Choose a PDF, EPUB or TXT file", highlighted = true, onClick = onUpload)
        Spacer(Modifier.height(10.dp))
        SheetOption(Icons.Outlined.Storefront, "Book store", "Browse free classics and add them", onClick = onStore)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Icon(Icons.Outlined.Lock, null, tint = Ok.TextFaint, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(6.dp))
            Text("Your files stay only on your device.", color = Ok.TextFaint, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SheetOption(icon: ImageVector, title: String, sub: String, highlighted: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .background(if (highlighted) Ok.AccentDim else Ok.Bg)
        .border(1.dp, if (highlighted) Ok.Accent else Ok.Border, RoundedCornerShape(14.dp))
        .clickable(onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(if (highlighted) Ok.Accent else Ok.SurfaceHi), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (highlighted) Ok.BgDeep else Ok.TextDim)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Ok.Text, fontWeight = FontWeight.SemiBold)
            Text(sub, color = Ok.TextFaint, fontSize = 12.sp)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = Ok.TextFaint)
    }
}
