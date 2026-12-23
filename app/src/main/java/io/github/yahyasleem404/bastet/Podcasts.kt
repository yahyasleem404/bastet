package io.github.yahyasleem404.bastet

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

data class PodcastShow(val feed:String,val title:String,val author:String,val image:String,val description:String)
data class PodcastEpisode(val guid:String,val feed:String,val title:String,val description:String,val audioUrl:String,val image:String,val published:String,val duration:String,val localPath:String?,val playedPosition:Long,val isPlayed:Boolean)
data class PodcastSearchResult(val title:String,val author:String,val feed:String,val image:String,val summary:String)

class PodcastStore(context:Context):SQLiteOpenHelper(context.applicationContext,"bastet_podcasts.db",null,1) {
 override fun onCreate(db:SQLiteDatabase) {
  db.execSQL("CREATE TABLE shows(feed TEXT PRIMARY KEY,title TEXT,author TEXT,image TEXT,description TEXT,autoDownload INTEGER DEFAULT 1)")
  db.execSQL("CREATE TABLE episodes(guid TEXT PRIMARY KEY,feed TEXT,title TEXT,description TEXT,audioUrl TEXT,image TEXT,published TEXT,duration TEXT,localPath TEXT,playedPosition INTEGER DEFAULT 0,isPlayed INTEGER DEFAULT 0)")
 }
 override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int)=Unit
 @Synchronized fun shows():List<PodcastShow> = readableDatabase.rawQuery("SELECT feed,title,author,image,description FROM shows ORDER BY title COLLATE NOCASE",null).use { c->buildList { while(c.moveToNext()) add(PodcastShow(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4))) } }
 @Synchronized fun episodes(feed:String?=null):List<PodcastEpisode> {
  val sql=if(feed==null)"SELECT guid,feed,title,description,audioUrl,image,published,duration,localPath,playedPosition,isPlayed FROM episodes ORDER BY published DESC" else "SELECT guid,feed,title,description,audioUrl,image,published,duration,localPath,playedPosition,isPlayed FROM episodes WHERE feed=? ORDER BY published DESC"
  return readableDatabase.rawQuery(sql,if(feed==null)null else arrayOf(feed)).use { c->buildList { while(c.moveToNext()) add(PodcastEpisode(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getString(6),c.getString(7),c.getString(8),c.getLong(9),c.getInt(10)!=0)) } }
 }
 @Synchronized fun subscribe(s:PodcastShow) { writableDatabase.execSQL("INSERT OR REPLACE INTO shows(feed,title,author,image,description,autoDownload) VALUES(?,?,?,?,?,COALESCE((SELECT autoDownload FROM shows WHERE feed=?),1))",arrayOf(s.feed,s.title,s.author,s.image,s.description,s.feed)) }
 @Synchronized fun autoDownload(feed:String,on:Boolean) { writableDatabase.execSQL("UPDATE shows SET autoDownload=? WHERE feed=?",arrayOf(if(on)1 else 0,feed)) }
 @Synchronized fun autoDownloadFeeds():Set<String> = readableDatabase.rawQuery("SELECT feed FROM shows WHERE autoDownload=1",null).use { c->buildSet { while(c.moveToNext()) add(c.getString(0)) } }
 @Synchronized fun upsert(e:PodcastEpisode) { writableDatabase.execSQL("INSERT OR IGNORE INTO episodes(guid,feed,title,description,audioUrl,image,published,duration) VALUES(?,?,?,?,?,?,?,?)",arrayOf(e.guid,e.feed,e.title,e.description,e.audioUrl,e.image,e.published,e.duration)) }
 @Synchronized fun downloaded(guid:String,path:String) { writableDatabase.execSQL("UPDATE episodes SET localPath=? WHERE guid=?",arrayOf(path,guid)) }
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
 var episodeTitle="";var episodeDescription="";var guid="";var audio="";var episodeImage="";var date="";var duration=""
 val episodes=mutableListOf<PodcastEpisode>()
 fun attr(name:String):String?=(0 until parser.attributeCount).firstOrNull { parser.getAttributeName(it).equals(name,true) }?.let { parser.getAttributeValue(it) }
 fun resetEntry(){episodeTitle="";episodeDescription="";guid="";audio="";episodeImage="";date="";duration=""}
 var event=parser.eventType
 while(event!=XmlPullParser.END_DOCUMENT) {
  when(event) {
   XmlPullParser.START_TAG -> {
    field=parser.name.lowercase()
    val local=parser.name.substringAfter(':').lowercase()
    if(local=="item"||local=="entry"){inEntry=true;resetEntry()}
    if(inEntry&&local=="enclosure")audio=attr("url").orEmpty()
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
     if(audio.startsWith("http")&&episodeTitle.isNotBlank())episodes+=PodcastEpisode(guid.ifBlank{audio},feed,episodeTitle,episodeDescription,audio,episodeImage.ifBlank{image},date,duration,null,0,false)
     inEntry=false
    }
   }
  }
  event=parser.next()
 }
 if(title.isBlank())title=Uri.parse(feed).host?: "Podcast"
 return PodcastShow(feed,title,author,image,description) to episodes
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
   work.cancelUniquePeriodicWork("podcast_refresh_periodic")
  } catch (_:Exception) { /* Scheduling must never block app startup. */ }
 }
 fun refresh(c:Context) = Unit
}

