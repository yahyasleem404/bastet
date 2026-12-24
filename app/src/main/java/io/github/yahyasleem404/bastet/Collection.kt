package io.github.yahyasleem404.bastet

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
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

    private fun load(): CollectionData {
        migrateLegacyIfNeeded()?.let { return it }
        return runCatching {
            val notes = JSONObject(prefs.getString(KEY_NOTES, "{}") ?: "{}").let { json ->
                buildMap {
                    val keys = json.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        json.optString(key).takeIf { it.isNotBlank() }?.let { put(key, it) }
                    }
                }
            }
            val songs = JSONArray(prefs.getString(KEY_SONGS, "[]") ?: "[]").toLongSet()
            val artists = JSONArray(prefs.getString(KEY_ARTISTS, "[]") ?: "[]").toStringSet()
            val playlistJson = JSONObject(prefs.getString(KEY_PLAYLISTS, "{}") ?: "{}")
            val playlists = buildMap {
                val keys = playlistJson.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, playlistJson.optJSONArray(key).toLongList())
                }
            }
            CollectionData(notes, songs, artists, playlists)
        }.getOrDefault(CollectionData())
    }

    /**
     * One-time, non-destructive migration from the original combined JSON value.
     * The legacy value is deliberately retained so older backups and recovery remain possible.
     */
    private fun migrateLegacyIfNeeded(): CollectionData? {
        if (prefs.getBoolean(KEY_SCHEMA, false)) return null
        val legacy = prefs.getString(LEGACY_KEY, "{}") ?: "{}"
        val parsed = runCatching { parseCollection(JSONObject(legacy)) }
        val value = parsed.getOrElse { CollectionData() }
        val editor = prefs.edit()
            .putString(KEY_NOTES, notesJson(value).toString())
            .putString(KEY_SONGS, JSONArray(value.favoriteSongs).toString())
            .putString(KEY_ARTISTS, JSONArray(value.favoriteArtists).toString())
            .putString(KEY_PLAYLISTS, playlistsJson(value).toString())
            .putBoolean(KEY_SCHEMA, true)
        if (parsed.isFailure) editor.putString(KEY_LEGACY_INVALID, legacy)
        // If commit fails, use the intact legacy value without marking migration complete.
        return if (editor.commit()) null else value
    }

    private fun parseCollection(root: JSONObject): CollectionData {
        val notesJson = root.optJSONObject("notes") ?: JSONObject()
        val notes = buildMap {
            val keys = notesJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                notesJson.optString(key).takeIf { it.isNotBlank() }?.let { put(key, it) }
            }
        }
        val playlistJson = root.optJSONObject("playlists") ?: JSONObject()
        val playlists = buildMap {
            val keys = playlistJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                put(key, playlistJson.optJSONArray(key).toLongList())
            }
        }
        return CollectionData(
            notes = notes,
            favoriteSongs = root.optJSONArray("favoriteSongs").toLongSet(),
            favoriteArtists = root.optJSONArray("favoriteArtists").toStringSet(),
            playlists = playlists,
        )
    }

    private fun JSONArray?.toLongList(): List<Long> = (0 until (this?.length() ?: 0))
        .mapNotNull { this?.optLong(it)?.takeIf { value -> value > 0 } }

    private fun JSONArray?.toLongSet(): Set<Long> = toLongList().toSet()

    private fun JSONArray?.toStringSet(): Set<String> = (0 until (this?.length() ?: 0))
        .mapNotNull { this?.optString(it)?.takeIf(String::isNotBlank) }.toSet()

    private fun notesJson(value: CollectionData) = JSONObject().apply {
        value.notes.forEach { (key, note) -> put(key, note) }
    }

    private fun playlistsJson(value: CollectionData) = JSONObject().apply {
        value.playlists.forEach { (name, ids) -> put(name, JSONArray(ids)) }
    }

    /** Backup format remains the same combined JSON structure used by previous versions. */
    fun exportJson(): JSONObject = JSONObject()
        .put("notes", notesJson(data))
        .put("favoriteSongs", JSONArray(data.favoriteSongs))
        .put("favoriteArtists", JSONArray(data.favoriteArtists))
        .put("playlists", playlistsJson(data))

    /** Replaces collection data from a backup while keeping the on-device split schema. */
    fun replaceFromJson(root: JSONObject) {
        val next = parseCollection(root)
        val saved = prefs.edit()
            .putString(KEY_NOTES, notesJson(next).toString())
            .putString(KEY_SONGS, JSONArray(next.favoriteSongs).toString())
            .putString(KEY_ARTISTS, JSONArray(next.favoriteArtists).toString())
            .putString(KEY_PLAYLISTS, playlistsJson(next).toString())
            .putBoolean(KEY_SCHEMA, true)
            .commit()
        check(saved) { "Could not save restored collection data" }
        data = next
    }

    private fun ensureMigrationBeforeWrite() {
        if (!prefs.getBoolean(KEY_SCHEMA, false)) {
            check(migrateLegacyIfNeeded() == null) { "Could not migrate existing collection data" }
        }
    }

    private fun persistNotes(next: CollectionData) {
        ensureMigrationBeforeWrite()
        prefs.edit().putString(KEY_NOTES, notesJson(next).toString()).putBoolean(KEY_SCHEMA, true).apply()
        data = next
    }

    private fun persistSongs(next: CollectionData) {
        ensureMigrationBeforeWrite()
        prefs.edit().putString(KEY_SONGS, JSONArray(next.favoriteSongs).toString()).putBoolean(KEY_SCHEMA, true).apply()
        data = next
    }

    private fun persistArtists(next: CollectionData) {
        ensureMigrationBeforeWrite()
        prefs.edit().putString(KEY_ARTISTS, JSONArray(next.favoriteArtists).toString()).putBoolean(KEY_SCHEMA, true).apply()
        data = next
    }

    private fun persistPlaylists(next: CollectionData) {
        ensureMigrationBeforeWrite()
        prefs.edit().putString(KEY_PLAYLISTS, playlistsJson(next).toString()).putBoolean(KEY_SCHEMA, true).apply()
        data = next
    }

    fun setNote(key: String, note: String) {
        val next = data.notes.toMutableMap().apply {
            if (note.isBlank()) remove(key) else put(key, note.trim())
        }
        persistNotes(data.copy(notes = next))
    }

    fun toggleSong(id: Long) = persistSongs(data.copy(
        favoriteSongs = data.favoriteSongs.let { if (id in it) it - id else it + id },
    ))

    fun toggleArtist(name: String) = persistArtists(data.copy(
        favoriteArtists = data.favoriteArtists.let { if (name in it) it - name else it + name },
    ))

    fun createPlaylist(name: String): String? {
        val cleaned = name.trim().take(40)
        if (cleaned.isEmpty() || cleaned in data.playlists) return null
        persistPlaylists(data.copy(playlists = data.playlists + (cleaned to emptyList())))
        return cleaned
    }

    fun addToPlaylist(name: String, trackId: Long) {
        val playlist = data.playlists[name] ?: return
        if (trackId !in playlist) persistPlaylists(data.copy(playlists = data.playlists + (name to (playlist + trackId))))
    }

    fun removeFromPlaylist(name: String, trackId: Long) {
        val playlist = data.playlists[name] ?: return
        persistPlaylists(data.copy(playlists = data.playlists + (name to playlist.filterNot { it == trackId })))
    }

    fun renamePlaylist(oldName: String, newName: String): Boolean {
        val cleaned = newName.trim().take(40)
        if (oldName !in data.playlists || cleaned.isEmpty()) return false
        if (cleaned != oldName && cleaned in data.playlists) return false
        if (cleaned == oldName) return true
        val updated = LinkedHashMap(data.playlists)
        val songs = updated.remove(oldName) ?: return false
        updated[cleaned] = songs
        persistPlaylists(data.copy(playlists = updated))
        return true
    }

    fun movePlaylistTrack(name: String, from: Int, to: Int) {
        val songs = data.playlists[name] ?: return
        if (from !in songs.indices || to !in songs.indices || from == to) return
        val reordered = songs.toMutableList().apply { add(to, removeAt(from)) }
        persistPlaylists(data.copy(playlists = data.playlists + (name to reordered)))
    }

    fun deletePlaylist(name: String) = persistPlaylists(data.copy(playlists = data.playlists - name))

    private companion object {
        const val LEGACY_KEY = "collection"
        const val KEY_SCHEMA = "collection_schema_v2"
        const val KEY_NOTES = "collection_v2_notes"
        const val KEY_SONGS = "collection_v2_favorite_songs"
        const val KEY_ARTISTS = "collection_v2_favorite_artists"
        const val KEY_PLAYLISTS = "collection_v2_playlists"
        const val KEY_LEGACY_INVALID = "collection_legacy_unparsed"
    }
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
    onPlay: (List<Track>, Int, Boolean) -> Unit, openArtist: (String) -> Unit, player: Player?,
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
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Cover(band.albums.last().id, Modifier.size(52.dp), requestedSize = 160)
                            TextButton(onClick = { openArtist(band.name) }, modifier = Modifier.weight(1f)) {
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
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Cover(track.albumId, Modifier.size(52.dp), requestedSize = 160)
                            Column(
                                Modifier.weight(1f).padding(start = 12.dp, top = 8.dp, bottom = 8.dp)
                                    .clickable { onPlay(favoriteTracks, favoriteTracks.indexOf(track), false) },
                            ) {
                                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${track.band} · ${track.album}", color = Mist, fontSize = 12.sp)
                            }
                            FavoriteButton(true, track.title) { collection.toggleSong(track.id) }
                        }
                        NoteButton(collection.data.notes["song:${track.id}"].orEmpty()) {
                            collection.setNote("song:${track.id}", it)
                        }
                        PlaylistButton(track.id, collection)
                        TrackQueueActions(track, player)
                        HorizontalDivider(color = Line)
                    }
                }
                if (favoriteTracks.isEmpty()) item { Text("Favorite songs will appear here.", color = Mist) }
            }
        }
    }
}

