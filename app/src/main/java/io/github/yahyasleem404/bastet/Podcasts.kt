package io.github.yahyasleem404.bastet

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.net.HttpURLConnection
import java.net.URL
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class PodcastShow(val feed:String,val title:String,val author:String,val image:String,val description:String)
data class PodcastEpisode(val guid:String,val feed:String,val title:String,val description:String,val audioUrl:String,val image:String,val published:String,val duration:String,val localPath:String?,val playedPosition:Long,val isPlayed:Boolean,val chaptersUrl:String="")
data class PodcastChapter(val startTime:Long,val title:String,val image:String="",val url:String="")
data class PodcastSearchResult(val title:String,val author:String,val feed:String,val image:String,val summary:String)

class PodcastStore(context:Context):SQLiteOpenHelper(context.applicationContext,"bastet_podcasts.db",null,2) {
 override fun onCreate(db:SQLiteDatabase) {
  db.execSQL("CREATE TABLE shows(feed TEXT PRIMARY KEY,title TEXT,author TEXT,image TEXT,description TEXT,autoDownload INTEGER DEFAULT 1)")
  db.execSQL("CREATE TABLE episodes(guid TEXT PRIMARY KEY,feed TEXT,title TEXT,description TEXT,audioUrl TEXT,image TEXT,published TEXT,duration TEXT,localPath TEXT,playedPosition INTEGER DEFAULT 0,isPlayed INTEGER DEFAULT 0,chaptersUrl TEXT DEFAULT '')")
 }
 override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int) {
  if(oldVersion<2) db.execSQL("ALTER TABLE episodes ADD COLUMN chaptersUrl TEXT DEFAULT ''")
 }
 @Synchronized fun shows():List<PodcastShow> = readableDatabase.rawQuery("SELECT feed,title,author,image,description FROM shows ORDER BY title COLLATE NOCASE",null).use { c->buildList { while(c.moveToNext()) add(PodcastShow(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4))) } }
 @Synchronized fun episodes(feed:String?=null):List<PodcastEpisode> {
  val sql="SELECT guid,feed,title,description,audioUrl,image,published,duration,localPath,playedPosition,isPlayed,chaptersUrl FROM episodes"+if(feed==null)"" else " WHERE feed=?"
  return readableDatabase.rawQuery(sql,if(feed==null)null else arrayOf(feed)).use { c->
   buildList { while(c.moveToNext()) add(PodcastEpisode(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getString(6),c.getString(7),c.getString(8),c.getLong(9),c.getInt(10)!=0,c.getString(11).orEmpty())) }
  }.sortedWith(compareByDescending<PodcastEpisode> { publishedEpoch(it.published) }.thenByDescending { it.published })
 }
 @Synchronized fun subscribe(s:PodcastShow) { writableDatabase.execSQL("INSERT OR REPLACE INTO shows(feed,title,author,image,description,autoDownload) VALUES(?,?,?,?,?,COALESCE((SELECT autoDownload FROM shows WHERE feed=?),1))",arrayOf(s.feed,s.title,s.author,s.image,s.description,s.feed)) }
 @Synchronized fun autoDownload(feed:String,on:Boolean) { writableDatabase.execSQL("UPDATE shows SET autoDownload=? WHERE feed=?",arrayOf(if(on)1 else 0,feed)) }
 @Synchronized fun autoDownloadFeeds():Set<String> = readableDatabase.rawQuery("SELECT feed FROM shows WHERE autoDownload=1",null).use { c->buildSet { while(c.moveToNext()) add(c.getString(0)) } }
 @Synchronized fun upsert(e:PodcastEpisode) { writableDatabase.execSQL("INSERT OR REPLACE INTO episodes(guid,feed,title,description,audioUrl,image,published,duration,chaptersUrl,localPath,playedPosition,isPlayed) VALUES(?,?,?,?,?,?,?,?,?,COALESCE((SELECT localPath FROM episodes WHERE guid=?),NULL),COALESCE((SELECT playedPosition FROM episodes WHERE guid=?),0),COALESCE((SELECT isPlayed FROM episodes WHERE guid=?),0))",arrayOf(e.guid,e.feed,e.title,e.description,e.audioUrl,e.image,e.published,e.duration,e.chaptersUrl,e.guid,e.guid,e.guid)) }
 @Synchronized fun downloaded(guid:String,path:String) { writableDatabase.execSQL("UPDATE episodes SET localPath=? WHERE guid=?",arrayOf(path,guid)) }

 /** Persist podcast progress independently of the music listening-history database. */
 @Synchronized fun updateProgress(guid:String,positionMs:Long,durationMs:Long) {
  val completed=durationMs>0L && positionMs>=durationMs-30_000L
  writableDatabase.execSQL(
   "UPDATE episodes SET playedPosition=?,isPlayed=CASE WHEN ? THEN 1 ELSE isPlayed END WHERE guid=?",
   arrayOf(positionMs.coerceAtLeast(0L),if(completed)1 else 0,guid)
  )
 }

 /** Portable podcast metadata/progress export. Audio files remain app-private and are not copied. */
 @Synchronized fun exportJson():JSONObject {
  val showArray=JSONArray()
  readableDatabase.rawQuery("SELECT feed,title,author,image,description,autoDownload FROM shows ORDER BY title COLLATE NOCASE",null).use { c ->
   while(c.moveToNext()) showArray.put(JSONObject()
    .put("feed",c.getString(0)).put("title",c.getString(1)).put("author",c.getString(2))
    .put("image",c.getString(3)).put("description",c.getString(4)).put("autoDownload",c.getInt(5)!=0))
  }
  val episodeArray=JSONArray()
  readableDatabase.rawQuery("SELECT guid,feed,title,description,audioUrl,image,published,duration,playedPosition,isPlayed,chaptersUrl FROM episodes",null).use { c ->
   while(c.moveToNext()) episodeArray.put(JSONObject()
    .put("guid",c.getString(0)).put("feed",c.getString(1)).put("title",c.getString(2))
    .put("description",c.getString(3)).put("audioUrl",c.getString(4)).put("image",c.getString(5))
    .put("published",c.getString(6)).put("duration",c.getString(7)).put("playedPosition",c.getLong(8))
    .put("isPlayed",c.getInt(9)!=0).put("chaptersUrl",c.getString(10)))
  }
  return JSONObject().put("version",1).put("shows",showArray).put("episodes",episodeArray)
 }

 @Synchronized fun importJson(root:JSONObject) {
  require(isValidExport(root)) { "Podcast backup data is invalid." }
  val db=writableDatabase
  db.beginTransaction()
  try {
   db.delete("episodes",null,null)
   db.delete("shows",null,null)
   val shows=root.getJSONArray("shows")
   for(i in 0 until shows.length()) {
    val item=shows.getJSONObject(i)
    db.execSQL("INSERT INTO shows(feed,title,author,image,description,autoDownload) VALUES(?,?,?,?,?,?)",
     arrayOf(item.getString("feed"),item.optString("title"),item.optString("author"),item.optString("image"),item.optString("description"),if(item.optBoolean("autoDownload",true))1 else 0))
   }
   val episodes=root.getJSONArray("episodes")
   for(i in 0 until episodes.length()) {
    val item=episodes.getJSONObject(i)
    db.execSQL("INSERT INTO episodes(guid,feed,title,description,audioUrl,image,published,duration,localPath,playedPosition,isPlayed,chaptersUrl) VALUES(?,?,?,?,?,?,?,?,NULL,?,?,?)",
     arrayOf(item.getString("guid"),item.getString("feed"),item.optString("title"),item.optString("description"),item.getString("audioUrl"),item.optString("image"),item.optString("published"),item.optString("duration"),item.optLong("playedPosition",0L).coerceAtLeast(0L),if(item.optBoolean("isPlayed"))1 else 0,item.optString("chaptersUrl")))
   }
   db.setTransactionSuccessful()
  } finally { db.endTransaction() }
 }

 companion object {
  fun isValidExport(root:JSONObject):Boolean = runCatching {
   require(root.optInt("version")==1)
   val shows=root.getJSONArray("shows")
   val episodes=root.getJSONArray("episodes")
   for(i in 0 until shows.length()) require(shows.getJSONObject(i).getString("feed").isNotBlank())
   for(i in 0 until episodes.length()) {
    val episode=episodes.getJSONObject(i)
    require(episode.getString("guid").isNotBlank())
    require(episode.getString("feed").isNotBlank())
    require(episode.getString("audioUrl").isNotBlank())
    require(episode.optLong("playedPosition",0L)>=0L)
   }
   true
  }.getOrDefault(false)
 }
}


