package com.zykrave.yorune.playback

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.media3.common.VideoSize

/**
 * Classified display shape of a video after applying pixel aspect ratio and unapplied rotation.
 */
enum class VideoShape {
    LANDSCAPE,
    PORTRAIT_OR_SQUARE;

    val sensorOrientation: Int
        get() = when (this) {
            LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            PORTRAIT_OR_SQUARE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }
}

/**
 * Effective display dimensions of a decoded video frame.
 */
data class EffectiveVideoDimensions(
    val width: Float,
    val height: Float
) {
    val aspectRatio: Float
        get() = if (height > 0f) width / height else 0f

    val shape: VideoShape
        get() = if (width > height) VideoShape.LANDSCAPE else VideoShape.PORTRAIT_OR_SQUARE
}

/**
 * Computes effective video display dimensions from Media3 size metadata:
 * - Ignores 0x0 (or non-positive) sizes by returning null.
 * - Effective width = width * pixelWidthHeightRatio.
 * - If unappliedRotationDegrees is 90 or 270, swaps effective width and height.
 * - Landscape = effective width > effective height; portrait or square = everything else.
 */
fun computeEffectiveVideoDimensions(
    width: Int,
    height: Int,
    pixelWidthHeightRatio: Float = 1f,
    unappliedRotationDegrees: Int = 0
): EffectiveVideoDimensions? {
    if (width <= 0 || height <= 0) return null
    val safeRatio = if (pixelWidthHeightRatio.isFinite() && pixelWidthHeightRatio > 0f) {
        pixelWidthHeightRatio
    } else {
        1f
    }
    var effectiveWidth = width.toFloat() * safeRatio
    var effectiveHeight = height.toFloat()
    val normalizedRotation = ((unappliedRotationDegrees % 360) + 360) % 360
    if (normalizedRotation == 90 || normalizedRotation == 270) {
        val temp = effectiveWidth
        effectiveWidth = effectiveHeight
        effectiveHeight = temp
    }
    if (!effectiveWidth.isFinite() || !effectiveHeight.isFinite() || effectiveWidth <= 0f || effectiveHeight <= 0f) {
        return null
    }
    return EffectiveVideoDimensions(width = effectiveWidth, height = effectiveHeight)
}

@Suppress("DEPRECATION")
fun computeEffectiveVideoDimensions(videoSize: VideoSize): EffectiveVideoDimensions? {
    return computeEffectiveVideoDimensions(
        width = videoSize.width,
        height = videoSize.height,
        pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio,
        unappliedRotationDegrees = videoSize.unappliedRotationDegrees
    )
}

/**
 * Session-scoped orientation state that can be retained in a ViewModel holder so rotation or
 * configuration changes never lose the detected video shape or the per-video manual toggle.
 */
class VideoOrientationSessionState {
    var currentVideoUri: String? = null
    var detectedShape: VideoShape? = null
    var manualOverrideOrientation: Int? = null
    var hasAutoAppliedForCurrentVideo: Boolean = false
    var lastAppliedOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    var isInPipMode: Boolean = false

    fun reset() {
        currentVideoUri = null
        detectedShape = null
        manualOverrideOrientation = null
        hasAutoAppliedForCurrentVideo = false
        lastAppliedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        isInPipMode = false
    }
}

/**
 * Media3 video-shape-aware orientation controller:
 * - Applies SCREEN_ORIENTATION_SENSOR_LANDSCAPE for landscape videos (both sides, even if system
 *   auto-rotate is locked) and SCREEN_ORIENTATION_SENSOR_PORTRAIT for portrait or square videos.
 * - Ignores 0x0 sizes and keeps the current orientation until a real video size arrives.
 * - Supports a per-video manual orientation toggle that resets when a different video starts.
 * - Never forces orientation while in Picture-in-Picture and re-applies on return to full screen.
 * - Restores SCREEN_ORIENTATION_UNSPECIFIED when leaving the video player.
 */
