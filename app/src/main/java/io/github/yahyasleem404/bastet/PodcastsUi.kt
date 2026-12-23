package io.github.yahyasleem404.bastet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun PodcastArtwork(url:String,modifier:Modifier=Modifier) {
 Box(modifier.clip(RoundedCornerShape(10.dp)).background(Slate),contentAlignment=Alignment.Center) {
  if(url.startsWith("https://")||url.startsWith("http://")) {
   SubcomposeAsyncImage(model=url,contentDescription="Podcast artwork",
    modifier=Modifier.fillMaxSize(),contentScale=androidx.compose.ui.layout.ContentScale.Crop,
    loading={CircularProgressIndicator(Modifier.size(16.dp),color=Ice,strokeWidth=1.5.dp)},
    error={Text("◉",color=Ice,fontSize=20.sp)})
  } else Text("◉",color=Ice,fontSize=20.sp)
 }
}

@Composable
private fun PodcastBusy(label:String) {
 Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
  CircularProgressIndicator(Modifier.size(16.dp),color=Ice,strokeWidth=2.dp)
  Text(label,Modifier.padding(start=9.dp),color=Mist,fontSize=11.sp)
 }
}

@Composable
private fun PodcastEpisodeRow(
 episode:PodcastEpisode,
 downloading:Boolean,
 progress:Float?,
 onPlay:()->Unit,
 onDownload:()->Unit
) {
 Row(Modifier.fillMaxWidth().padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
  Column(Modifier.weight(1f).clickable(onClick=onPlay).padding(end=8.dp)) {
   Text(episode.title,color=Snow,maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=13.sp)
   Text(if(episode.localPath!=null)"Downloaded" else episode.published.ifBlank{"Tap to stream"},
    color=if(episode.localPath!=null)Ice else Mist,fontSize=9.sp)
   if(downloading) {
    if(progress!=null) LinearProgressIndicator(progress=progress,modifier=Modifier.fillMaxWidth().padding(top=5.dp),color=Ice,trackColor=Line)
    else LinearProgressIndicator(modifier=Modifier.fillMaxWidth().padding(top=5.dp),color=Ice,trackColor=Line)
    Text(progress?.let { "${(it*100).toInt()}% downloaded" } ?: "Downloading…",color=Ice,fontSize=9.sp)
   }
  }
  if(episode.localPath!=null) {
   Text("SAVED",color=Ice,fontSize=9.sp,modifier=Modifier.padding(horizontal=7.dp))
  } else {
   TextButton(enabled=!downloading,onClick=onDownload,contentPadding=PaddingValues(horizontal=7.dp,vertical=2.dp)) {
    Text(if(downloading)"Saving…" else "↓ Download",fontSize=10.sp)
   }
  }
  Text("▶",color=Ice,fontSize=15.sp,modifier=Modifier.clickable(onClick=onPlay).padding(start=5.dp,end=3.dp))
 }
 HorizontalDivider(color=Line.copy(alpha=.4f))
}

