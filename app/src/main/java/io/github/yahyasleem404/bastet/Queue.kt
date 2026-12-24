package io.github.yahyasleem404.bastet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player

fun Track.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id.toString())
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
    .setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album)
            .setAlbumArtist(band).setArtworkUri(albumArt(albumId)).build()
    )
    .build()

fun addTrackToQueue(player: Player?, track: Track) {
    if (player == null) return
    val item = track.toMediaItem()
    if (player.currentMediaItem?.mediaId?.startsWith("podcast:") == true ||
        player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED
    ) {
        player.setMediaItem(item)
        player.prepare()
        player.play()
    } else {
        player.addMediaItem(item)
    }
}

fun playTrackNext(player: Player?, track: Track) {
    if (player == null) return
    val item = track.toMediaItem()
    if (player.currentMediaItem?.mediaId?.startsWith("podcast:") == true ||
        player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED
    ) {
        player.setMediaItem(item)
        player.prepare()
        player.play()
    } else {
        val insertAt = (player.currentMediaItemIndex + 1).coerceIn(0, player.mediaItemCount)
        player.addMediaItem(insertAt, item)
    }
}

@Composable
fun TrackQueueActions(track: Track, player: Player?) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Text("⋮", color = Mist, fontSize = 22.sp)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("Play next") }, onClick = { playTrackNext(player, track); expanded = false })
            DropdownMenuItem(text = { Text("Add to queue") }, onClick = { addTrackToQueue(player, track); expanded = false })
        }
    }
}

@Composable
fun QueueScreen(player: Player, close: () -> Unit) {
    val queueVersion = remember(player) { mutableIntStateOf(0) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) { queueVersion.intValue++ }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    // Read an immutable snapshot keyed by the listener revision. Reading Player
    // properties directly during composition does not make Compose observe changes.
    val revision = queueVersion.intValue
    val queueItems = remember(player, revision) {
        (0 until player.mediaItemCount).map(player::getMediaItemAt)
    }
    val currentIndex = remember(player, revision) { player.currentMediaItemIndex }
    val count = queueItems.size
    var reordering by rememberSaveable(player) { mutableStateOf(false) }
    val canChangeQueue = remember(player, revision) {
        player.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)
    }
    var editError by remember(player) { mutableStateOf<String?>(null) }
    fun moveQueueItem(from: Int, to: Int) {
        if (!player.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) {
            editError = "Queue editing is not permitted by the playback session."
            return
        }
        if (from <= player.currentMediaItemIndex || to <= player.currentMediaItemIndex ||
            from !in 0 until player.mediaItemCount || to !in 0 until player.mediaItemCount
        ) return
        runCatching { player.moveMediaItem(from, to) }
            .onSuccess { editError = null }
            .onFailure { editError = it.message ?: "Could not reorder this song." }
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = close) { Text("Back") }
            Text("Queue", style = serif(25), color = Snow)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { reordering = !reordering },
                    enabled = canChangeQueue && count > currentIndex + 1,
                ) {
                    Text(
                        "↕",
                        color = if (reordering) Ice else Mist,
                        fontSize = 22.sp,
                    )
                }
                TextButton(
                onClick = {
                    val activeIndex = player.currentMediaItemIndex
                    if (activeIndex >= 0) player.removeMediaItems(activeIndex + 1, player.mediaItemCount)
                    else player.clearMediaItems()
                },
                enabled = count > currentIndex + 1,
                ) { Text("Clear upcoming") }
            }
        }
        Text(
            if (!canChangeQueue) "Queue editing unavailable: player command not granted"
            else if (count == 0) "Nothing queued" else "${(count - currentIndex - 1).coerceAtLeast(0)} upcoming",
            Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            color = if (canChangeQueue) Mist else MaterialTheme.colorScheme.error,
            fontSize = 12.sp,
        )
        editError?.let {
            Text(it, Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        }
        if (count == 0) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Play some music to start a queue.", color = Mist)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
                itemsIndexed(queueItems, key = { index, item -> item.mediaId + "#$index" }) { index, item ->
                    val metadata = item.mediaMetadata
                    val isCurrent = index == player.currentMediaItemIndex
                    val albumId = metadata.artworkUri?.lastPathSegment?.toLongOrNull()
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            Modifier.weight(1f).clickable { player.seekTo(index, 0L); player.play() },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (albumId != null) Cover(albumId, Modifier.size(46.dp), requestedSize = 160)
                            else Spacer(Modifier.size(46.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(metadata.title?.toString().orEmpty().ifBlank { "Unknown track" }, color = if (isCurrent) Ice else Snow, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(metadata.artist?.toString().orEmpty(), color = Mist, fontSize = 11.sp, maxLines = 1)
                                if (isCurrent) Text("NOW PLAYING", color = Ice, fontSize = 9.sp, letterSpacing = 1.sp)
                            }
                        }
                        if (!isCurrent && index > currentIndex) {
                            if (reordering) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    IconButton(
                                        onClick = { moveQueueItem(index, index - 1) },
                                        enabled = canChangeQueue && index > currentIndex + 1,
                                    ) { Text("↑", color = Snow, fontSize = 20.sp) }
                                    IconButton(
                                        onClick = { moveQueueItem(index, index + 1) },
                                        enabled = canChangeQueue && index < count - 1,
                                    ) { Text("↓", color = Snow, fontSize = 20.sp) }
                                }
                            }
                            TextButton(
                                onClick = { if (canChangeQueue) player.removeMediaItem(index) },
                                enabled = canChangeQueue,
                                contentPadding = PaddingValues(horizontal = 4.dp),
                            ) { Text("Remove") }
                        }
                    }
                    HorizontalDivider(color = Line)
                }
            }
        }
    }
}
