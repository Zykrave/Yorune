package com.zykrave.yorune.data.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import coil.ImageLoader
import coil.annotation.ExperimentalCoilApi
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.Options
import coil.size.pxOrElse
import com.zykrave.yorune.playback.VideoPlaybackResourceGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Typed Coil model for smart, disk-cached, non-black video thumbnails.
 */
data class VideoThumbnailRequest(
    val uri: String,
    val videoId: Long = 0L,
    val dateModifiedSec: Long = 0L,
    val durationMs: Long = 0L
) {
    val stableVideoId: String
        get() = if (videoId > 0L) videoId.toString() else uri.hashCode().toUInt().toString(16)
}

data class FrameBrightnessStats(
    val averageLuma: Float,
    val stdDevLuma: Float
) {
    val isNearlyBlack: Boolean
        get() = averageLuma < VideoThumbnailAnalyzer.NEAR_BLACK_LUMA_THRESHOLD

    val isUsableFrame: Boolean
        get() = averageLuma >= VideoThumbnailAnalyzer.COMPLETELY_BLACK_LUMA_THRESHOLD ||
            stdDevLuma >= VideoThumbnailAnalyzer.MIN_NON_BLACK_STDDEV
}

/**
 * Pure frame timestamp & luma helpers (easy to unit test on JVM/Robolectric).
 */
object VideoThumbnailAnalyzer {
    const val MAX_FIRST_SAMPLE_MS = 10_000L
    const val NEAR_BLACK_LUMA_THRESHOLD = 18.0f
    const val COMPLETELY_BLACK_LUMA_THRESHOLD = 6.0f
    const val MIN_NON_BLACK_STDDEV = 4.5f

    /**
     * Candidate frame positions in ms:
     * 1) ~10% of duration (capped at 10 seconds)
     * 2) ~30% of duration
     * 3) ~50% of duration
     */
    fun candidateTimestampsMs(durationMs: Long): List<Long> {
        if (durationMs <= 0L) {
            return listOf(1_500L, 5_000L, 10_000L)
        }
        val maxValid = (durationMs - 1L).coerceAtLeast(0L)
        val first = min((durationMs * 0.10).toLong(), MAX_FIRST_SAMPLE_MS).coerceIn(0L, maxValid)
        val second = (durationMs * 0.30).toLong().coerceIn(0L, maxValid)
        val third = (durationMs * 0.50).toLong().coerceIn(0L, maxValid)
        return listOf(first, second, third).distinct()
    }

    /**
     * Computes Rec.709 average luma and standard deviation across an inner 80% sampling grid
     * (ignoring outer letterbox/pillarbox bars).
     */
    fun measureBrightness(bitmap: Bitmap): FrameBrightnessStats {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return FrameBrightnessStats(0f, 0f)

        val readable = if (bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return FrameBrightnessStats(0f, 0f)
        } else {
            bitmap
        }

        try {
            val xStart = (w * 0.10f).toInt().coerceIn(0, w - 1)
            val xEnd = (w * 0.90f).toInt().coerceIn(xStart + 1, w)
            val yStart = (h * 0.10f).toInt().coerceIn(0, h - 1)
            val yEnd = (h * 0.90f).toInt().coerceIn(yStart + 1, h)

            val cols = min(16, xEnd - xStart).coerceAtLeast(1)
            val rows = min(16, yEnd - yStart).coerceAtLeast(1)

            var sum = 0.0
            var sumSq = 0.0
            var count = 0

            for (r in 0 until rows) {
                val y = yStart + (((r + 0.5f) * (yEnd - yStart)) / rows).toInt()
                    .coerceIn(0, (yEnd - yStart - 1).coerceAtLeast(0))
                for (c in 0 until cols) {
                    val x = xStart + (((c + 0.5f) * (xEnd - xStart)) / cols).toInt()
                        .coerceIn(0, (xEnd - xStart - 1).coerceAtLeast(0))
                    val pixel = readable.getPixel(x, y)
                    val red = (pixel shr 16) and 0xFF
                    val green = (pixel shr 8) and 0xFF
                    val blue = pixel and 0xFF
                    val luma = 0.2126 * red + 0.7152 * green + 0.0722 * blue
                    sum += luma
                    sumSq += luma * luma
                    count++
                }
            }
            if (count == 0) return FrameBrightnessStats(0f, 0f)
            val mean = sum / count
            val variance = (sumSq / count - mean * mean).coerceAtLeast(0.0)
            return FrameBrightnessStats(
                averageLuma = mean.toFloat(),
                stdDevLuma = sqrt(variance).toFloat()
            )
        } finally {
            if (readable !== bitmap && !readable.isRecycled) {
                readable.recycle()
            }
        }
    }

