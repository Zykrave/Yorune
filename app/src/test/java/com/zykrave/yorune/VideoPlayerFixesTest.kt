package com.zykrave.yorune

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Rect
import androidx.media3.common.PlaybackException
import androidx.media3.common.VideoSize
import androidx.test.core.app.ApplicationProvider
import com.zykrave.yorune.data.local.VideoGestureAction
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.data.local.VideoSortOption
import com.zykrave.yorune.data.local.YorunePreferencesRepository
import com.zykrave.yorune.data.local.YoruneSettings
import com.zykrave.yorune.domain.VideoFolderTree
import com.zykrave.yorune.playback.VideoOrientationController
import com.zykrave.yorune.playback.VideoOrientationSessionState
import com.zykrave.yorune.playback.VideoPlaybackResourceGate
import com.zykrave.yorune.playback.VideoPlayerHolder
import com.zykrave.yorune.playback.VideoShape
import com.zykrave.yorune.playback.ZeroVolumeAction
import com.zykrave.yorune.playback.ZeroVolumePolicy
import com.zykrave.yorune.playback.computeEffectiveVideoDimensions
import com.zykrave.yorune.ui.video.LockedGestureAxis
import com.zykrave.yorune.ui.video.VIDEO_MIN_BRIGHTNESS
import com.zykrave.yorune.ui.video.VideoNavAction
import com.zykrave.yorune.ui.video.buildDisabledAutoPipParams
import com.zykrave.yorune.ui.video.buildVideoPipParams
import com.zykrave.yorune.ui.video.computeBrightnessForDrag
import com.zykrave.yorune.ui.video.computeClampedPipAspectRatio
import com.zykrave.yorune.ui.video.computeHorizontalSeekTarget
import com.zykrave.yorune.ui.video.computeVolumeForDrag
import com.zykrave.yorune.ui.video.isSoftwareVideoDecoder
import com.zykrave.yorune.ui.video.isWithinEdgeExclusion
import com.zykrave.yorune.ui.video.lockGestureAxis
import com.zykrave.yorune.ui.video.resolveNextVideoAction
import com.zykrave.yorune.ui.video.resolvePreviousVideoAction
import com.zykrave.yorune.ui.video.shouldAutoFallbackToSoftware
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VideoPlayerFixesTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        VideoPlaybackResourceGate.setVideoPlaying(false)
    }

    @After
    fun tearDown() {
        VideoPlaybackResourceGate.setVideoPlaying(false)
    }

    private fun makeVideo(
        id: Int,
        name: String,
        folder: String = "Movies/Season1",
        width: Int = 1920,
        height: Int = 1080,
        mime: String = "video/x-matroska",
        dateAddedSec: Long = 1_700_000_000L + id * 100L,
        sizeBytes: Long = 500_000_000L + id * 1_000_000L,
        durationMs: Long = 1_440_000L
    ) = VideoItemEntity(
        uri = "content://media/external/video/media/$id",
        mediaStoreId = id.toLong(),
        displayName = name,
        title = name.substringBeforeLast('.'),
        folderPath = folder,
        durationMs = durationMs,
        width = width,
        height = height,
        sizeBytes = sizeBytes,
        mimeType = mime,
        dateAddedSec = dateAddedSec,
        dateModifiedSec = dateAddedSec
    )

    // --- A. Picture-in-Picture ---

    @Test
    fun pipAspectRatio_clampsExtremeDimensionsAndHandles720pAnd1080p() {
        // 720p and 1080p (16:9)
        val r720 = computeClampedPipAspectRatio(1280, 720)
        val r1080 = computeClampedPipAspectRatio(1920, 1080)
        assertEquals(16f / 9f, r720.toFloat(), 0.01f)
        assertEquals(16f / 9f, r1080.toFloat(), 0.01f)

        // Vertical 9:16 video
        val rVert = computeClampedPipAspectRatio(1080, 1920)
        assertEquals(9f / 16f, rVert.toFloat(), 0.01f)

        // Ultrawide exceeds 2.39 -> clamped to 239/100
        val rUltra = computeClampedPipAspectRatio(3840, 1080)
        assertEquals(239, rUltra.numerator)
        assertEquals(100, rUltra.denominator)

        // Super tall below 1/2.39 -> clamped to 100/239
        val rTall = computeClampedPipAspectRatio(720, 2600)
        assertEquals(100, rTall.numerator)
        assertEquals(239, rTall.denominator)

        // Invalid dimensions fall back safely to 16:9
        val rInvalid = computeClampedPipAspectRatio(0, 0)
        assertEquals(16, rInvalid.numerator)
        assertEquals(9, rInvalid.denominator)
    }

    @Test
    fun pipParams_configuresRemoteActionsEnablementAutoEnterAndSourceRect() {
        val rect = Rect(0, 120, 1080, 728)

        // Playing, first item in queue: Prev disabled, Pause shown, Next enabled, autoEnter ON
        val playingFirst = buildVideoPipParams(
            context = context,
            isPlaying = true,
            hasPrevious = false,
            hasNext = true,
            videoWidth = 1920,
            videoHeight = 1080,
            sourceRectHint = rect,
            autoEnterEnabled = true
        )
        assertEquals(3, playingFirst.actions.size)
        assertFalse(playingFirst.actions[0].isEnabled)
        assertTrue(playingFirst.actions[1].isEnabled)
        assertEquals("Pause", playingFirst.actions[1].title.toString())
        assertTrue(playingFirst.actions[2].isEnabled)
        assertEquals(rect, playingFirst.sourceRectHint)
        assertTrue(playingFirst.isAutoEnterEnabled)
        assertTrue(playingFirst.isSeamlessResizeEnabled)

        // Paused, last item in queue: Prev enabled, Play shown, Next disabled, autoEnter OFF
        val pausedLast = buildVideoPipParams(
            context = context,
            isPlaying = false,
            hasPrevious = true,
            hasNext = false,
            videoWidth = 1280,
            videoHeight = 720,
            sourceRectHint = rect,
            autoEnterEnabled = false
        )
        assertTrue(pausedLast.actions[0].isEnabled)
        assertEquals("Play", pausedLast.actions[1].title.toString())
        assertFalse(pausedLast.actions[2].isEnabled)
        assertFalse(pausedLast.isAutoEnterEnabled)

        val disabled = buildDisabledAutoPipParams()
        assertFalse(disabled.isAutoEnterEnabled)
        assertTrue(disabled.actions.isEmpty())
    }

    // --- B. Next and Previous on Every Video ---

    @Test
    fun folderSiblings_followFolderSortOrderForMkvAndMp4Videos() {
        val ep3 = makeVideo(3, "Episode_03_1080p.mkv", width = 1920, height = 1080, mime = "video/x-matroska", dateAddedSec = 300)
        val ep1 = makeVideo(1, "Episode_01_720p.mp4", width = 1280, height = 720, mime = "video/mp4", dateAddedSec = 100)
        val ep2 = makeVideo(2, "Episode_02_1080p.mkv", width = 1920, height = 1080, mime = "video/x-matroska", dateAddedSec = 200)
        val otherFolder = makeVideo(4, "Movie_1080p.mp4", folder = "Movies/Films")

        val tree = VideoFolderTree.build(
            videos = listOf(ep3, ep1, ep2, otherFolder),
            excludedPaths = emptySet(),
            sortOption = VideoSortOption.NAME_ASC
        )
        val byName = tree.orderedSiblingVideos(ep2, VideoSortOption.NAME_ASC)
        assertEquals(listOf(ep1.uri, ep2.uri, ep3.uri), byName.map { it.uri })

        val byDate = tree.orderedSiblingVideos(ep2, VideoSortOption.DATE_DESC)
        assertEquals(listOf(ep3.uri, ep2.uri, ep1.uri), byDate.map { it.uri })
    }

    @Test
    fun previousAndNextResolution_handlesQueueEndsAndThreeSecondRestartRule() {
        // First video in folder: Previous unavailable even when played past 3s
        val firstPrev = resolvePreviousVideoAction(currentIndex = 0, queueSize = 3, positionMs = 15_000L, isPlaylist = false)
        assertTrue(firstPrev is VideoNavAction.Unavailable)
        assertEquals("First video in folder", (firstPrev as VideoNavAction.Unavailable).hint)

        // Second video > 3s -> restarts current video
        val midRestart = resolvePreviousVideoAction(currentIndex = 1, queueSize = 3, positionMs = 3_001L, isPlaylist = false)
        assertEquals(VideoNavAction.RestartCurrent, midRestart)

        // Second video <= 3s -> goes to previous video (index 0)
        val midSwitch = resolvePreviousVideoAction(currentIndex = 1, queueSize = 3, positionMs = 3_000L, isPlaylist = false)
        assertEquals(VideoNavAction.SwitchToIndex(0), midSwitch)

        // Last video in playlist: Next unavailable with playlist hint
        val lastNext = resolveNextVideoAction(currentIndex = 2, queueSize = 3, isPlaylist = true)
        assertTrue(lastNext is VideoNavAction.Unavailable)
        assertEquals("Last video in playlist", (lastNext as VideoNavAction.Unavailable).hint)

        // Middle video: Next advances to index + 1
        val midNext = resolveNextVideoAction(currentIndex = 1, queueSize = 3, isPlaylist = false)
        assertEquals(VideoNavAction.SwitchToIndex(2), midNext)
    }

    @Test
    fun preferences_autoPlayNextAndGestureDefaultsAreCorrectAndPersist() = runTest {
        val defaults = YoruneSettings()
        assertTrue(defaults.videoAutoPlayNext)
        assertEquals(VideoGestureAction.BRIGHTNESS, defaults.videoLeftVerticalSwipe)
        assertEquals(VideoGestureAction.VOLUME, defaults.videoRightVerticalSwipe)
        assertTrue(defaults.videoDefaultHwDecode)

        val repo = YorunePreferencesRepository(context)
        repo.update { it.copy(videoAutoPlayNext = false) }
        assertFalse(repo.snapshot().videoAutoPlayNext)
        repo.resetAll()
        assertTrue(repo.snapshot().videoAutoPlayNext)
    }

    // --- C. Volume and Brightness Gestures ---

    @Test
    fun gestureEdgeExclusionAndSingleAxisLock_workInPortraitAndLandscape() {
        val edgePx = 96f // 32dp at xxhdpi

        // Portrait 1080x2400
        assertTrue(isWithinEdgeExclusion(20f, 1200f, 1080f, 2400f, edgePx))
        assertTrue(isWithinEdgeExclusion(1050f, 1200f, 1080f, 2400f, edgePx))
        assertTrue(isWithinEdgeExclusion(540f, 40f, 1080f, 2400f, edgePx))
        assertTrue(isWithinEdgeExclusion(540f, 2360f, 1080f, 2400f, edgePx))
        assertFalse(isWithinEdgeExclusion(540f, 1200f, 1080f, 2400f, edgePx))

        // Landscape 2400x1080
        assertTrue(isWithinEdgeExclusion(40f, 540f, 2400f, 1080f, edgePx))
        assertFalse(isWithinEdgeExclusion(1800f, 540f, 2400f, 1080f, edgePx))

        // Axis lock waits for touch slop
        assertNull(lockGestureAxis(8f, 10f, startX = 1800f, widthPx = 2400f, touchSlopPx = 24f))
        // Vertical on right half -> VERTICAL_RIGHT (Volume by default)
        assertEquals(
            LockedGestureAxis.VERTICAL_RIGHT,
            lockGestureAxis(6f, -32f, startX = 1800f, widthPx = 2400f, touchSlopPx = 24f)
        )
        // Vertical on left half -> VERTICAL_LEFT (Brightness by default)
        assertEquals(
            LockedGestureAxis.VERTICAL_LEFT,
            lockGestureAxis(6f, 32f, startX = 400f, widthPx = 2400f, touchSlopPx = 24f)
        )
        // Horizontal drag -> HORIZONTAL_SEEK
        assertEquals(
            LockedGestureAxis.HORIZONTAL_SEEK,
            lockGestureAxis(48f, 10f, startX = 1200f, widthPx = 2400f, touchSlopPx = 24f)
        )
    }

    @Test
    fun volumeAndBrightnessDragMath_smoothFullHeightAndZeroVolumePauseIntegration() {
        // Full height drag up from 0% reaches 100%
        val fullUp = computeVolumeForDrag(startFraction = 0f, cumulativeDyPx = -1000f, containerHeightPx = 1000f, maxVolume = 15)
        assertEquals(15, fullUp.streamVolume)
        assertEquals(100, fullUp.percent)
        assertFalse(fullUp.isMuted)

        // Full height drag down from 50% reaches 0% muted
        val muted = computeVolumeForDrag(startFraction = 0.5f, cumulativeDyPx = 500f, containerHeightPx = 1000f, maxVolume = 15)
        assertEquals(0, muted.streamVolume)
        assertEquals(0, muted.percent)
        assertTrue(muted.isMuted)

        // Zero-volume pause integrates cleanly with swipe-to-zero volume
        val zv = ZeroVolumePolicy()
        assertEquals(ZeroVolumeAction.AUTO_PAUSE, zv.onVolumeObserved(muted.streamVolume, isCurrentlyPlaying = true))
        val nudgedUp = computeVolumeForDrag(startFraction = 0f, cumulativeDyPx = -100f, containerHeightPx = 1000f, maxVolume = 15)
        assertTrue(nudgedUp.streamVolume > 0)
        assertEquals(ZeroVolumeAction.AUTO_RESUME, zv.onVolumeObserved(nudgedUp.streamVolume, isCurrentlyPlaying = false))

        // Manual pause must NOT auto-resume on volume raise
        zv.onManualUserAction()
        assertEquals(ZeroVolumeAction.NONE, zv.onVolumeObserved(nudgedUp.streamVolume, isCurrentlyPlaying = false))

        // Brightness never goes fully black (clamped at VIDEO_MIN_BRIGHTNESS = 0.05f)
        val minB = computeBrightnessForDrag(startBrightness = 0.4f, cumulativeDyPx = 2000f, containerHeightPx = 1000f)
        assertEquals(VIDEO_MIN_BRIGHTNESS, minB, 0.001f)
        val maxB = computeBrightnessForDrag(startBrightness = 0.4f, cumulativeDyPx = -2000f, containerHeightPx = 1000f)
        assertEquals(1.0f, maxB, 0.001f)

        // Horizontal seek clamps cleanly within video duration
        val seeked = computeHorizontalSeekTarget(30_000L, cumulativeDxPx = 250f, containerWidthPx = 1000f, durationMs = 1_440_000L)
        assertEquals(52_500L, seeked)
    }

    // --- D. Decoder Classification, Auto-Fallback, and Resource Gate ---

    @Test
    fun decoderClassificationAndAutoFallback_handlesHwAndSwCodecsForMkvAndMp4() {
        // Common hardware decoders for 720p/1080p H.264/HEVC in MP4/MKV
        assertFalse(isSoftwareVideoDecoder("c2.qti.avc.decoder"))
        assertFalse(isSoftwareVideoDecoder("c2.mtk.hevc.decoder"))
        assertFalse(isSoftwareVideoDecoder("c2.exynos.h264.decoder"))
        assertFalse(isSoftwareVideoDecoder("OMX.qcom.video.decoder.avc"))

        // Common software decoders
        assertTrue(isSoftwareVideoDecoder("c2.android.avc.decoder"))
        assertTrue(isSoftwareVideoDecoder("c2.android.hevc.decoder"))
        assertTrue(isSoftwareVideoDecoder("OMX.google.h264.decoder"))
        assertTrue(isSoftwareVideoDecoder("c2.android.vp9.decoder"))

        // Automatic HW -> SW fallback triggers once on decoder errors, not on unrelated errors
        assertTrue(
            shouldAutoFallbackToSoftware(
                preferHwDecode = true,
                alreadyFellBackForCurrentVideo = false,
                errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
            )
        )
        assertTrue(
            shouldAutoFallbackToSoftware(
                preferHwDecode = true,
                alreadyFellBackForCurrentVideo = false,
                errorCode = PlaybackException.ERROR_CODE_DECODING_FAILED
            )
        )
        assertFalse(
            shouldAutoFallbackToSoftware(
                preferHwDecode = true,
                alreadyFellBackForCurrentVideo = true,
                errorCode = PlaybackException.ERROR_CODE_DECODING_FAILED
            )
        )
        assertFalse(
            shouldAutoFallbackToSoftware(
                preferHwDecode = false,
                alreadyFellBackForCurrentVideo = false,
                errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
            )
        )
        assertFalse(
            shouldAutoFallbackToSoftware(
                preferHwDecode = true,
                alreadyFellBackForCurrentVideo = false,
                errorCode = PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND
            )
        )
    }

    @Test
    fun videoPlaybackResourceGate_pausesAndResumesBackgroundWork() = runTest {
        VideoPlaybackResourceGate.setVideoPlaying(true)
        var resumed = false
        val bgJob = async {
            VideoPlaybackResourceGate.awaitIdle()
            resumed = true
        }
        advanceUntilIdle()
        assertFalse(resumed)

        VideoPlaybackResourceGate.setVideoPlaying(false)
        advanceUntilIdle()
        bgJob.await()
        assertTrue(resumed)
    }

    @Test
    fun videoShapeDetection_handlesParRotationSquareAndZeroSizes() {
        // 0x0 and invalid dimensions are ignored
        assertNull(computeEffectiveVideoDimensions(VideoSize.UNKNOWN))
        assertNull(computeEffectiveVideoDimensions(0, 1080))
        assertNull(computeEffectiveVideoDimensions(1920, 0))

        // Standard horizontal 16:9 -> LANDSCAPE -> SENSOR_LANDSCAPE
        val landscape = computeEffectiveVideoDimensions(1920, 1080, pixelWidthHeightRatio = 1f, unappliedRotationDegrees = 0)
        assertEquals(VideoShape.LANDSCAPE, landscape?.shape)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, landscape?.shape?.sensorOrientation)

        // Standard vertical 9:16 -> PORTRAIT_OR_SQUARE -> SENSOR_PORTRAIT
        val portrait = computeEffectiveVideoDimensions(1080, 1920, pixelWidthHeightRatio = 1f, unappliedRotationDegrees = 0)
        assertEquals(VideoShape.PORTRAIT_OR_SQUARE, portrait?.shape)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, portrait?.shape?.sensorOrientation)

        // Square 1:1 -> PORTRAIT_OR_SQUARE -> SENSOR_PORTRAIT
        val square = computeEffectiveVideoDimensions(1080, 1080, pixelWidthHeightRatio = 1f, unappliedRotationDegrees = 0)
        assertEquals(VideoShape.PORTRAIT_OR_SQUARE, square?.shape)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, square?.shape?.sensorOrientation)

        // Unapplied rotation 90 swaps 1920x1080 -> 1080x1920 (portrait)
        val rotatedPortrait = computeEffectiveVideoDimensions(1920, 1080, pixelWidthHeightRatio = 1f, unappliedRotationDegrees = 90)
        assertEquals(VideoShape.PORTRAIT_OR_SQUARE, rotatedPortrait?.shape)
        assertEquals(1080f, rotatedPortrait!!.width, 0.01f)
        assertEquals(1920f, rotatedPortrait.height, 0.01f)

        // Unapplied rotation 270 swaps 1080x1920 -> 1920x1080 (landscape)
        val rotatedLandscape = computeEffectiveVideoDimensions(1080, 1920, pixelWidthHeightRatio = 1f, unappliedRotationDegrees = 270)
        assertEquals(VideoShape.LANDSCAPE, rotatedLandscape?.shape)
        assertEquals(1920f, rotatedLandscape!!.width, 0.01f)
        assertEquals(1080f, rotatedLandscape.height, 0.01f)

        // Anamorphic pixelWidthHeightRatio turns 576x720 (PAR 1.5 -> 864x720) into landscape
        val anamorphic = computeEffectiveVideoDimensions(576, 720, pixelWidthHeightRatio = 1.5f, unappliedRotationDegrees = 0)
        assertEquals(VideoShape.LANDSCAPE, anamorphic?.shape)
        assertEquals(864f, anamorphic!!.width, 0.01f)
    }

    @Test
    fun orientationController_autoAppliesPerVideoTogglesAndResetsOnNextVideoAndExit() {
        val applied = mutableListOf<Int>()
        var isDisplayLandscape = false
        val sessionState = VideoOrientationSessionState()
        val controller = VideoOrientationController(
            applyRequestedOrientation = { orientation ->
                applied.add(orientation)
                if (orientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
                    isDisplayLandscape = true
                } else if (orientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT) {
                    isDisplayLandscape = false
                }
            },
            isDisplayCurrentlyLandscape = { isDisplayLandscape },
            state = sessionState
        )

        // Video 1 (horizontal): 0x0 arrives first -> ignored, orientation untouched
        controller.onVideoChanged("content://video/1")
        controller.onVideoSizeChanged(VideoSize.UNKNOWN)
        assertTrue(applied.isEmpty())

        // Real 1920x1080 arrives -> SENSOR_LANDSCAPE applied once (no flip-flopping on repeat callbacks)
        controller.onVideoSizeChanged(1920, 1080)
        assertEquals(listOf(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE), applied)
        controller.onVideoSizeChanged(1280, 720)
        assertEquals(1, applied.size)

        // Orientation button toggles current video to SENSOR_PORTRAIT
        val toggledTo = controller.toggleManualOrientation()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, toggledTo)
        assertTrue(controller.hasManualOverride)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, applied.last())

        // Extra size callback for the SAME video does not override manual toggle
        controller.onVideoSizeChanged(1920, 1080)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, applied.last())

        // Switching to Video 2 (vertical 1080x1920) resets manual toggle and keeps current orientation until real size arrives
        controller.onVideoChanged("content://video/2")
        assertFalse(controller.hasManualOverride)
        val countBeforeSize2 = applied.size
        controller.onVideoSizeChanged(0, 0)
        assertEquals(countBeforeSize2, applied.size)

        controller.onVideoSizeChanged(1080, 1920)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, controller.currentAppliedOrientation)

        // Switching to Video 3 (horizontal 1920x1080) automatically switches back to SENSOR_LANDSCAPE
        controller.onVideoChanged("content://video/3")
        controller.onVideoSizeChanged(1920, 1080)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, applied.last())

        // Toggle Video 3 manually to portrait, then switch to Video 4 with identical 1920x1080 via onRenderedFirstFrame
        controller.toggleManualOrientation()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, applied.last())
        controller.onVideoChanged("content://video/4")
        assertFalse(controller.hasManualOverride)
        controller.onRenderedFirstFrame(VideoSize(1920, 1080))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, applied.last())

        // Leaving the player restores SCREEN_ORIENTATION_UNSPECIFIED
        controller.restoreUnspecified()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, applied.last())
        assertFalse(controller.hasManualOverride)
    }

    @Test
    fun orientationController_doesNotForceInPipAndReappliesOnFullscreenReturn() {
        val applied = mutableListOf<Int>()
        val controller = VideoOrientationController(
            applyRequestedOrientation = { applied.add(it) },
            isDisplayCurrentlyLandscape = { false }
        )

        // Start landscape video
        controller.onVideoChanged("content://video/landscape")
        controller.onVideoSizeChanged(1920, 1080)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, applied.last())

        // Enter PiP -> releases forced orientation
        controller.onEnterPip()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, applied.last())
        val countInPip = applied.size

        // While in PiP, switching to a vertical video records shape WITHOUT forcing orientation
        controller.onVideoChanged("content://video/vertical")
        controller.onVideoSizeChanged(1080, 1920)
        assertEquals(countInPip, applied.size)

        // Manual toggle is ignored while in PiP
        controller.toggleManualOrientation()
        assertEquals(countInPip, applied.size)

        // Returning to full screen re-applies the vertical video's orientation automatically
        controller.onExitPipToFullscreen()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, applied.last())
    }

    @Test
    fun videoPlayerHolder_reusesSingleExoPlayerAndSkipsReloadOnSameVideo() {
        val holder = VideoPlayerHolder(context)
        try {
            val first = holder.getOrCreatePlayer(preferHw = true)
            val second = holder.getOrCreatePlayer(preferHw = true)
            assertTrue("Same ExoPlayer instance must be reused across rotations", first === second)

            var openedCount = 0
            val initialLoaded = holder.loadMediaIfNeeded(
                videoUri = "content://media/external/video/media/99",
                externalSubUri = null,
                defaultStartPositionMs = 12_000L,
                repeatLoop = false,
                playbackSpeed = 1.0f,
                onNewVideoStarted = { openedCount++ }
            )
            assertTrue(initialLoaded)
            assertEquals(1, openedCount)

            // Re-invoking loadMediaIfNeeded for the same video (as on rotation/recomposition) must NOT reload
            val reloadedOnRotation = holder.loadMediaIfNeeded(
                videoUri = "content://media/external/video/media/99",
                externalSubUri = null,
                defaultStartPositionMs = 0L,
                repeatLoop = false,
                playbackSpeed = 1.0f,
                onNewVideoStarted = { openedCount++ }
            )
            assertFalse("Rotation must never reload or reset active media item", reloadedOnRotation)
            assertEquals(1, openedCount)
        } finally {
            holder.releaseSession()
        }
    }
}
