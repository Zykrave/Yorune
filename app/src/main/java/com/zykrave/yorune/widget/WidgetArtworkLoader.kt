package com.zykrave.yorune.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Size
import com.zykrave.yorune.ui.common.DefaultCoverGenerator
import kotlin.math.max
import kotlin.math.min

/**
 * Safe, memory-bounded bitmap loader for RemoteViews widgets.
 * - Downscales artwork and video thumbnails well below the Binder transaction limit
 * - Applies crisp rounded corners directly into the target bitmap (works on API 29+)
 * - Recycles all intermediate bitmaps immediately
 * - Catches missing permissions, deleted files, and corrupted media without crashing
 */
object WidgetArtworkLoader {

    fun isMediaReadable(context: Context, uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    /**
     * Shared music cover resolver used by both home-screen widgets and the MediaSession BitmapLoader.
     *
     * Priority:
     * 1. Custom cover (`file://` URI, including `?v=<lastModified>` query suffix)
     * 2. Embedded picture inside the audio file ([MediaMetadataRetriever.getEmbeddedPicture])
     * 3. Existing MediaStore album art URI
     * 4. [DefaultCoverGenerator] keyed by [defaultCoverKey]
     */
    fun resolveMusicArtworkBitmap(
        context: Context,
        artworkUri: String?,
        trackUri: String?,
        targetWidthPx: Int,
        targetHeightPx: Int,
        defaultCoverKey: String? = null
    ): Bitmap? {
        if (trackUri.isNullOrBlank()) return null

        val isCustomCover = !artworkUri.isNullOrBlank() && artworkUri.startsWith("file://")
        return (if (isCustomCover) decodeDownscaledUri(context, artworkUri, targetWidthPx, targetHeightPx) else null)
            ?: decodeEmbeddedAudioArt(context, trackUri, targetWidthPx, targetHeightPx)
            ?: (if (!artworkUri.isNullOrBlank()) decodeDownscaledUri(context, artworkUri, targetWidthPx, targetHeightPx) else null)
            ?: (if (!defaultCoverKey.isNullOrBlank()) {
                runCatching {
                    DefaultCoverGenerator.generate(
                        key = defaultCoverKey,
                        sizePx = max(targetWidthPx, targetHeightPx).coerceAtLeast(1),
                        context = context
                    )
                }.getOrNull()
            } else {
                null
            })
    }

    fun loadMusicArtwork(
        context: Context,
        artworkUri: String?,
        trackUri: String?,
        targetWidthPx: Int,
        targetHeightPx: Int,
        cornerRadiusPx: Float,
        defaultCoverKey: String? = null
    ): Bitmap? {
        val raw = resolveMusicArtworkBitmap(
            context = context,
            artworkUri = artworkUri,
            trackUri = trackUri,
            targetWidthPx = targetWidthPx,
            targetHeightPx = targetHeightPx,
            defaultCoverKey = defaultCoverKey
        ) ?: return null

        return try {
            centerCropRounded(raw, targetWidthPx, targetHeightPx, cornerRadiusPx)
        } finally {
            if (!raw.isRecycled) raw.recycle()
        }
    }

    fun loadVideoThumbnail(
        context: Context,
        videoUri: String?,
        positionMs: Long,
        targetWidthPx: Int,
        targetHeightPx: Int,
        cornerRadiusPx: Float
    ): Bitmap? {
        if (videoUri.isNullOrBlank()) return null
        val uri = runCatching { Uri.parse(videoUri) }.getOrNull() ?: return null

        val raw = runCatching {
            context.contentResolver.loadThumbnail(uri, Size(targetWidthPx, targetHeightPx), null)
        }.getOrNull() ?: decodeVideoFrameFallback(context, uri, positionMs, targetWidthPx, targetHeightPx)
            ?: return null

        return try {
            centerCropRounded(raw, targetWidthPx, targetHeightPx, cornerRadiusPx)
        } finally {
            if (!raw.isRecycled) raw.recycle()
        }
    }

    /**
     * Renders a tiny (~12 KB) rounded horizontal progress bar bitmap for Android 10-11 (API 29-30),
     * where RemoteViews.setColorStateList on ProgressBar is unavailable.
     */
    fun createLegacyProgressBarBitmap(
        widthPx: Int,
        heightPx: Int,
        progressPermille: Int,
        trackArgb: Int,
        fillArgb: Int
    ): Bitmap {
        val safeW = widthPx.coerceIn(64, 360)
        val safeH = heightPx.coerceIn(6, 16)
        val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val radius = safeH / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        paint.color = trackArgb
        canvas.drawRoundRect(RectF(0f, 0f, safeW.toFloat(), safeH.toFloat()), radius, radius, paint)

        val clamped = progressPermille.coerceIn(0, 1000)
        if (clamped > 0) {
            val fillWidth = max(safeH.toFloat(), safeW * (clamped / 1000f)).coerceAtMost(safeW.toFloat())
            paint.color = fillArgb
            canvas.drawRoundRect(RectF(0f, 0f, fillWidth, safeH.toFloat()), radius, radius, paint)
        }
        return bmp
    }

    internal fun decodeDownscaledUri(
        context: Context,
        uriString: String?,
        reqW: Int,
        reqH: Int
    ): Bitmap? {
        if (uriString.isNullOrBlank()) return null
        return runCatching {
            val uri = Uri.parse(uriString)
            fun openStream(): java.io.InputStream? =
                if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                    val file = java.io.File(uri.path!!)
                    if (file.exists()) java.io.FileInputStream(file) else null
                } else {
                    context.contentResolver.openInputStream(uri)
                }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream()?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return null

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            openStream()?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull()
    }

    private fun decodeEmbeddedAudioArt(
        context: Context,
        trackUri: String?,
        reqW: Int,
        reqH: Int
    ): Bitmap? {
        if (trackUri.isNullOrBlank()) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(trackUri))
            val bytes = retriever.embeddedPicture ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeVideoFrameFallback(
        context: Context,
        uri: Uri,
        positionMs: Long,
        reqW: Int,
        reqH: Int
    ): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val targetTimeUs = (positionMs.coerceAtLeast(1_500L)) * 1000L
            retriever.getScaledFrameAtTime(
                targetTimeUs,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                reqW,
                reqH
            ) ?: retriever.getScaledFrameAtTime(
                0L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                reqW,
                reqH
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun computeInSampleSize(srcW: Int, srcH: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (srcH > reqH || srcW > reqW) {
            val halfH = srcH / 2
            val halfW = srcW / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun centerCropRounded(
        source: Bitmap,
        targetW: Int,
        targetH: Int,
        cornerRadiusPx: Float
    ): Bitmap {
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = max(targetW.toFloat() / source.width, targetH.toFloat() / source.height)
        val dx = (targetW - source.width * scale) * 0.5f
        val dy = (targetH - source.height * scale) * 0.5f
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        shader.setLocalMatrix(matrix)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.shader = shader
        }
        val safeRadius = min(cornerRadiusPx, min(targetW, targetH) / 2f)
        canvas.drawRoundRect(RectF(0f, 0f, targetW.toFloat(), targetH.toFloat()), safeRadius, safeRadius, paint)
        return out
    }
}
