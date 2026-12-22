package com.har.holybible

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Gold = Color(0xFFD6AE63)
private val Forest = Color(0xFF241B18)
private val Cream = Color(0xFFF4EBDD)
private val Muted = Color(0xFFB7A99A)
private val Cocoa = Color(0xFF171210)
private val Panel = Color(0xFF2B211D)

private data class Verse(val number: Int, val text: String)
private data class Chapter(val number: Int, val verses: List<Verse>)
private data class BibleBook(val id: Int, val name: String, val chapters: List<Chapter>)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { HolyBibleApp() }
    }
}

private fun readBible(context: Context): List<BibleBook> {
    val raw = context.assets.open("bible.json").bufferedReader().use { it.readText() }
    val root = JSONObject(raw)
    val array = root.getJSONArray("books")
    return (0 until array.length()).map { i ->
        val book = array.getJSONObject(i)
        val chapterArray = book.getJSONArray("chapters")
        BibleBook(
            book.getInt("id"),
            book.getString("name"),
            (0 until chapterArray.length()).map { c ->
                val chapter = chapterArray.getJSONObject(c)
                val verses = chapter.getJSONArray("verses")
                Chapter(chapter.getInt("chapter"), (0 until verses.length()).map { v ->
                    val verse = verses.getJSONObject(v)
                    Verse(verse.getInt("verse"), verse.getString("text"))
                })
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HolyBibleApp() {
    val context = LocalContext.current
    // Parse the complete offline Bible on a background thread to avoid blocking UI frames.
    val booksState = produceState<List<BibleBook>?>(initialValue = null, context) {
        value = withContext(Dispatchers.IO) {
            runCatching { readBible(context) }.getOrDefault(emptyList())
        }
    }
    val books = booksState.value
    val prefs = remember { context.getSharedPreferences("holy_bible", Context.MODE_PRIVATE) }
    var dark by remember { mutableStateOf(prefs.getBoolean("dark", true)) }
    var query by remember { mutableStateOf("") }
    var selectedBook by remember { mutableStateOf<BibleBook?>(null) }
    var selectedChapter by remember { mutableStateOf<Chapter?>(null) }
    var fontSize by remember { mutableFloatStateOf(prefs.getFloat("font_size", 19f)) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()) }

    val colors = if (dark) darkColorScheme(primary = Gold, secondary = Gold, background = Cocoa, surface = Panel, onSurface = Cream, onBackground = Cream)
    else lightColorScheme(primary = Forest, secondary = Gold, background = Cream, surface = Color(0xFFFFFCF6), onSurface = Forest, onBackground = Forest)

    MaterialTheme(colorScheme = colors) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("HOLY BIBLE PREMIUM", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text("A QUIET PLACE FOR THE WORD", fontSize = 9.sp, color = Gold, letterSpacing = 2.sp)
                        }
                    },
                    navigationIcon = {
                        if (selectedBook != null) IconButton(onClick = { selectedBook = null; selectedChapter = null }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = { dark = !dark; prefs.edit().putBoolean("dark", dark).apply() }) {
                            Icon(Icons.Default.Settings, contentDescription = "Toggle theme")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            }
        ) { padding ->
            when {
                books == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Gold)
                }
                books.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text("Bible text could not be loaded. Please rebuild the complete offline edition.")
                }
                selectedBook != null && selectedChapter != null -> ReaderScreen(
                    book = selectedBook!!,
                    chapter = selectedChapter!!,
                    favorites = favorites,
                    onFavorite = { key ->
                        favorites = if (key in favorites) favorites - key else favorites + key
                        prefs.edit().putStringSet("favorites", favorites).apply()
                    },
                    fontSize = fontSize,
                    onFontSize = { fontSize = it; prefs.edit().putFloat("font_size", it).apply() },
                    modifier = Modifier.padding(padding)
                )
                selectedBook != null -> ChaptersScreen(selectedBook!!, onSelect = { selectedChapter = it }, modifier = Modifier.padding(padding))
                else -> BooksScreen(
                    books = books,
                    query = query,
                    onQuery = { query = it },
                    onSelect = { selectedBook = it },
                    modifier = Modifier.padding(padding)
                )
            }
        }
    }
}

