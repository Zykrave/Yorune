package com.zykrave.yorune.ui.video

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.annotation.RequiresApi
import androidx.media3.common.PlaybackException
import com.zykrave.yorune.BuildConfig
import com.zykrave.yorune.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Broadcast actions for Picture-in-Picture system RemoteActions.
 */
object VideoPipActions {
    val ACTION_PREVIOUS: String = "${BuildConfig.APPLICATION_ID}.action.PIP_PREVIOUS"
    val ACTION_PLAY_PAUSE: String = "${BuildConfig.APPLICATION_ID}.action.PIP_PLAY_PAUSE"
    val ACTION_NEXT: String = "${BuildConfig.APPLICATION_ID}.action.PIP_NEXT"

    const val REQ_PREVIOUS = 4101
    const val REQ_PLAY_PAUSE = 4102
    const val REQ_NEXT = 4103

    /**
     * Android PiP requires aspect ratios strictly between 1:2.39 and 2.39:1.
     */
    const val MIN_ASPECT_RATIO = 100f / 239f
    const val MAX_ASPECT_RATIO = 239f / 100f
}

/**
 * Computes a valid Picture-in-Picture Rational aspect ratio from the actual video dimensions,
 * clamped to Android's allowed range [100/239, 239/100]. Falls back to 16:9 when unknown.
 */
fun computeClampedPipAspectRatio(videoWidth: Int, videoHeight: Int): Rational {
    if (videoWidth <= 0 || videoHeight <= 0) {
        return Rational(16, 9)
    }
    val rawRatio = videoWidth.toFloat() / videoHeight.toFloat()
    val clamped = rawRatio.coerceIn(VideoPipActions.MIN_ASPECT_RATIO, VideoPipActions.MAX_ASPECT_RATIO)
    return when {
        clamped <= VideoPipActions.MIN_ASPECT_RATIO + 0.0001f -> Rational(100, 239)
        clamped >= VideoPipActions.MAX_ASPECT_RATIO - 0.0001f -> Rational(239, 100)
        else -> {
            val denom = 1000
            val numer = (clamped * denom).roundToInt().coerceIn(419, 2389)
            Rational(numer, denom)
        }
    }
}

/**
 * Builds PictureInPictureParams with real video aspect ratio, source rect hint,
 * seamless resize, auto-enter (Android 12+ when playing), and Previous / Play-Pause / Next RemoteActions.
 */
@RequiresApi(Build.VERSION_CODES.O)
fun buildVideoPipParams(
    context: Context,
    isPlaying: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    videoWidth: Int,
    videoHeight: Int,
    sourceRectHint: Rect?,
    autoEnterEnabled: Boolean
): PictureInPictureParams {
    val actions = listOf(
        createPipRemoteAction(
            context = context,
            actionName = VideoPipActions.ACTION_PREVIOUS,
            requestCode = VideoPipActions.REQ_PREVIOUS,
            iconRes = R.drawable.ic_widget_prev,
            title = context.getString(R.string.pip_action_previous),
            enabled = hasPrevious
        ),
        createPipRemoteAction(
            context = context,
            actionName = VideoPipActions.ACTION_PLAY_PAUSE,
            requestCode = VideoPipActions.REQ_PLAY_PAUSE,
            iconRes = if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            title = context.getString(if (isPlaying) R.string.pip_action_pause else R.string.pip_action_play),
            enabled = true
        ),
        createPipRemoteAction(
            context = context,
            actionName = VideoPipActions.ACTION_NEXT,
            requestCode = VideoPipActions.REQ_NEXT,
            iconRes = R.drawable.ic_widget_next,
            title = context.getString(R.string.pip_action_next),
            enabled = hasNext
        )
    )

    val builder = PictureInPictureParams.Builder()
        .setAspectRatio(computeClampedPipAspectRatio(videoWidth, videoHeight))
        .setActions(actions)

    if (sourceRectHint != null && sourceRectHint.width() > 0 && sourceRectHint.height() > 0) {
        builder.setSourceRectHint(sourceRectHint)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setSeamlessResizeEnabled(true)
        builder.setAutoEnterEnabled(autoEnterEnabled)
    }
    return builder.build()
}