@Composable
fun PlaylistsScreen(tracks: List<Track>, collection: CollectionStore, onPlay: (List<Track>, Int, Boolean) -> Unit, player: Player?) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var renameDraft by rememberSaveable { mutableStateOf("") }
    var renameError by rememberSaveable { mutableStateOf<String?>(null) }
    var reorderMode by rememberSaveable { mutableStateOf(false) }

    val playlistIds = selected?.let { collection.data.playlists[it] }
    val playlist = remember(playlistIds, tracks) {
        val byId = tracks.associateBy { it.id }
        playlistIds.orEmpty().mapNotNull(byId::get)
    }

    if (selected == null) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Header("Playlists", "${count(collection.data.playlists.size, "playlist")}")
            Button(onClick = { creating = true }) { Text("New playlist") }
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
            LazyColumn(Modifier.fillMaxSize()) {
                items(collection.data.playlists.keys.sorted(), key = { it }) { name ->
                    val size = collection.data.playlists[name].orEmpty().size
                    Row(
                        Modifier.fillMaxWidth().clickable { selected = name }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_playlist), contentDescription = null, tint = Ice)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(count(size, "song"), color = Mist, fontSize = 12.sp)
                        }
                        IconButton(onClick = {
                            val queue = collection.data.playlists[name].orEmpty().mapNotNull { id ->
                                tracks.firstOrNull { it.id == id }
                            }
                            if (queue.isNotEmpty()) onPlay(queue, 0, false)
                        }) {
                            Icon(painterResource(R.drawable.ic_play), contentDescription = "Play $name", tint = Ice)
                        }
                        IconButton(onClick = {
                            selected = name
                            renameDraft = name
                            renameError = null
                            renaming = true
                        }) {
                            Icon(painterResource(R.drawable.ic_edit), contentDescription = "Rename $name", tint = Ice)
                        }
                        IconButton(onClick = { collection.deletePlaylist(name) }) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = "Delete $name", tint = Mist)
                        }
                    }
                    HorizontalDivider(color = Line)
                }
                if (collection.data.playlists.isEmpty()) {
                    item { Text("Create a playlist to start building your collection.", Modifier.padding(vertical = 24.dp), color = Mist) }
                }
            }
        }
    } else {
        val name = selected.orEmpty()
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, style = serif(25), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { renameDraft = name; renameError = null; renaming = true }) {
                    Icon(painterResource(R.drawable.ic_edit), contentDescription = "Rename playlist", tint = Ice)
                }
                IconButton(onClick = { reorderMode = !reorderMode }) {
                    Icon(
                        painterResource(R.drawable.ic_reorder),
                        contentDescription = if (reorderMode) "Finish reordering" else "Reorder songs",
                        tint = if (reorderMode) Ice else Mist,
                    )
                }
                IconButton(onClick = { selected = null; reorderMode = false }) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = "Close playlist", tint = Snow)
                }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            ) {
                item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        playlist.firstOrNull()?.let { first ->
                            Cover(first.albumId, Modifier.size(196.dp).padding(top = 8.dp), requestedSize = 320)
                        }
                        Text(name, Modifier.padding(top = 16.dp), style = serif(27), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(count(playlist.size, "song"), Modifier.padding(top = 4.dp), color = Mist, fontSize = 13.sp)
                        Row(
                            Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Button(
                                onClick = { if (playlist.isNotEmpty()) onPlay(playlist, 0, false) },
                                enabled = playlist.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(painterResource(R.drawable.ic_play), contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Play")
                            }
                            OutlinedButton(
                                onClick = { if (playlist.isNotEmpty()) onPlay(playlist, 0, true) },
                                enabled = playlist.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(painterResource(R.drawable.ic_shuffle), contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Shuffle")
                            }
                        }
                        if (playlist.isEmpty()) {
                            Text("This playlist has no available songs.", Modifier.padding(vertical = 20.dp), color = Mist)
                        }
                    }
                }
                itemsIndexed(playlist, key = { _, track -> track.id }) { index, track ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.weight(1f).clickable { onPlay(playlist, index, false) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Cover(track.albumId, Modifier.size(54.dp), requestedSize = 160)
                            Column(Modifier.weight(1f).padding(start = 12.dp, top = 8.dp, bottom = 8.dp)) {
                                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${track.artist} · ${track.album}", color = Mist, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        TrackQueueActions(track, player)
                        if (reorderMode) {
                            Column {
                                IconButton(
                                    onClick = { collection.movePlaylistTrack(name, index, index - 1) },
                                    enabled = index > 0,
                                ) {
                                    Icon(painterResource(R.drawable.ic_move_up), contentDescription = "Move song up", tint = if (index > 0) Snow else Mist)
                                }
                                IconButton(
                                    onClick = { collection.movePlaylistTrack(name, index, index + 1) },
                                    enabled = index < playlist.lastIndex,
                                ) {
                                    Icon(painterResource(R.drawable.ic_move_down), contentDescription = "Move song down", tint = if (index < playlist.lastIndex) Snow else Mist)
                                }
                            }
                        }
                        IconButton(onClick = { collection.removeFromPlaylist(name, track.id) }) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = "Remove song", tint = Mist)
                        }
                    }
                    HorizontalDivider(color = Line)
                }
            }
        }
    }

    if (renaming) {
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename playlist") },
            text = {
                Column {
                    OutlinedTextField(
                        renameDraft,
                        { renameDraft = it; renameError = null },
                        singleLine = true,
                        isError = renameError != null,
                        label = { Text("Playlist name") },
                    )
                    renameError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val oldName = selected
                    val cleaned = renameDraft.trim().take(40)
                    when {
                        cleaned.isEmpty() -> renameError = "Enter a playlist name."
                        oldName != null && cleaned != oldName && cleaned in collection.data.playlists ->
                            renameError = "A playlist with that name already exists."
                        oldName != null && collection.renamePlaylist(oldName, cleaned) -> {
                            selected = cleaned
                            renaming = false
                        }
                        else -> renameError = "The playlist could not be renamed."
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
}
