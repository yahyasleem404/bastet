package io.github.yahyasleem404.bastet

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import kotlinx.coroutines.launch

@Composable
fun ArtistsScreen(
    library: List<Band>, state: LazyListState, collection: CollectionStore, open: (String) -> Unit,
) {
    val albums = remember(library) { library.sumOf { it.albums.size } }
    val letters = remember(library) {
        library.map { artistLetter(it.name) }.distinct().sortedBy { if (it == "#") "ZZ" else it }
    }
    val artistIndexes = remember(library) {
        library.mapIndexed { index, band -> artistLetter(band.name) to index }
            .distinctBy { it.first }.toMap()
    }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().padding(end = 28.dp), state,
            contentPadding = PaddingValues(start = 24.dp, end = 12.dp),
        ) {
            item { Header("Artists", "${count(library.size, "artist")} · ${count(albums, "album")}") }
            items(library, key = { it.name }) { band ->
                Column {
                    Row(
                        Modifier.fillMaxWidth().animateContentSize(tween(240, easing = FastOutSlowInEasing)).clickable { open(band.name) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Cover(band.albums.last().id, Modifier.width(48.dp), requestedSize = 144)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(band.name, style = serif(21), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            NoteButton(collection.data.notes["artist:${band.name}"].orEmpty()) {
                                collection.setNote("artist:${band.name}", it)
                            }
                        }
                        FavoriteButton(band.name in collection.data.favoriteArtists, band.name) {
                            collection.toggleArtist(band.name)
                        }
                        Text(count(band.albums.size, "album"), color = Mist, fontSize = 13.sp)
                    }
                    HorizontalDivider(color = Line)
                }
            }
        }
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(28.dp).padding(vertical = 8.dp)
                .clip(RoundedCornerShape(16.dp)).background(Slate.copy(alpha = 0.55f))
                .pointerInput(letters, artistIndexes) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fun jumpTo(y: Float) {
                            val index = ((y / size.height) * letters.size).toInt().coerceIn(0, letters.lastIndex)
                            artistIndexes[letters[index]]?.let { target ->
                                scope.launch { state.scrollToItem(target + 1) }
                            }
                        }
                        jumpTo(down.position.y)
                        while (true) {
                            val event = awaitPointerEvent()
                            jumpTo(event.changes.first().position.y)
                            if (event.changes.none { it.pressed }) break
                        }
                    }
                },
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            letters.forEach { letter ->
                Text(letter, color = Ice, fontSize = 9.sp, lineHeight = 10.sp)
            }
        }
    }
}

private fun artistLetter(name: String): String = name.firstOrNull()?.uppercaseChar()
    ?.takeIf { it in 'A'..'Z' }?.toString() ?: "#"

@Composable
private fun AlbumTile(album: Album, detail: String, onClick: () -> Unit) {
    Column(Modifier.animateContentSize(tween(260, easing = FastOutSlowInEasing)).clickable(onClick = onClick)) {
        Cover(album.id, Modifier.fillMaxWidth())
        Text(album.title, Modifier.padding(top = 8.dp), style = serif(17), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, color = Mist, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TileGrid(state: LazyGridState, content: LazyGridScope.() -> Unit) {
    LazyVerticalGrid(
        GridCells.Adaptive(140.dp), Modifier.fillMaxSize(), state,
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        content = content,
    )
}

@Composable
fun AlbumsScreen(
    library: List<Band>, state: LazyGridState, sort: Int, onSort: (Int) -> Unit, open: (Album) -> Unit,
) {
    val all = remember(library) { library.flatMap { it.albums } }
    val sorted = remember(all, sort) {
        when (sort) {
            1 -> all.sortedWith(
                compareBy<Album> { it.year == 0 }.thenBy { it.year }.thenBy { it.title.lowercase() }
            )
            2 -> all.sortedByDescending { it.added }
            else -> all.sortedBy { it.title.lowercase() }
        }
    }
    TileGrid(state) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Header("Albums", count(all.size, "album"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("A to Z", "Year", "Newly added").forEachIndexed { i, label ->
                        FilterChip(selected = sort == i, onClick = { onSort(i) }, label = { Text(label) })
                    }
                }
            }
        }
        items(sorted, key = { it.key }) { album ->
            val detail = buildList {
                add(album.band)
                if (album.year > 0) add(album.year.toString())
                add(album.durationLabel)
            }.joinToString(" · ")
            AlbumTile(album, detail) { open(album) }
        }
    }
}

@Composable
fun BandScreen(
    band: Band, onPlay: (List<Track>, Int, Boolean) -> Unit,
    collection: CollectionStore, open: (Long) -> Unit,
) {
    val discography = remember(band.albums) {
        band.albums.sortedWith(
            compareBy<Album> { it.year == 0 }.thenBy { it.year }.thenBy { it.title.lowercase() }
        )
    }
    val tracks = remember(discography) { discography.flatMap { it.tracks } }
    val years = remember(discography) { discography.map { it.year }.filter { it > 0 } }
    val span = when {
        years.isEmpty() -> ""
        years.min() == years.max() -> " · ${years.min()}"
        else -> " · ${years.min()} to ${years.max()}"
    }
    val minutes = remember(tracks) { tracks.sumOf { it.durationMs } / 60000 }
    TileGrid(rememberLazyGridState()) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                discography.lastOrNull()?.let { album ->
                    Cover(album.id, Modifier.padding(top = 16.dp).fillMaxWidth(0.7f).align(Alignment.CenterHorizontally))
                }
                Header(band.name, "${count(band.albums.size, "album")} · ${count(tracks.size, "track")} · $minutes min$span", "ARTIST");
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        NoteButton(collection.data.notes["artist:${band.name}"].orEmpty()) {
                            collection.setNote("artist:${band.name}", it)
                        }
                    }
                    FavoriteButton(band.name in collection.data.favoriteArtists, band.name) {
                        collection.toggleArtist(band.name)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { onPlay(tracks, 0, false) }, Modifier.weight(1f)) { Text("Play all") }
                    OutlinedButton(onClick = { onPlay(tracks, 0, true) }, Modifier.weight(1f)) { Text("Shuffle") }
                }
                Text("Discography", Modifier.padding(top = 20.dp), style = serif(22))
            }
        }
        items(discography, key = { it.id }) { album ->
            val metadata = buildList {
                if (album.year > 0) add(album.year.toString())
                add(album.durationLabel)
                add(count(album.tracks.size, "track"))
            }.joinToString(" · ")
            AlbumTile(album, metadata) { open(album.id) }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { MissingAlbums(band) }
    }
}