@RequiresApi(Build.VERSION_CODES.S)
fun buildDisabledAutoPipParams(): PictureInPictureParams {
    return PictureInPictureParams.Builder()
        .setAutoEnterEnabled(false)
        .setActions(emptyList())
        .build()
}

@RequiresApi(Build.VERSION_CODES.O)
private fun createPipRemoteAction(
    context: Context,
    actionName: String,
    requestCode: Int,
    iconRes: Int,
    title: String,
    enabled: Boolean
): RemoteAction {
    val intent = Intent(actionName).setPackage(context.packageName)
    val pendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    return RemoteAction(
        Icon.createWithResource(context, iconRes),
        title,
        title,
        pendingIntent
    ).apply {
        isEnabled = enabled
    }
}

/**
 * Navigation outcomes for Previous and Next controls in the video player and PiP RemoteActions.
 */
sealed class VideoNavAction {
    data object RestartCurrent : VideoNavAction()
    data class SwitchToIndex(val targetIndex: Int) : VideoNavAction()
    data class Unavailable(val hint: String) : VideoNavAction()
}

const val VIDEO_PREVIOUS_RESTART_THRESHOLD_MS = 3_000L

fun resolvePreviousVideoAction(
    currentIndex: Int,
    queueSize: Int,
    positionMs: Long,
    isPlaylist: Boolean
): VideoNavAction {
    if (queueSize <= 1 || currentIndex <= 0) {
        val scope = if (isPlaylist) "playlist" else "folder"
        return VideoNavAction.Unavailable("First video in $scope")
    }
    return if (positionMs > VIDEO_PREVIOUS_RESTART_THRESHOLD_MS) {
        VideoNavAction.RestartCurrent
    } else {
        VideoNavAction.SwitchToIndex(currentIndex - 1)
    }
}

fun resolveNextVideoAction(
    currentIndex: Int,
    queueSize: Int,
    isPlaylist: Boolean
): VideoNavAction {
    if (queueSize <= 1 || currentIndex < 0 || currentIndex >= queueSize - 1) {
        val scope = if (isPlaylist) "playlist" else "folder"
        return VideoNavAction.Unavailable("Last video in $scope")
    }
    return VideoNavAction.SwitchToIndex(currentIndex + 1)
}

/**
 * Accurate classification of Android MediaCodec video decoder names for HW / SW reporting.
 */
fun isSoftwareVideoDecoder(decoderName: String?): Boolean {
    if (decoderName.isNullOrBlank()) return false
    val lower = decoderName.lowercase()
    return lower.startsWith("omx.google.") ||
        lower.startsWith("c2.android.") ||
        lower.contains(".sw.") ||
        lower.contains("ffmpeg") ||
        lower.contains("dav1d") ||
        lower.contains("libvpx") ||
        lower.contains("software")
}

/**
 * Returns true when a Media3 PlaybackException indicates a hardware decoder failure
 * that should automatically fall back to software decoding.
 */
fun isHardwareDecoderFailure(errorCode: Int): Boolean {
    return errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ||
        errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
}

fun shouldAutoFallbackToSoftware(
    preferHwDecode: Boolean,
    alreadyFellBackForCurrentVideo: Boolean,
    errorCode: Int
): Boolean {
    return preferHwDecode && !alreadyFellBackForCurrentVideo && isHardwareDecoderFailure(errorCode)
}

/**
 * Returns true for containers (.wmv, .asf) that Media3 ExoPlayer does not support
 * natively and should start directly on libVLC.
 */
fun shouldStartWithVlc(videoUri: String, title: String? = null): Boolean {
    fun hasVlcOnlyExt(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val clean = value.substringBefore('?').substringBefore('#').lowercase()
        return clean.endsWith(".wmv") || clean.endsWith(".asf")
    }
    return hasVlcOnlyExt(videoUri) || hasVlcOnlyExt(title)
}

/**
 * Returns true when a Media3 PlaybackException indicates an unsupported container,
 * format, or unrecoverable decoder error that should fall back to libVLC.
 */
fun shouldFallbackToVlc(errorCode: Int): Boolean {
    return errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
        errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ||
        errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
        errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
}

/**
 * Pure gesture arbitration and level calculation math (shared by UI and unit tests).
 */