@Composable
fun PodcastsScreen(onPlay:(PodcastEpisode)->Unit) {
 val context=LocalContext.current
 val scope=rememberCoroutineScope()
 val store=remember { PodcastStore(context) }
 var shows by remember { mutableStateOf<List<PodcastShow>>(emptyList()) }
 var episodes by remember { mutableStateOf<List<PodcastEpisode>>(emptyList()) }
 var auto by remember { mutableStateOf<Set<String>>(emptySet()) }
 var query by remember { mutableStateOf("") }
 var feedUrl by remember { mutableStateOf("") }
 var results by remember { mutableStateOf<List<PodcastSearchResult>>(emptyList()) }
 var selected by remember { mutableStateOf<String?>(null) }
 var section by remember { mutableStateOf("Shows") }
 var downloading by remember { mutableStateOf<Set<String>>(emptySet()) }
 var downloadProgress by remember { mutableStateOf<Map<String,Float>>(emptyMap()) }
 var busy by remember { mutableStateOf(false) }
 var busyLabel by remember { mutableStateOf("Loading your podcasts…") }
 var loadingFeeds by remember { mutableStateOf<Set<String>>(emptySet()) }
 var error by remember { mutableStateOf<String?>(null) }
 var discover by remember { mutableStateOf(false) }
 var ready by remember { mutableStateOf(false) }

 suspend fun reload() {
  val data=withContext(Dispatchers.IO){Triple(store.shows(),store.episodes(),store.autoDownloadFeeds())}
  shows=data.first;episodes=data.second;auto=data.third;ready=true
 }
 suspend fun addSubscription(feed:String,fallback:PodcastSearchResult?=null) {
  val parsed=withContext(Dispatchers.IO){parsePodcastFeed(feed)}
  val show=if(parsed.first.image.isBlank()&&fallback!=null)parsed.first.copy(image=fallback.image)else parsed.first
  withContext(Dispatchers.IO) {
   store.subscribe(show)
   parsed.second.forEach { ep->store.upsert(if(ep.image.isBlank()&&show.image.isNotBlank())ep.copy(image=show.image)else ep) }
  }
  reload()
  PodcastScheduler.refresh(context)
  discover=false
 }
 suspend fun fetchFeed(feed:String) {
  loadingFeeds=loadingFeeds+feed
  try {
   val parsed=withContext(Dispatchers.IO){parsePodcastFeed(feed)}
   withContext(Dispatchers.IO){parsed.second.forEach { ep->store.upsert(if(ep.image.isBlank())ep.copy(image=parsed.first.image)else ep) }}
   reload()
  } finally { loadingFeeds=loadingFeeds-feed }
 }
 LaunchedEffect(Unit) {
  try { busy=true;busyLabel="Loading your podcast library…";reload() }
  catch(e:Exception){error=e.message?: "Could not load podcast library";ready=true}
  finally {busy=false}
 }
 DisposableEffect(store) { onDispose { store.close() } }

 Column(Modifier.fillMaxSize()) {
  Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
   Column(Modifier.weight(1f)) {
    Text("Podcasts",style=serif(25),color=Snow)
    Text(if(busy)busyLabel else "Your shows and episodes",color=Mist,fontSize=11.sp)
   }
   TextButton(onClick={discover=!discover;selected=null;error=null}) { Text(if(discover)"Library" else "Discover") }
   TextButton(enabled=!busy,onClick={
    scope.launch {
     busy=true;busyLabel="Fetching episode lists…";error=null
     try {
      val feeds=withContext(Dispatchers.IO){store.shows().map{it.feed}}
      feeds.forEach { fetchFeed(it) }
      PodcastScheduler.refresh(context)
     } catch(e:Exception){error=e.message?: "Could not refresh podcasts"}
     finally {busy=false}
    }
   }) { Text("Refresh") }
  }
  if(busy) LinearProgressIndicator(Modifier.fillMaxWidth(),color=Ice,trackColor=Line)
  error?.let { Text(it,Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=5.dp),color=MaterialTheme.colorScheme.error,fontSize=11.sp) }

  if(discover) {
   OutlinedTextField(query,{query=it},Modifier.fillMaxWidth().padding(horizontal=16.dp),singleLine=true,
    label={Text("Search podcasts")},placeholder={Text("Title, creator or topic")})
   Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
    Button(enabled=!busy&&query.isNotBlank(),onClick={
     busy=true;busyLabel="Searching podcast directory…";error=null
     scope.launch { try { results=searchPodcastDirectory(query) } catch(e:Exception){error=e.message?: "Search failed"} finally {busy=false} }
    }) { Text("Search") }
    if(busy) { CircularProgressIndicator(Modifier.padding(start=12.dp).size(18.dp),color=Ice,strokeWidth=2.dp);Text(busyLabel,Modifier.padding(start=8.dp),fontSize=11.sp,color=Mist) }
   }
   OutlinedTextField(feedUrl,{feedUrl=it},Modifier.fillMaxWidth().padding(horizontal=16.dp),singleLine=true,
    label={Text("RSS feed URL")},placeholder={Text("https://…/feed.xml")})
   TextButton(enabled=!busy&&feedUrl.isNotBlank(),onClick={
    busy=true;busyLabel="Reading feed and adding show…";error=null
    scope.launch { try { addSubscription(feedUrl.trim());feedUrl="";selected=null } catch(e:Exception){error=e.message?: "Could not add this feed"} finally {busy=false} }
   }) { Text("Add RSS feed") }
   if(results.isNotEmpty()) {
    Text("DISCOVER",Modifier.padding(start=16.dp,top=7.dp,bottom=3.dp),color=Ice,fontSize=10.sp,letterSpacing=1.2.sp)
    LazyColumn(contentPadding=PaddingValues(bottom=12.dp)) {
     items(results,key={it.feed}) { result ->
      Row(Modifier.fillMaxWidth().clickable(enabled=!busy) {
       busy=true;busyLabel="Adding podcast…";error=null
       scope.launch { try { addSubscription(result.feed,result) } catch(e:Exception){error=e.message?: "Could not subscribe"} finally {busy=false} }
      }.padding(horizontal=16.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
       PodcastArtwork(result.image,Modifier.size(46.dp))
       Column(Modifier.weight(1f).padding(horizontal=10.dp)) {
        Text(result.title,color=Snow,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text(result.author,color=Mist,fontSize=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
       }
       Text("＋",color=Ice,fontSize=20.sp)
      }
     }
    }
   }
  } else {
   Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
    Text("MANUAL DOWNLOADS ONLY",color=Mist,fontSize=10.sp,letterSpacing=.7.sp)
   }
   Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
    listOf("Shows","New","Downloads").forEach { item ->
     val active=section==item
     TextButton(onClick={section=item;selected=null},modifier=Modifier.weight(1f),contentPadding=PaddingValues(vertical=4.dp)) {
      Text(item,color=if(active)Ice else Mist,fontSize=12.sp)
     }
    }
   }
   if(!ready) {
    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){PodcastBusy("Loading your library…")}
   } else if(section=="New") {
    val latest=episodes.take(50)
    if(latest.isEmpty()) {
     Column(Modifier.fillMaxSize().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
      Text("No episodes yet.",style=serif(20),color=Snow)
      Text("Refresh your shows to find the latest releases.",Modifier.padding(top=6.dp),color=Mist,fontSize=11.sp)
     }
    } else {
     Text("LATEST RELEASES · NEWEST FIRST",Modifier.padding(start=16.dp,top=5.dp,bottom=4.dp),color=Ice,fontSize=10.sp,letterSpacing=.8.sp)
     LazyColumn(contentPadding=PaddingValues(start=16.dp,end=16.dp,bottom=24.dp)) {
      items(latest,key={it.guid}) { ep ->
       PodcastEpisodeRow(ep,ep.guid in downloading,downloadProgress[ep.guid],{onPlay(ep)}) {
        downloading=downloading+ep.guid
        downloadProgress=downloadProgress+(ep.guid to 0f)
        scope.launch {
         try { downloadPodcastEpisode(context,ep) { done,total ->
          downloadProgress=downloadProgress+(ep.guid to if(total>0L) (done.toFloat()/total).coerceIn(0f,1f) else 0f)
         };reload() }
         catch(e:Exception){error=e.message?: "Could not download episode"}
         finally { downloading=downloading-ep.guid;downloadProgress=downloadProgress-ep.guid }
        }
       }
      }
     }
    }
   } else if(section=="Downloads") {
    val showByFeed=shows.associateBy { it.feed }
    val active=episodes.filter { it.guid in downloading }
    val saved=episodes.filter { ep -> ep.localPath?.let { java.io.File(it).exists() }==true }
    if(active.isEmpty()&&saved.isEmpty()) {
     Column(Modifier.fillMaxSize().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
      Text("Nothing downloaded yet.",style=serif(20),color=Snow)
      Text("Use Download beside an episode to save it for offline listening.",Modifier.padding(top=6.dp),color=Mist,fontSize=11.sp)
     }
    } else {
     LazyColumn(contentPadding=PaddingValues(start=16.dp,end=16.dp,bottom=24.dp)) {
      if(active.isNotEmpty()) {
       item { Text("DOWNLOADING · ${active.size}",Modifier.padding(top=5.dp,bottom=4.dp),color=Ice,fontSize=10.sp,letterSpacing=.8.sp) }
       items(active,key={ "active:${it.guid}" }) { ep ->
        Column {
         val show=showByFeed[ep.feed]
         Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
          PodcastArtwork(show?.image?.takeIf { it.isNotBlank() } ?: ep.image,Modifier.size(38.dp))
          Column(Modifier.weight(1f).padding(start=9.dp)) {
           Text(show?.title ?: ep.feed,color=Ice,fontSize=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
           Text("DOWNLOADING",color=Mist,fontSize=8.sp,letterSpacing=.7.sp)
          }
         }
         PodcastEpisodeRow(ep,true,downloadProgress[ep.guid],{onPlay(ep)}) {}
        }
       }
      }
      if(saved.isNotEmpty()) {
       item { Text(saved.size.toString()+" DOWNLOADED EPISODES",Modifier.padding(top=if(active.isEmpty())5.dp else 14.dp,bottom=4.dp),color=Ice,fontSize=10.sp,letterSpacing=.8.sp) }
       items(saved,key={ "saved:${it.guid}" }) { ep ->
         Column {
          val show=showByFeed[ep.feed]
          Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
           PodcastArtwork(show?.image?.takeIf { it.isNotBlank() } ?: ep.image,Modifier.size(38.dp))
           Column(Modifier.weight(1f).padding(start=9.dp)) {
            Text(show?.title ?: ep.feed,color=Ice,fontSize=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text("PODCAST",color=Mist,fontSize=8.sp,letterSpacing=.7.sp)
           }
          }
          PodcastEpisodeRow(ep,false,null,{onPlay(ep)}) {}
         }
        }
      }
     }
    }
   } else if(selected!=null) {
    val show=shows.firstOrNull{it.feed==selected}
    if(show==null) {
     selected=null
    } else {
     val showEpisodes=episodes.filter{it.feed==show.feed}
     val isLoading=show.feed in loadingFeeds
     LazyColumn(contentPadding=PaddingValues(start=16.dp,end=16.dp,bottom=24.dp)) {
      item {
       Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
        TextButton(onClick={selected=null},contentPadding=PaddingValues(horizontal=4.dp)) { Text("‹  All shows",color=Ice) }
        Spacer(Modifier.weight(1f))
        TextButton(enabled=!isLoading,onClick={
         scope.launch {
          try { fetchFeed(show.feed) }
          catch(e:Exception){error=e.message?: "Could not fetch episode list"}
         }
        }) { Text(if(isLoading)"Fetching…" else "Refresh episodes") }
       }
       Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
        PodcastArtwork(show.image,Modifier.size(68.dp))
        Column(Modifier.weight(1f).padding(start=12.dp)) {
         Text(show.title,style=serif(20),color=Snow,maxLines=2,overflow=TextOverflow.Ellipsis)
         Text(show.author.ifBlank{"Podcast"},color=Mist,fontSize=11.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
         Text(showEpisodes.size.toString()+" episodes",color=Ice,fontSize=10.sp)
        }
       }
       if(show.description.isNotBlank()) Text(show.description,Modifier.fillMaxWidth().padding(vertical=6.dp),color=Mist,fontSize=11.sp,maxLines=3,overflow=TextOverflow.Ellipsis)
       HorizontalDivider(Modifier.padding(vertical=6.dp),color=Line)
      }
      when {
       isLoading && showEpisodes.isEmpty() -> item { PodcastBusy("Fetching episode list…") }
       showEpisodes.isEmpty() -> item {
        Column(Modifier.fillMaxWidth().padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally) {
         Text("No episodes loaded yet.",color=Mist,fontSize=12.sp)
         TextButton(onClick={scope.launch { try{fetchFeed(show.feed)}catch(e:Exception){error=e.message?: "Fetch failed"} }}) { Text("Fetch episodes") }
        }
       }
       else -> items(showEpisodes,key={it.guid}) { ep ->
        PodcastEpisodeRow(ep,ep.guid in downloading,downloadProgress[ep.guid],{onPlay(ep)}) {
         downloading=downloading+ep.guid
         downloadProgress=downloadProgress+(ep.guid to 0f)
         scope.launch {
          try { downloadPodcastEpisode(context,ep) { done,total ->
           downloadProgress=downloadProgress+(ep.guid to if(total>0L) (done.toFloat()/total).coerceIn(0f,1f) else 0f)
          };reload() }
          catch(e:Exception){error=e.message?: "Could not download episode"}
          finally { downloading=downloading-ep.guid;downloadProgress=downloadProgress-ep.guid }
         }
        }
       }
      }
     }
    }
   } else if(shows.isEmpty()) {
    Column(Modifier.fillMaxSize().padding(28.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
     Text("Your listening shelf is waiting.",style=serif(21),color=Snow)
     Text("Discover a show or add an RSS feed.",Modifier.padding(top=6.dp),color=Mist,fontSize=11.sp)
     Button(onClick={discover=true},Modifier.padding(top=14.dp)) { Text("Discover podcasts") }
    }
   } else {
    LazyColumn(contentPadding=PaddingValues(start=12.dp,end=12.dp,bottom=20.dp)) {
     items(shows,key={it.feed}) { show ->
      val showEpisodes=episodes.count{it.feed==show.feed}
      Column(Modifier.fillMaxWidth().padding(vertical=5.dp).background(Slate.copy(alpha=.34f),RoundedCornerShape(13.dp))
       .clickable { selected=show.feed }.padding(horizontal=12.dp,vertical=12.dp)) {
       Row(verticalAlignment=Alignment.CenterVertically) {
        PodcastArtwork(show.image,Modifier.size(58.dp))
        Column(Modifier.weight(1f).padding(horizontal=11.dp)) {
         Text(show.title,style=serif(17),color=Snow,maxLines=1,overflow=TextOverflow.Ellipsis)
         Text(show.author.ifBlank{"Podcast"},color=Mist,fontSize=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
         Text(showEpisodes.toString()+" episodes",color=Ice,fontSize=10.sp)
        }
        Text("›",color=Ice,fontSize=27.sp)
       }
      }
     }
    }
   }
  }
 }
}
