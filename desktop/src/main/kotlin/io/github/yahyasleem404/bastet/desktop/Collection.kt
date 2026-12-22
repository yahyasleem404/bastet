package io.github.yahyasleem404.bastet.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.StandardCopyOption

data class Listen(
    val title: String,
    val band: String,
    val album: String,
    val playedAt: Long,
    val listenedMs: Long,
)

data class ShelfData(
    val favoriteSongs: Set<String> = emptySet(),
    val favoriteArtists: Set<String> = emptySet(),
    val notes: Map<String, String> = emptyMap(),
    val playlists: Map<String, List<String>> = emptyMap(),
    val missingAlbums: Map<String, List<String>> = emptyMap(),
    val listens: List<Listen> = emptyList(),
    val lastPlayed: Map<String, Long> = emptyMap(),
    val folders: List<String> = emptyList(),
    val theme: String = "winter",
    val sounds: Boolean = true,
)

class ShelfStore(private val file: Path) {
    var loadError by mutableStateOf<String?>(null)
        private set
    var data by mutableStateOf(read())
        private set

    private fun read(): ShelfData {
        if (!Files.exists(file)) return ShelfData()
        return try {
            decode(JSONObject(Files.readString(file)))
        } catch (error: Exception) {
            loadError = "Could not read the Bastet collection: ${error.message ?: error.javaClass.simpleName}"
            ShelfData()
        }
    }

    private fun decode(root: JSONObject): ShelfData {
        if (root.optString("format") != "bastet-linux-backup") {
            root.optJSONObject("linuxData")?.let { return decode(it) }
            error("This is not a supported Bastet Linux collection.")
        }
        fun strings(name: String) = root.optJSONArray(name).strings()
        val notesJson = root.optJSONObject("notes") ?: JSONObject()
        val notes = buildMap {
            notesJson.keys().forEach { key -> notesJson.optString(key).takeIf(String::isNotBlank)?.let { put(key, it) } }
        }
        val playlistJson = root.optJSONObject("playlists") ?: JSONObject()
        val playlists = buildMap {
            playlistJson.keys().forEach { key -> put(key, playlistJson.optJSONArray(key).strings()) }
        }
        val gapsJson = root.optJSONObject("missingAlbums") ?: JSONObject()
        val gaps = buildMap {
            gapsJson.keys().forEach { key -> put(key, gapsJson.optJSONArray(key).strings()) }
        }
        val lastPlayedJson = root.optJSONObject("lastPlayed") ?: JSONObject()
        val lastPlayed = buildMap {
            lastPlayedJson.keys().forEach { key -> put(key, lastPlayedJson.optLong(key)) }
        }
        val listens = root.optJSONArray("listens").let { array ->
            (0 until (array?.length() ?: 0)).mapNotNull { index ->
                val entry = array?.optJSONObject(index) ?: return@mapNotNull null
                Listen(
                    entry.optString("title"), entry.optString("band"), entry.optString("album"),
                    entry.optLong("playedAt"), entry.optLong("listenedMs").coerceAtLeast(0),
                )
            }
        }
        return ShelfData(
            favoriteSongs = strings("favoriteSongs").toSet(),
            favoriteArtists = strings("favoriteArtists").toSet(),
            notes = notes,
            playlists = playlists,
            missingAlbums = gaps,
            listens = listens,
            lastPlayed = lastPlayed,
            folders = strings("folders"),
            theme = root.optString("theme", "winter"),
            sounds = root.optBoolean("sounds", true),
        )
    }

