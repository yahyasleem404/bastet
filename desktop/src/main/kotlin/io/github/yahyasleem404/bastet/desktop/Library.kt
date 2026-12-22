package io.github.yahyasleem404.bastet.desktop

import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale

data class Song(
    val id: String,
    val path: String,
    val title: String,
    val artist: String,
    val band: String,
    val album: String,
    val trackNumber: Int,
    val year: Int,
    val durationMs: Long,
    val modifiedAt: Long,
)

data class RecordAlbum(
    val band: String,
    val title: String,
    val year: Int,
    val songs: List<Song>,
) {
    val key: String get() = "$band\u0000$title"
}

data class Artist(val name: String, val albums: List<RecordAlbum>) {
    val songs: List<Song> get() = albums.flatMap { it.songs }
}

data class LibraryScan(val songs: List<Song>, val problems: List<String>)

fun scanLibrary(roots: List<Path>): LibraryScan {
    val supported = setOf("mp3", "flac", "m4a", "aac", "ogg", "opus", "wav", "aiff", "aif", "wma")
    val problems = roots.filterNot(Files::exists).mapTo(mutableListOf()) { it.toString() }
    val files = roots.filter(Files::exists).flatMap { root ->
        try {
            Files.walk(root).use { stream -> stream.filter(Files::isRegularFile).toList() }
        } catch (error: Exception) {
            problems += root.toString()
            emptyList()
        }
        .filter { it.fileName.toString().substringAfterLast('.', "").lowercase(Locale.ROOT) in supported }
    }.distinct()

    val songs = files.mapNotNull { path ->
        try {
            readSong(path)
        } catch (_: Exception) {
            problems += path.toString()
            null
        }
    }
        .sortedWith(compareBy<Song> { it.band.lowercase(Locale.ROOT) }
            .thenBy { it.album.lowercase(Locale.ROOT) }
            .thenBy { it.trackNumber }
            .thenBy { it.title.lowercase(Locale.ROOT) })
    return LibraryScan(songs, problems)
}

private fun readSong(path: Path): Song {
    val file = path.toFile()
    val name = file.nameWithoutExtension.replace('_', ' ').trim().ifBlank { "Untitled" }
    val audio = AudioFileIO.read(file)
    val tag = audio.tag
    fun field(key: FieldKey, fallback: String) = runCatching {
        tag?.getFirst(key)?.trim()?.takeIf(String::isNotBlank) ?: fallback
    }.getOrDefault(fallback)
    val artist = field(FieldKey.ARTIST, "Unknown artist")
    return Song(
        id = file.canonicalPath,
        path = file.canonicalPath,
        title = field(FieldKey.TITLE, name),
        artist = artist,
        band = field(FieldKey.ALBUM_ARTIST, artist),
        album = field(FieldKey.ALBUM, "Unknown album"),
        trackNumber = field(FieldKey.TRACK, "0").substringBefore('/').toIntOrNull() ?: 0,
        year = field(FieldKey.YEAR, "0").toIntOrNull() ?: 0,
        durationMs = audio.audioHeader.trackLength * 1000L,
        modifiedAt = file.lastModified(),
    )
}

fun buildArtists(songs: List<Song>): List<Artist> = songs.groupBy { it.band }
    .map { (name, tracks) ->
        Artist(
            name,
            tracks.groupBy { it.album }.map { (album, albumSongs) ->
                RecordAlbum(name, album, albumSongs.maxOfOrNull { it.year } ?: 0,
                    albumSongs.sortedWith(compareBy<Song> { it.trackNumber }.thenBy { it.title }))
            }.sortedWith(compareBy<RecordAlbum> { it.year }.thenBy { it.title.lowercase(Locale.ROOT) }),
        )
    }
    .sortedBy { it.name.lowercase(Locale.ROOT) }

fun embeddedCover(song: Song): ByteArray? = runCatching {
    AudioFileIO.read(File(song.path)).tag?.firstArtwork?.binaryData
}.getOrNull()
