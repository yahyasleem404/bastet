package io.github.yahyasleem404.bastet

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalTime

private fun greeting(name: String): String {
    val part = when (LocalTime.now().hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
    return if (name.isBlank()) part else "$part, ${name.trim()}"
}

/** The picture behind the greeting. */
@Composable
private fun Backdrop(modifier: Modifier) {
    val skin = Look.skin
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun ridge(color: Color, vararg points: Pair<Float, Float>) {
            val path = Path().apply {
                moveTo(0f, h)
                points.forEach { (x, y) -> lineTo(x * w, y * h) }
                lineTo(w, h)
                close()
            }
            drawPath(path, color)
        }
        when (skin.id) {
            "winter" -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF304454), Color(0xFF1D2A37))))
                ridge(Color(0xFF3B5265), 0f to .68f, .2f to .29f, .36f to .62f, .56f to .2f, .8f to .68f, 1f to .4f)
                ridge(skin.night, 0f to .87f, .28f to .72f, .54f to .84f, 1f to .76f)
                for (i in 0 until 46) {
                    val at = Offset((i * 83 % 390) / 390f * w, (i * 47 % 190) / 190f * h)
                    drawCircle(Color.White.copy(alpha = .65f), (1 + i % 3 * .6f) * density, at)
                }
            }
            "golden" -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF352717), Color(0xFF17120C), skin.night)))
                // Restrained, architectural geometry: a warm halo and fine horizon lines.
                drawCircle(
                    color = Color(0xFFD5AA55).copy(alpha = .13f),
                    radius = h * .48f,
                    center = Offset(w * .82f, h * .05f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2f * density),
                )
                drawCircle(
                    color = Color(0xFFD5AA55).copy(alpha = .08f),
                    radius = h * .36f,
                    center = Offset(w * .82f, h * .05f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f * density),
                )
                drawLine(Color(0xFFD5AA55).copy(alpha = .22f), Offset(0f, h * .78f), Offset(w, h * .78f), 1f * density)
                drawLine(Color(0xFFD5AA55).copy(alpha = .10f), Offset(0f, h * .84f), Offset(w, h * .84f), 1f * density)
            }
            "vinyl" -> {
                val colors = listOf(0xFF8A4B2A, 0xFFD9A441, 0xFF4F5D3A, 0xFF6B2F2F, 0xFFD8C3A0, 0xFF355060).map { Color(it) }
                var x = 0f
                var i = 0
                while (x < w) {
                    val width = (12 + i * 7 % 13) * density
                    val height = h * (.34f + (i * 11 % 24) / 100f)
                    drawRect(colors[i % colors.size].copy(alpha = .55f), Offset(x, h - height), Size(width, height))
                    x += width + 3 * density
                    i++
                }
                drawRect(Color(0xFF7A4E2C), Offset(0f, h - 7 * density), Size(w, 7 * density))
            }
            else -> Unit
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, top = 28.dp, end = 24.dp, bottom = 13.dp)) {
        Text(text.uppercase(), color = Ice, fontSize = 10.sp, letterSpacing = 2.sp)
        Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = serif(25), color = Snow)
            Spacer(Modifier.weight(1f))
            Box(Modifier.width(42.dp).height(1.dp).background(Ice.copy(alpha = .55f)))
        }
    }
}

@Composable
private fun QuoteCard(quote: String, author: String, onSave: (String?, String?) -> Unit) {
    val skin = Look.skin
    val shape = RoundedCornerShape(skin.corner + 4.dp)
    var editing by remember { mutableStateOf(false) }
    var draftQuote by remember(quote) { mutableStateOf(quote) }
    var draftAuthor by remember(author) { mutableStateOf(author) }
    Surface(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp).fillMaxWidth(),
        shape = shape,
        color = skin.slate,
        contentColor = skin.snow,
        tonalElevation = 4.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, skin.accent.copy(alpha = .28f)),
    ) {
        Column(
            Modifier.background(Brush.verticalGradient(listOf(skin.slate, skin.night))).padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Text("“", style = serif(40), color = Ice, lineHeight = 42.sp)
                Text(quote, Modifier.weight(1f).padding(start = 8.dp, top = 4.dp), style = serif(20), lineHeight = 27.sp)
                TextButton(onClick = { draftQuote = quote; draftAuthor = author; editing = true }) { Text("Edit") }
            }
            Text(author, Modifier.align(Alignment.End).padding(top = 10.dp), color = skin.cardLabel, fontSize = 13.sp)
        }
    }
    if (editing) {
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Edit featured quote") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        draftQuote, { draftQuote = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Quote") }, minLines = 3, maxLines = 6,
                    )
                    OutlinedTextField(
                        draftAuthor, { draftAuthor = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Author") }, singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (draftQuote.isNotBlank()) {
                        onSave(draftQuote.trim(), draftAuthor.trim())
                        editing = false
                    }
                }, enabled = draftQuote.isNotBlank()) { Text("Save") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { onSave(null, null); editing = false }) { Text("Restore default") }
                    TextButton(onClick = { editing = false }) { Text("Cancel") }
                }
            },
        )
    }
}