    fun buildCacheKey(request: VideoThumbnailRequest, targetW: Int, targetH: Int): String {
        return "vthumb_${request.stableVideoId}_${request.dateModifiedSec}_${targetW}x${targetH}"
    }
}

class VideoThumbnailKeyer : Keyer<VideoThumbnailRequest> {
    override fun key(data: VideoThumbnailRequest, options: Options): String {
        val targetW = options.size.width.pxOrElse { 480 }.coerceIn(96, 640)
        val targetH = options.size.height.pxOrElse { 270 }.coerceIn(64, 480)
        return VideoThumbnailAnalyzer.buildCacheKey(data, targetW, targetH)
    }
}

/**
 * Custom Coil Fetcher that:
 * 1. Checks Coil's existing DiskCache first (keyed by video id + modified date + card size).
 * 2. Throttles concurrent MediaMetadataRetriever decodes via a Semaphore.
 * 3. Samples frame at ~10% (max 10s), retrying at 30% and 50% if nearly black.
 * 4. Downscales to card size and persists the chosen frame in Coil's existing DiskCache.
 * 5. Never returns a plain black box (falls through to Coil error -> tonal video icon placeholder).
 */
@OptIn(ExperimentalCoilApi::class)
class SmartVideoThumbnailFetcher(
    private val data: VideoThumbnailRequest,
    private val options: Options,
    private val diskCache: DiskCache?,
    private val decodeSemaphore: () -> Semaphore
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val targetW = options.size.width.pxOrElse { 480 }.coerceIn(96, 640)
        val targetH = options.size.height.pxOrElse { 270 }.coerceIn(64, 480)
        val cacheKey = VideoThumbnailAnalyzer.buildCacheKey(data, targetW, targetH)

        // Fast path: serve from existing Coil disk cache without acquiring a decoder slot
        if (options.diskCachePolicy.readEnabled) {
            val cached = withContext(Dispatchers.IO) { readFromDiskCache(cacheKey) }
            if (cached != null) {
                return DrawableResult(
                    drawable = BitmapDrawable(options.context.resources, cached),
                    isSampled = true,
                    dataSource = DataSource.DISK
                )
            }
        }

        // Pause MediaMetadataRetriever decodes while a video is actively playing
        VideoPlaybackResourceGate.awaitIdle()

        // Concurrency-limited decode path governed by active Performance Mode
        val decoded = decodeSemaphore().withPermit {
            VideoPlaybackResourceGate.awaitIdle()
            withContext(Dispatchers.IO) {
                if (options.diskCachePolicy.readEnabled) {
                    val raceCached = readFromDiskCache(cacheKey)
                    if (raceCached != null) {
                        return@withContext raceCached
                    }
                }
                val frame = extractBestNonBlackFrame(targetW, targetH)
                if (frame != null && options.diskCachePolicy.writeEnabled) {
                    writeToDiskCache(cacheKey, frame)
                }
                frame
            }
        } ?: throw IOException("No usable video thumbnail frame available for ${data.uri}")

        return DrawableResult(
            drawable = BitmapDrawable(options.context.resources, decoded),
            isSampled = true,
            dataSource = DataSource.DISK
        )
    }

    private fun readFromDiskCache(cacheKey: String): Bitmap? {
        val cache = diskCache ?: return null
        return runCatching {
            cache.openSnapshot(cacheKey)?.use { snapshot ->
                val decodeOpts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeFile(snapshot.data.toFile().absolutePath, decodeOpts)
            }
        }.getOrNull()
    }

    private fun writeToDiskCache(cacheKey: String, bitmap: Bitmap) {
        val cache = diskCache ?: return
        runCatching {
            val editor = cache.openEditor(cacheKey) ?: return
            try {
                FileOutputStream(editor.data.toFile()).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                }
                editor.commit()
            } catch (_: Throwable) {
                runCatching { editor.abort() }
            }
        }
    }

    private fun extractBestNonBlackFrame(targetW: Int, targetH: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        var bestBitmap: Bitmap? = null
        var bestStats: FrameBrightnessStats? = null

        return try {
            retriever.setDataSource(options.context, Uri.parse(data.uri))
            val durationMs = data.durationMs.takeIf { it > 0L }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: 0L

            val candidates = VideoThumbnailAnalyzer.candidateTimestampsMs(durationMs)
            for (timeMs in candidates) {
                val raw = fetchScaledFrame(retriever, timeMs * 1000L, targetW, targetH) ?: continue
                val stats = VideoThumbnailAnalyzer.measureBrightness(raw)

                if (!stats.isNearlyBlack) {
                    bestBitmap?.takeIf { it !== raw && !it.isRecycled }?.recycle()
                    return ensureDownscaled(raw, targetW, targetH)
                }

                // Keep the brightest candidate seen so far in case all candidates are dark scenes
                if (bestStats == null || stats.averageLuma > bestStats.averageLuma) {
                    bestBitmap?.takeIf { it !== raw && !it.isRecycled }?.recycle()
                    bestBitmap = raw
                    bestStats = stats
                } else {
                    if (!raw.isRecycled) raw.recycle()
                }
            }

            // Never return a completely black box; fall back to tonal placeholder instead
            val finalBmp = bestBitmap
            val finalStats = bestStats
            if (finalBmp != null && finalStats != null && finalStats.isUsableFrame) {
                bestBitmap = null // transfer ownership
                ensureDownscaled(finalBmp, targetW, targetH)
            } else {
                bestBitmap?.takeIf { !it.isRecycled }?.recycle()
                bestBitmap = null
                null
            }
        } catch (_: Throwable) {
            bestBitmap?.takeIf { !it.isRecycled }?.recycle()
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun fetchScaledFrame(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        targetW: Int,
        targetH: Int
    ): Bitmap? {
        return runCatching {
            retriever.getScaledFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                targetW,
                targetH
            )
        }.getOrNull() ?: runCatching {
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }.getOrNull()
    }

    private fun ensureDownscaled(source: Bitmap, maxW: Int, maxH: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxW && h <= maxH) return source
        val scale = min(maxW.toFloat() / w, maxH.toFloat() / h).coerceAtMost(1f)
        val outW = (w * scale).toInt().coerceAtLeast(1)
        val outH = (h * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(source, outW, outH, true)
        if (scaled !== source && !source.isRecycled) {
            source.recycle()
        }
        return scaled
    }

    companion object {
        @Volatile
        private var currentConcurrency: Int = 2
        @Volatile
        private var sharedSemaphore: Semaphore = Semaphore(permits = 2)

        fun setMaxConcurrentDecodes(maxConcurrent: Int) {
            val clamped = maxConcurrent.coerceIn(1, 3)
            if (clamped != currentConcurrency) {
                currentConcurrency = clamped
                sharedSemaphore = Semaphore(permits = clamped)
            }
        }
    }

    class Factory(lowRam: Boolean) : Fetcher.Factory<VideoThumbnailRequest> {
        init {
            setMaxConcurrentDecodes(if (lowRam) 1 else 2)
        }

        override fun create(
            data: VideoThumbnailRequest,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher {
            return SmartVideoThumbnailFetcher(
                data = data,
                options = options,
                diskCache = imageLoader.diskCache,
                decodeSemaphore = { sharedSemaphore }
            )
        }
    }
}
