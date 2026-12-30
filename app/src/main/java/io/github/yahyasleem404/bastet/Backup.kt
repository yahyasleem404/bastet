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

private fun exportPreferences(context: Context): JSONObject {
    val result = JSONObject()
    context.getSharedPreferences("bastet", Context.MODE_PRIVATE).all.forEach { (key, value) ->
        when (value) {
            is String -> result.put(key, value)
            is Boolean -> result.put(key, value)
            is Int -> result.put(key, value)
            is Long -> result.put(key, value)
            is Float -> result.put(key, value.toDouble())
            is Set<*> -> result.put(key, JSONArray(value.filterIsInstance<String>()))
        }
    }
    return result
}

private fun restorePreferences(context: Context, json: JSONObject): Boolean {
    val editor = context.getSharedPreferences("bastet", Context.MODE_PRIVATE).edit().clear()
    json.keys().forEach { key ->
        when (val value = json.opt(key)) {
            is String -> editor.putString(key, value)
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Double -> editor.putFloat(key, value.toFloat())
            is JSONArray -> editor.putStringSet(
                key, (0 until value.length()).map { value.getString(it) }.toSet()
            )
        }
    }
    return editor.commit()
}

private fun portablePlaybackSnapshot(
    saved: JSONObject?,
    podcasts: JSONObject,
): JSONObject? {
    if (saved == null) return null
    val episodes = podcasts.getJSONArray("episodes")
    val original = saved.getJSONArray("items")
    val portable = JSONArray()
    var restoredCurrentIndex = -1
    val oldCurrentIndex = saved.optInt("currentIndex", 0)
    for (index in 0 until original.length()) {
        val item = JSONObject(original.getJSONObject(index).toString())
        val mediaId = item.optString("mediaId")
        if (mediaId.startsWith("podcast:")) {
            val guid = mediaId.removePrefix("podcast:")
            val episode = (0 until episodes.length())
                .map { episodes.getJSONObject(it) }
                .firstOrNull { it.optString("guid") == guid }
                ?: continue
            // Never export an app-private download path; use the feed's remote audio URL.
            item.put("uri", episode.getString("audioUrl"))
        }
        if (index == oldCurrentIndex) restoredCurrentIndex = portable.length()
        portable.put(item)
    }
    if (portable.length() == 0) return null
    val result = JSONObject(saved.toString())
        .put("items", portable)
        .put("currentIndex", restoredCurrentIndex.takeIf { it >= 0 } ?: 0)
    if (restoredCurrentIndex < 0) result.put("positionMs", 0L)
    return result.takeIf { PlaybackStateStore.isValidExport(it) }
}

fun writeBackup(context: Context, uri: Uri, tracks: List<Track>) {
    val prefs = context.getSharedPreferences("bastet", Context.MODE_PRIVATE)
    val known = JSONObject()
    tracks.forEach { known.put("${it.id}", JSONArray(listOf(it.title, it.band, it.album, it.albumId))) }
    val podcastBackup = PodcastStore(context).use { it.exportJson() }
    val playbackBackup = portablePlaybackSnapshot(
        PlaybackStateStore(context).exportJson(), podcastBackup
    )
    val root = JSONObject()
        .put("app", "bastet").put("version", 2)
        .put("name", prefs.getString("name", "Yahya"))
        .put("skin", prefs.getString("skin", "winter"))
        .put("coverColors", prefs.getBoolean("coverColors", true))
        .put("folders", JSONArray(prefs.getStringSet("folders", emptySet())))
        .put("collection", CollectionStore(context).exportJson())
        .put("gaps", JSONObject(prefs.getString("gaps", "{}")!!))
        .put("history", StatsDb.get(context).export())
        .put("tracks", known)
        .put("preferences", exportPreferences(context))
        .put("podcasts", podcastBackup)
        .put("playback", playbackBackup)
    context.contentResolver.openOutputStream(uri, "wt")!!.use {
        it.write(root.toString().toByteArray(Charsets.UTF_8))
        it.flush()
    }
}

