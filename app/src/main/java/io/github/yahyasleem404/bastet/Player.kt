package io.github.yahyasleem404.bastet

import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.PlaybackParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import coil.compose.SubcomposeAsyncImage

data class Now(
    val trackId: Long?,
    val title: String, val artist: String, val album: String, val albumId: Long?,
    val playing: Boolean, val shuffle: Boolean, val repeat: Int,
)

private fun read(p: Player) = Now(
    trackId = p.currentMediaItem?.mediaId?.toLongOrNull(),
    title = p.mediaMetadata.title?.toString().orEmpty(),
    artist = p.mediaMetadata.artist?.toString().orEmpty(),
    album = p.mediaMetadata.albumTitle?.toString().orEmpty(),
    albumId = p.mediaMetadata.artworkUri?.lastPathSegment?.toLongOrNull(),
    playing = p.playWhenReady && p.playbackState != Player.STATE_ENDED,
    shuffle = p.shuffleModeEnabled,
    repeat = p.repeatMode,
)

@Composable
fun rememberNow(player: Player): Now {
    var now by remember(player) { mutableStateOf(read(player)) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                now = read(p)
            }
        }
        now = read(player)
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    return now
}

private fun toggle(player: Player, playing: Boolean) {
    if (playing) player.pause() else {
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0, 0L)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }
}

@Composable
private fun Control(@DrawableRes icon: Int, label: String, active: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painterResource(icon), label, tint = if (active) MaterialTheme.colorScheme.primary else Snow)
    }
}

@Composable
fun MiniPlayer(player: Player, now: Now, expand: () -> Unit) {
    if (now.title.isEmpty()) return
    val tint = rememberTint(now.albumId)
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp)
            .clickable(onClickLabel = "Open now playing", onClick = expand),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF211B12),
        border = androidx.compose.foundation.BorderStroke(1.dp, Ice.copy(alpha = .28f)),
        shadowElevation = 8.dp,
    ) {
        Row(
            Modifier.background(Brush.horizontalGradient(listOf(tint.wash.copy(alpha = .72f), Color(0xFF211B12))))
                .padding(start = 10.dp, end = 5.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            now.albumId?.let { Cover(it, Modifier.width(48.dp), requestedSize = 144) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(now.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = Snow)
                Text(now.artist, maxLines = 1, color = Mist, fontSize = 11.sp)
            }
            Control(if (now.playing) R.drawable.ic_pause else R.drawable.ic_play, if (now.playing) "Pause" else "Play") {
                toggle(player, now.playing)
            }
            Control(R.drawable.ic_next, "Next") { player.seekToNext() }
        }
    }
}

