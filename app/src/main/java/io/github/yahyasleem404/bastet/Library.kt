package io.github.yahyasleem404.bastet

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore

data class Track(
    val id: Long, val title: String, val artist: String, val band: String, val album: String,
    val albumId: Long, val number: Int, val year: Int, val durationMs: Long,
    val added: Long, val folder: String,
) {
    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
}

data class Album(val id: Long, val band: String, val title: String, val year: Int, val tracks: List<Track>) {
    val key: String get() = "$id/$band"
    val added: Long get() = tracks.maxOf { it.added }
    val durationMs: Long get() = tracks.sumOf { it.durationMs }
    val durationLabel: String get() = albumDurationLabel(durationMs)
}

fun albumDurationLabel(durationMs: Long): String {
    val totalMinutes = (durationMs.coerceAtLeast(0L) + 30_000L) / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) "$hours hr $minutes min" else "$totalMinutes min"
}

data class Band(val name: String, val albums: List<Album>, val tracks: List<Track>)

fun albumArt(albumId: Long): Uri =
    ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, albumId)

/** Every music file on the phone. A folder is written as "volume:path/". */
fun loadTracks(context: Context): List<Track> {
    val columns = arrayOf(
        MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM_ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID,
        MediaStore.Audio.Media.TRACK, MediaStore.Audio.Media.YEAR, MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.VOLUME_NAME,
        MediaStore.Audio.Media.RELATIVE_PATH,
    )
    val tracks = mutableListOf<Track>()
    context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns,
        "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null,
    )?.use { c ->
        while (c.moveToNext()) {
            val artist = c.getString(2) ?: "Unknown artist"
            tracks += Track(
                id = c.getLong(0), title = c.getString(1) ?: "Untitled", artist = artist,
                band = c.getString(3)?.takeIf { it.isNotBlank() } ?: artist,
                album = c.getString(4) ?: "Unknown album", albumId = c.getLong(5),
                number = c.getInt(6), year = c.getInt(7), durationMs = c.getLong(8),
                added = c.getLong(9), folder = "${c.getString(10).orEmpty()}:${c.getString(11).orEmpty()}",
            )
        }
    }
    return tracks
}

/** An empty selection means all music. A chosen folder includes its subfolders. */
fun buildLibrary(tracks: List<Track>, folders: Set<String>): List<Band> =
    tracks.filter { t -> folders.isEmpty() || folders.any { t.folder.startsWith(it) } }
        .groupBy { it.band }
        .map { (name, songs) ->
            val albums = songs.groupBy { it.albumId }.map { (id, list) ->
                val sorted = list.sortedWith(compareBy<Track> { it.number }.thenBy { it.title })
                val releaseYear = list.map { it.year }.filter { it > 0 }
                    .groupingBy { it }.eachCount().entries
                    .maxWithOrNull(compareBy<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
                    ?.key ?: 0
                Album(id, name, sorted.first().album, releaseYear, sorted)
            }.sortedWith(
                compareBy<Album> { it.year == 0 }
                    .thenBy { it.year }
                    .thenBy { it.title.lowercase() }
            )
            Band(name, albums, albums.flatMap { it.tracks })
        }
        .sortedBy { it.name.lowercase() }

/** All folders holding music, parents included, with the number of tracks inside each. */
fun folderCounts(tracks: List<Track>): List<Pair<String, Int>> {
    val counts = sortedMapOf<String, Int>()
    for (t in tracks) {
        val volume = t.folder.substringBefore(':')
        var path = ""
        for (part in t.folder.substringAfter(':').split('/').filter { it.isNotEmpty() }) {
            path += "$part/"
            counts.merge("$volume:$path", 1, Int::plus)
        }
    }
    return counts.toList()
}