/** Restores version-1 and version-2 backups. Returns a message for the user. */
fun restoreBackup(context: Context, uri: Uri, tracks: List<Track>): String {
    val text = context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
    val root = JSONObject(text)
    require(root.getString("app") == "bastet") { "This is not a Bastet backup." }
    val version = root.optInt("version", 0)
    require(version in 1..2) { "This Bastet backup version is not supported." }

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
    fun songs(old: List<Long>) = JSONArray(old.mapNotNull {
        songIds[it].also { new -> if (new == null) lost++ }
    })

    val collection = JSONObject(root.getJSONObject("collection").toString())
    collection.put("favoriteSongs", songs(collection.optJSONArray("favoriteSongs").longs()))
    val playlists = collection.optJSONObject("playlists") ?: JSONObject()
    playlists.keysList().forEach { playlists.put(it, songs(playlists.getJSONArray(it).longs())) }
    val notes = collection.optJSONObject("notes") ?: JSONObject()
    val moved = JSONObject()
    notes.keysList().forEach { key ->
        val value = notes.getString(key)
        val newKey = when {
            key.startsWith("song:") ->
                songIds[key.removePrefix("song:").toLongOrNull()]?.let { "song:$it" }
            key.startsWith("album:") -> {
                val rest = key.removePrefix("album:")
                albumIds[rest.substringBefore('/').toLongOrNull()]?.let {
                    "album:$it/${rest.substringAfter('/')}"
                }
            }
            else -> key
        }
        if (newKey == null) lost++ else moved.put(newKey, value)
    }
    collection.put("notes", moved)

    val saved = root.getJSONArray("history")
    val history = (0 until saved.length()).map {
        val item = saved.getJSONArray(it)
        Listen(
            songIds[item.getLong(0)] ?: -1,
            item.getString(1), item.getString(2), item.getString(3),
            item.getLong(4), item.getLong(5),
        )
    }
    val folders = root.getJSONArray("folders").let { array ->
        (0 until array.length()).map { array.getString(it) }.toSet()
    }

    // Validate optional state before mutating any existing user data.
    val podcastJson = root.optJSONObject("podcasts")
    val playbackJson = root.optJSONObject("playback")
    if (podcastJson != null) require(PodcastStore.isValidExport(podcastJson))
    if (playbackJson != null) require(PlaybackStateStore.isValidExport(playbackJson))

    StatsDb.get(context).replaceAll(history)
    val preferences = root.optJSONObject("preferences")
    if (preferences != null) {
        check(restorePreferences(context, preferences)) { "App preferences could not be restored." }
    } else {
        // Backward-compatible version-1 restore.
        context.getSharedPreferences("bastet", Context.MODE_PRIVATE).edit()
            .putString("name", root.getString("name"))
            .putString("skin", root.getString("skin"))
            .putBoolean("coverColors", root.getBoolean("coverColors"))
            .putStringSet("folders", folders)
            .putString("gaps", root.getJSONObject("gaps").toString())
            .commit().also { check(it) { "App preferences could not be restored." } }
    }
    // Restore collection after preferences: restorePreferences clears the preference file,
    // so writing collection first would silently erase the split collection schema and data.
    CollectionStore(context).replaceFromJson(collection)
    if (podcastJson != null) PodcastStore(context).use { it.importJson(podcastJson) }
    if (playbackJson != null) {
        require(PlaybackStateStore(context).importJson(playbackJson)) { "Saved playback state could not be restored." }
    } else {
        PlaybackStateStore(context).clear()
    }

    return if (lost == 0) {
        if (version == 1) "Backup restored. Podcast data and playback state were not included in this older backup."
        else "Backup restored. Downloaded podcast audio must be downloaded again."
    } else {
        "Restored. ${count(lost, "item")} had no matching song on this phone."
    }
}
