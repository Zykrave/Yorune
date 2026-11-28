package com.zykrave.yorune

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.zykrave.yorune.data.local.ChapterSkipMode
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.data.local.YoruneSettings
import com.zykrave.yorune.data.media.VideoChapter
import com.zykrave.yorune.ui.settings.searchSettingsEntries
import com.zykrave.yorune.ui.theme.YoruneTheme
import com.zykrave.yorune.ui.video.ActiveSkipPrompt
import com.zykrave.yorune.ui.video.AutoSkipUndoState
import com.zykrave.yorune.ui.video.ChapterSkipDetector
import com.zykrave.yorune.ui.video.ChapterSkipSessionTracker
import com.zykrave.yorune.ui.video.ChapterSkipSettings
import com.zykrave.yorune.ui.video.SKIP_PILL_COMPACT_DELAY_MS
import com.zykrave.yorune.ui.video.SkipTriggerAction
import com.zykrave.yorune.ui.video.SkippableChapterType
import com.zykrave.yorune.ui.video.VideoChapterSkipOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VideoChapterSkipTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleVideo = VideoItemEntity(
        uri = "file:///storage/emulated/0/Anime/ep01.mkv",
        mediaStoreId = 101L,
        displayName = "ep01.mkv",
        title = "Episode 01",
        folderPath = "Anime",
        durationMs = 1_440_000L,
        width = 1920,
        height = 1080,
        sizeBytes = 600_000_000L,
        mimeType = "video/x-matroska",
        dateAddedSec = 1_700_000_000L,
        dateModifiedSec = 1_700_000_000L
    )

    private val animeChapters = listOf(
        VideoChapter(index = 0, title = "Avant", startMs = 0L, endMs = 60_000L),
        VideoChapter(index = 1, title = "Opening", startMs = 60_000L, endMs = 150_000L),
        VideoChapter(index = 2, title = "Part A", startMs = 150_000L, endMs = 750_000L),
        VideoChapter(index = 3, title = "Part B", startMs = 750_000L, endMs = 1_335_000L),
        VideoChapter(index = 4, title = "Ending", startMs = 1_335_000L, endMs = 1_425_000L),
        VideoChapter(index = 5, title = "Preview", startMs = 1_425_000L, endMs = 1_440_000L)
    )

    @Test
    fun detector_matchesAllRequiredOpeningEndingPreviewVariants_caseInsensitive() {
        val openingTitles = listOf(
            "Opening", "opening", "OP", "op", "OP1", "OP 2", "Intro", "INTRO",
            "Opening Song", "Opening Credits", "Opening Theme", "OP 1 Theme", "オープニング"
        )
        openingTitles.forEach { title ->
            assertEquals("Expected OPENING for '$title'", SkippableChapterType.OPENING, ChapterSkipDetector.classifyTitle(title))
        }

        val endingTitles = listOf(
            "Ending", "ending", "ED", "ed", "ED1", "ED 2", "Outro", "Credits",
            "Ending Song", "Ending Credits", "Ending Theme", "エンディング"
        )
        endingTitles.forEach { title ->
            assertEquals("Expected ENDING for '$title'", SkippableChapterType.ENDING, ChapterSkipDetector.classifyTitle(title))
        }

        val previewTitles = listOf(
            "Preview", "preview", "Next Episode Preview", "Next Time", "予告", "次回予告"
        )
        previewTitles.forEach { title ->
            assertEquals("Expected PREVIEW for '$title'", SkippableChapterType.PREVIEW, ChapterSkipDetector.classifyTitle(title))
        }
    }

    @Test
    fun detector_rejectsFalsePositivesAndNormalChapters() {
        val nonSkippable = listOf(
            "Operation",
            "Operation Midnight",
            "Edward",
            "Edward's Secret",
            "Opening Night Part 2 Recap",
            "Opening Night",
            "Ending of the World",
            "Intro to Alchemy",
            "Post-Credits",
            "Part A",
            "Part B",
            "Avant",
            "Prologue",
            "Epilogue",
            "Chapter 1",
            ""
        )
        nonSkippable.forEach { title ->
            assertNull("Expected null for '$title'", ChapterSkipDetector.classifyTitle(title))
        }
    }

    @Test
    fun detector_enforcesOpEdDurationSafetyBounds_20sTo4Min() {
        // 19s Opening -> ignored
        assertNull(
            ChapterSkipDetector.classifyChapter(VideoChapter(0, "Opening", 0L, 19_000L))
        )
        // 20s Opening -> valid
        assertEquals(
            SkippableChapterType.OPENING,
            ChapterSkipDetector.classifyChapter(VideoChapter(0, "Opening", 0L, 20_000L))
        )
        // 4 min (240s) Ending -> valid
        assertEquals(
            SkippableChapterType.ENDING,
            ChapterSkipDetector.classifyChapter(VideoChapter(3, "Ending", 1_000_000L, 1_240_000L))
        )
        // 4m01s (241s) Ending -> ignored
        assertNull(
            ChapterSkipDetector.classifyChapter(VideoChapter(3, "Ending", 1_000_000L, 1_241_000L))
        )
        // 15s Preview -> valid (previews are commonly < 20s)
        assertEquals(
            SkippableChapterType.PREVIEW,
            ChapterSkipDetector.classifyChapter(VideoChapter(5, "Preview", 1_425_000L, 1_440_000L))
        )
    }

    @Test
    fun resolveSkipPrompt_handlesNextEpisodeForTrailingEndingAndEndingPlusPreview() {
        val defaultSettings = ChapterSkipSettings()

        // Ending + Preview is last part of video, with next episode -> "Next Episode"
        val endingPromptWithNext = ChapterSkipDetector.resolveSkipPrompt(
            chapters = animeChapters,
            currentChapter = animeChapters[4],
            hasNextVideo = true,
            skipSettings = defaultSettings
        )
        assertNotNull(endingPromptWithNext)
        assertEquals("Next Episode", endingPromptWithNext!!.label)
        assertEquals(SkipTriggerAction.PLAY_NEXT_EPISODE, endingPromptWithNext.action)

        // Same Ending + Preview when NO next episode exists -> "Skip Ending"
        val endingPromptNoNext = ChapterSkipDetector.resolveSkipPrompt(
            chapters = animeChapters,
            currentChapter = animeChapters[4],
            hasNextVideo = false,
            skipSettings = defaultSettings
        )
        assertNotNull(endingPromptNoNext)
        assertEquals("Skip Ending", endingPromptNoNext!!.label)
        assertEquals(SkipTriggerAction.SEEK_TO_CHAPTER_END, endingPromptNoNext.action)

        // Ending followed by Epilogue -> NOT last part -> "Skip Ending" even if next episode exists
        val withEpilogue = listOf(
            VideoChapter(0, "Opening", 0L, 90_000L),
            VideoChapter(1, "Part A", 90_000L, 1_200_000L),
            VideoChapter(2, "Ending", 1_200_000L, 1_290_000L),
            VideoChapter(3, "Epilogue", 1_290_000L, 1_360_000L)
        )
        val endingBeforeEpilogue = ChapterSkipDetector.resolveSkipPrompt(
            chapters = withEpilogue,
            currentChapter = withEpilogue[2],
            hasNextVideo = true,
            skipSettings = defaultSettings
        )
        assertNotNull(endingBeforeEpilogue)
        assertEquals("Skip Ending", endingBeforeEpilogue!!.label)
        assertEquals(SkipTriggerAction.SEEK_TO_CHAPTER_END, endingBeforeEpilogue.action)

        // Operation chapter -> null
        val operationChapters = listOf(
            VideoChapter(0, "Operation", 0L, 90_000L),
            VideoChapter(1, "Part A", 90_000L, 600_000L)
        )
        assertNull(
            ChapterSkipDetector.resolveSkipPrompt(
                chapters = operationChapters,
                currentChapter = operationChapters[0],
                hasNextVideo = true,
                skipSettings = defaultSettings
            )
        )

        // Video without chapters -> null
        assertNull(
            ChapterSkipDetector.resolveSkipPrompt(
                chapters = emptyList(),
                currentChapter = null,
                hasNextVideo = true,
                skipSettings = defaultSettings
            )
        )

        // Setting OFF suppresses prompt completely
        val offSettings = ChapterSkipSettings(opening = ChapterSkipMode.OFF)
        assertNull(
            ChapterSkipDetector.resolveSkipPrompt(
                chapters = animeChapters,
                currentChapter = animeChapters[1],
                hasNextVideo = true,
                skipSettings = offSettings
            )
        )
    }

    @Test
    fun autoSkipTracker_naturalEntrySkips_andUndoPreventsReAutoSkipForVideo() {
        val tracker = ChapterSkipSessionTracker()
        val autoSettings = ChapterSkipSettings(
            opening = ChapterSkipMode.AUTO_SKIP,
            ending = ChapterSkipMode.AUTO_SKIP,
            preview = ChapterSkipMode.SHOW_BUTTON
        )

        tracker.onVideoStarted(sampleVideo.uri, startPositionMs = 0L)

        // Start in Avant -> no skip
        assertNull(
            tracker.evaluateAutoSkip(
                videoUri = sampleVideo.uri,
                positionMs = 1_000L,
                chapters = animeChapters,
                currentChapter = animeChapters[0],
                hasNextVideo = true,
                skipSettings = autoSettings,
                isPlaying = true,
                nowElapsedMs = 1_000L
            )
        )

        // Playback naturally crosses into Opening -> auto-skips!
        val decision = tracker.evaluateAutoSkip(
            videoUri = sampleVideo.uri,
            positionMs = 60_250L,
            chapters = animeChapters,
            currentChapter = animeChapters[1],
            hasNextVideo = true,
            skipSettings = autoSettings,
            isPlaying = true,
            nowElapsedMs = 60_250L
        )
        assertNotNull(decision)
        assertEquals(SkippableChapterType.OPENING, decision!!.type)
        assertEquals(SkipTriggerAction.SEEK_TO_CHAPTER_END, decision.action)

        // User taps Undo -> returns to Opening start; must NOT auto-skip Opening again for this video
        tracker.onUndoAutoSkip(sampleVideo.uri, chapterIndex = 1)
        assertTrue(tracker.isChapterUndoSuppressed(sampleVideo.uri, 1))

        assertNull(
            tracker.evaluateAutoSkip(
                videoUri = sampleVideo.uri,
                positionMs = 60_000L,
                chapters = animeChapters,
                currentChapter = animeChapters[1],
                hasNextVideo = true,
                skipSettings = autoSettings,
                isPlaying = true,
                nowElapsedMs = 62_000L
            )
        )

        // Even if playback goes back to Avant and re-enters Opening naturally, still suppressed for this video
        assertNull(
            tracker.evaluateAutoSkip(
                videoUri = sampleVideo.uri,
                positionMs = 58_000L,
                chapters = animeChapters,
                currentChapter = animeChapters[0],
                hasNextVideo = true,
                skipSettings = autoSettings,
                isPlaying = true,
                nowElapsedMs = 64_000L
            )
        )
        assertNull(
            tracker.evaluateAutoSkip(
                videoUri = sampleVideo.uri,
                positionMs = 60_200L,
                chapters = animeChapters,
                currentChapter = animeChapters[1],
                hasNextVideo = true,
                skipSettings = autoSettings,
                isPlaying = true,
                nowElapsedMs = 66_000L
            )
        )
    }

    @Test
    fun autoSkipTracker_neverAutoSkipsOnManualSeekOrResumeLessThan2sIntoChapter() {
        val autoSettings = ChapterSkipSettings(
            opening = ChapterSkipMode.AUTO_SKIP,
            ending = ChapterSkipMode.AUTO_SKIP
        )

        // Case 1: Manual seek into Opening -> never auto-skip
        val manualTracker = ChapterSkipSessionTracker()
        manualTracker.onVideoStarted(sampleVideo.uri, startPositionMs = 0L)
        manualTracker.evaluateAutoSkip(
            videoUri = sampleVideo.uri,
            positionMs = 5_000L,
            chapters = animeChapters,
            currentChapter = animeChapters[0],
            hasNextVideo = true,
            skipSettings = autoSettings,
            isPlaying = true,
            nowElapsedMs = 1_000L
        )
        manualTracker.onManualSeek(targetPositionMs = 61_000L, chapters = animeChapters)
        assertNull(
            manualTracker.evaluateAutoSkip(
                videoUri = sampleVideo.uri,
                positionMs = 61_000L,
                chapters = animeChapters,
                currentChapter = animeChapters[1],
                hasNextVideo = true,
                skipSettings = autoSettings,
                isPlaying = true,
                nowElapsedMs = 2_000L
            )
        )

        // Case 2: Video starts from resume position 1 second (< 2s) into Opening -> never auto-skip
        val resumeTracker = ChapterSkipSessionTracker()
        resumeTracker.onVideoStarted(sampleVideo.uri, startPositionMs = 61_000L)
        assertNull(
            resumeTracker.evaluateAutoSkip(
                videoUri = sampleVideo.uri,
                positionMs = 61_000L,
                chapters = animeChapters,
                currentChapter = animeChapters[1],
                hasNextVideo = true,
                skipSettings = autoSettings,
                isPlaying = true,
                nowElapsedMs = 500L
            )
        )
        // But prompt is still available so the Skip Opening button shows instead
        val fallbackPrompt = ChapterSkipDetector.resolveSkipPrompt(
            chapters = animeChapters,
            currentChapter = animeChapters[1],
            hasNextVideo = true,
            skipSettings = autoSettings
        )
        assertNotNull(fallbackPrompt)
        assertEquals("Skip Opening", fallbackPrompt!!.label)
    }

    @Test
    fun uiOverlay_showsSkipOpeningAndNextEpisode_persistsWhenControlsHidden_andHandlesUndo() {
        var currentPrompt by mutableStateOf<ActiveSkipPrompt?>(
            ChapterSkipDetector.resolveSkipPrompt(
                chapters = animeChapters,
                currentChapter = animeChapters[1],
                hasNextVideo = true,
                skipSettings = ChapterSkipSettings()
            )
        )
        var controlsVisible by mutableStateOf(false)
        var undoState by mutableStateOf<AutoSkipUndoState?>(null)
        var skippedPrompts = mutableListOf<ActiveSkipPrompt>()
        var undoClicks = 0

        composeRule.setContent {
            YoruneTheme {
                Box(modifier = Modifier.size(width = 411.dp, height = 891.dp)) {
                    VideoChapterSkipOverlay(
                        videoUri = sampleVideo.uri,
                        skipPrompt = currentPrompt,
                        controlsVisible = controlsVisible,
                        suppressPill = false,
                        undoState = undoState,
                        onSkipClick = { skippedPrompts.add(it) },
                        onUndoClick = { undoClicks++ }
                    )
                }
            }
        }

        // Visible even while controls are hidden
        composeRule.onNodeWithTag("video_skip_chapter_button").assertIsDisplayed()
        composeRule.onNodeWithText("Skip Opening", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("video_skip_chapter_button").performClick()
        assertEquals(1, skippedPrompts.size)
        assertEquals(150_000L, skippedPrompts.first().chapter.endMs)

        // Advance past 6 seconds while controls remain hidden -> pill stays visible (compact)
        composeRule.mainClock.advanceTimeBy(SKIP_PILL_COMPACT_DELAY_MS + 500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_skip_chapter_button").assertIsDisplayed()

        // Show controls -> pill remains visible and returns to full size
        controlsVisible = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_skip_chapter_button").assertIsDisplayed()

        // Switch to trailing Ending with next episode -> shows "Next Episode"
        currentPrompt = ChapterSkipDetector.resolveSkipPrompt(
            chapters = animeChapters,
            currentChapter = animeChapters[4],
            hasNextVideo = true,
            skipSettings = ChapterSkipSettings()
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Next Episode", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("video_skip_chapter_button").performClick()
        assertEquals(SkipTriggerAction.PLAY_NEXT_EPISODE, skippedPrompts.last().action)

        // Auto-skip Undo snackbar displays and invokes undo callback
        currentPrompt = null
        undoState = AutoSkipUndoState(
            id = 1L,
            sourceVideoUri = sampleVideo.uri,
            sourceVideo = sampleVideo,
            chapterIndex = 1,
            chapterStartMs = 60_000L,
            type = SkippableChapterType.OPENING,
            message = "Skipped opening"
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_skip_undo_snackbar").assertIsDisplayed()
        composeRule.onNodeWithText("Skipped opening", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("video_skip_undo_button").performClick()
        assertEquals(1, undoClicks)
    }

    @Test
    fun uiOverlay_rendersNothingWhenNoMatchingChapterOrSuppressed() {
        composeRule.setContent {
            YoruneTheme {
                Box(modifier = Modifier.size(width = 411.dp, height = 891.dp)) {
                    VideoChapterSkipOverlay(
                        videoUri = sampleVideo.uri,
                        skipPrompt = null,
                        controlsVisible = true,
                        suppressPill = false,
                        undoState = null,
                        onSkipClick = {},
                        onUndoClick = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("video_skip_chapter_button").assertDoesNotExist()
        composeRule.onNodeWithTag("video_skip_undo_snackbar").assertDoesNotExist()
    }

    @Test
    fun settingsDefaults_andSearchIndex_includeSkipOpeningEndingPreview() {
        val defaults = YoruneSettings()
        assertEquals(ChapterSkipMode.SHOW_BUTTON, defaults.videoSkipOpening)
        assertEquals(ChapterSkipMode.SHOW_BUTTON, defaults.videoSkipEnding)
        assertEquals(ChapterSkipMode.SHOW_BUTTON, defaults.videoSkipPreview)

        val results = searchSettingsEntries("skip opening")
        assertFalse(results.isEmpty())
        assertTrue(results.any { it.id == "video_chapter_skip" })
    }
}
