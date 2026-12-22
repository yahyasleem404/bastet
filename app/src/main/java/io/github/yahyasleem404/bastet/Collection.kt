package io.github.yahyasleem404.bastet

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

data class CollectionData(
    val notes: Map<String, String> = emptyMap(),
    val favoriteSongs: Set<Long> = emptySet(),
    val favoriteArtists: Set<String> = emptySet(),
    val playlists: Map<String, List<Long>> = emptyMap(),
)

class CollectionStore(context: Context) {
    private val prefs = context.getSharedPreferences("bastet", Context.MODE_PRIVATE)
    var data by mutableStateOf(load())
        private set

    private fun load(): CollectionData = runCatching {
        val root = JSONObject(prefs.getString("collection", "{}") ?: "{}")
        val notesJson = root.optJSONObject("notes") ?: JSONObject()
        val notes = buildMap {
            val keys = notesJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                notesJson.optString(key).takeIf { it.isNotBlank() }?.let { put(key, it) }
            }
        }
        val songs = root.optJSONArray("favoriteSongs").toLongSet()
        val artists = root.optJSONArray("favoriteArtists").toStringSet()
        val playlistJson = root.optJSONObject("playlists") ?: JSONObject()
        val playlists = buildMap {
            val keys = playlistJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                put(key, playlistJson.optJSONArray(key).toLongList())
            }
        }
        CollectionData(notes, songs, artists, playlists)
    }.getOrDefault(CollectionData())

    private fun JSONArray?.toLongList(): List<Long> = (0 until (this?.length() ?: 0))
        .mapNotNull { this?.optLong(it)?.takeIf { value -> value > 0 } }

    private fun JSONArray?.toLongSet(): Set<Long> = toLongList().toSet()

    private fun JSONArray?.toStringSet(): Set<String> = (0 until (this?.length() ?: 0))
        .mapNotNull { this?.optString(it)?.takeIf(String::isNotBlank) }.toSet()

    private fun persist(next: CollectionData) {
        val notes = JSONObject().apply { next.notes.forEach { (key, value) -> put(key, value) } }
        val playlists = JSONObject().apply {
            next.playlists.forEach { (name, ids) -> put(name, JSONArray(ids)) }
        }
        val root = JSONObject().apply {
            put("notes", notes)
            put("favoriteSongs", JSONArray(next.favoriteSongs))
            put("favoriteArtists", JSONArray(next.favoriteArtists))
            put("playlists", playlists)
        }
        prefs.edit().putString("collection", root.toString()).apply()
        data = next
    }

    fun setNote(key: String, note: String) {
        val next = data.notes.toMutableMap().apply {
            if (note.isBlank()) remove(key) else put(key, note.trim())
        }
        persist(data.copy(notes = next))
    }

    fun toggleSong(id: Long) = persist(data.copy(
        favoriteSongs = data.favoriteSongs.let { if (id in it) it - id else it + id },
    ))

    fun toggleArtist(name: String) = persist(data.copy(
        favoriteArtists = data.favoriteArtists.let { if (name in it) it - name else it + name },
    ))

    fun createPlaylist(name: String): String? {
        val cleaned = name.trim().take(40)
        if (cleaned.isEmpty() || cleaned in data.playlists) return null
        persist(data.copy(playlists = data.playlists + (cleaned to emptyList())))
        return cleaned
    }

    fun addToPlaylist(name: String, trackId: Long) {
        val playlist = data.playlists[name] ?: return
        if (trackId !in playlist) persist(data.copy(playlists = data.playlists + (name to (playlist + trackId))))
    }

    fun removeFromPlaylist(name: String, trackId: Long) {
        val playlist = data.playlists[name] ?: return
        persist(data.copy(playlists = data.playlists + (name to playlist.filterNot { it == trackId })))
    }

    fun deletePlaylist(name: String) = persist(data.copy(playlists = data.playlists - name))
}

@Composable
fun rememberCollectionStore(): CollectionStore {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember(context) { CollectionStore(context.applicationContext) }
}

