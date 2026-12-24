package io.github.yahyasleem404.bastet

import android.os.SystemClock
import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Column

enum class SleepMode { OFF, MINUTES, SONG, ALBUM }

/** Set by the player screen, carried out by the playback service. */
object SleepTimer {
    var mode by mutableStateOf(SleepMode.OFF)
        private set
    var endsAt = 0L
        private set

    fun minutes(n: Int) {
        endsAt = SystemClock.elapsedRealtime() + n * 60_000L
        mode = SleepMode.MINUTES
    }

    fun set(next: SleepMode) {
        mode = next
    }
}

@Composable
fun SleepButton() {
    var showing by remember { mutableStateOf(false) }
    IconButton(onClick = { showing = true }) {
        Text("Z Z Z", color = Color(0xFFB7D9D5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
    if (showing) {
        fun choose(action: () -> Unit) {
            action()
            showing = false
        }
        AlertDialog(
            onDismissRequest = { showing = false },
            title = { Text("Stop the music") },
            text = {
                Column {
                    listOf(15, 30, 60).forEach { n ->
                        TextButton(onClick = { choose { SleepTimer.minutes(n) } }) { Text("In $n minutes") }
                    }
                    TextButton(onClick = { choose { SleepTimer.set(SleepMode.SONG) } }) { Text("After this song") }
                    TextButton(onClick = { choose { SleepTimer.set(SleepMode.ALBUM) } }) { Text("After this album") }
                }
            },
            confirmButton = { TextButton(onClick = { showing = false }) { Text("Close") } },
            dismissButton = {
                if (SleepTimer.mode != SleepMode.OFF) {
                    TextButton(onClick = { choose { SleepTimer.set(SleepMode.OFF) } }) { Text("Turn off") }
                }
            },
        )
    }
}