    private fun decodeAndroidBackup(root: JSONObject, songs: List<Song>): ShelfData {
        require(root.optString("app") == "bastet") { "This is not a supported Bastet backup." }
        require(root.optInt("version") == 1) { "This Bastet backup version is not supported." }
        val known = root.optJSONObject("tracks") ?: error("The backup has no track information.")
        val songIdMap = mutableMapOf<Long, Song>()
        val albumIdMap = mutableMapOf<Long, String>()
        known.keys().forEach { oldId ->
            val metadata = known.optJSONArray(oldId) ?: return@forEach
            if (metadata.length() < 4) return@forEach
            val title = metadata.optString(0)
            val band = metadata.optString(1)
            val album = metadata.optString(2)
            songs.firstOrNull { it.title == title && it.band == band && it.album == album }
                ?.let { songIdMap[oldId.toLongOrNull() ?: return@let] = it }
            val id = metadata.optLong(3, -1)
            if (id > 0) albumIdMap[id] = "$band\u0000$album"
        }
        val collection = root.optJSONObject("collection") ?: error("The backup has no collection.")
        val oldNotes = collection.optJSONObject("notes") ?: JSONObject()
        val notes = buildMap {
            oldNotes.keys().forEach { oldKey ->
                val value = oldNotes.optString(oldKey).takeIf(String::isNotBlank) ?: return@forEach
                val newKey = when {
                    oldKey.startsWith("song:") ->
                        oldKey.removePrefix("song:").toLongOrNull()?.let(songIdMap::get)?.let { "song:${it.id}" }
                    oldKey.startsWith("album:") -> {
                        val rest = oldKey.removePrefix("album:")
                        rest.substringBefore('/').toLongOrNull()?.let(albumIdMap::get)?.let { "album:$it" }
                    }
                    else -> oldKey
                }
                if (newKey != null) put(newKey, value)
            }
        }
        val favorites = collection.optJSONArray("favoriteSongs").longs()
            .mapNotNull { songIdMap[it]?.id }.toSet()
        val playlistsJson = collection.optJSONObject("playlists") ?: JSONObject()
        val playlists = buildMap {
            playlistsJson.keys().forEach { name ->
                put(name, playlistsJson.optJSONArray(name).longs().mapNotNull { songIdMap[it]?.id })
            }
        }
        val listensJson = root.optJSONArray("history")
        val listens = (0 until (listensJson?.length() ?: 0)).mapNotNull { index ->
            val entry = listensJson?.optJSONArray(index) ?: return@mapNotNull null
            if (entry.length() < 6) return@mapNotNull null
            Listen(entry.optString(1), entry.optString(2), entry.optString(3),
                entry.optLong(4), entry.optLong(5).coerceAtLeast(0))
        }
        val gapsJson = root.optJSONObject("gaps") ?: JSONObject()
        val gaps = buildMap {
            gapsJson.keys().forEach { artist -> put(artist, gapsJson.optJSONArray(artist).strings()) }
        }
        val folders = root.optJSONArray("folders").strings()
        return ShelfData(
            favoriteSongs = favorites,
            favoriteArtists = collection.optJSONArray("favoriteArtists").strings().toSet(),
            notes = notes,
            playlists = playlists,
            missingAlbums = gaps,
            listens = listens,
            lastPlayed = listens.associate { "${it.band}\u0000${it.album}" to it.playedAt },
            folders = folders,
            theme = root.optString("skin", "winter").takeIf { it in setOf("winter", "grimoire", "vinyl") } ?: "winter",
        )
    }

    private fun encodeLinux(value: ShelfData) = JSONObject().apply {
        put("format", "bastet-linux-backup")
        put("version", 1)
        put("favoriteSongs", JSONArray(value.favoriteSongs))
        put("favoriteArtists", JSONArray(value.favoriteArtists))
        put("notes", JSONObject(value.notes))
        put("playlists", JSONObject().apply {
            value.playlists.forEach { (name, songs) -> put(name, JSONArray(songs)) }
        })
        put("missingAlbums", JSONObject().apply {
            value.missingAlbums.forEach { (artist, albums) -> put(artist, JSONArray(albums)) }
        })
        put("listens", JSONArray().apply {
            value.listens.forEach { listen ->
                put(JSONObject().apply {
                    put("title", listen.title)
                    put("band", listen.band)
                    put("album", listen.album)
                    put("playedAt", listen.playedAt)
                    put("listenedMs", listen.listenedMs)
                })
            }
        })
        put("lastPlayed", JSONObject(value.lastPlayed))
        put("folders", JSONArray(value.folders))
        put("theme", value.theme)
        put("sounds", value.sounds)
    }

    private fun encode(value: ShelfData, songs: List<Song>): JSONObject {
        val songIds = songs.sortedBy { it.id }.mapIndexed { index, song -> song.id to index + 1L }.toMap()
        val albumIds = songs.map { "${it.band}\u0000${it.album}" }.distinct().sorted()
            .mapIndexed { index, key -> key to index + 1L }.toMap()
        val trackInfo = songs.associateBy { songIds.getValue(it.id).toString() }
        val collection = JSONObject().apply {
            put("favoriteSongs", JSONArray(value.favoriteSongs.mapNotNull(songIds::get)))
            put("favoriteArtists", JSONArray(value.favoriteArtists))
            put("playlists", JSONObject().apply {
                value.playlists.forEach { (name, ids) -> put(name, JSONArray(ids.mapNotNull(songIds::get))) }
            })
            put("notes", JSONObject().apply {
                value.notes.forEach { (key, note) ->
                    val exportedKey = when {
                        key.startsWith("song:") -> songIds[key.removePrefix("song:")]?.let { "song:$it" }
                        key.startsWith("album:") -> {
                            val albumKey = key.removePrefix("album:")
                            val (band, album) = albumKey.split('\u0000', limit = 2).let {
                                if (it.size == 2) it[0] to it[1] else "" to ""
                            }
                            albumIds["$band\u0000$album"]?.let { "album:$it/$band" }
                        }
                        else -> key
                    }
                    if (exportedKey != null) put(exportedKey, note)
                }
            })
        }
        val history = JSONArray().apply {
            value.listens.forEach { listen ->
                val id = songs.firstOrNull {
                    it.title == listen.title && it.band == listen.band && it.album == listen.album
                }?.let { songIds[it.id] } ?: -1L
                put(JSONArray(listOf(id, listen.title, listen.band, listen.album, listen.playedAt, listen.listenedMs)))
            }
        }
        return JSONObject().apply {
            put("app", "bastet")
            put("version", 1)
            put("name", System.getProperty("user.name", "Bastet listener"))
            put("skin", value.theme)
            put("coverColors", true)
            put("folders", JSONArray(value.folders))
            put("collection", collection)
            put("gaps", JSONObject().apply {
                value.missingAlbums.forEach { (artist, albums) -> put(artist, JSONArray(albums)) }
            })
            put("history", history)
            put("tracks", JSONObject().apply {
                trackInfo.forEach { (id, song) ->
                    put(id, JSONArray(listOf(
                        song.title, song.band, song.album,
                        albumIds.getValue("${song.band}\u0000${song.album}"),
                    )))
                }
            })
            put("linuxData", encodeLinux(value))
        }
    }

