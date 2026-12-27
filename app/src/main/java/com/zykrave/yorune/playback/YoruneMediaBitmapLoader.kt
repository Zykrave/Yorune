package com.zykrave.yorune.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.zykrave.yorune.widget.WidgetArtworkLoader
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.math.max

/**
 * Custom Media3 [BitmapLoader] for the music notification and lock screen.
 *
 * Implements [BitmapLoader] directly (not wrapped in CacheBitmapLoader so
 * [loadBitmapFromMetadata] is never bypassed), runs off the main thread,
 * downscales to at most [MAX_NOTIFICATION_ART_PX], caches in a small bounded LRU,
 * and shares [WidgetArtworkLoader.resolveMusicArtworkBitmap] for identical cover priority:
 * custom cover -> embedded picture -> album art -> DefaultCoverGenerator.
 */
@OptIn(UnstableApi::class)
class YoruneMediaBitmapLoader(
    context: Context
) : BitmapLoader {

    private val appContext = context.applicationContext
    private val executor = MoreExecutors.listeningDecorator(
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "Yorune-MediaArt").apply { isDaemon = true }
        }
    )
    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_ENTRIES) {}

    override fun supportsMimeType(mimeType: String): Boolean =
        mimeType.startsWith("image/", ignoreCase = true)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        executor.submit<Bitmap> {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_NOTIFICATION_ART_PX)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(data, 0, data.size, opts)
                ?: throw IOException("Failed to decode bitmap bytes")
        }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        executor.submit<Bitmap> {
            val uriStr = uri.toString()
            val cacheKey = "uri|$uriStr"
            synchronized(cache) { cache.get(cacheKey) }?.let { return@submit it }
            val bmp = WidgetArtworkLoader.decodeDownscaledUri(
                context = appContext,
                uriString = uriStr,
                reqW = MAX_NOTIFICATION_ART_PX,
                reqH = MAX_NOTIFICATION_ART_PX
            ) ?: throw IOException("Failed to load bitmap from $uriStr")
            synchronized(cache) { cache.put(cacheKey, bmp) }
            bmp
        }

    override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap>? {
        val extras = metadata.extras
        val trackUri = extras?.getString(EXTRA_TRACK_URI)
        if (!trackUri.isNullOrBlank()) {
            val artworkUri = extras.getString(EXTRA_ARTWORK_URI) ?: metadata.artworkUri?.toString()
            val sizeBytes = extras.getLong(EXTRA_SIZE_BYTES, 0L)
            val defaultCoverKey = extras.getString(EXTRA_DEFAULT_COVER_KEY)
            val cacheKey = "meta|$trackUri|$sizeBytes|${artworkUri.orEmpty()}|${defaultCoverKey.orEmpty()}"

            return executor.submit<Bitmap> {
                synchronized(cache) { cache.get(cacheKey) }?.let { return@submit it }
                val bmp = WidgetArtworkLoader.resolveMusicArtworkBitmap(
                    context = appContext,
                    artworkUri = artworkUri,
                    trackUri = trackUri,
                    targetWidthPx = MAX_NOTIFICATION_ART_PX,
                    targetHeightPx = MAX_NOTIFICATION_ART_PX,
                    defaultCoverKey = defaultCoverKey
                ) ?: throw IOException("No artwork available for $trackUri")
                synchronized(cache) { cache.put(cacheKey, bmp) }
                bmp
            }
        }

        val data = metadata.artworkData
        if (data != null) return decodeBitmap(data)
        val uri = metadata.artworkUri
        if (uri != null) return loadBitmap(uri)
        return null
    }

    fun shutdown() {
        executor.shutdownNow()
        synchronized(cache) { cache.evictAll() }
    }

    private fun computeInSampleSize(srcW: Int, srcH: Int, maxSidePx: Int): Int {
        if (srcW <= 0 || srcH <= 0) return 1
        var sampleSize = 1
        val srcMax = max(srcW, srcH)
        while (srcMax / (sampleSize * 2) >= maxSidePx) {
            sampleSize *= 2
        }
        return sampleSize
    }

    companion object {
        const val EXTRA_TRACK_URI = "com.zykrave.yorune.extra.TRACK_URI"
        const val EXTRA_ARTWORK_URI = "com.zykrave.yorune.extra.ARTWORK_URI"
        const val EXTRA_SIZE_BYTES = "com.zykrave.yorune.extra.SIZE_BYTES"
        const val EXTRA_DEFAULT_COVER_KEY = "com.zykrave.yorune.extra.DEFAULT_COVER_KEY"
        const val MAX_NOTIFICATION_ART_PX = 512
        private const val MAX_CACHE_ENTRIES = 6
    }
}