@Composable
fun NowPlaying(
    player: Player, now: Now, collection: CollectionStore, close: () -> Unit, openArtist: (String) -> Unit, openQueue: () -> Unit,
) {
    val isPodcast = player.currentMediaItem?.mediaId?.startsWith("podcast:") == true
    var speed by remember(player) { mutableFloatStateOf(player.playbackParameters.speed) }
    val podcastMetadata = player.currentMediaItem?.mediaMetadata?.extras
    val podcastShowTitle = podcastMetadata?.getString("bastet.podcast.showTitle").orEmpty()
    val podcastDescription = podcastMetadata?.getString("bastet.podcast.description").orEmpty().let { android.text.Html.fromHtml(it, android.text.Html.FROM_HTML_MODE_COMPACT).toString().trim() }
    val podcastImage = podcastMetadata?.getString("bastet.podcast.image").orEmpty()
    val chaptersUrl = podcastMetadata?.getString("bastet.podcast.chaptersUrl").orEmpty()
    var chaptersExpanded by rememberSaveable(chaptersUrl) { mutableStateOf(false) }
    var showSongInfo by rememberSaveable(now.trackId) { mutableStateOf(false) }
    val mediaMetadata = player.mediaMetadata
    val infoItems = buildList {
        add("Title" to now.title)
        if (now.artist.isNotBlank()) add("Artist" to now.artist)
        if (mediaMetadata.albumTitle?.toString().orEmpty().isNotBlank()) {
            add("Album" to mediaMetadata.albumTitle.toString())
        }
        if (mediaMetadata.albumArtist?.toString().orEmpty().isNotBlank()) {
            add("Album artist" to mediaMetadata.albumArtist.toString())
        }
        if (mediaMetadata.genre?.toString().orEmpty().isNotBlank()) {
            add("Genre" to mediaMetadata.genre.toString())
        }
        mediaMetadata.trackNumber?.takeIf { it > 0 }?.let { add("Track number" to it.toString()) }
        mediaMetadata.discNumber?.takeIf { it > 0 }?.let { add("Disc number" to it.toString()) }
        (mediaMetadata.recordingYear ?: mediaMetadata.releaseYear)?.takeIf { it > 0 }
            ?.let { add("Year" to it.toString()) }
        player.duration.takeIf { it > 0L }?.let { add("Duration" to clock(it)) }
        if (isPodcast && podcastShowTitle.isNotBlank()) add("Podcast" to podcastShowTitle)
    }
    val chapters by produceState<List<PodcastChapter>>(emptyList(), chaptersUrl) {
        value = emptyList()
        if (chaptersUrl.isNotBlank()) value = try { fetchPodcastChapters(chaptersUrl) } catch (_: Exception) { emptyList() }
    }
    val tint = rememberTint(now.albumId)

    Tinted(tint) {
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tint.wash, Night)))
                .verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showSongInfo) {
                AlertDialog(
                    onDismissRequest = { showSongInfo = false },
                    title = { Text(if (isPodcast) "Episode information" else "Song information", style = serif(24)) },
                    text = {
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            infoItems.forEach { (label, value) ->
                                Column {
                                    Text(label.uppercase(), color = Mist, fontSize = 10.sp, letterSpacing = 1.sp)
                                    Text(value, color = Snow, fontSize = 14.sp)
                                }
                            }
                            if (isPodcast && podcastDescription.isNotBlank()) {
                                HorizontalDivider(color = Line)
                                Text("EPISODE DESCRIPTION", color = Mist, fontSize = 10.sp, letterSpacing = 1.sp)
                                Text(podcastDescription, color = Snow, fontSize = 13.sp, lineHeight = 19.sp)
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showSongInfo = false }) { Text("Close") }
                    },
                )
            }
            val context = LocalContext.current
            val equalizer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = close) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = "Close player", tint = Ice)
                }
                IconButton(onClick = { showSongInfo = true }) {
                    Text("ⓘ", color = Ice, fontSize = 25.sp, lineHeight = 25.sp)
                }
                IconButton(onClick = openQueue) {
                    Icon(painterResource(R.drawable.ic_queue), contentDescription = "Queue", tint = Ice)
                }
                SleepButton()
                IconButton(onClick = {
                    val panel = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
                        .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, PlaybackService.audioSession)
                        .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                    try {
                        equalizer.launch(panel)
                    } catch (e: ActivityNotFoundException) {
                        Toast.makeText(context, "This phone has no system equalizer", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Icon(painterResource(R.drawable.ic_equalizer), contentDescription = "Equalizer", tint = Ice)
                }
            }
            val lyrics by produceState<String?>(null, now.trackId) {
                value = null
                value = now.trackId?.let { id -> withContext(Dispatchers.IO) { readLyrics(context, id) } }
            }
            var showLyrics by rememberSaveable { mutableStateOf(false) }
            val words = lyrics
            if (showLyrics && words != null) {
                key(now.trackId) {
                    Text(
                        words,
                        Modifier.padding(vertical = 20.dp).fillMaxWidth().height(340.dp).verticalScroll(rememberScrollState()),
                        textAlign = TextAlign.Center, fontSize = 17.sp, lineHeight = 28.sp,
                    )
                }
            } else if (isPodcast && podcastImage.startsWith("http")) {
                SubcomposeAsyncImage(model = podcastImage, contentDescription = "Podcast artwork",
                    modifier = Modifier.padding(vertical = 24.dp).fillMaxWidth(.88f).aspectRatio(1f),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    loading = { CircularProgressIndicator(color = tint.accent) },
                    error = { Text("Podcast", color = Mist) })
            } else {
                AnimatedContent(
                    targetState = now.albumId,
                    transitionSpec = {
                        fadeIn(tween(260, easing = FastOutSlowInEasing)) togetherWith fadeOut(tween(180))
                    },
                    label = "album artwork transition",
                ) { artworkId ->
                    artworkId?.let {
                        Cover(it, Modifier.padding(vertical = 24.dp).fillMaxWidth(.88f), requestedSize = 720)
                    }
                }
            }
            if (words != null) {
                TextButton(onClick = { showLyrics = !showLyrics }) { Text(if (showLyrics) "Show cover" else "Lyrics") }
            }
            Text(now.title, style = serif(34), textAlign = TextAlign.Center, lineHeight = 39.sp, color = Snow)
            if (isPodcast) {
                Text(podcastShowTitle.ifBlank { "Podcast" }, Modifier.padding(top = 8.dp), color = tint.accent, textAlign = TextAlign.Center)
                if (now.artist.isNotBlank() && now.artist != podcastShowTitle) Text(now.artist, color = Mist, fontSize = 12.sp, textAlign = TextAlign.Center)
            } else {
                Text(now.artist, Modifier.padding(top = 6.dp).clickable { openArtist(now.artist) }, color = tint.accent)
                Text(now.album.uppercase(), color = Mist, fontSize = 10.sp, letterSpacing = 1.4.sp)
            }
            if (isPodcast) {
                if (podcastDescription.isNotBlank()) {
                    var notesExpanded by rememberSaveable(now.title) { mutableStateOf(false) }
                    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                        TextButton(onClick = { notesExpanded = !notesExpanded }) { Text(if (notesExpanded) "Hide episode notes" else "Episode notes") }
                        if (notesExpanded) Text(podcastDescription, Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), color = Mist, fontSize = 13.sp, lineHeight = 20.sp)
                    }
                }
                if (chapters.isNotEmpty()) {
                    PodcastChapters(chapters, player, tint.accent, chaptersExpanded) {
                        chaptersExpanded = it
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { player.seekTo((player.currentPosition - 15_000L).coerceAtLeast(0L)) }) { Text("−15s") }
                    TextButton(onClick = {
                        val rates = listOf(1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f)
                        val next = rates[(rates.indexOfFirst { it >= speed - .01f }.let { if (it < 0) 0 else it } + 1) % rates.size]
                        player.setPlaybackParameters(PlaybackParameters(next))
                        speed = next
                    }) { Text(String.format(java.util.Locale.US, "%.2gx", speed)) }
                    TextButton(onClick = { player.seekTo((player.currentPosition + 30_000L).coerceAtMost(player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE)) }) { Text("+30s") }
                }
            }
            now.trackId?.let { id ->
                NoteButton(collection.data.notes["song:$id"].orEmpty()) {
                    collection.setNote("song:$id", it)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FavoriteButton(id in collection.data.favoriteSongs, now.title) { collection.toggleSong(id) }
                    PlaylistButton(id, collection)
                }
            }

            PlaybackProgress(player)

            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                Control(R.drawable.ic_stop, "Stop playback") {
                    player.stop()
                    player.clearMediaItems()
                    close()
                }
                Control(R.drawable.ic_shuffle, if (now.shuffle) "Shuffle on" else "Shuffle off", now.shuffle) {
                    player.shuffleModeEnabled = !now.shuffle
                }
                Control(R.drawable.ic_prev, "Previous") { player.seekToPrevious() }
                FilledIconButton(onClick = { toggle(player, now.playing) }, Modifier.size(64.dp)) {
                    AnimatedContent(
                        targetState = now.playing,
                        transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
                        label = "playback control transition",
                    ) { playing ->
                        Icon(
                            painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                            if (playing) "Pause" else "Play", Modifier.size(34.dp),
                        )
                    }
                }
                Control(R.drawable.ic_next, "Next") { player.seekToNext() }
                val repeatLabel = when (now.repeat) {
                    Player.REPEAT_MODE_ONE -> "Repeating one"
                    Player.REPEAT_MODE_ALL -> "Repeating all"
                    else -> "Repeat off"
                }
                Control(R.drawable.ic_repeat, repeatLabel, now.repeat != Player.REPEAT_MODE_OFF) {
                    player.repeatMode = (now.repeat + 2) % 3
                }
            }
            if (now.repeat == Player.REPEAT_MODE_ONE) Text("Repeating this song", color = tint.accent, fontSize = 12.sp)
        }
    }
}