    private fun JSONArray?.strings(): List<String> =
        (0 until (this?.length() ?: 0)).mapNotNull { this?.optString(it)?.takeIf(String::isNotBlank) }

    private fun JSONArray?.longs(): List<Long> =
        (0 until (this?.length() ?: 0)).mapNotNull { this?.optLong(it) }

    private fun save(next: ShelfData) {
        if (loadError != null && Files.exists(file)) {
            val damaged = file.resolveSibling("${file.fileName}.corrupt-${System.currentTimeMillis()}")
            Files.copy(file, damaged)
        }
        Files.createDirectories(file.parent)
        val temporary = file.resolveSibling("${file.fileName}.tmp")
        Files.writeString(temporary, encodeLinux(next).toString(2))
        try {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING)
        }
        data = next
        loadError = null
    }

    fun setFolders(folders: List<String>) = save(data.copy(folders = folders.distinct()))
    fun setTheme(theme: String) = save(data.copy(theme = theme))
    fun setSounds(enabled: Boolean) = save(data.copy(sounds = enabled))
    fun setNote(key: String, note: String) = save(data.copy(notes = data.notes.toMutableMap().apply {
        if (note.isBlank()) remove(key) else put(key, note.trim())
    }))
    fun toggleSong(id: String) = save(data.copy(favoriteSongs = data.favoriteSongs.let {
        if (id in it) it - id else it + id
    }))
    fun toggleArtist(name: String) = save(data.copy(favoriteArtists = data.favoriteArtists.let {
        if (name in it) it - name else it + name
    }))
    fun createPlaylist(name: String): String? {
        val clean = name.trim().take(50)
        if (clean.isBlank() || clean in data.playlists) return null
        save(data.copy(playlists = data.playlists + (clean to emptyList())))
        return clean
    }
    fun addToPlaylist(name: String, songId: String) {
        val songs = data.playlists[name] ?: return
        if (songId !in songs) save(data.copy(playlists = data.playlists + (name to (songs + songId))))
    }
    fun removeFromPlaylist(name: String, songId: String) {
        save(data.copy(playlists = data.playlists + (name to data.playlists[name].orEmpty().filterNot { it == songId })))
    }
    fun deletePlaylist(name: String) = save(data.copy(playlists = data.playlists - name))
    fun addMissingAlbum(artist: String, title: String) {
        val clean = title.trim().take(120)
        if (clean.isNotBlank() && data.missingAlbums[artist].orEmpty().none { it.equals(clean, true) }) {
            save(data.copy(missingAlbums = data.missingAlbums + (artist to (data.missingAlbums[artist].orEmpty() + clean))))
        }
    }
    fun removeMissingAlbum(artist: String, title: String) {
        val remaining = data.missingAlbums[artist].orEmpty().filterNot { it == title }
        save(data.copy(missingAlbums = if (remaining.isEmpty()) data.missingAlbums - artist
        else data.missingAlbums + (artist to remaining)))
    }
    fun played(song: Song, elapsedMs: Long) {
        if (elapsedMs <= 0) return
        val now = System.currentTimeMillis()
        save(data.copy(
            listens = (data.listens + Listen(song.title, song.band, song.album, now, elapsedMs)).takeLast(20_000),
            lastPlayed = data.lastPlayed + ("${song.band}\u0000${song.album}" to now),
        ))
    }
    fun restoreBackup(path: Path, songs: List<Song>) {
        val root = JSONObject(Files.readString(path))
        val linuxData = root.optJSONObject("linuxData")
        val restored = when {
            linuxData != null -> decode(linuxData)
            root.optString("format") == "bastet-linux-backup" && root.optInt("version") == 1 -> decode(root)
            else -> decodeAndroidBackup(root, songs)
        }
        save(restored)
    }
    fun exportBackup(path: Path, songs: List<Song>) {
        check(loadError == null) { "Cannot back up the collection until its saved data has been restored." }
        Files.createDirectories(path.toAbsolutePath().parent)
        Files.writeString(path, encode(data, songs).toString(2))
    }
}
