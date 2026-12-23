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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun PodcastArtwork(url:String,modifier:Modifier=Modifier) {
 Box(modifier.background(Slate,RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center) {
  AsyncImage(model=url.takeIf{it.startsWith("https://")||it.startsWith("http://")},
   contentDescription="Podcast artwork",modifier=Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
   contentScale=androidx.compose.ui.layout.ContentScale.Crop)
  if(url.isBlank())Text("◉",color=Ice,fontSize=22.sp)
 }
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
 var loading by remember { mutableStateOf(false) }
 var error by remember { mutableStateOf<String?>(null) }
 var discover by remember { mutableStateOf(false) }
 var ready by remember { mutableStateOf(false) }

 suspend fun reload() {
  val data=withContext(Dispatchers.IO) { Triple(store.shows(),store.episodes(),store.autoDownloadFeeds()) }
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
 LaunchedEffect(Unit) { try { reload() } catch(e:Exception){error=e.message?: "Could not load podcast library";ready=true} }
 DisposableEffect(store) { onDispose { store.close() } }

 Column(Modifier.fillMaxSize()) {
  Row(Modifier.fillMaxWidth().padding(horizontal=22.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically) {
   Column(Modifier.weight(1f)) { Text("Podcasts",style=serif(29),color=Snow);Text("Stories, ideas and voices.",color=Mist,fontSize=12.sp) }
   TextButton(onClick={discover=!discover;selected=null;error=null}) { Text(if(discover)"My library" else "Discover") }
   TextButton(onClick={scope.launch { loading=true;try { PodcastScheduler.refresh(context);reload() }catch(e:Exception){error=e.message};loading=false }}) { Text("Refresh") }
  }
  if(discover) {
   OutlinedTextField(query,{query=it},Modifier.fillMaxWidth().padding(horizontal=20.dp),singleLine=true,label={Text("Find podcasts")},placeholder={Text("Search by title or topic")})
   Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=8.dp)) {
    Button(onClick={
     if(query.isNotBlank()) { loading=true;error=null;scope.launch { try { results=searchPodcastDirectory(query) } catch(e:Exception) { error=e.message?: "Search failed" };loading=false } }
    },enabled=!loading) { Text(if(loading)"Searching…" else "Search directory") }
   }
   OutlinedTextField(feedUrl,{feedUrl=it},Modifier.fillMaxWidth().padding(horizontal=20.dp),singleLine=true,label={Text("Add RSS feed URL")},placeholder={Text("https://example.com/podcast.xml")})
   TextButton(onClick={
    if(feedUrl.isNotBlank()) { loading=true;error=null;scope.launch { try { addSubscription(feedUrl.trim());feedUrl="" } catch(e:Exception){error=e.message?: "Could not read this feed"};loading=false } }
   },enabled=!loading&&feedUrl.isNotBlank()) { Text("Add feed") }
   error?.let { Text(it,Modifier.padding(horizontal=22.dp),color=MaterialTheme.colorScheme.error,fontSize=12.sp) }
   if(results.isNotEmpty()) {
    Text("DIRECTORY RESULTS",Modifier.padding(start=22.dp,top=10.dp,bottom=6.dp),color=Ice,fontSize=10.sp,letterSpacing=1.5.sp)
    LazyColumn { items(results,key={it.feed}) { result ->
     Row(Modifier.fillMaxWidth().clickable(enabled=!loading) {
      loading=true;error=null;scope.launch { try { addSubscription(result.feed,result) } catch(e:Exception){error=e.message?: "Could not subscribe"};loading=false }
     }.padding(horizontal=22.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
      PodcastArtwork(result.image,Modifier.size(54.dp))
      Column(Modifier.weight(1f).padding(horizontal=12.dp)) { Text(result.title,maxLines=1,overflow=TextOverflow.Ellipsis);Text(result.author,color=Mist,fontSize=11.sp) }
      Text("＋",color=Ice,fontSize=22.sp)
     }
    } }
   }
  } else {
   Row(Modifier.fillMaxWidth().padding(horizontal=22.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text("Automatic downloads",color=Snow);Text("Latest 3 episodes · network required",color=Mist,fontSize=11.sp) }
    Text(auto.size.toString()+"/"+shows.size.toString(),color=Ice,fontSize=12.sp)
   }
   if(!ready) {
    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){CircularProgressIndicator(color=Ice)}
   } else if(shows.isEmpty()) {
    Column(Modifier.fillMaxSize().padding(32.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
     Text("Your listening shelf is waiting.",style=serif(23),color=Snow)
     Text("Discover a show or add an RSS feed to begin.",Modifier.padding(top=8.dp),color=Mist,fontSize=12.sp)
     Button(onClick={discover=true},Modifier.padding(top=18.dp)) { Text("Discover podcasts") }
    }
   } else {
    LazyColumn(contentPadding=PaddingValues(bottom=24.dp)) {
     items(shows,key={it.feed}) { show ->
      val isSelected=selected==show.feed
      val showEpisodes=episodes.filter{it.feed==show.feed}
      Column(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=8.dp).background(Slate.copy(alpha=.45f),RoundedCornerShape(16.dp)).padding(14.dp)) {
       Row(verticalAlignment=Alignment.CenterVertically) {
        PodcastArtwork(show.image,Modifier.size(58.dp))
        Column(Modifier.weight(1f).padding(horizontal=12.dp).clickable { selected=if(isSelected)null else show.feed }) {
         Text(show.title,style=serif(18),color=Snow,maxLines=1,overflow=TextOverflow.Ellipsis)
         Text(show.author.ifBlank{"Podcast"},color=Mist,fontSize=11.sp)
        }
        Switch(checked=show.feed in auto,onCheckedChange={enabled->scope.launch {
         withContext(Dispatchers.IO){store.autoDownload(show.feed,enabled)}
         reload();if(enabled)PodcastScheduler.refresh(context)
        }})
       }
       Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
        Text(showEpisodes.size.toString()+" episodes · "+showEpisodes.count{it.localPath!=null}.toString()+" downloaded",color=Mist,fontSize=10.sp)
        TextButton(onClick={selected=if(isSelected)null else show.feed}) { Text(if(isSelected)"Hide episodes" else "Episodes") }
       }
       if(isSelected)showEpisodes.forEach { ep ->
        HorizontalDivider(color=Line.copy(alpha=.5f))
        Row(Modifier.fillMaxWidth().clickable { onPlay(ep) }.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
         Column(Modifier.weight(1f)) {
          Text(ep.title,color=Snow,maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=13.sp)
          Text(if(ep.localPath!=null)"Downloaded" else ep.published.ifBlank{"Ready to stream"},color=if(ep.localPath!=null)Ice else Mist,fontSize=10.sp)
         }
         Text("▶",color=Ice,modifier=Modifier.padding(start=10.dp))
        }
       }
      }
     }
    }
   }
  }
 }
}