/** Downloads only after an explicit user action; no WorkManager/background job is created. */
suspend fun downloadPodcastEpisode(context:Context, episode:PodcastEpisode, onProgress:(Long,Long)->Unit = {_,_->}):String = withContext(Dispatchers.IO) {
 require(episode.audioUrl.startsWith("https://",true)||episode.audioUrl.startsWith("http://",true)) { "This episode has no valid audio URL." }
 val directory=File(context.applicationContext.filesDir,"podcasts").apply { mkdirs() }
 val digest=MessageDigest.getInstance("SHA-256").digest(episode.guid.toByteArray()).joinToString("") { "%02x".format(it) }
 val target=File(directory,"$digest.audio")
 if(target.exists()&&target.length()>0L) {
  PodcastStore(context).use { it.downloaded(episode.guid,target.absolutePath) }
  return@withContext target.absolutePath
 }
 val temporary=File(directory,"$digest.part")
 val connection=(URL(episode.audioUrl).openConnection() as HttpURLConnection).apply {
  connectTimeout=15000;readTimeout=30000;instanceFollowRedirects=true
  setRequestProperty("User-Agent","Bastet Podcasts/1.0")
  setRequestProperty("Accept","audio/*, */*")
 }
 try {
  val code=connection.responseCode
  if(code !in 200..299) throw IllegalStateException("Download failed: server returned HTTP $code")
  val total=connection.contentLengthLong
  var downloaded=0L
  connection.inputStream.use { input ->
   temporary.outputStream().buffered().use { output ->
    val buffer=ByteArray(64*1024)
    while(true) {
     val count=input.read(buffer)
     if(count<0) break
     output.write(buffer,0,count)
     downloaded+=count
     onProgress(downloaded,total)
    }
   }
  }
  if(!temporary.exists()||temporary.length()==0L) throw IllegalStateException("The downloaded episode is empty.")
  if(!temporary.renameTo(target)) {
   temporary.copyTo(target,overwrite=true)
   temporary.delete()
  }
  PodcastStore(context).use { it.downloaded(episode.guid,target.absolutePath) }
  target.absolutePath
 } catch(e:Exception) {
  temporary.delete()
  throw e
 } finally { connection.disconnect() }
}

