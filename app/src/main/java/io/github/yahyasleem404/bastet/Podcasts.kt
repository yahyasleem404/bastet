package io.github.yahyasleem404.bastet

import android.content.Context
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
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

class PodcastStore(context:Context):SQLiteOpenHelper(context,"bastet_podcasts.db",null,1) {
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
 @Synchronized fun unsubscribe(feed:String) { writableDatabase.delete("shows","feed=?",arrayOf(feed));writableDatabase.delete("episodes","feed=?",arrayOf(feed)) }
 @Synchronized fun autoDownload(feed:String,on:Boolean) { writableDatabase.execSQL("UPDATE shows SET autoDownload=? WHERE feed=?",arrayOf(if(on)1 else 0,feed)) }
 @Synchronized fun autoDownloadFeeds():Set<String> = readableDatabase.rawQuery("SELECT feed FROM shows WHERE autoDownload=1",null).use { c->buildSet { while(c.moveToNext()) add(c.getString(0)) } }
 @Synchronized fun upsert(e:PodcastEpisode) { writableDatabase.execSQL("INSERT OR IGNORE INTO episodes(guid,feed,title,description,audioUrl,image,published,duration) VALUES(?,?,?,?,?,?,?,?)",arrayOf(e.guid,e.feed,e.title,e.description,e.audioUrl,e.image,e.published,e.duration)) }
 @Synchronized fun downloaded(guid:String,path:String) { writableDatabase.execSQL("UPDATE episodes SET localPath=? WHERE guid=?",arrayOf(path,guid)) }
 @Synchronized fun progress(guid:String,pos:Long,played:Boolean) { writableDatabase.execSQL("UPDATE episodes SET playedPosition=?,isPlayed=? WHERE guid=?",arrayOf(pos,if(played)1 else 0,guid)) }
}

private fun podcastGet(url:String):String {
 val c=(URL(url).openConnection() as HttpURLConnection).apply { connectTimeout=15000;readTimeout=20000;instanceFollowRedirects=true;setRequestProperty("User-Agent","Bastet Podcasts/1.0") }
 return try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
}

fun parsePodcastFeed(feed:String):Pair<PodcastShow,List<PodcastEpisode>> {
 val p=XmlPullParserFactory.newInstance().newPullParser();p.setInput(podcastGet(feed).reader())
 var title="Untitled podcast";var author="";var image="";var description="";var tag="";var inside=false
 var et="";var ed="";var guid="";var audio="";var ei="";var date="";var duration=""
 val episodes=mutableListOf<PodcastEpisode>()
 fun attr(n:String):String?=(0 until p.attributeCount).firstOrNull { p.getAttributeName(it).equals(n,true) }?.let { p.getAttributeValue(it) }
 var event=p.eventType
 while(event!=XmlPullParser.END_DOCUMENT) {
  when(event) {
   XmlPullParser.START_TAG -> {
    tag=p.name.lowercase()
    if(tag=="item"||tag=="entry") { inside=true;et="";ed="";guid="";audio="";ei="";date="";duration="" }
    if(inside&&tag=="enclosure") audio=attr("url").orEmpty()
    if(inside&&tag=="link"&&(attr("rel")=="enclosure"||attr("type")?.startsWith("audio/")==true)) audio=attr("href")?:attr("url")?:audio
    if(tag=="itunes:image"||tag=="image"||tag=="thumbnail") { val u=attr("href")?:attr("url").orEmpty();if(inside)ei=u else image=u }
   }
   XmlPullParser.TEXT,XmlPullParser.CDSECT -> {
    val v=p.text?.trim().orEmpty()
    if(v.isNotEmpty()) when(tag) {
     "title"->if(inside)et=v else title=v
     "description","summary","content:encoded"->if(inside)ed=v else description=v
     "guid","id"->if(inside)guid=v
     "link"->if(inside&&audio.isBlank()&&v.startsWith("http"))audio=v
     "pubdate","published","updated"->if(inside)date=v
     "itunes:duration"->if(inside)duration=v
     "itunes:author","author"->if(!inside)author=v
    }
   }
   XmlPullParser.END_TAG -> if(p.name.equals("item",true)||p.name.equals("entry",true)) {
    if(audio.startsWith("http")&&et.isNotBlank()) episodes+=PodcastEpisode(guid.ifBlank{audio},feed,et,ed,audio,ei.ifBlank{image},date,duration,null,0,false)
    inside=false
   }
  }
  event=p.next()
 }
 if(title=="Untitled podcast") title=Uri.parse(feed).host?:title
 return PodcastShow(feed,title,author,image,description) to episodes
}