@Composable
fun FavoriteButton(favorite: Boolean, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(
            painter = painterResource(if (favorite) R.drawable.ic_favorite else R.drawable.ic_favorite_outline),
            contentDescription = if (favorite) "Remove $label from favorites" else "Add $label to favorites",
            tint = if (favorite) Ice else Mist,
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
fun NoteButton(note: String, onSave: (String) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        if (note.isNotBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                color = Slate.copy(alpha = .58f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Line.copy(alpha = .65f)),
            ) {
                Text(
                    note,
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    color = Look.skin.cardMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(
            onClick = { editing = true },
            modifier = Modifier.align(Alignment.End).size(32.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_edit),
                contentDescription = "Edit note",
                tint = Ice,
                modifier = Modifier.size(16.dp),
            )
        }
    }
    if (editing) {
        var draft by remember(note) { mutableStateOf(note) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Personal note") },
            text = {
                OutlinedTextField(
                    value = draft, onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 8,
                    placeholder = { Text("Write something to remember…") },
                )
            },
            confirmButton = {
                TextButton(onClick = { onSave(draft); editing = false }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (note.isNotBlank()) TextButton(onClick = { onSave(""); editing = false }) { Text("Delete") }
                    TextButton(onClick = { editing = false }) { Text("Cancel") }
                }
            },
        )
    }
}

@Composable
fun PlaylistButton(trackId: Long, collection: CollectionStore) {
    var showing by rememberSaveable { mutableStateOf(false) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    TextButton(onClick = { showing = true }) { Text("+ Playlist") }
    if (showing) AlertDialog(
        onDismissRequest = { showing = false },
        title = { Text("Add to playlist") },
        text = {
            Column {
                if (collection.data.playlists.isEmpty()) Text("Create a playlist to start building a listening list.")
                collection.data.playlists.keys.sorted().forEach { playlist ->
                    TextButton(onClick = { collection.addToPlaylist(playlist, trackId); showing = false }) {
                        Text(playlist)
                    }
                }
                if (creating) OutlinedTextField(name, { name = it }, label = { Text("Playlist name") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (!creating) creating = true else {
                    collection.createPlaylist(name)?.let {
                        collection.addToPlaylist(it, trackId)
                        showing = false
                    }
                }
            }) { Text(if (creating) "Create and add" else "New playlist") }
        },
        dismissButton = { TextButton(onClick = { showing = false }) { Text("Done") } },
    )
}

@Composable
fun FavoritesScreen(
    library: List<Band>, allTracks: List<Track>, collection: CollectionStore,
    onPlay: (List<Track>, Int, Boolean) -> Unit, openArtist: (String) -> Unit,
) {
    var showingArtists by rememberSaveable { mutableStateOf(false) }
    val favoriteTracks = remember(allTracks, collection.data.favoriteSongs) {
        allTracks.filter { it.id in collection.data.favoriteSongs }
    }
    val bands = remember(library, collection.data.favoriteArtists) {
        library.filter { it.name in collection.data.favoriteArtists }
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Header("Favorites", "${count(favoriteTracks.size, "song")} · ${count(bands.size, "artist")}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showingArtists, onClick = { showingArtists = false }, label = { Text("Songs") })
                FilterChip(selected = showingArtists, onClick = { showingArtists = true }, label = { Text("Artists") })
            }
        }
        if (showingArtists) {
            LazyColumn(contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)) {
                items(bands, key = { it.name }) { band ->
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = { openArtist(band.name) }) {
                                Text(band.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FavoriteButton(true, "${band.name}") { collection.toggleArtist(band.name) }
                        }
                        NoteButton(collection.data.notes["artist:${band.name}"].orEmpty()) {
                            collection.setNote("artist:${band.name}", it)
                        }
                        HorizontalDivider(color = Line)
                    }
                }
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)) {
                if (favoriteTracks.isNotEmpty()) item {
                    Button(onClick = { onPlay(favoriteTracks, 0, false) }, Modifier.fillMaxWidth()) { Text("Play favorites") }
                }
                items(favoriteTracks, key = { it.id }) { track ->
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${track.band} · ${track.album}", color = Mist, fontSize = 12.sp)
                            }
                            FavoriteButton(true, track.title) { collection.toggleSong(track.id) }
                        }
                        NoteButton(collection.data.notes["song:${track.id}"].orEmpty()) {
                            collection.setNote("song:${track.id}", it)
                        }
                        PlaylistButton(track.id, collection)
                        HorizontalDivider(color = Line)
                    }
                }
                if (favoriteTracks.isEmpty()) item { Text("Favorite songs will appear here.", color = Mist) }
            }
        }
    }
}

@Composable
fun PlaylistsScreen(tracks: List<Track>, collection: CollectionStore, onPlay: (List<Track>, Int, Boolean) -> Unit) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val playlist = selected?.let { collection.data.playlists[it]?.mapNotNull { id -> tracks.find { t -> t.id == id } } }
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Header("Playlists", "${count(collection.data.playlists.size, "playlist")}")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { creating = true }) { Text("New playlist") }
            if (selected != null) TextButton(onClick = { selected = null }) { Text("All playlists") }
        }
        if (creating) {
            OutlinedTextField(draft, { draft = it }, label = { Text("Playlist name") }, singleLine = true)
            Row {
                TextButton(onClick = {
                    selected = collection.createPlaylist(draft)
                    draft = ""
                    creating = false
                }) { Text("Create") }
                TextButton(onClick = { creating = false }) { Text("Cancel") }
            }
        }
        if (selected == null) {
            LazyColumn {
                items(collection.data.playlists.keys.sorted(), key = { it }) { name ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { selected = name }) {
                            val size = collection.data.playlists[name].orEmpty().size
                            Text("$name · ${count(size, "song")}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = {
                            val ids = collection.data.playlists[name].orEmpty()
                            val queue = ids.mapNotNull { id -> tracks.find { it.id == id } }
                            if (queue.isNotEmpty()) onPlay(queue, 0, false)
                        }) { Text("Play") }
                        TextButton(onClick = { collection.deletePlaylist(name) }) { Text("Delete") }
                    }
                    HorizontalDivider(color = Line)
                }
            }
        } else {
            val name = selected.orEmpty()
            Text(name, style = serif(22), modifier = Modifier.padding(vertical = 8.dp))
            playlist?.let { songs ->
                if (songs.isNotEmpty()) Button(onClick = { onPlay(songs, 0, false) }, Modifier.fillMaxWidth()) { Text("Play playlist") }
                LazyColumn {
                    items(songs, key = { it.id }) { track ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, color = Mist, fontSize = 12.sp)
                            }
                            TextButton(onClick = { collection.removeFromPlaylist(name, track.id) }) { Text("Remove") }
                        }
                        HorizontalDivider(color = Line)
                    }
                }
            }
        }
    }
}