@Composable
private fun Featured(album: Album, track: Track, onClick: () -> Unit) {
    val skin = Look.skin
    Row(
        Modifier.padding(horizontal = 24.dp).fillMaxWidth().clip(RoundedCornerShape(skin.corner + 4.dp))
            .background(Brush.horizontalGradient(listOf(skin.card, skin.slate))).border(
                1.dp, skin.accent.copy(alpha = .25f), RoundedCornerShape(skin.corner + 4.dp),
            ).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (skin.id == "vinyl") {
            Box(Modifier.size(96.dp).clip(CircleShape).background(Color(0xFF111111)), Alignment.Center) {
                Box(Modifier.size(80.dp).border(1.dp, Color(0xFF2A2A2A), CircleShape))
                Cover(album.id, Modifier.width(50.dp).clip(CircleShape), requestedSize = 144)
            }
        } else {
            Cover(album.id, Modifier.width(92.dp), requestedSize = 192)
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text(skin.continueLabel, color = skin.cardLabel, fontSize = 12.sp)
            Text(track.title, style = serif(22), color = skin.onCard, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${album.title} · ${album.band}", color = skin.cardMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun HomeScreen(
    library: List<Band>, name: String, playingId: Long?, state: LazyListState, collection: CollectionStore,
    query: String, onQuery: (String) -> Unit,
    openBand: (String) -> Unit, openAlbum: (Album) -> Unit, onPlay: (List<Track>, Int, Boolean) -> Unit,
    openRecap: () -> Unit, homeSectionOrder: List<String>, visibleHomeSections: Set<String>,
) {
    val context = LocalContext.current
    val skin = Look.skin
    val albums = remember(library) { library.flatMap { it.albums } }
    val favoriteArtists = remember(library, collection.data.favoriteArtists) {
        library.filter { it.name in collection.data.favoriteArtists }
    }
    val lastId = playingId
        ?: context.getSharedPreferences("bastet", Context.MODE_PRIVATE).getLong("lastTrack", -1)
    val last = remember(albums, lastId) {
        albums.firstNotNullOfOrNull { album ->
            album.tracks.indexOfFirst { it.id == lastId }.takeIf { it >= 0 }?.let { album to it }
        }
    }
    val recent = remember(albums) { albums.sortedByDescending { it.added }.take(3) }
    val quotePrefs = remember(context) { context.getSharedPreferences("bastet", Context.MODE_PRIVATE) }
    var customQuote by remember(context) { mutableStateOf(quotePrefs.getString("homeQuote", null)) }
    var customQuoteAuthor by remember(context) { mutableStateOf(quotePrefs.getString("homeQuoteAuthor", null)) }
    val defaultQuote = quoteOfTheDay()
    val quote = customQuote ?: defaultQuote.first
    val author = customQuoteAuthor ?: defaultQuote.second
    val daily = rememberAlbumOfTheDay(albums)
    val search = query.trim()
    val bands = remember(library, search) {
        if (search.isEmpty()) emptyList() else library.asSequence()
            .filter { it.name.contains(search, ignoreCase = true) }.take(10).toList()
    }
    val found = remember(albums, search) {
        if (search.isEmpty()) emptyList() else albums.asSequence()
            .filter { it.title.contains(search, ignoreCase = true) }.take(15).toList()
    }
    val songs = remember(albums, search) {
        if (search.isEmpty()) emptyList() else albums.asSequence()
            .flatMap { album -> album.tracks.asSequence().mapIndexed { index, track -> Triple(album, index, track) } }
            .filter { it.third.title.contains(search, ignoreCase = true) }.take(30).toList()
    }

    LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            val frame = if (skin.id == "grimoire") {
                Modifier.padding(14.dp).border(1.dp, skin.coverBorder!!).padding(4.dp).border(1.dp, skin.coverBorder)
            } else Modifier
            Box(frame.fillMaxWidth()) {
                Backdrop(Modifier.matchParentSize())
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 20.dp)) {
                    Text(greeting(name), style = serif(30), lineHeight = 36.sp)
                    val owned = count(albums.size, "album")
                    Text(
                        if (skin.id == "grimoire") "Being a collection of $owned" else "$owned on your shelf",
                        color = Ice, fontSize = 13.sp,
                    )
                    OutlinedTextField(
                        query, onQuery, Modifier.fillMaxWidth().padding(top = 14.dp),
                        singleLine = true, shape = RoundedCornerShape(skin.corner * 2),
                        placeholder = { Text("Search bands, albums, songs") },
                        trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { onQuery("") }) { Text("Clear") } },
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = skin.night.copy(alpha = .8f),
                            focusedContainerColor = skin.night.copy(alpha = .9f),
                        ),
                    )
                }
            }
        }
        if (search.isNotEmpty()) {
            if (bands.isEmpty() && found.isEmpty() && songs.isEmpty()) {
                item { Text("Nothing matches that.", Modifier.padding(24.dp), color = Mist) }
            }
            items(bands) { ResultRow(it.name, "Artist") { openBand(it.name) } }
            items(found) { ResultRow(it.title, "Album · ${it.band}") { openAlbum(it) } }
            items(songs) { (album, index, track) ->
                ResultRow(track.title, "Song · ${album.band}") { onPlay(album.tracks, index, false) }
            }
        } else {
            homeSectionOrder.filter { it in visibleHomeSections }.forEach { section ->
                when (section) {
                    "quote" -> item(key = "home_quote") {
                        QuoteCard(quote, author) { text, byline ->
                            customQuote = text
                            customQuoteAuthor = byline
                            quotePrefs.edit().apply {
                                if (text == null) remove("homeQuote") else putString("homeQuote", text)
                                if (byline == null) remove("homeQuoteAuthor") else putString("homeQuoteAuthor", byline)
                            }.apply()
                        }
                    }
                    "album_of_day" -> if (daily != null) item(key = "home_album_of_day") {
                        Row(
                            Modifier.padding(horizontal = 24.dp).padding(bottom = 14.dp).fillMaxWidth()
                                .clip(RoundedCornerShape(skin.corner)).background(skin.card)
                                .clickable { openAlbum(daily) }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Cover(daily.id, Modifier.width(72.dp), requestedSize = 192)
                            Column(Modifier.padding(start = 14.dp)) {
                                Text("Album of the day", color = skin.cardLabel, fontSize = 12.sp)
                                Text(daily.title, style = serif(20), color = skin.onCard, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(daily.band, color = skin.cardMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    "continue_listening" -> if (last != null) item(key = "home_continue_listening") {
                        Featured(last.first, last.first.tracks[last.second]) {
                            if (playingId != lastId) onPlay(last.first.tracks, last.second, false)
                            else openAlbum(last.first)
                        }
                    }
                    "recently_added" -> item(key = "home_recently_added") {
                        SectionTitle(skin.recentLabel)
                        Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (i in 0 until 3) {
                                val album = recent.getOrNull(i)
                                if (album == null) Spacer(Modifier.weight(1f))
                                else Column(Modifier.weight(1f).clickable { openAlbum(album) }) {
                                    Cover(album.id, Modifier.fillMaxWidth())
                                    Text(album.title, Modifier.padding(top = 6.dp), style = serif(16), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(album.band, color = Mist, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    "wrapped" -> item(key = "home_wrapped") {
                        OutlinedButton(onClick = openRecap, Modifier.padding(horizontal = 24.dp).padding(top = 20.dp).fillMaxWidth()) {
                            Text("Your Bastet Wrapped")
                        }
                    }
                    "favorite_artists" -> if (favoriteArtists.isNotEmpty()) item(key = "home_favorite_artists") {
                        SectionTitle("Favorite artists")
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            favoriteArtists.forEach { artist ->
                                Column(
                                    Modifier.width(96.dp).clickable { openBand(artist.name) },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Cover(artist.albums.last().id, Modifier.width(76.dp), requestedSize = 192)
                                    Text(
                                        artist.name,
                                        Modifier.padding(top = 6.dp),
                                        style = serif(15),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(title: String, detail: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 10.dp)) {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, color = Mist, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