private fun publishedEpoch(value:String):Long {
 if(value.isBlank()) return Long.MIN_VALUE
 val formats=listOf(
  DateTimeFormatter.RFC_1123_DATE_TIME,
  DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss Z",Locale.US),
  DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss z",Locale.US)
 )
 try { return Instant.parse(value).toEpochMilli() } catch (_:Exception) {}
 try { return OffsetDateTime.parse(value).toInstant().toEpochMilli() } catch (_:Exception) {}
 try { return ZonedDateTime.parse(value).toInstant().toEpochMilli() } catch (_:Exception) {}
 for(format in formats) {
  try { return ZonedDateTime.parse(value,format).toInstant().toEpochMilli() } catch (_:Exception) {}
 }
 return Long.MIN_VALUE
}

private fun podcastGet(url:String):String {
 val connection=(URL(url).openConnection() as HttpURLConnection).apply {
  connectTimeout=12000;readTimeout=18000;instanceFollowRedirects=true
  setRequestProperty("User-Agent","Bastet Podcasts/1.0")
  setRequestProperty("Accept","application/rss+xml, application/atom+xml, application/xml, text/xml, */*")
 }
 return try {
  val code=connection.responseCode
  if(code !in 200..299) throw IllegalStateException("Server returned HTTP $code")
  connection.inputStream.bufferedReader().use { it.readText() }
 } finally { connection.disconnect() }
}