class PodcastRefreshWorker(c:Context,p:WorkerParameters):CoroutineWorker(c,p) {
 override suspend fun doWork():Result = Result.success()
 
 /*
  Background refresh/download implementation is retained below for reference during
  the stability investigation, but doWork exits above and cannot execute it.
  */
 private suspend fun legacyWork():Result=withContext(Dispatchers.IO) {
  val store=PodcastStore(applicationContext)
  try {
   val subscribed=store.shows()
   if(subscribed.isNotEmpty()) {
    val manager=applicationContext.getSystemService(NotificationManager::class.java)
    if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(NotificationChannel("podcast_downloads","Podcast downloads",NotificationManager.IMPORTANCE_LOW))
    val notification=NotificationCompat.Builder(applicationContext,"podcast_downloads").setSmallIcon(android.R.drawable.stat_sys_download)
     .setContentTitle("Bastet Podcasts").setContentText("Checking subscriptions and downloading new episodes")
     .setOngoing(true).setOnlyAlertOnce(true).build()
    if(Build.VERSION.SDK_INT>=29)setForeground(ForegroundInfo(7312,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC))else setForeground(ForegroundInfo(7312,notification))
   }
   val auto=store.autoDownloadFeeds()
   for(show in subscribed) {
    val (_,fresh)=parsePodcastFeed(show.feed)
    fresh.forEach { store.upsert(it) }
    if(show.feed in auto)for(ep in fresh.take(3)) {
     val saved=store.episodes(show.feed).firstOrNull{it.guid==ep.guid}
     if(saved?.localPath?.let{File(it).exists()}==true)continue
     try {
      val segment=Uri.parse(ep.audioUrl).lastPathSegment.orEmpty()
      val ext=segment.substringAfterLast('.', "mp3").takeIf{it.matches(Regex("[A-Za-z0-9]{2,5}"))}?: "mp3"
      val dir=File(applicationContext.filesDir,"podcasts").apply{mkdirs()}
      val target=File(dir,ep.guid.hashCode().toUInt().toString(16)+".$ext")
      val connection=(URL(ep.audioUrl).openConnection() as HttpURLConnection).apply{connectTimeout=12000;readTimeout=30000;instanceFollowRedirects=true}
      try{connection.inputStream.use{input->target.outputStream().use{output->input.copyTo(output)}}}finally{connection.disconnect()}
      store.downloaded(ep.guid,target.absolutePath)
     }catch(_:Exception){/* Retry on next scheduled refresh. */}
    }
   }
   Result.success()
  }catch(_:Exception){Result.retry()}finally{store.close()}
 }
}
