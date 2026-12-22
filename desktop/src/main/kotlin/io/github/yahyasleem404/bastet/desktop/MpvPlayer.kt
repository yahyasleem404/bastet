package io.github.yahyasleem404.bastet.desktop

import org.json.JSONObject
import java.io.BufferedReader
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import kotlin.concurrent.thread

data class PlaybackState(
    val song: Song? = null,
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val error: String? = null,
)

class MpvPlayer : AutoCloseable {
    private val socketPath = Path.of("/tmp/bastet-mpv-${ProcessHandle.current().pid()}.sock")
    private var process: Process? = null
    private var queue: List<Song> = emptyList()
    private var index = -1
    private var paused = true
    private var lastSample = System.nanoTime()
    private var accumulatedMs = 0L
    private var sleepDeadline = 0L
    private var sleepAlbum = false
    private var sleepAfterSong = false
    var state = PlaybackState()
        private set
    var onState: (PlaybackState) -> Unit = {}
    var onListened: (Song, Long) -> Unit = { _, _ -> }

    fun play(songs: List<Song>, start: Int = 0) {
        if (songs.isEmpty()) return
        recordCurrent()
        queue = songs
        index = start.coerceIn(songs.indices)
        accumulatedMs = 0
        paused = false
        try {
            ensureStarted()
            sendCommand("loadfile", queue[index].path, "replace")
            sendCommand("set_property", "pause", false)
            lastSample = System.nanoTime()
            updateState()
        } catch (error: Exception) {
            fail(error)
        }
    }

    fun togglePause() {
        if (process?.isAlive != true) return
        paused = !paused
        sendCommand("set_property", "pause", paused)
        lastSample = System.nanoTime()
        updateState()
    }

    fun next() {
        if (index + 1 in queue.indices) play(queue, index + 1) else stop()
    }

    fun previous() {
        if (state.positionMs > 3_000) {
            sendCommand("seek", 0, "absolute")
        } else if (index > 0) play(queue, index - 1)
    }

    fun seek(positionMs: Long) = sendCommand("seek", positionMs / 1000.0, "absolute")

    fun stopAfterThirtyMinutes() {
        sleepDeadline = System.nanoTime() + Duration.ofMinutes(30).toNanos()
        sleepAlbum = false
        sleepAfterSong = false
    }

    fun stopAfterAlbum() {
        sleepDeadline = 0
        sleepAlbum = true
        sleepAfterSong = false
    }

    fun stopAfterSong() {
        sleepDeadline = 0
        sleepAlbum = false
        sleepAfterSong = true
    }

    fun cancelSleepTimer() {
        sleepDeadline = 0
        sleepAlbum = false
        sleepAfterSong = false
    }

    fun timerLabel(): String? = when {
        sleepDeadline > 0 -> "30 minutes"
        sleepAlbum -> "end of album"
        sleepAfterSong -> "end of song"
        else -> null
    }

    fun tick() {
        if (process?.isAlive != true) return
        val now = System.nanoTime()
        if (!paused && state.song != null) accumulatedMs += ((now - lastSample) / 1_000_000).coerceAtMost(1500)
        lastSample = now
        val position = property("time-pos")?.optDouble("data", 0.0)?.times(1000)?.toLong() ?: state.positionMs
        val duration = property("duration")?.optDouble("data", 0.0)?.times(1000)?.toLong() ?: state.durationMs

        if (sleepDeadline > 0 && now >= sleepDeadline) stop()
        val ended = property("eof-reached")?.optBoolean("data", false) == true ||
            (duration > 0 && position >= duration - 250)
        if (ended && index in queue.indices) {
            val finished = queue[index]
            recordCurrent()
            accumulatedMs = 0
            val next = queue.getOrNull(index + 1)
            if (sleepAfterSong || next == null ||
                (sleepAlbum && (next.band != finished.band || next.album != finished.album))
            ) {
                stop()
            } else {
                play(queue, index + 1)
            }
        } else {
            updateState(position, duration)
        }
    }

    private fun ensureStarted() {
        if (process?.isAlive == true && Files.exists(socketPath)) return
        Files.deleteIfExists(socketPath)
        val executable = findMpv()
        val started = ProcessBuilder(
            executable, "--idle=yes", "--no-video", "--no-terminal", "--force-window=no",
            "--input-ipc-server=${socketPath}",
        ).redirectErrorStream(true).start()
        process = started
        thread(isDaemon = true, name = "bastet-mpv-output") {
            started.inputStream.bufferedReader().use(BufferedReader::readText)
        }
        val until = System.nanoTime() + Duration.ofSeconds(5).toNanos()
        while (!Files.exists(socketPath) && process?.isAlive == true && System.nanoTime() < until) Thread.sleep(25)
        check(Files.exists(socketPath)) { "mpv did not create its control socket." }
    }

    private fun findMpv(): String = sequenceOf(
        "/usr/bin/mpv", "/usr/local/bin/mpv", "mpv",
    ).firstOrNull { candidate ->
        if (candidate == "mpv") runCatching { ProcessBuilder("mpv", "--version").start().waitFor() == 0 }.getOrDefault(false)
        else Files.isExecutable(Path.of(candidate))
    } ?: error("Install mpv to play music (Fedora: sudo dnf install mpv).")

    private fun sendCommand(vararg values: Any) {
        val command = JSONObject().put("command", org.json.JSONArray(values.toList()))
        ipc(command, readReply = false)
    }

    private fun property(name: String): JSONObject? = ipc(
        JSONObject().put("command", org.json.JSONArray(listOf("get_property", name))),
        readReply = true,
    )

    private fun ipc(message: JSONObject, readReply: Boolean): JSONObject? = try {
        SocketChannel.open(StandardProtocolFamily.UNIX).use { channel ->
            channel.connect(UnixDomainSocketAddress.of(socketPath))
            val request = ByteBuffer.wrap((message.toString() + "\n").toByteArray())
            while (request.hasRemaining()) channel.write(request)
            if (!readReply) return@use null
            val response = StringBuilder()
            val buffer = ByteBuffer.allocate(4096)
            while (response.length < 16_384) {
                buffer.clear()
                if (channel.read(buffer) <= 0) break
                buffer.flip()
                while (buffer.hasRemaining()) {
                    val char = (buffer.get().toInt() and 0xff).toChar()
                    if (char == '\n') return@use JSONObject(response.toString())
                    response.append(char)
                }
            }
            JSONObject(response.toString())
        }
    } catch (error: Exception) {
        fail(error)
        null
    }

    private fun recordCurrent() {
        val current = queue.getOrNull(index) ?: return
        if (accumulatedMs <= 0) return
        try {
            onListened(current, accumulatedMs)
        } catch (error: Exception) {
            fail(error)
        }
    }

    private fun fail(error: Exception) {
        state = state.copy(error = error.message ?: error.javaClass.simpleName)
        onState(state)
    }

    private fun updateState(positionMs: Long = state.positionMs, durationMs: Long = state.durationMs) {
        val song = queue.getOrNull(index)
        state = PlaybackState(song, song != null && !paused, positionMs, durationMs)
        onState(state)
    }

    private fun stop() {
        recordCurrent()
        accumulatedMs = 0
        sleepDeadline = 0
        sleepAlbum = false
        sleepAfterSong = false
        queue = emptyList()
        index = -1
        paused = true
        if (process?.isAlive == true) sendCommand("stop")
        state = PlaybackState()
        onState(state)
    }

    override fun close() {
        recordCurrent()
        if (process?.isAlive == true) runCatching { sendCommand("quit") }
        process?.destroy()
        process = null
        runCatching { Files.deleteIfExists(socketPath) }
    }
}
