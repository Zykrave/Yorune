package com.zykrave.yorune.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.zykrave.yorune.R
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.data.media.AudioArtworkRequest
import com.zykrave.yorune.data.media.VideoThumbnailRequest
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkCard
import com.zykrave.yorune.ui.theme.creamInkTonalPlateColor
import com.zykrave.yorune.ui.theme.yoruneButtonColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Stable wrapper for Compose list parameters so callers passing immutable lists skip recomposition.
 */
@Immutable
data class ImmutableListWrapper<T>(val items: List<T> = emptyList())

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return buildString(8) {
        if (hours > 0L) {
            append(hours)
            append(':')
        }
        if (minutes < 10L) append('0')
        append(minutes)
        append(':')
        if (seconds < 10L) append('0')
        append(seconds)
    }
}

private val LOSSLESS_FORMAT_TAGS = setOf("FLAC", "ALAC", "WAV", "AIFF", "DSD", "APE", "PCM")

/**
 * Resolves a short uppercase audio format label (e.g., "FLAC", "MP3", "AAC") from MIME type
 * or file extension, or returns null when blank/unrecognized.
 */
fun formatAudioFormatTag(mimeType: String, displayName: String = ""): String? {
    val mime = mimeType.trim().lowercase()
    val ext = displayName.substringAfterLast('.', "").trim().lowercase()
    return when {
        mime.contains("flac") || ext == "flac" -> "FLAC"
        mime.contains("alac") || ext == "alac" -> "ALAC"
        mime.contains("wav") || mime.contains("x-wav") || ext == "wav" -> "WAV"
        mime.contains("aiff") || ext == "aiff" || ext == "aif" -> "AIFF"
        mime.contains("dsd") || mime.contains("dsf") || ext == "dsf" || ext == "dff" -> "DSD"
        mime.contains("ape") || ext == "ape" -> "APE"
        mime.contains("opus") || ext == "opus" -> "OPUS"
        mime.contains("ogg") || mime.contains("vorbis") || ext == "ogg" -> "OGG"
        mime.contains("aac") || ext == "aac" -> "AAC"
        mime.contains("mp4") || mime.contains("m4a") || ext == "m4a" -> "M4A"
        mime.contains("wma") || ext == "wma" -> "WMA"
        mime.contains("mpeg") || mime.contains("mp3") || ext == "mp3" -> "MP3"
        mime.startsWith("audio/") -> mime.removePrefix("audio/").removePrefix("x-").uppercase().takeIf { it.isNotBlank() && it.length <= 6 }
        else -> null
    }
}

/**
 * Returns true for lossless formats (FLAC, ALAC, WAV, AIFF, DSD, APE, PCM) or high-bitrate tracks (>= 320 kbps).
 */
fun isHdAudioTrack(track: AudioTrackEntity): Boolean {
    val formatTag = formatAudioFormatTag(track.mimeType, track.displayName)
    return (formatTag != null && formatTag in LOSSLESS_FORMAT_TAGS) || track.bitrateKbps >= 320
}

/**
 * Formats compact technical specs (e.g. "FLAC • 1024 kbps" or "MP3 • 320 kbps"), omitting missing values.
 */
fun formatAudioSpecsLabel(track: AudioTrackEntity): String? {
    val parts = buildList {
        formatAudioFormatTag(track.mimeType, track.displayName)?.let { add(it) }
        if (track.bitrateKbps > 0) add("${track.bitrateKbps} kbps")
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
}

/**
 * Compact Cream Ink pill badge for HD / HQ audio quality indicators.
 */
@Composable
fun CreamInkAudioQualityBadge(
    label: String = "HQ",
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        shape = CircleShape,
        color = accent.copy(alpha = 0.14f),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}

fun formatCompactDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return buildString(8) {
        if (hours > 0L) {
            append(hours)
            append(':')
            if (minutes < 10L) append('0')
        }
        append(minutes)
        append(':')
        if (seconds < 10L) append('0')
        append(seconds)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> {
            val hundredths = (gb * 100.0).roundToInt()
            val whole = hundredths / 100
            val frac = hundredths % 100
            "$whole.${if (frac < 10) "0$frac" else "$frac"} GB"
        }
        mb >= 1.0 -> {
            val tenths = (mb * 10.0).roundToInt()
            "${tenths / 10}.${tenths % 10} MB"
        }
        kb >= 1.0 -> "${kb.roundToInt()} KB"
        else -> "$bytes B"
    }
}

fun formatMinutesReadable(ms: Long): String {
    val totalMin = (ms / 60_000L).coerceAtLeast(0L)
    val hours = totalMin / 60L
    val mins = totalMin % 60L
    return when {
        hours > 0 -> "${hours}h ${mins}m"
        totalMin > 0 -> "${mins}m"
        else -> "<1m"
    }
}

