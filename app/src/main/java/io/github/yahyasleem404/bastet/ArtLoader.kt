package io.github.yahyasleem404.bastet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.media3.common.util.BitmapLoader
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

/**
 * Process-wide memory cache shared by Compose covers and Media3 notification artwork.
 * Keys include the content URI and requested dimensions so differently sized renders
 * cannot accidentally reuse an unsuitable thumbnail.
 */
object ArtworkCache {
    private val cache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 8).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    private val loading = ConcurrentHashMap<String, CountDownLatch>()

    fun load(context: Context, uri: Uri, size: Int): Bitmap {
        val key = "$uri@$size"
        cache.get(key)?.let { if (!it.isRecycled) return it }
        val existing = loading[key]
        if (existing != null) {
            existing.await()
            cache.get(key)?.let { if (!it.isRecycled) return it }
        }

        val created = CountDownLatch(1)
        val owner = loading.putIfAbsent(key, created) ?: created
        if (owner !== created) {
            owner.await()
            cache.get(key)?.let { if (!it.isRecycled) return it }
        }

        try {
            val bitmap = context.applicationContext.contentResolver.loadThumbnail(
                uri, Size(size, size), null
            )
            cache.put(key, bitmap)
            return bitmap
        } finally {
            loading.remove(key, created)
            created.countDown()
        }
    }
}

/** Gives the notification the same cached covers the app shows. */
class ArtLoader(private val context: Context) : BitmapLoader {
    private val executor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())

    override fun supportsMimeType(mimeType: String) = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = executor.submit(Callable {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        // Very large embedded art is shrunk so the notification can carry it.
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        requireNotNull(BitmapFactory.decodeByteArray(data, 0, data.size, options))
    })

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = executor.submit(Callable {
        ArtworkCache.load(context, uri, 720)
    })

    fun release() = executor.shutdown()
}