@Composable
fun AlbumScreen(album: Album, onPlay: (List<Track>, Int, Boolean) -> Unit, collection: CollectionStore, player: Player?) {
    val tint = rememberTint(album.id)
    Tinted(tint) {
        LazyColumn(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tint.wash, Night))),
            contentPadding = PaddingValues(horizontal = 24.dp),
        ) {
            item {
                val metadata = buildList {
                    add(album.band)
                    if (album.year > 0) add(album.year.toString())
                    add(album.durationLabel)
                }.joinToString(" · ")
                Header(album.title, metadata, "ALBUM DETAILS")
                Cover(album.id, Modifier.width(236.dp))
                NoteButton(collection.data.notes["album:${album.key}"].orEmpty()) {
                    collection.setNote("album:${album.key}", it)
                }
                Button(
                    onClick = { onPlay(album.tracks, 0, false) },
                    Modifier.fillMaxWidth().padding(vertical = 12.dp).height(52.dp),
                ) { Text("Play the whole album") }
            }
            itemsIndexed(album.tracks, key = { _, t -> t.id }) { index, track ->
                Column {
                    Row(Modifier.fillMaxWidth().animateContentSize(tween(220)).clickable { onPlay(album.tracks, index, false) }.padding(top = 14.dp)) {
                        Text("${index + 1}. ${track.title}", Modifier.weight(1f).padding(end = 12.dp))
                        Text(clock(track.durationMs), color = Mist)
                    }
                    NoteButton(collection.data.notes["song:${track.id}"].orEmpty()) {
                        collection.setNote("song:${track.id}", it)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FavoriteButton(track.id in collection.data.favoriteSongs, track.title) {
                            collection.toggleSong(track.id)
                        }
                        PlaylistButton(track.id, collection)
                        TrackQueueActions(track, player)
                    }
                    HorizontalDivider(color = Line)
                }
            }
        }
    }
}

@Composable
fun FoldersScreen(tracks: List<Track>, chosen: Set<String>, onChange: (Set<String>) -> Unit, done: () -> Unit) {
    val folders = folderCounts(tracks)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 24.dp)) {
        item {
            Header("Music folders", if (chosen.isEmpty()) "Showing all music. Tick folders to narrow it." else "${count(chosen.size, "folder")} chosen")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = done) { Text("Done") }
                TextButton(onClick = { onChange(emptySet()) }) { Text("Show all music") }
            }
        }
        items(folders, key = { it.first }) { (folder, n) ->
            val volume = folder.substringBefore(':')
            val parts = folder.substringAfter(':').trimEnd('/').split('/')
            val inherited = chosen.any { it != folder && folder.startsWith(it) }
            val ticked = inherited || folder in chosen
            fun toggle() {
                onChange(if (ticked) chosen - folder else chosen.filterNot { it.startsWith(folder) }.toSet() + folder)
            }
            Row(
                Modifier.fillMaxWidth().clickable(enabled = !inherited) { toggle() }
                    .padding(start = (16 * (parts.size - 1).coerceAtMost(5)).dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(ticked, onCheckedChange = { toggle() }, enabled = !inherited)
                val card = if (volume == "external_primary") "" else " (SD card)"
                Text(parts.last() + card, Modifier.weight(1f).padding(horizontal = 8.dp))
                Text("$n", color = Mist, fontSize = 13.sp)
            }
        }
    }
}