fun parsePodcastFeed(feed:String):Pair<PodcastShow,List<PodcastEpisode>> {
 require(feed.startsWith("https://",true)||feed.startsWith("http://",true)) { "Enter a valid RSS or Atom feed URL." }
 val parser=XmlPullParserFactory.newInstance().newPullParser()
 parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true)
 parser.setInput(podcastGet(feed).reader())
 var title="";var author="";var image="";var description=""
 var inEntry=false;var field=""
 var episodeTitle="";var episodeDescription="";var guid="";var audio="";var episodeImage="";var date="";var duration="";var chaptersUrl=""
 val episodes=mutableListOf<PodcastEpisode>()
 fun attr(name:String):String?=(0 until parser.attributeCount).firstOrNull { parser.getAttributeName(it).equals(name,true) }?.let { parser.getAttributeValue(it) }
 fun resetEntry(){episodeTitle="";episodeDescription="";guid="";audio="";episodeImage="";date="";duration="";chaptersUrl=""}
 var event=parser.eventType
 while(event!=XmlPullParser.END_DOCUMENT) {
  when(event) {
   XmlPullParser.START_TAG -> {
    field=parser.name.lowercase()
    val local=parser.name.substringAfter(':').lowercase()
    if(local=="item"||local=="entry"){inEntry=true;resetEntry()}
    if(inEntry&&local=="enclosure")audio=attr("url").orEmpty()
    if(inEntry&&local=="chapters") chaptersUrl=attr("url").orEmpty()
    if(inEntry&&local=="link"&&(attr("rel")=="enclosure"||attr("type")?.startsWith("audio/")==true))audio=attr("href")?:attr("url")?:audio
    if(local=="image"||local=="thumbnail") {
     val imageUrl=attr("href")?:attr("url")
     if(!imageUrl.isNullOrBlank()){if(inEntry)episodeImage=imageUrl else image=imageUrl}
    }
    if(local=="url"&&!inEntry&&image.isBlank())field="channel_image_url"
   }
   XmlPullParser.TEXT,XmlPullParser.CDSECT -> {
    val value=parser.text?.trim().orEmpty()
    if(value.isNotEmpty())when(field.substringAfter(':')) {
     "title"->if(inEntry)episodeTitle=value else title=value
     "description","summary","encoded"->if(inEntry)episodeDescription=value else description=value
     "guid","id"->if(inEntry)guid=value
     "link"->if(inEntry&&audio.isBlank()&&value.startsWith("http"))audio=value
     "pubdate","published","updated"->if(inEntry)date=value
     "duration"->if(inEntry)duration=value
     "author","creator"->if(!inEntry)author=value
     "channel_image_url"->image=value
    }
   }
   XmlPullParser.END_TAG -> {
    val local=parser.name.substringAfter(':').lowercase()
    if(local=="item"||local=="entry") {
     if(audio.startsWith("http")&&episodeTitle.isNotBlank())episodes+=PodcastEpisode(guid.ifBlank{audio},feed,episodeTitle,episodeDescription,audio,episodeImage.ifBlank{image},date,duration,null,0,false,chaptersUrl)
     inEntry=false
    }
   }
  }
  event=parser.next()
 }
 if(title.isBlank())title=Uri.parse(feed).host?: "Podcast"
 return PodcastShow(feed,title,author,image,description) to episodes
}


suspend fun fetchPodcastChapters(url:String):List<PodcastChapter> = withContext(Dispatchers.IO) {
 if(!url.startsWith("https://",true)&&!url.startsWith("http://",true)) return@withContext emptyList()
 val root=org.json.JSONObject(podcastGet(url))
 val array=root.optJSONArray("chapters")?:JSONArray()
 buildList {
  for(i in 0 until array.length()) {
   val item=array.optJSONObject(i)?:continue
   val start=item.optLong("startTime",-1L)
   val title=item.optString("title").trim()
   if(start>=0L&&title.isNotBlank()) add(PodcastChapter(start,title,item.optString("img"),item.optString("url")))
  }
 }.sortedBy { it.startTime }
}

suspend fun searchPodcastDirectory(query:String):List<PodcastSearchResult> = withContext(Dispatchers.IO) {
 val q=java.net.URLEncoder.encode(query,"UTF-8")
 val arr=org.json.JSONObject(podcastGet("https://itunes.apple.com/search?media=podcast&entity=podcast&limit=30&term=$q")).optJSONArray("results")?:JSONArray()
 buildList { for(i in 0 until arr.length()) { val x=arr.optJSONObject(i)?:continue;val f=x.optString("feedUrl");if(f.isNotBlank())add(PodcastSearchResult(x.optString("collectionName"),x.optString("artistName"),f,x.optString("artworkUrl600").ifBlank{x.optString("artworkUrl100")},"")) } }
}

object PodcastScheduler {
 // Background podcast refresh and downloads are deliberately paused while runtime
 // stability is investigated. Cancel work queued by earlier app versions as well.
 fun ensure(c:Context) {
  try {
   val work=WorkManager.getInstance(c.applicationContext)
   work.cancelUniqueWork("podcast_refresh_periodic")
   work.cancelUniqueWork("podcast_refresh_manual")
  } catch (_:Exception) { /* Scheduling must never block app startup. */ }
 }
 fun refresh(c:Context) = Unit
}

class PodcastRefreshWorker(c:Context,p:WorkerParameters):CoroutineWorker(c,p) {
 override suspend fun doWork():Result = Result.success()
}