suspend fun searchPodcastDirectory(query:String):List<PodcastSearchResult> = withContext(Dispatchers.IO) {
 val q=java.net.URLEncoder.encode(query,"UTF-8")
 val arr=org.json.JSONObject(podcastGet("https://itunes.apple.com/search?media=podcast&entity=podcast&limit=30&term=$q")).optJSONArray("results")?:JSONArray()
 buildList { for(i in 0 until arr.length()) { val x=arr.optJSONObject(i)?:continue;val f=x.optString("feedUrl");if(f.isNotBlank())add(PodcastSearchResult(x.optString("collectionName"),x.optString("artistName"),f,x.optString("artworkUrl600"),"")) } }
}

object PodcastScheduler {
 fun ensure(c:Context) {
  val constraints=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
  val periodic=PeriodicWorkRequestBuilder<PodcastRefreshWorker>(12,TimeUnit.HOURS).setConstraints(constraints).build()
  WorkManager.getInstance(c).enqueueUniquePeriodicWork("podcast_refresh_periodic",ExistingPeriodicWorkPolicy.KEEP,periodic)
  val initial=OneTimeWorkRequestBuilder<PodcastRefreshWorker>().setConstraints(constraints).build()
  WorkManager.getInstance(c).enqueueUniqueWork("podcast_refresh_initial",ExistingWorkPolicy.KEEP,initial)
 }
 fun refresh(c:Context) {
  val request=OneTimeWorkRequestBuilder<PodcastRefreshWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
  WorkManager.getInstance(c).enqueueUniqueWork("podcast_refresh_manual",ExistingWorkPolicy.KEEP,request)
 }
}

class PodcastRefreshWorker(c:Context,p:WorkerParameters):CoroutineWorker(c,p) {
 override suspend fun doWork():Result=withContext(Dispatchers.IO) {
  val store=PodcastStore(applicationContext)
  try {
   val subscribed=store.shows()
   if(subscribed.isNotEmpty()) {
    val manager=applicationContext.getSystemService(NotificationManager::class.java)
    if(Build.VERSION.SDK_INT>=26) manager.createNotificationChannel(NotificationChannel("podcast_downloads","Podcast downloads",NotificationManager.IMPORTANCE_LOW))
    val notification=NotificationCompat.Builder(applicationContext,"podcast_downloads")
     .setSmallIcon(android.R.drawable.stat_sys_download)
     .setContentTitle("Bastet Podcasts")
     .setContentText("Checking subscriptions and downloading new episodes")
     .setOngoing(true).setOnlyAlertOnce(true).build()
    if(Build.VERSION.SDK_INT>=29) setForeground(ForegroundInfo(7312,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)) else setForeground(ForegroundInfo(7312,notification))
   }
   val auto=store.autoDownloadFeeds()
   for(show in subscribed) {
    val (_,fresh)=parsePodcastFeed(show.feed)
    fresh.forEach { store.upsert(it) }
    if(show.feed in auto) for(ep in fresh.take(3)) {
     if(store.episodes(show.feed).firstOrNull{it.guid==ep.guid}?.localPath!=null)continue
     try {
      val name=Uri.parse(ep.audioUrl).lastPathSegment.orEmpty()
      val ext=name.substringAfterLast('.', "mp3").takeIf{it.matches(Regex("[A-Za-z0-9]{2,5}"))}?: "mp3"
      val dir=File(applicationContext.filesDir,"podcasts").apply{mkdirs()}
      val target=File(dir,ep.guid.hashCode().toUInt().toString(16)+".$ext")
      val c=(URL(ep.audioUrl).openConnection() as HttpURLConnection).apply{connectTimeout=15000;readTimeout=30000;instanceFollowRedirects=true}
      try{c.inputStream.use{input->target.outputStream().use{output->input.copyTo(output)}}}finally{c.disconnect()}
      store.downloaded(ep.guid,target.absolutePath)
     }catch(_:Exception){/* Retry on next scheduled refresh. */}
    }
   }
   Result.success()
  }catch(_:Exception){Result.retry()}finally{store.close()}
 }
}
