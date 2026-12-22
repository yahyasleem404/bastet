package io.github.yahyasleem404.bastet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ArtistsScreen(library: List<Band>, state: LazyListState, open: (String) -> Unit) {
    val albums = library.sumOf { it.albums.size }
    LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(horizontal = 24.dp)) {
        item { Header("Artists", "${count(library.size, "artist")} · ${count(albums, "album")}") }
        items(library, key = { it.name }) { band ->
            Row(
                Modifier.fillMaxWidth().clickable { open(band.name) }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(band.albums.last().id, Modifier.width(48.dp))
                Text(
                    band.name, Modifier.weight(1f).padding(horizontal = 14.dp),
                    style = serif(21), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(count(band.albums.size, "album"), color = Mist, fontSize = 13.sp)
            }
            HorizontalDivider(color = Line)
        }
    }
}

@Composable
private fun AlbumTile(album: Album, detail: String, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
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
    val all = library.flatMap { it.albums }
    val sorted = when (sort) {
        1 -> all.sortedWith(compareBy<Album> { it.year }.thenBy { it.title })
        2 -> all.sortedByDescending { it.added }
        else -> all.sortedBy { it.title.lowercase() }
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
        items(sorted, key = { it.key }) { album -> AlbumTile(album, album.band) { open(album) } }
    }
}

@Composable
fun BandScreen(
    band: Band, onPlay: (List<Track>, Int, Boolean) -> Unit,
    collection: CollectionStore, open: (Long) -> Unit,
) {
    val tracks = band.tracks
    val years = band.albums.map { it.year }.filter { it > 0 }
    val span = when {
        years.isEmpty() -> ""
        years.min() == years.max() -> " · ${years.min()}"
        else -> " · ${years.min()} to ${years.max()}"
    }
    val minutes = tracks.sumOf { it.durationMs } / 60000
    TileGrid(rememberLazyGridState()) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Cover(band.albums.last().id, Modifier.padding(top = 16.dp).fillMaxWidth(0.7f).align(Alignment.CenterHorizontally))
                Header(band.name, "${count(band.albums.size, "album")} · ${count(tracks.size, "track")} · $minutes min$span")
                Row {
                    TextButton(onClick = { collection.toggleArtist(band.name) }) {
                        Text(if (band.name in collection.data.favoriteArtists) "♥ Favorite artist" else "♡ Favorite artist")
                    }
                    NoteButton(collection.data.notes["artist:${band.name}"].orEmpty()) {
                        collection.setNote("artist:${band.name}", it)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { onPlay(tracks, 0, false) }, Modifier.weight(1f)) { Text("Play all") }
                    OutlinedButton(onClick = { onPlay(tracks, 0, true) }, Modifier.weight(1f)) { Text("Shuffle") }
                }
                Text("Discography", Modifier.padding(top = 20.dp), style = serif(22))
            }
        }
        items(band.albums, key = { it.id }) { album ->
            val year = if (album.year > 0) "${album.year} · " else ""
            AlbumTile(album, year + count(album.tracks.size, "track")) { open(album.id) }
        }
    }
}

@Composable
fun AlbumScreen(album: Album, onPlay: (List<Track>, Int, Boolean) -> Unit, collection: CollectionStore) {
    val tint = rememberTint(album.id)
    Tinted(tint) {
        LazyColumn(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tint.wash, Night))),
            contentPadding = PaddingValues(horizontal = 24.dp),
        ) {
            item {
                Header(album.title, album.band + if (album.year > 0) " · ${album.year}" else "")
                Cover(album.id, Modifier.width(220.dp))
                Row(Modifier.padding(top = 8.dp)) {
                    NoteButton(collection.data.notes["album:${album.key}"].orEmpty()) {
                        collection.setNote("album:${album.key}", it)
                    }
                }
                Button(
                    onClick = { onPlay(album.tracks, 0, false) },
                    Modifier.fillMaxWidth().padding(vertical = 12.dp).height(52.dp),
                ) { Text("Play the whole album") }
            }
            itemsIndexed(album.tracks, key = { _, t -> t.id }) { index, track ->
                Column {
                    Row(Modifier.fillMaxWidth().clickable { onPlay(album.tracks, index, false) }.padding(top = 14.dp)) {
                        Text("${index + 1}. ${track.title}", Modifier.weight(1f).padding(end = 12.dp))
                        Text(clock(track.durationMs), color = Mist)
                    }
                    Row {
                        NoteButton(collection.data.notes["song:${track.id}"].orEmpty()) {
                            collection.setNote("song:${track.id}", it)
                        }
                        TextButton(onClick = { collection.toggleSong(track.id) }) {
                            Text(if (track.id in collection.data.favoriteSongs) "♥" else "♡")
                        }
                        PlaylistButton(track.id, collection)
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
