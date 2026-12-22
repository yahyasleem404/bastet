package io.github.yahyasleem404.bastet

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.exoplayer.MetadataRetriever
import androidx.media3.extractor.metadata.id3.BinaryFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment

private val timestamps = Regex("\\[\\d{1,3}:\\d{2}([.:]\\d{1,3})?]")

/** Unsynced lyrics frame: encoding byte, 3 letter language, description, 0, text. */
private fun decodeUslt(data: ByteArray): String? {
    if (data.size < 5) return null
    val charset = when (data[0].toInt()) {
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> Charsets.ISO_8859_1
    }
    val body = String(data, 4, data.size - 4, charset)
    return body.substringAfter('\u0000', body).trimStart('\uFEFF')
}

private fun lyricsIn(entry: Metadata.Entry): String? = when {
    // MP3
    entry is BinaryFrame && (entry.id == "USLT" || entry.id == "ULT") -> decodeUslt(entry.data)
    // M4A
    entry is TextInformationFrame && entry.id == "USLT" -> entry.values.firstOrNull()
    // FLAC, OGG, Opus
    entry is VorbisComment && entry.key.uppercase() in setOf("LYRICS", "UNSYNCEDLYRICS") -> entry.value
    else -> null
}

/** Reads the lyrics stored inside the song file, or null if it has none. Call off the main thread. */
fun readLyrics(context: Context, trackId: Long): String? = runCatching {
    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, trackId)
    val groups = MetadataRetriever.retrieveMetadata(context, MediaItem.fromUri(uri)).get()
    (0 until groups.length).asSequence()
        .flatMap { g -> (0 until groups[g].length).asSequence().map { groups[g].getFormat(it) } }
        .mapNotNull { it.metadata }
        .flatMap { m -> (0 until m.length()).asSequence().map { m[it] } }
        .mapNotNull { lyricsIn(it) }
        .map { it.replace(timestamps, "").replace("\r\n", "\n").replace('\r', '\n').trim() }
        .firstOrNull { it.isNotEmpty() }
}.getOrNull()
