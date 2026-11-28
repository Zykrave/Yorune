package com.zykrave.yorune

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.data.media.VideoChapter
import com.zykrave.yorune.ui.theme.YoruneTheme
import com.zykrave.yorune.ui.video.VideoChaptersOverlay
import com.zykrave.yorune.ui.video.VideoControlsOverlay
import com.zykrave.yorune.ui.video.computeChapterBoundaryFractions
import com.zykrave.yorune.ui.video.formatChapterLength
import com.zykrave.yorune.ui.video.formatScrubPreviewLabel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VideoChapterUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleVideo = VideoItemEntity(
        uri = "file:///storage/emulated/0/Movies/anime_ep01.mkv",
        mediaStoreId = 42L,
        displayName = "anime_ep01.mkv",
        title = "anime_ep01",
        folderPath = "Movies",
        durationMs = 1_440_000L,
        width = 1920,
        height = 1080,
        sizeBytes = 500_000_000L,
        mimeType = "video/x-matroska",
        dateAddedSec = 1_700_000_000L,
        dateModifiedSec = 1_700_000_000L
    )

    private val sampleChapters = listOf(
        VideoChapter(index = 0, title = "Opening", startMs = 0L, endMs = 90_000L),
        VideoChapter(index = 1, title = "Part A", startMs = 90_000L, endMs = 252_000L),
        VideoChapter(index = 2, title = "Part B", startMs = 252_000L, endMs = 1_350_000L),
        VideoChapter(index = 3, title = "Ending", startMs = 1_350_000L, endMs = 1_440_000L)
    )

    @Test
    fun chapterBoundaryFractions_onlyProducesBoundariesWhenAtLeastTwoChapters() {
        assertEquals(0, computeChapterBoundaryFractions(emptyList(), 600_000L).size)
        assertEquals(
            0,
            computeChapterBoundaryFractions(
                listOf(VideoChapter(0, "Only One", 0L, 600_000L)),
                600_000L
            ).size
        )
        assertEquals(0, computeChapterBoundaryFractions(sampleChapters, 0L).size)

        // 4 chapters starting at 0, 90s, 252s, 1350s in a 1440s video -> 3 interior boundaries
        val fracs = computeChapterBoundaryFractions(sampleChapters, 1_440_000L)
        assertEquals(3, fracs.size)
        assertArrayEquals(
            floatArrayOf(90_000f / 1_440_000f, 252_000f / 1_440_000f, 1_350_000f / 1_440_000f),
            fracs,
            0.0005f
        )

        // When first chapter starts after 0ms, its startMs is also an interior boundary
        val lateStart = listOf(
            VideoChapter(0, "OP", 10_000L, 100_000L),
            VideoChapter(1, "Main", 100_000L, 200_000L)
        )
        val lateFracs = computeChapterBoundaryFractions(lateStart, 200_000L)
        assertArrayEquals(floatArrayOf(0.05f, 0.5f), lateFracs, 0.0005f)
    }

    @Test
    fun scrubPreviewAndChapterLengthFormatting_matchesExpectedFormat() {
        assertEquals("1:30", formatChapterLength(90_000L))
        assertEquals("0:45", formatChapterLength(45_000L))
        assertEquals("2:42", formatChapterLength(162_000L))
        assertEquals("1:02:05", formatChapterLength(3_725_000L))

        // With 2+ chapters, scrub preview shows "<time> · <chapter>"
        assertEquals("12:34 · Part B", formatScrubPreviewLabel(754_000L, sampleChapters))
        assertEquals("00:30 · Opening", formatScrubPreviewLabel(30_000L, sampleChapters))

        // Without chapters (or < 2 chapters), scrub preview shows plain timestamp
        assertEquals("12:34", formatScrubPreviewLabel(754_000L, emptyList()))
        assertEquals("12:34", formatScrubPreviewLabel(754_000L, listOf(sampleChapters.first())))
    }

    @Test
    fun videoControlsOverlay_hidesAllChapterUiWhenFewerThanTwoChapters() {
        composeRule.setContent {
            YoruneTheme {
                VideoControlsOverlay(
                    video = sampleVideo,
                    player = null,
                    durationMs = sampleVideo.durationMs,
                    isPlaying = true,
                    controlsVisible = true,
                    isInForeground = true,
                    isInPipMode = false,
                    screenLocked = false,
                    activeDecoderIsHw = true,
                    audioOnlyMode = false,
                    orientationOverridden = false,
                    playbackSpeed = 1f,
                    repeatLoop = false,
                    abActive = false,
                    zoomScale = 1f,
                    hasPrevious = true,
                    hasNext = true,
                    hiddenCtrls = emptySet(),
                    seekSignal = 0,
                    chapters = listOf(sampleChapters.first()), // only 1 chapter -> must hide all chapter UI
                    currentChapter = sampleChapters.first(),
                    chaptersSheetOpen = false,
                    onExit = {},
                    onToggleDecoder = {},
                    onOpenAudioSheet = {},
                    onOpenSubSheet = {},
                    onOpenMoreSheet = {},
                    onOpenChapters = {},
                    onPrevious = {},
                    onTogglePlayPause = {},
                    onNext = {},
                    onToggleAudioOnly = {},
                    onLockScreen = {},
                    onUnlockScreen = {},
                    onRotateScreen = {},
                    onOpenSpeedSheet = {},
                    onToggleRepeat = {},
                    onCycleAbRepeat = {},
                    onScreenshot = {},
                    onCycleZoom = {},
                    onEnterPip = {},
                    onCycleAspect = {},
                    onPositionSeeked = {},
                    onScrubPreviewChanged = {},
                    onTouchHud = {}
                )
            }
        }

        composeRule.onNodeWithTag("video_chapters_button").assertDoesNotExist()
        composeRule.onNodeWithTag("video_current_chapter_label").assertDoesNotExist()
    }

    @Test
    fun videoControlsOverlay_showsCurrentChapterLabelAndChaptersButtonWhenChaptersExist() {
        var openCount = 0
        composeRule.setContent {
            YoruneTheme {
                VideoControlsOverlay(
                    video = sampleVideo,
                    player = null,
                    durationMs = sampleVideo.durationMs,
                    isPlaying = true,
                    controlsVisible = true,
                    isInForeground = true,
                    isInPipMode = false,
                    screenLocked = false,
                    activeDecoderIsHw = true,
                    audioOnlyMode = false,
                    orientationOverridden = false,
                    playbackSpeed = 1f,
                    repeatLoop = false,
                    abActive = false,
                    zoomScale = 1f,
                    hasPrevious = true,
                    hasNext = true,
                    hiddenCtrls = emptySet(),
                    seekSignal = 0,
                    chapters = sampleChapters,
                    currentChapter = sampleChapters[0],
                    chaptersSheetOpen = false,
                    onExit = {},
                    onToggleDecoder = {},
                    onOpenAudioSheet = {},
                    onOpenSubSheet = {},
                    onOpenMoreSheet = {},
                    onOpenChapters = { openCount++ },
                    onPrevious = {},
                    onTogglePlayPause = {},
                    onNext = {},
                    onToggleAudioOnly = {},
                    onLockScreen = {},
                    onUnlockScreen = {},
                    onRotateScreen = {},
                    onOpenSpeedSheet = {},
                    onToggleRepeat = {},
                    onCycleAbRepeat = {},
                    onScreenshot = {},
                    onCycleZoom = {},
                    onEnterPip = {},
                    onCycleAspect = {},
                    onPositionSeeked = {},
                    onScrubPreviewChanged = {},
                    onTouchHud = {}
                )
            }
        }

        composeRule.onNodeWithTag("video_chapters_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("video_current_chapter_label").assertIsDisplayed().performClick()
        assertEquals(2, openCount)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun chaptersOverlay_portraitBottomSheet_listsChaptersHighlightsCurrentAndSupportsActions() {
        var selectedChapter: VideoChapter? = null
        var prevClicks = 0
        var nextClicks = 0
        var dismissed = false

        composeRule.setContent {
            YoruneTheme {
                Box(modifier = Modifier.size(width = 400.dp, height = 800.dp)) {
                    VideoChaptersOverlay(
                        visible = true,
                        videoUri = sampleVideo.uri,
                        chapters = sampleChapters,
                        currentChapter = sampleChapters[1],
                        onSelectChapter = { selectedChapter = it },
                        onPreviousChapter = { prevClicks++ },
                        onNextChapter = { nextClicks++ },
                        onDismiss = { dismissed = true }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("chapters_bottom_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("chapters_side_panel").assertDoesNotExist()
        composeRule.onNodeWithText("Chapters").assertIsDisplayed()
        composeRule.onNodeWithText("4").assertIsDisplayed()
        composeRule.onNodeWithText("Opening", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Part A", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("01:30", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("2:42", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("chapter_now_playing_badge", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("chapters_prev_button").performClick()
        composeRule.onNodeWithTag("chapters_next_button").performClick()
        assertEquals(1, prevClicks)
        assertEquals(1, nextClicks)

        composeRule.onNodeWithTag("chapter_row_2").performClick()
        assertEquals(sampleChapters[2], selectedChapter)

        // Tapping outside the bottom sheet (exposed upper scrim area) dismisses the sheet
        composeRule.onNodeWithTag("chapters_scrim").performTouchInput {
            click(Offset(centerX, 40f))
        }
        assertTrue(dismissed)
    }

    @Test
    @Config(qualifiers = "w840dp-h411dp")
    fun chaptersOverlay_landscapeRendersRightSidePanel() {
        composeRule.setContent {
            YoruneTheme {
                Box(modifier = Modifier.size(width = 840.dp, height = 400.dp)) {
                    VideoChaptersOverlay(
                        visible = true,
                        videoUri = sampleVideo.uri,
                        chapters = sampleChapters,
                        currentChapter = sampleChapters[2],
                        onSelectChapter = {},
                        onPreviousChapter = {},
                        onNextChapter = {},
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("chapters_side_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("chapters_bottom_sheet").assertDoesNotExist()
        composeRule.onNodeWithText("Part B", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("chapter_now_playing_badge", useUnmergedTree = true).assertIsDisplayed()
    }
}
