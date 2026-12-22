package io.github.yahyasleem404.bastet

import android.content.ContentUris
import android.graphics.Bitmap
import android.provider.MediaStore
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Night = Color(0xFF0D1217)
private val Slate = Color(0xFF161E26)
private val Line = Color(0xFF222D37)
private val Snow = Color(0xFFDCE4EA)
private val Mist = Color(0xFF8D9DAC)
private val Ice = Color(0xFFA9CBE0)

private fun serif(size: Int) = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = size.sp)

@Composable
fun BastetApp(
    library: List<Band>?, allowed: Boolean, player: Player?,
    onAllow: () -> Unit, onPlay: (List<Track>, Int) -> Unit,
) {
    var bandName by rememberSaveable { mutableStateOf<String?>(null) }
    var albumId by rememberSaveable { mutableStateOf<Long?>(null) }
    val band = library?.find { it.name == bandName }
    val album = band?.albums?.find { it.id == albumId }

    BackHandler(enabled = bandName != null) {
        if (albumId != null) albumId = null else bandName = null
    }

    MaterialTheme(colorScheme = darkColorScheme(background = Night, surface = Night, primary = Ice, onPrimary = Night)) {
        Surface(Modifier.fillMaxSize(), color = Night, contentColor = Snow) {
            Column(Modifier.safeDrawingPadding()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        !allowed -> Message("Bastet needs access to your music files.", "Allow access", onAllow)
                        library == null -> Message("Reading your shelf…")
                        library.isEmpty() -> Message("No music found on this phone yet.")
                        album != null -> AlbumScreen(band, album, onPlay)
                        band != null -> BandScreen(band) { albumId = it }
                        else -> LibraryScreen(library) { bandName = it; albumId = null }
                    }
                }
                if (player != null) MiniPlayer(player)
            }
        }
    }
}

@Composable
private fun Message(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = serif(24))
        if (action != null) Button(onClick = onAction, Modifier.padding(top = 20.dp)) { Text(action) }
    }
}

@Composable
private fun Header(title: String, detail: String, kicker: String? = null) {
    Column(Modifier.padding(top = 28.dp, bottom = 16.dp)) {
        if (kicker != null) Text(kicker, color = Ice, fontSize = 13.sp)
        Text(title, style = serif(38), lineHeight = 44.sp)
        Text(detail, color = Mist, fontSize = 13.sp)
    }
}

private fun count(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"

@Composable
private fun LibraryScreen(library: List<Band>, open: (String) -> Unit) {
    val albums = library.sumOf { it.albums.size }
    val tracks = library.sumOf { b -> b.albums.sumOf { it.tracks.size } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 24.dp)) {
        item { Header("Your library", "${count(albums, "album")} · ${count(tracks, "track")}", "Bastet") }
        items(library, key = { it.name }) { band ->
            Row(
                Modifier.fillMaxWidth().clickable { open(band.name) }.padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(band.name, Modifier.weight(1f), style = serif(21), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(count(band.albums.size, "album"), color = Mist, fontSize = 13.sp)
            }
            HorizontalDivider(color = Line)
        }
    }
}

@Composable
private fun BandScreen(band: Band, open: (Long) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 24.dp)) {
        item { Header(band.name, "${count(band.albums.size, "album")}, oldest first") }
        items(band.albums, key = { it.id }) { album ->
            Row(
                Modifier.fillMaxWidth().clickable { open(album.id) }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(album.id, 64.dp)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(album.title, style = serif(20))
                    val year = if (album.year > 0) "${album.year} · " else ""
                    Text(year + count(album.tracks.size, "track"), color = Mist, fontSize = 12.sp)
                }
            }
            HorizontalDivider(color = Line)
        }
    }
}

@Composable
private fun AlbumScreen(band: Band, album: Album, onPlay: (List<Track>, Int) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 24.dp)) {
        item {
            Header(album.title, band.name + if (album.year > 0) " · ${album.year}" else "")
            Cover(album.id, 200.dp)
            Button(
                onClick = { onPlay(album.tracks, 0) },
                Modifier.fillMaxWidth().padding(vertical = 16.dp).height(52.dp),
            ) { Text("Play the whole album") }
        }
        itemsIndexed(album.tracks, key = { _, t -> t.id }) { index, track ->
            Row(Modifier.fillMaxWidth().clickable { onPlay(album.tracks, index) }.padding(vertical = 14.dp)) {
                Text("${index + 1}. ${track.title}", Modifier.weight(1f).padding(end = 12.dp))
                val seconds = track.durationMs / 1000
                Text("%d:%02d".format(seconds / 60, seconds % 60), color = Mist)
            }
            HorizontalDivider(color = Line)
        }
    }
}

@Composable
private fun Cover(albumId: Long, size: Dp) {
    val context = LocalContext.current
    val art by produceState<Bitmap?>(null, albumId) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val uri = ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, albumId)
                context.contentResolver.loadThumbnail(uri, Size(600, 600), null)
            }.getOrNull()
        }
    }
    val shape = Modifier.size(size).clip(RoundedCornerShape(6.dp))
    val bitmap = art
    if (bitmap != null) Image(bitmap.asImageBitmap(), null, shape, contentScale = ContentScale.Crop)
    else Box(shape.background(Color(0xFF2B3A48)))
}

@Composable
private fun MiniPlayer(player: Player) {
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var playing by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        fun read() {
            title = player.mediaMetadata.title?.toString().orEmpty()
            artist = player.mediaMetadata.artist?.toString().orEmpty()
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
        }
        val listener = object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) = read()
        }
        read()
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    if (title.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().background(Slate).padding(start = 24.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
            Text(artist, maxLines = 1, color = Mist, fontSize = 12.sp)
        }
        TextButton(onClick = { player.seekToPrevious() }) { Text("Prev") }
        TextButton(onClick = {
            if (playing) player.pause() else {
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0, 0L)
                player.play()
            }
        }) { Text(if (playing) "Pause" else "Play") }
        TextButton(onClick = { player.seekToNext() }) { Text("Next") }
    }
}