@Composable
private fun BooksScreen(books: List<BibleBook>, query: String, onQuery: (String) -> Unit, onSelect: (BibleBook) -> Unit, modifier: Modifier = Modifier) {
    val filtered = remember(books, query) { books.filter { it.name.contains(query, ignoreCase = true) } }
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 18.dp),
        contentPadding = PaddingValues(top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp)).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("WELCOME TO THE WORD", color = Gold, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Text("Find peace in\nevery page.", color = Cream, fontFamily = FontFamily.Serif, fontSize = 27.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(9.dp))
                        Text("World English Bible • Read offline", color = Color(0xFFE7DCCB), fontSize = 11.sp)
                    }
                    Image(painterResource(R.drawable.bible_icon), contentDescription = "Bible and cross", modifier = Modifier.size(96.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("66 BOOKS")
                    Pill("1,189 CHAPTERS")
                    Pill("OFFLINE")
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Find a book") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(15.dp)
            )
        }
        item {
            Text("EXPLORE THE SCRIPTURES", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("OLD TESTAMENT" to "39 books", "NEW TESTAMENT" to "27 books").forEach { item ->
                    Column(Modifier.weight(1f).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp)).padding(13.dp)) {
                        Text(item.first, color = Gold, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Text(item.second, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("ALL BOOKS", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
        }
        items(filtered, key = { it.id }, contentType = { "book" }) { book ->
            Card(
                onClick = { onSelect(book) },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(43.dp).background(Color(0xFF49372A), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                        Text(book.id.toString().padStart(2, '0'), color = Gold, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Text(book.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text("${book.chapters.size} chapters • ${if (book.id <= 39) "Old Testament" else "New Testament"}", color = Muted, fontSize = 12.sp)
                    }
                    Text("›", color = Gold, fontSize = 28.sp)
                }
            }
        }
    }
}

@Composable
private fun Pill(label: String) {
    Text(label, color = Color.White, fontSize = 9.sp, letterSpacing = 1.sp, modifier = Modifier.background(Color(0xFF34483D), RoundedCornerShape(40.dp)).padding(horizontal = 10.dp, vertical = 7.dp))
}

@Composable
private fun ChaptersScreen(book: BibleBook, onSelect: (Chapter) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(20.dp)) {
        Text(book.name, fontFamily = FontFamily.Serif, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(if (book.id <= 39) "OLD TESTAMENT" else "NEW TESTAMENT", color = Gold, letterSpacing = 2.sp, fontSize = 11.sp)
        Spacer(Modifier.height(18.dp))
        Text("CHOOSE A CHAPTER", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            items(book.chapters.chunked(4), key = { group -> group.first().number }, contentType = { "chapter-row" }) { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    group.forEach { chapter ->
                        Card(
                            onClick = { onSelect(chapter) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(13.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                                Text(chapter.number.toString(), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            }
                        }
                    }
                    repeat(4 - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun ReaderScreen(
    book: BibleBook,
    chapter: Chapter,
    favorites: Set<String>,
    onFavorite: (String) -> Unit,
    fontSize: Float,
    onFontSize: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(book.name, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("Chapter ${chapter.number}", fontFamily = FontFamily.Serif, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("Take your time. Reflect on each verse.", color = Muted, fontSize = 11.sp)
            }
            TextButton(onClick = { onFontSize((fontSize - 1f).coerceAtLeast(14f)) }) { Text("A−") }
            TextButton(onClick = { onFontSize((fontSize + 1f).coerceAtMost(30f)) }) { Text("A+") }
        }
        HorizontalDivider(color = Gold.copy(alpha = 0.35f))
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 18.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(chapter.verses, key = { it.number }, contentType = { "verse" }) { verse ->
                val key = "${book.id}:${chapter.number}:${verse.number}"
                val saved = key in favorites
                Row(verticalAlignment = Alignment.Top) {
                    Text(verse.number.toString(), color = Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.width(30.dp).padding(top = 4.dp))
                    Text(verse.text, modifier = Modifier.weight(1f), fontFamily = FontFamily.Serif, fontSize = fontSize.sp, lineHeight = (fontSize * 1.55f).sp)
                    IconButton(onClick = { onFavorite(key) }, modifier = Modifier.size(32.dp)) {
                        Icon(if (saved) Icons.Default.Star else Icons.Default.Bookmark, contentDescription = "Bookmark verse", tint = if (saved) Gold else Muted)
                    }
                }
            }
        }
    }
}
