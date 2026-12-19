package com.zykrave.yorune.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.zykrave.yorune.data.local.AudioTrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Persists user-selected custom track cover images under filesDir/custom_covers/<sha256>.jpg.
 * Keyed by the track's file path (folderPath + displayName) so covers survive MediaStore rescans
 * and app updates without modifying audio files or Room schemas.
 */
class CustomCoverStore(private val context: Context) {

    private val coversDir: File by lazy {
        File(context.filesDir, "custom_covers").apply { mkdirs() }
    }

    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    fun trackKey(track: AudioTrackEntity): String {
        val cleanFolder = track.folderPath.trim().trim('/')
        val rawPath = if (cleanFolder.isNotEmpty()) {
            "$cleanFolder/${track.displayName.trim()}"
        } else {
            track.displayName.trim()
        }
        return rawPath.lowercase()
    }

    fun getCoverFile(track: AudioTrackEntity): File? {
        val file = coverFileForKey(trackKey(track))
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    fun hasCustomCover(track: AudioTrackEntity): Boolean = getCoverFile(track) != null

    fun getCoverUri(track: AudioTrackEntity): String? {
        val file = getCoverFile(track) ?: return null
        return "${Uri.fromFile(file)}?v=${file.lastModified()}"
    }

    fun resolveArtworkUri(track: AudioTrackEntity): String? {
        return getCoverUri(track) ?: track.artworkUri
    }

    fun applyToTrack(track: AudioTrackEntity): AudioTrackEntity {
        val resolved = resolveArtworkUri(track)
        return if (resolved != track.artworkUri) track.copy(artworkUri = resolved) else track
    }

    suspend fun saveCover(track: AudioTrackEntity, imageUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val decoded = decodeDownscaledBitmap(imageUri, MAX_COVER_SIDE_PX) ?: return@withContext false
        val target = coverFileForKey(trackKey(track))
        val temp = File(coversDir, "${target.name}.tmp")
        var scaled: Bitmap? = null
        try {
            val longest = max(decoded.width, decoded.height)
            val bitmapToWrite = if (longest > MAX_COVER_SIDE_PX && longest > 0) {
                val ratio = MAX_COVER_SIDE_PX.toFloat() / longest.toFloat()
                val dstW = (decoded.width * ratio).roundToInt().coerceAtLeast(1)
                val dstH = (decoded.height * ratio).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, dstW, dstH, true).also { scaled = it }
            } else {
                decoded
            }
            coversDir.mkdirs()
            FileOutputStream(temp).use { out ->
                if (!bitmapToWrite.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                    return@withContext false
                }
            }
            if (target.exists()) {
                target.delete()
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            _version.value = _version.value + 1L
            true
        } catch (_: Exception) {
            temp.delete()
            false
        } finally {
            if (scaled != null && scaled !== decoded) {
                scaled?.recycle()
            }
            decoded.recycle()
        }
    }

    suspend fun removeCover(track: AudioTrackEntity): Boolean = withContext(Dispatchers.IO) {
        val target = coverFileForKey(trackKey(track))
        val deleted = if (target.exists()) target.delete() else false
        if (deleted) {
            _version.value = _version.value + 1L
        }
        deleted
    }

    private fun decodeDownscaledBitmap(uri: Uri, maxSidePx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
        }
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var sampleSize = 1
        while (max(srcW / sampleSize, srcH / sampleSize) > maxSidePx * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            }
        }.getOrNull()
    }

    private fun coverFileForKey(key: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { byte -> "%02x".format(byte) }
        return File(coversDir, "$hex.jpg")
    }

    companion object {
        private const val MAX_COVER_SIDE_PX = 1024
        private const val JPEG_QUALITY = 90
    }
}
