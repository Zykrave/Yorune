package com.zykrave.yorune.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.Options
import coil.size.pxOrElse
import com.zykrave.yorune.ui.common.DefaultCoverGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Typed Coil model for per-song artwork resolution.
 *
 * Priority:
 * 1. Custom cover (`file://` URI set by [CustomCoverStore])
 * 2. Embedded picture inside the audio file ([MediaMetadataRetriever.getEmbeddedPicture])
 * 3. Existing album art URI (`content://media/external/audio/albumart/<albumId>`)
 * 4. Generated default cover via [DefaultCoverGenerator] keyed by [defaultCoverKey]
 */
data class AudioArtworkRequest(
    val trackUri: String,
    val artworkUri: String? = null,
    val sizeBytes: Long = 0L,
    val defaultCoverKey: String? = null
) {
    val cacheKey: String
        get() = "audio_art:$trackUri:$sizeBytes:${artworkUri.orEmpty()}:${defaultCoverKey.orEmpty()}"
}

class AudioArtworkKeyer : Keyer<AudioArtworkRequest> {
    override fun key(data: AudioArtworkRequest, options: Options): String = data.cacheKey
}

/**
 * Reads per-track embedded pictures off the main thread with bounded concurrency,
 * always releasing [MediaMetadataRetriever], and falls back to [AudioArtworkRequest.artworkUri].
 */
class AudioArtworkFetcher(
    private val data: AudioArtworkRequest,
    private val options: Options,
    private val decodeSemaphore: Semaphore,
    private val lowRam: Boolean
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        val reqW = options.size.width.pxOrElse { DEFAULT_TARGET_PX }.coerceAtLeast(1)
        val reqH = options.size.height.pxOrElse { DEFAULT_TARGET_PX }.coerceAtLeast(1)
        val config = if (lowRam) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888

        // 1. Custom cover (file:// URI) always takes highest priority.
        val artUri = data.artworkUri
        if (!artUri.isNullOrBlank() && artUri.startsWith("file://")) {
            decodeUriBitmap(options.context, artUri, reqW, reqH, config)?.let { (bmp, sampled) ->
                return@withContext DrawableResult(
                    drawable = BitmapDrawable(options.context.resources, bmp),
                    isSampled = sampled,
                    dataSource = DataSource.DISK
                )
            }
        }

        // 2. Embedded picture from the audio file itself (concurrency-limited).
        val embedded = decodeSemaphore.withPermit {
            decodeEmbeddedPicture(options.context, data.trackUri, reqW, reqH, config)
        }
        if (embedded != null) {
            return@withContext DrawableResult(
                drawable = BitmapDrawable(options.context.resources, embedded.first),
                isSampled = embedded.second,
                dataSource = DataSource.DISK
            )
        }

        // 3. Fall back to existing MediaStore album art URI if present.
        if (!artUri.isNullOrBlank()) {
            decodeUriBitmap(options.context, artUri, reqW, reqH, config)?.let { (bmp, sampled) ->
                return@withContext DrawableResult(
                    drawable = BitmapDrawable(options.context.resources, bmp),
                    isSampled = sampled,
                    dataSource = DataSource.DISK
                )
            }
        }

        // 4. Generated default cover fallback when no custom/embedded/album art exists or loads.
        val coverKey = data.defaultCoverKey
        if (!coverKey.isNullOrBlank()) {
            val sizePx = max(reqW, reqH).coerceAtLeast(1)
            val generated = runCatching {
                DefaultCoverGenerator.generate(
                    key = coverKey,
                    sizePx = sizePx,
                    context = options.context
                )
            }.getOrNull()
            if (generated != null) {
                return@withContext DrawableResult(
                    drawable = BitmapDrawable(options.context.resources, generated),
                    isSampled = false,
                    dataSource = DataSource.MEMORY
                )
            }
        }

        // Only reached if default cover key is blank or generation fails; leaves FallbackArtworkGlyph visible.
        null
    }

    private fun decodeEmbeddedPicture(
        context: Context,
        trackUri: String,
        reqW: Int,
        reqH: Int,
        config: Bitmap.Config
    ): Pair<Bitmap, Boolean>? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(trackUri))
            val bytes = retriever.embeddedPicture ?: return null
            if (bytes.isEmpty()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = config
            }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            bmp to (sampleSize > 1)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeUriBitmap(
        context: Context,
        uriString: String,
        reqW: Int,
        reqH: Int,
        config: Bitmap.Config
    ): Pair<Bitmap, Boolean>? = runCatching {
        val uri = Uri.parse(uriString)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return@runCatching null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = config
        }
        val bmp = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        } ?: return@runCatching null
        bmp to (sampleSize > 1)
    }.getOrNull()

    class Factory(private val lowRam: Boolean) : Fetcher.Factory<AudioArtworkRequest> {
        private val decodeSemaphore = Semaphore(if (lowRam) 1 else 2)

        override fun create(
            data: AudioArtworkRequest,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher = AudioArtworkFetcher(
            data = data,
            options = options,
            decodeSemaphore = decodeSemaphore,
            lowRam = lowRam
        )
    }

    companion object {
        private const val DEFAULT_TARGET_PX = 256

        fun computeInSampleSize(srcW: Int, srcH: Int, reqW: Int, reqH: Int): Int {
            var sampleSize = 1
            val targetMax = max(reqW, reqH).coerceAtLeast(1)
            val srcMax = max(srcW, srcH)
            while (srcMax / (sampleSize * 2) >= targetMax) {
                sampleSize *= 2
            }
            return sampleSize
        }
    }
}
