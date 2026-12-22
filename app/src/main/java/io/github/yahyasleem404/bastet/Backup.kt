package io.github.yahyasleem404.bastet

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/*
 * Song ids differ between phones and installs, so the backup also records each
 * song's title, band and album, and restoring matches on those.
 */

private fun JSONArray?.longs() = (0 until (this?.length() ?: 0)).map { this!!.getLong(it) }

private fun JSONObject.keysList() = keys().asSequence().toList()

fun writeBackup(context: Context, uri: Uri, tracks: List<Track>) {
    val prefs = context.getSharedPreferences("bastet", Context.MODE_PRIVATE)
    val known = JSONObject()
    tracks.forEach { known.put("${it.id}", JSONArray(listOf(it.title, it.band, it.album, it.albumId))) }
    val root = JSONObject()
        .put("app", "bastet").put("version", 1)
        .put("name", prefs.getString("name", "Yahya"))
        .put("skin", prefs.getString("skin", "winter"))
        .put("coverColors", prefs.getBoolean("coverColors", true))
        .put("folders", JSONArray(prefs.getStringSet("folders", emptySet())))
        .put("collection", JSONObject(prefs.getString("collection", "{}")!!))
        .put("gaps", JSONObject(prefs.getString("gaps", "{}")!!))
        .put("history", StatsDb.get(context).export())
        .put("tracks", known)
    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(root.toString().toByteArray()) }
}

/** Replaces the current data with the backup. Returns a message for the user. */
fun restoreBackup(context: Context, uri: Uri, tracks: List<Track>): String {
    val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
    val root = JSONObject(text)
    require(root.getString("app") == "bastet")

    val known = root.getJSONObject("tracks")
    val byName = tracks.associateBy { Triple(it.title, it.band, it.album) }
    val songIds = mutableMapOf<Long, Long>()
    val albumIds = mutableMapOf<Long, Long>()
    known.keysList().forEach { key ->
        val t = known.getJSONArray(key)
        byName[Triple(t.getString(0), t.getString(1), t.getString(2))]?.let {
            songIds[key.toLong()] = it.id
            albumIds[t.getLong(3)] = it.albumId
        }
    }
    var lost = 0
    fun songs(old: List<Long>) = JSONArray(old.mapNotNull { songIds[it].also { new -> if (new == null) lost++ } })

    val collection = root.getJSONObject("collection")
    collection.put("favoriteSongs", songs(collection.optJSONArray("favoriteSongs").longs()))
    val playlists = collection.optJSONObject("playlists") ?: JSONObject()
    playlists.keysList().forEach { playlists.put(it, songs(playlists.getJSONArray(it).longs())) }
    val notes = collection.optJSONObject("notes") ?: JSONObject()
    val moved = JSONObject()
    notes.keysList().forEach { key ->
        val value = notes.getString(key)
        val newKey = when {
            key.startsWith("song:") -> songIds[key.removePrefix("song:").toLongOrNull()]?.let { "song:$it" }
            key.startsWith("album:") -> {
                val rest = key.removePrefix("album:")
                albumIds[rest.substringBefore('/').toLongOrNull()]?.let { "album:$it/${rest.substringAfter('/')}" }
            }
            else -> key
        }
        if (newKey == null) lost++ else moved.put(newKey, value)
    }
    collection.put("notes", moved)

    val saved = root.getJSONArray("history")
    val history = (0 until saved.length()).map {
        val l = saved.getJSONArray(it)
        Listen(
            songIds[l.getLong(0)] ?: -1, l.getString(1), l.getString(2), l.getString(3),
            l.getLong(4), l.getLong(5),
        )
    }
    val folders = root.getJSONArray("folders").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }

    // Everything has been read without error, so it is safe to write.
    StatsDb.get(context).replaceAll(history)
    context.getSharedPreferences("bastet", Context.MODE_PRIVATE).edit()
        .putString("name", root.getString("name"))
        .putString("skin", root.getString("skin"))
        .putBoolean("coverColors", root.getBoolean("coverColors"))
        .putStringSet("folders", folders)
        .putString("collection", collection.toString())
        .putString("gaps", root.getJSONObject("gaps").toString())
        .apply()
    return if (lost == 0) "Backup restored" else "Restored. ${count(lost, "item")} had no matching song on this phone."
}