/**
 * Low-resolution (~72px) pre-blurred bitmap cache used to replace per-frame Modifier.blur()
 * on Now Playing artwork neighbors without runtime GPU RenderEffect thrashing.
 */
object LowResBlurCache {
    private val cache = object : LruCache<String, ImageBitmap>(12) {}

    fun get(uri: String): ImageBitmap? = synchronized(cache) { cache.get(uri) }

    suspend fun getOrDecodeBlurred(context: Context, uriString: String): ImageBitmap? {
        get(uriString)?.let { return it }
        return withContext(Dispatchers.Default) {
            runCatching {
                val uri = Uri.parse(uriString)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                val rawW = bounds.outWidth
                val rawH = bounds.outHeight
                if (rawW <= 0 || rawH <= 0) return@runCatching null

                var sample = 1
                while ((rawW / sample) > 144 && (rawH / sample) > 144) {
                    sample *= 2
                }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(
                        stream,
                        null,
                        BitmapFactory.Options().apply {
                            inSampleSize = sample
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        }
                    )
                } ?: return@runCatching null

                val small = Bitmap.createScaledBitmap(decoded, 64, 64, true)
                if (small !== decoded && !decoded.isRecycled) decoded.recycle()
                val blurred = fastBoxBlur(small, radius = 4, passes = 2)
                if (blurred !== small && !small.isRecycled) small.recycle()
                val img = blurred.asImageBitmap()
                synchronized(cache) { cache.put(uriString, img) }
                img
            }.getOrNull()
        }
    }

    private fun fastBoxBlur(source: Bitmap, radius: Int, passes: Int): Bitmap {
        val w = source.width
        val h = source.height
        val pix = IntArray(w * h)
        val tmp = IntArray(w * h)
        source.getPixels(pix, 0, w, 0, 0, w, h)
        val div = radius * 2 + 1
        repeat(passes) {
            // Horizontal pass
            for (y in 0 until h) {
                val row = y * w
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (dx in -radius..radius) {
                    val c = pix[row + dx.coerceIn(0, w - 1)]
                    rSum += (c shr 16) and 0xFF
                    gSum += (c shr 8) and 0xFF
                    bSum += c and 0xFF
                }
                for (x in 0 until w) {
                    tmp[row + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val outIdx = (x - radius).coerceIn(0, w - 1)
                    val inIdx = (x + radius + 1).coerceIn(0, w - 1)
                    val cOut = pix[row + outIdx]
                    val cIn = pix[row + inIdx]
                    rSum += ((cIn shr 16) and 0xFF) - ((cOut shr 16) and 0xFF)
                    gSum += ((cIn shr 8) and 0xFF) - ((cOut shr 8) and 0xFF)
                    bSum += (cIn and 0xFF) - (cOut and 0xFF)
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (dy in -radius..radius) {
                    val c = tmp[dy.coerceIn(0, h - 1) * w + x]
                    rSum += (c shr 16) and 0xFF
                    gSum += (c shr 8) and 0xFF
                    bSum += c and 0xFF
                }
                for (y in 0 until h) {
                    pix[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val outIdx = (y - radius).coerceIn(0, h - 1)
                    val inIdx = (y + radius + 1).coerceIn(0, h - 1)
                    val cOut = tmp[outIdx * w + x]
                    val cIn = tmp[inIdx * w + x]
                    rSum += ((cIn shr 16) and 0xFF) - ((cOut shr 16) and 0xFF)
                    gSum += ((cIn shr 8) and 0xFF) - ((cOut shr 8) and 0xFF)
                    bSum += (cIn and 0xFF) - (cOut and 0xFF)
                }
            }
        }
        return Bitmap.createBitmap(pix, w, h, Bitmap.Config.ARGB_8888)
    }
}

@Composable
fun rememberLowResBlurredArtwork(artworkUri: String?, enabled: Boolean): ImageBitmap? {
    val context = LocalContext.current
    var bitmap by remember(artworkUri, enabled) {
        mutableStateOf(
            if (enabled && !artworkUri.isNullOrBlank()) LowResBlurCache.get(artworkUri) else null
        )
    }
    LaunchedEffect(artworkUri, enabled) {
        if (!enabled || artworkUri.isNullOrBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        bitmap = LowResBlurCache.getOrDecodeBlurred(context, artworkUri)
    }
    return bitmap
}

@Composable
fun MediaArtworkBox(
    artworkUri: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = LocalYoruneExtras.current.smallRadius,
    isVideo: Boolean = false,
    videoId: Long = 0L,
    videoDateModifiedSec: Long = 0L,
    videoDurationMs: Long = 0L,
    decodeSizePx: Int? = null,
    decodeWidthPx: Int? = null,
    decodeHeightPx: Int? = null,
    crossfade: Boolean = true,
    placeholderIconSize: Dp = 24.dp,
    audioTrackUri: String? = null,
    audioSizeBytes: Long = 0L,
    audioDefaultCoverKey: String? = null
) {
    val context = LocalContext.current
    val extras = LocalYoruneExtras.current
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

    val targetW: Int
    val targetH: Int
    if (decodeWidthPx != null && decodeHeightPx != null && decodeWidthPx > 0 && decodeHeightPx > 0) {
        val scale = if (isVideo) extras.thumbnailDecodeScale else 1f
        targetW = (decodeWidthPx * scale).roundToInt().coerceIn(72, extras.maxArtworkPx)
        targetH = (decodeHeightPx * scale).roundToInt().coerceIn(72, extras.maxArtworkPx)
    } else if (decodeSizePx != null && decodeSizePx > 0) {
        val capped = decodeSizePx.coerceIn(72, extras.maxArtworkPx)
        targetW = capped
        targetH = capped
    } else if (isVideo) {
        targetW = (420 * extras.thumbnailDecodeScale).roundToInt().coerceIn(160, extras.maxArtworkPx)
        targetH = (236 * extras.thumbnailDecodeScale).roundToInt().coerceIn(96, extras.maxArtworkPx)
    } else {
        // Safe default prevents decoding multi-megapixel album art into small list/card slots
        val defaultSlotPx = minOf(256, extras.maxArtworkPx)
        targetW = defaultSlotPx
        targetH = defaultSlotPx
    }

    val effectiveCrossfadeMs = if (!crossfade || extras.reducedMotion || extras.imageCrossfadeMs <= 0) {
        0
    } else {
        extras.imageCrossfadeMs
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        // Lightweight fallback glyph sits behind AsyncImage (zero SubcomposeAsyncImage subcomposition overhead)
        FallbackArtworkGlyph(isVideo = isVideo, iconSize = placeholderIconSize)

        val isCustomCover = !artworkUri.isNullOrBlank() && artworkUri.startsWith("file://")
        val useAudioFetcher = !isVideo && !audioTrackUri.isNullOrBlank() && !isCustomCover

        if (useAudioFetcher || !artworkUri.isNullOrBlank()) {
            val request = remember(
                artworkUri,
                audioTrackUri,
                audioSizeBytes,
                audioDefaultCoverKey,
                useAudioFetcher,
                isVideo,
                videoId,
                videoDateModifiedSec,
                videoDurationMs,
                targetW,
                targetH,
                effectiveCrossfadeMs
            ) {
                val model: Any = when {
                    isVideo -> VideoThumbnailRequest(
                        uri = artworkUri.orEmpty(),
                        videoId = videoId,
                        dateModifiedSec = videoDateModifiedSec,
                        durationMs = videoDurationMs
                    )
                    useAudioFetcher -> AudioArtworkRequest(
                        trackUri = audioTrackUri,
                        artworkUri = artworkUri,
                        sizeBytes = audioSizeBytes,
                        defaultCoverKey = audioDefaultCoverKey
                    )
                    else -> artworkUri.orEmpty()
                }
                ImageRequest.Builder(context)
                    .data(model)
                    .apply {
                        if (!isVideo && !useAudioFetcher && !artworkUri.isNullOrBlank()) {
                            memoryCacheKey(artworkUri)
                            diskCacheKey(artworkUri)
                        }
                    }
                    .size(targetW, targetH)
                    .precision(Precision.INEXACT)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .crossfade(effectiveCrossfadeMs)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun FallbackArtworkGlyph(isVideo: Boolean, iconSize: Dp = 24.dp) {
    Icon(
        imageVector = if (isVideo) YoruneIcons.Movie else YoruneIcons.MusicNote,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(iconSize)
    )
}

/**
 * Consistent Cream Ink empty state used across every screen:
 * Yorune Y brand mark, one concise line of text, and one optional 48dp pill action,
 * resting on a calm tonal card container.
 */
@Composable
fun CreamInkEmptyState(
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val cardShape = RoundedCornerShape(extras.cardRadius)
    val emptyLogoRes = if (extras.isDark) {
        R.drawable.yorune_logo_white
    } else {
        R.drawable.yorune_logo_charcoal
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 24.dp)
            .creamInkCard(shape = cardShape)
            .padding(horizontal = 24.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(creamInkTonalPlateColor(onCard = true))
                    .border(1.dp, colors.outlineSubtle, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = emptyLogoRes),
                    contentDescription = stringResource(id = R.string.cd_yorune_logo),
                    contentScale = ContentScale.Fit,
                    alpha = 0.85f,
                    modifier = Modifier.size(72.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    CreamInkButtonLabel(text = actionLabel)
                }
            }
        }
    }
}