class VideoOrientationController(
    private val applyRequestedOrientation: (Int) -> Unit,
    private val isDisplayCurrentlyLandscape: () -> Boolean,
    private val autoOrientationEnabled: () -> Boolean = { true },
    private val isRotationLocked: () -> Boolean = { false },
    private val state: VideoOrientationSessionState = VideoOrientationSessionState()
) {

    constructor(
        activity: Activity,
        autoOrientationEnabled: () -> Boolean = { true },
        isRotationLocked: () -> Boolean = { false },
        state: VideoOrientationSessionState = VideoOrientationSessionState()
    ) : this(
        applyRequestedOrientation = { orientation ->
            activity.requestedOrientation = orientation
        },
        isDisplayCurrentlyLandscape = {
            activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        },
        autoOrientationEnabled = autoOrientationEnabled,
        isRotationLocked = isRotationLocked,
        state = state
    )

    val hasManualOverride: Boolean
        get() = state.manualOverrideOrientation != null

    val currentAppliedOrientation: Int
        get() = state.lastAppliedOrientation

    /**
     * Notifies the controller that a video URI is active. When a different video starts, clears
     * the per-video manual toggle and waits for a real VideoSize without flipping orientation.
     */
    fun onVideoChanged(videoUri: String) {
        if (state.currentVideoUri == videoUri) return
        state.currentVideoUri = videoUri
        state.detectedShape = null
        state.manualOverrideOrientation = null
        state.hasAutoAppliedForCurrentVideo = false
    }

    /**
     * Handles Media3 Player.Listener.onVideoSizeChanged(videoSize).
     * Ignores 0x0 sizes and never flips back and forth once the video's shape is applied.
     */
    fun onVideoSizeChanged(videoSize: VideoSize): EffectiveVideoDimensions? {
        val dims = computeEffectiveVideoDimensions(videoSize) ?: return null
        handleDetectedDimensions(dims)
        return dims
    }

    /**
     * Overload accepting explicit dimension fields for direct invocation and unit testing.
     */
    fun onVideoSizeChanged(
        width: Int,
        height: Int,
        pixelWidthHeightRatio: Float = 1f,
        unappliedRotationDegrees: Int = 0
    ): EffectiveVideoDimensions? {
        val dims = computeEffectiveVideoDimensions(
            width = width,
            height = height,
            pixelWidthHeightRatio = pixelWidthHeightRatio,
            unappliedRotationDegrees = unappliedRotationDegrees
        ) ?: return null
        handleDetectedDimensions(dims)
        return dims
    }

    /**
     * Safety net when switching between two videos that have identical decoded dimensions
     * (where Media3 may reuse the decoder without re-emitting onVideoSizeChanged).
     */
    fun onRenderedFirstFrame(videoSize: VideoSize): EffectiveVideoDimensions? {
        if (state.hasAutoAppliedForCurrentVideo || state.manualOverrideOrientation != null) {
            return computeEffectiveVideoDimensions(videoSize)
        }
        return onVideoSizeChanged(videoSize)
    }

    /**
     * Toggles landscape / portrait for the CURRENT video only. Resets when a different video starts.
     * Uses SENSOR_LANDSCAPE / SENSOR_PORTRAIT so both sides remain usable.
     */
    fun toggleManualOrientation(): Int {
        if (state.isInPipMode) return state.lastAppliedOrientation
        val currentlyLandscape = when (state.lastAppliedOrientation) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE -> true

            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT,
            ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT -> false

            else -> isDisplayCurrentlyLandscape()
        }
        val target = if (currentlyLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        state.manualOverrideOrientation = target
        applyOrientation(target, force = true)
        return target
    }

    /**
     * Suspends forced orientation while in Picture-in-Picture mode.
     */
    fun onEnterPip() {
        if (state.isInPipMode) return
        state.isInPipMode = true
        state.lastAppliedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        applyRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
    }

    /**
     * Re-applies the active video's orientation (manual override or detected video shape)
     * when returning from Picture-in-Picture to full screen.
     */
    fun onExitPipToFullscreen() {
        state.isInPipMode = false
        val desired = resolveDesiredOrientation() ?: return
        if (state.manualOverrideOrientation == null) {
            state.hasAutoAppliedForCurrentVideo = true
        }
        applyOrientation(desired, force = true)
    }

    /**
     * Restores normal system orientation when leaving the video player.
     */
    fun restoreUnspecified() {
        state.reset()
        applyRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
    }

    private fun handleDetectedDimensions(dims: EffectiveVideoDimensions) {
        state.detectedShape = dims.shape
        if (state.isInPipMode) return
        if (state.manualOverrideOrientation != null) return
        if (!autoOrientationEnabled() || isRotationLocked()) return
        if (state.hasAutoAppliedForCurrentVideo) return

        state.hasAutoAppliedForCurrentVideo = true
        applyOrientation(dims.shape.sensorOrientation, force = false)
    }

    private fun resolveDesiredOrientation(): Int? {
        state.manualOverrideOrientation?.let { return it }
        if (!autoOrientationEnabled() || isRotationLocked()) return null
        return state.detectedShape?.sensorOrientation
    }

    private fun applyOrientation(orientation: Int, force: Boolean) {
        if (!force && orientation == state.lastAppliedOrientation) return
        state.lastAppliedOrientation = orientation
        applyRequestedOrientation(orientation)
    }
}
