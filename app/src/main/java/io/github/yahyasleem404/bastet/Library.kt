package io.github.yahyasleem404.bastet

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore

data class Track(
    val id: Long, val title: String, val artist: String, val album: String,
    val albumId: Long, val number: Int, val year: Int, val durationMs: Long,
) {
    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
}

data class Album(val id: Long, val title: String, val year: Int, val tracks: List<Track>)
data class Band(val name: String, val albums: List<Album>)

fun loadLibrary(context: Context): List<Band> {
    val columns = arrayOf(
        MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM_ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID,
        MediaStore.Audio.Media.TRACK, MediaStore.Audio.Media.YEAR, MediaStore.Audio.Media.DURATION,
    )
    val tracks = mutableListOf<Pair<String, Track>>()
    context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns,
        "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null,
    )?.use { c ->
        while (c.moveToNext()) {
            val artist = c.getString(2) ?: "Unknown artist"
            val band = c.getString(3)?.takeIf { it.isNotBlank() } ?: artist
            tracks += band to Track(
                c.getLong(0), c.getString(1) ?: "Untitled", artist, c.getString(4) ?: "Unknown album",
                c.getLong(5), c.getInt(6), c.getInt(7), c.getLong(8),
            )
        }
    }
    return tracks.groupBy({ it.first }, { it.second }).map { (name, songs) ->
        val albums = songs.groupBy { it.albumId }.map { (id, list) ->
            val sorted = list.sortedWith(compareBy<Track> { it.number }.thenBy { it.title })
            Album(id, sorted.first().album, sorted.maxOf { it.year }, sorted)
        }.sortedWith(compareBy<Album> { it.year }.thenBy { it.title })
        Band(name, albums)
    }.sortedBy { it.name.lowercase() }
}
