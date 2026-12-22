package io.github.yahyasleem404.bastet

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin

private data class Chime(val first: Double, val second: Double, val overtone: Double)

private object UiSounds {
    private const val SAMPLE_RATE = 22_050
    private const val DURATION_MS = 155
    private val worker = Executors.newSingleThreadExecutor()
    private val tracks = mutableMapOf<String, AudioTrack>()

    fun play(skinId: String) {
        worker.execute {
            try {
                val track = synchronized(tracks) {
                    tracks.getOrPut(skinId) { createTrack(skinId) }
                }
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.pause()
                track.setPlaybackHeadPosition(0)
                track.play()
            } catch (error: Exception) {
                Log.w("Bastet", "Could not play interface sound", error)
            }
        }
    }

    private fun createTrack(skinId: String): AudioTrack {
        // Distinct musical colours for each skin.
        val chime = when (skinId) {
            "winter" -> Chime(880.0, 1318.51, 2.0)
            "grimoire" -> Chime(349.23, 523.25, 1.5)
            "vinyl" -> Chime(392.0, 493.88, 2.0)
            "golden" -> Chime(783.99, 1046.5, 2.5)
            else -> Chime(783.99, 1046.5, 2.5)
        }
        val samples = ShortArray(SAMPLE_RATE * DURATION_MS / 1000) { index ->
            val time = index.toDouble() / SAMPLE_RATE
            val total = SAMPLE_RATE * DURATION_MS / 1000.0
            val fadeOut = (1.0 - index / total).coerceAtLeast(0.0)
            val fadeIn = (index / (SAMPLE_RATE * 0.008)).coerceIn(0.0, 1.0)
            val envelope = fadeIn * fadeOut * fadeOut
            val secondNote = if (time < 0.028) 0.0 else 0.48
            val wave = sin(2 * PI * chime.first * time) +
                secondNote * sin(2 * PI * chime.second * time) +
                0.13 * sin(2 * PI * chime.first * chime.overtone * time)
            (wave * envelope * 6500).toInt().toShort()
        }
        val audioFormat = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        return AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(audioFormat)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
            .build()
            .apply {
                write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
                setVolume(0.3f)
            }
    }
}

fun Modifier.uiSoundEffects(): Modifier = pointerInput(Look.uiSounds, Look.skin.id) {
    if (!Look.uiSounds) return@pointerInput
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var moved = false
        var endedAt = down.uptimeMillis
        var ended = false
        while (!ended) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            if (event.changes.size != 1) moved = true
            val change = event.changes.firstOrNull() ?: break
            val distance = change.position - down.position
            if (distance.getDistance() > viewConfiguration.touchSlop) moved = true
            endedAt = change.uptimeMillis
            ended = !change.pressed
        }
        if (ended && !moved && endedAt - down.uptimeMillis < 600 && Look.uiSounds) {
            UiSounds.play(Look.skin.id)
        }
    }
}
