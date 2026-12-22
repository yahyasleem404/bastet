package io.github.yahyasleem404.bastet

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray

/** One listen. Names are stored too, so history survives moved or renamed files. */
data class Listen(
    val trackId: Long, val title: String, val band: String, val album: String, val at: Long, val ms: Long,
)

/** The listening history, kept only on this phone. */
class StatsDb private constructor(context: Context) : SQLiteOpenHelper(context, "stats.db", null, 1) {
    companion object {
        @Volatile private var instance: StatsDb? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: StatsDb(context.applicationContext).also { instance = it }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE listens (id INTEGER PRIMARY KEY, trackId INTEGER, title TEXT, band TEXT, album TEXT, at INTEGER, ms INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private fun values(l: Listen) = ContentValues().apply {
        put("trackId", l.trackId); put("title", l.title); put("band", l.band)
        put("album", l.album); put("at", l.at); put("ms", l.ms)
    }

    fun add(listen: Listen): Long = writableDatabase.insert("listens", null, values(listen))

    fun setTime(row: Long, ms: Long) {
        writableDatabase.update("listens", ContentValues().apply { put("ms", ms) }, "id = ?", arrayOf("$row"))
    }

    fun since(time: Long): List<Listen> = readableDatabase.rawQuery(
        "SELECT trackId, title, band, album, at, ms FROM listens WHERE at >= ?", arrayOf("$time"),
    ).use { c ->
        buildList {
            while (c.moveToNext()) add(
                Listen(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4), c.getLong(5))
            )
        }
    }

    fun export() = JSONArray().also { out ->
        since(0).forEach { out.put(JSONArray(listOf(it.trackId, it.title, it.band, it.album, it.at, it.ms))) }
    }

    fun replaceAll(listens: List<Listen>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("listens", null, null)
            listens.forEach { db.insert("listens", null, values(it)) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