@Composable
private fun PlaybackProgress(player: Player) {
    var position by remember(player) { mutableLongStateOf(player.currentPosition.coerceAtLeast(0L)) }
    var duration by remember(player) { mutableLongStateOf(player.duration.coerceAtLeast(0L)) }
    var dragging by remember(player) { mutableStateOf<Float?>(null) }

    LaunchedEffect(player) {
        while (true) {
            if (dragging == null) position = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.coerceAtLeast(0L)
            delay(500)
        }
    }

    val fraction = if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Slider(
        value = dragging ?: fraction,
        onValueChange = { dragging = it },
        onValueChangeFinished = {
            dragging?.let { player.seekTo((it * duration).toLong()) }
            dragging = null
        },
        modifier = Modifier.padding(top = 20.dp),
    )
    Row(Modifier.fillMaxWidth()) {
        Text(
            clock(dragging?.let { (it * duration).toLong() } ?: position),
            Modifier.weight(1f), color = Mist, fontSize = 12.sp,
        )
        Text(clock(duration), color = Mist, fontSize = 12.sp)
    }
}


@Composable
private fun PodcastChapters(
    chapters: List<PodcastChapter>,
    player: Player,
    accent: Color,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
) {
    var position by remember(player) { mutableLongStateOf(player.currentPosition.coerceAtLeast(0L)) }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0L)
            delay(500)
        }
    }
    val activeChapter = chapters.indexOfLast { it.startTime * 1000L <= position }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        TextButton(onClick = { onExpandedChange(!expanded) }, modifier = Modifier.fillMaxWidth()) {
            Text((if (expanded) "⌄  Chapters (" else "›  Chapters (") + chapters.size + ")")
        }
        if (expanded) {
            chapters.forEachIndexed { index, chapter ->
                val active = index == activeChapter
                Row(
                    Modifier.fillMaxWidth().clickable { player.seekTo(chapter.startTime * 1000L) }
                        .padding(vertical = 9.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        String.format(java.util.Locale.US, "%d:%02d", chapter.startTime / 60, chapter.startTime % 60),
                        color = accent, fontSize = 11.sp, modifier = Modifier.width(48.dp),
                    )
                    Text(
                        chapter.title, Modifier.weight(1f),
                        color = if (active) accent else Snow, fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    )
                }
                HorizontalDivider(color = accent.copy(alpha = .14f))
            }
        }
    }
}
