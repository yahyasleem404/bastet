package io.github.yahyasleem404.bastet

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.*
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var future: ListenableFuture<MediaController>? = null
    private var player by mutableStateOf<MediaController?>(null)
    private var resumes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = dark, navigationBarStyle = dark)

        val audio = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
        val wanted = if (Build.VERSION.SDK_INT >= 33) arrayOf(audio, Manifest.permission.POST_NOTIFICATIONS)
        else arrayOf(audio)

        setContent {
            var allowed by remember {
                mutableStateOf(checkSelfPermission(audio) == PackageManager.PERMISSION_GRANTED)
            }
            val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                allowed = checkSelfPermission(audio) == PackageManager.PERMISSION_GRANTED
            }
            var library by remember { mutableStateOf<List<Band>?>(null) }
            LaunchedEffect(Unit) { if (!allowed) ask.launch(wanted) }
            LaunchedEffect(allowed, resumes) {
                if (allowed) library = withContext(Dispatchers.IO) { loadLibrary(applicationContext) }
            }
            BastetApp(library, allowed, player, onAllow = { ask.launch(wanted) }, onPlay = ::play)
        }
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        future = MediaController.Builder(this, token).buildAsync().also { f ->
            f.addListener({ if (!f.isCancelled) player = f.get() }, mainExecutor)
        }
    }

    override fun onResume() {
        super.onResume()
        resumes++
    }

    override fun onStop() {
        future?.let { MediaController.releaseFuture(it) }
        player = null
        super.onStop()
    }

    private fun play(tracks: List<Track>, start: Int) {
        val controller = player ?: return
        val items = tracks.map { t ->
            MediaItem.Builder()
                .setMediaId(t.id.toString())
                .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(t.uri).build())
                .setMediaMetadata(MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist).setAlbumTitle(t.album).build())
                .build()
        }
        controller.shuffleModeEnabled = false
        controller.repeatMode = Player.REPEAT_MODE_OFF
        controller.setMediaItems(items, start, 0L)
        controller.prepare()
        controller.play()
    }
}