enum class LockedGestureAxis {
    HORIZONTAL_SEEK,
    VERTICAL_LEFT,
    VERTICAL_RIGHT
}

data class VolumeGestureResult(
    val visualFraction: Float,
    val streamVolume: Int,
    val percent: Int,
    val isMuted: Boolean
)

const val VIDEO_MIN_BRIGHTNESS = 0.05f
const val VIDEO_EDGE_EXCLUSION_DP = 32f
const val VIDEO_GESTURE_INDICATOR_FADE_DELAY_MS = 600L

/**
 * Ignores swipes starting within [edgeExclusionPx] (32dp) of any screen edge
 * to preserve Android's system back / navigation / notification shade gestures.
 */
fun isWithinEdgeExclusion(
    startX: Float,
    startY: Float,
    widthPx: Float,
    heightPx: Float,
    edgeExclusionPx: Float
): Boolean {
    if (widthPx <= 0f || heightPx <= 0f) return true
    val safeMargin = edgeExclusionPx.coerceAtLeast(0f)
    return startX < safeMargin ||
        startX > widthPx - safeMargin ||
        startY < safeMargin ||
        startY > heightPx - safeMargin
}

/**
 * Locks a single-finger drag strictly to one axis after exceeding [touchSlopPx].
 */
fun lockGestureAxis(
    cumulativeDx: Float,
    cumulativeDy: Float,
    startX: Float,
    widthPx: Float,
    touchSlopPx: Float
): LockedGestureAxis? {
    val absX = abs(cumulativeDx)
    val absY = abs(cumulativeDy)
    if (absX < touchSlopPx && absY < touchSlopPx) return null
    return if (absX > absY) {
        LockedGestureAxis.HORIZONTAL_SEEK
    } else {
        if (startX < widthPx / 2f) LockedGestureAxis.VERTICAL_LEFT else LockedGestureAxis.VERTICAL_RIGHT
    }
}

/**
 * Smooth full-height volume drag calculation.
 * Dragging the full screen height spans 0% to 100%, keeping fractional progress smooth.
 */
fun computeVolumeForDrag(
    startFraction: Float,
    cumulativeDyPx: Float,
    containerHeightPx: Float,
    maxVolume: Int
): VolumeGestureResult {
    val safeMax = maxVolume.coerceAtLeast(1)
    val safeHeight = containerHeightPx.coerceAtLeast(1f)
    val fraction = (startFraction - (cumulativeDyPx / safeHeight)).coerceIn(0f, 1f)
    val streamVol = (fraction * safeMax).roundToInt().coerceIn(0, safeMax)
    val isMuted = streamVol == 0
    val percent = if (isMuted) 0 else (fraction * 100f).roundToInt().coerceIn(1, 100)
    return VolumeGestureResult(
        visualFraction = if (isMuted) 0f else fraction,
        streamVolume = streamVol,
        percent = percent,
        isMuted = isMuted
    )
}

/**
 * Smooth full-height app-window brightness drag calculation, clamped above [minBrightness]
 * so the display never goes completely black.
 */
fun computeBrightnessForDrag(
    startBrightness: Float,
    cumulativeDyPx: Float,
    containerHeightPx: Float,
    minBrightness: Float = VIDEO_MIN_BRIGHTNESS
): Float {
    val safeHeight = containerHeightPx.coerceAtLeast(1f)
    val span = (1f - minBrightness).coerceAtLeast(0.05f)
    return (startBrightness - (cumulativeDyPx / safeHeight) * span).coerceIn(minBrightness, 1f)
}

/**
 * Horizontal scrub seek calculation scaled gently to container width (~90s across full width,
 * capped sensibly for short clips).
 */
fun computeHorizontalSeekTarget(
    startPositionMs: Long,
    cumulativeDxPx: Float,
    containerWidthPx: Float,
    durationMs: Long
): Long {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val safeWidth = containerWidthPx.coerceAtLeast(1f)
    val fullWidthSpanMs = minOf(safeDuration, 90_000L).coerceAtLeast(15_000L)
    val deltaMs = ((cumulativeDxPx / safeWidth) * fullWidthSpanMs).toLong()
    return (startPositionMs + deltaMs).coerceIn(0L, safeDuration)
}
