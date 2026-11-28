package com.zykrave.yorune.ui.video

import com.zykrave.yorune.data.local.ChapterSkipMode
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.data.local.YoruneSettings
import com.zykrave.yorune.data.media.ChapterNavigation
import com.zykrave.yorune.data.media.VideoChapter
import java.util.Locale

enum class SkippableChapterType(
    val skipButtonLabel: String,
    val skippedSnackbarText: String
) {
    OPENING("Skip Opening", "Skipped opening"),
    ENDING("Skip Ending", "Skipped ending"),
    PREVIEW("Skip Preview", "Skipped preview")
}

enum class SkipTriggerAction {
    SEEK_TO_CHAPTER_END,
    PLAY_NEXT_EPISODE
}

data class ActiveSkipPrompt(
    val chapter: VideoChapter,
    val type: SkippableChapterType,
    val label: String,
    val action: SkipTriggerAction
)

data class ChapterSkipSettings(
    val opening: ChapterSkipMode = ChapterSkipMode.SHOW_BUTTON,
    val ending: ChapterSkipMode = ChapterSkipMode.SHOW_BUTTON,
    val preview: ChapterSkipMode = ChapterSkipMode.SHOW_BUTTON
) {
    fun modeFor(type: SkippableChapterType): ChapterSkipMode = when (type) {
        SkippableChapterType.OPENING -> opening
        SkippableChapterType.ENDING -> ending
        SkippableChapterType.PREVIEW -> preview
    }

    companion object {
        fun from(settings: YoruneSettings): ChapterSkipSettings = ChapterSkipSettings(
            opening = settings.videoSkipOpening,
            ending = settings.videoSkipEnding,
            preview = settings.videoSkipPreview
        )
    }
}

data class AutoSkipUndoState(
    val id: Long,
    val sourceVideoUri: String,
    val sourceVideo: VideoItemEntity?,
    val chapterIndex: Int,
    val chapterStartMs: Long,
    val type: SkippableChapterType,
    val message: String,
    val switchedToNextEpisode: Boolean = false
)

/**
 * Strict case-insensitive, whole-word detector for skippable Opening, Ending, and Preview chapters.
 *
 * Rules:
 * - Keyword must be the main word (only numbers, "Song", "Credits", "Theme" modifiers allowed).
 * - Prevents false positives on names like "Operation", "Edward", "Opening Night Part 2 Recap",
 *   "Part A", "Part B", "Avant", "Prologue", "Epilogue".
 * - Safety duration guard: OPENING and ENDING must be between 20 seconds and 4 minutes long.
 */
object ChapterSkipDetector {
    const val MIN_OP_ED_DURATION_MS = 20_000L
    const val MAX_OP_ED_DURATION_MS = 240_000L

    private val SEPARATOR_REGEX = Regex("[:\\-_/()\\[\\]·•]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    private val OPENING_REGEX = Regex(
        "^(?:(?:opening|intro)(?:\\s+(?:song|credits|theme|\\d+))*|op(?:\\s*\\d+)?(?:\\s+(?:song|credits|theme|\\d+))*|オープニング(?:\\s*\\d+)?(?:\\s*(?:テーマ|曲|ソング|クレジット|\\d+))*)$"
    )
    private val ENDING_REGEX = Regex(
        "^(?:(?:ending|outro)(?:\\s+(?:song|credits|theme|\\d+))*|ed(?:\\s*\\d+)?(?:\\s+(?:song|credits|theme|\\d+))*|(?:end\\s+)?credits(?:\\s+(?:song|theme|\\d+))*|エンディング(?:\\s*\\d+)?(?:\\s*(?:テーマ|曲|ソング|クレジット|\\d+))*)$"
    )
    private val PREVIEW_REGEX = Regex(
        "^(?:(?:preview|next\\s+episode\\s+preview|next\\s+time)(?:\\s+(?:song|credits|theme|\\d+))*|(?:次回\\s*)?予告(?:\\s*\\d+)?)$"
    )

    fun classifyTitle(title: String): SkippableChapterType? {
        val normalized = title
            .replace('\u0000', ' ')
            .replace(SEPARATOR_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
            .lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return null

        return when {
            OPENING_REGEX.matches(normalized) -> SkippableChapterType.OPENING
            ENDING_REGEX.matches(normalized) -> SkippableChapterType.ENDING
            PREVIEW_REGEX.matches(normalized) -> SkippableChapterType.PREVIEW
            else -> null
        }
    }

    fun classifyChapter(chapter: VideoChapter): SkippableChapterType? {
        val type = classifyTitle(chapter.title) ?: return null
        val durationMs = chapter.endMs - chapter.startMs
        return when (type) {
            SkippableChapterType.OPENING,
            SkippableChapterType.ENDING -> {
                if (durationMs in MIN_OP_ED_DURATION_MS..MAX_OP_ED_DURATION_MS) type else null
            }
            SkippableChapterType.PREVIEW -> {
                if (durationMs > 0L) type else null
            }
        }
    }

    /**
     * Returns true when [chapter] is a valid ENDING chapter and constitutes the final part
     * of the video (either the last chapter, or followed only by PREVIEW chapter(s)).
     */
    fun isEndingLastPartOfVideo(
        chapters: List<VideoChapter>,
        chapter: VideoChapter
    ): Boolean {
        if (chapters.size < 2) return false
        if (classifyChapter(chapter) != SkippableChapterType.ENDING) return false
        val idx = chapters.indexOfFirst { it.index == chapter.index }
        if (idx < 0) return false
        if (idx == chapters.lastIndex) return true
        val trailing = chapters.subList(idx + 1, chapters.size)
        return trailing.all { classifyChapter(it) == SkippableChapterType.PREVIEW }
    }

    /**
     * Resolves the skip prompt to display (or auto-skip) for [currentChapter], or null when
     * the chapter is not skippable, the video has fewer than 2 chapters, or the category is Off.
     */
    fun resolveSkipPrompt(
        chapters: List<VideoChapter>,
        currentChapter: VideoChapter?,
        hasNextVideo: Boolean,
        skipSettings: ChapterSkipSettings
    ): ActiveSkipPrompt? {
        if (chapters.size < 2 || currentChapter == null) return null
        val type = classifyChapter(currentChapter) ?: return null
        if (skipSettings.modeFor(type) == ChapterSkipMode.OFF) return null

        val useNextEpisode = type == SkippableChapterType.ENDING &&
            hasNextVideo &&
            isEndingLastPartOfVideo(chapters, currentChapter)

        return if (useNextEpisode) {
            ActiveSkipPrompt(
                chapter = currentChapter,
                type = type,
                label = "Next Episode",
                action = SkipTriggerAction.PLAY_NEXT_EPISODE
            )
        } else {
            ActiveSkipPrompt(
                chapter = currentChapter,
                type = type,
                label = type.skipButtonLabel,
                action = SkipTriggerAction.SEEK_TO_CHAPTER_END
            )
        }
    }
}

/**
 * Pure session state machine governing auto-skip eligibility per video:
 * - Auto-skips ONLY when playback naturally enters a skippable chapter whose mode is AUTO_SKIP.
 * - Never auto-skips when the user manually seeks or scrubs into the chapter (shows button instead).
 * - Never auto-skips when the video starts inside a chapter via a resume position (including < 2s into it).
 * - Never auto-skips a chapter again for the same video after the user taps Undo.
 * - Guards briefly against ExoPlayer reporting a stale pre-seek position right after a skip.
 */
class ChapterSkipSessionTracker {
    private var activeVideoUri: String? = null
    private var initialStartPositionMs: Long = 0L
    private var initializedWithChapters: Boolean = false
    private var lastObservedChapterIndex: Int? = null
    private var manualOrResumeChapterIndex: Int? = null
    private var isUserScrubbing: Boolean = false
    private var skipGuardChapterIndex: Int? = null
    private var skipGuardExpiresAtMs: Long = 0L

    private val undoSuppressedByVideo: MutableMap<String, MutableSet<Int>> = mutableMapOf()

    fun onVideoStarted(videoUri: String, startPositionMs: Long) {
        if (activeVideoUri == videoUri && initializedWithChapters) return
        activeVideoUri = videoUri
        initialStartPositionMs = startPositionMs.coerceAtLeast(0L)
        initializedWithChapters = false
        lastObservedChapterIndex = null
        manualOrResumeChapterIndex = null
        isUserScrubbing = false
        skipGuardChapterIndex = null
        skipGuardExpiresAtMs = 0L
    }

    fun onScrubbingChanged(scrubbing: Boolean) {
        isUserScrubbing = scrubbing
    }

    fun onManualSeek(targetPositionMs: Long, chapters: List<VideoChapter>) {
        val targetChapter = ChapterNavigation.findChapterAtPosition(chapters, targetPositionMs)
        manualOrResumeChapterIndex = targetChapter?.index
        lastObservedChapterIndex = targetChapter?.index
        if (chapters.size >= 2) {
            initializedWithChapters = true
        }
        skipGuardChapterIndex = null
        skipGuardExpiresAtMs = 0L
    }

    fun onUndoAutoSkip(videoUri: String, chapterIndex: Int) {
        undoSuppressedByVideo.getOrPut(videoUri) { mutableSetOf() }.add(chapterIndex)
        if (activeVideoUri == videoUri) {
            manualOrResumeChapterIndex = chapterIndex
            lastObservedChapterIndex = chapterIndex
            initializedWithChapters = true
            skipGuardChapterIndex = null
            skipGuardExpiresAtMs = 0L
        }
    }

    fun onSkipExecuted(skippedChapterIndex: Int, nowElapsedMs: Long) {
        skipGuardChapterIndex = skippedChapterIndex
        skipGuardExpiresAtMs = nowElapsedMs + SKIP_GUARD_WINDOW_MS
        lastObservedChapterIndex = skippedChapterIndex
    }

    fun isChapterUndoSuppressed(videoUri: String, chapterIndex: Int): Boolean {
        return undoSuppressedByVideo[videoUri]?.contains(chapterIndex) == true
    }

    fun clearSession() {
        activeVideoUri = null
        initialStartPositionMs = 0L
        initializedWithChapters = false
        lastObservedChapterIndex = null
        manualOrResumeChapterIndex = null
        isUserScrubbing = false
        skipGuardChapterIndex = null
        skipGuardExpiresAtMs = 0L
        undoSuppressedByVideo.clear()
    }

    /**
     * Evaluates whether playback should auto-skip on the current observation.
     * Returns the [ActiveSkipPrompt] to execute automatically, or null if no auto-skip should occur.
     */
    fun evaluateAutoSkip(
        videoUri: String,
        positionMs: Long,
        chapters: List<VideoChapter>,
        currentChapter: VideoChapter?,
        hasNextVideo: Boolean,
        skipSettings: ChapterSkipSettings,
        isPlaying: Boolean,
        nowElapsedMs: Long
    ): ActiveSkipPrompt? {
        if (activeVideoUri != videoUri) {
            onVideoStarted(videoUri, positionMs)
        }
        if (chapters.size < 2) return null

        val currentIdx = currentChapter?.index

        // Ignore brief stale position ticks right after executing a skip
        if (skipGuardChapterIndex != null) {
            if (nowElapsedMs < skipGuardExpiresAtMs && currentIdx == skipGuardChapterIndex) {
                return null
            }
            if (currentIdx != skipGuardChapterIndex || nowElapsedMs >= skipGuardExpiresAtMs) {
                skipGuardChapterIndex = null
                skipGuardExpiresAtMs = 0L
            }
        }

        if (isUserScrubbing) {
            manualOrResumeChapterIndex = currentIdx
            lastObservedChapterIndex = currentIdx
            initializedWithChapters = true
            return null
        }

        if (!isPlaying) {
            return null
        }

        if (!initializedWithChapters) {
            initializedWithChapters = true
            lastObservedChapterIndex = currentIdx

            if (currentChapter == null) return null

            // Video resumed from a saved position inside this chapter (including < 2s into it):
            // never auto-skip on resume; show the Skip button instead.
            if (initialStartPositionMs > 0L) {
                val resumeChapter = ChapterNavigation.findChapterAtPosition(chapters, initialStartPositionMs)
                if (resumeChapter?.index == currentChapter.index) {
                    manualOrResumeChapterIndex = currentChapter.index
                    return null
                }
            }

            // Fresh playback starting at 0ms directly inside a chapter at start 0ms
            // (e.g. anime episode whose Opening begins at 00:00).
            if (isChapterUndoSuppressed(videoUri, currentChapter.index)) return null
            val intoChapterMs = (positionMs - currentChapter.startMs).coerceAtLeast(0L)
            if (intoChapterMs >= INITIAL_FRESH_START_AUTO_SKIP_WINDOW_MS) {
                manualOrResumeChapterIndex = currentChapter.index
                return null
            }

            val prompt = ChapterSkipDetector.resolveSkipPrompt(
                chapters = chapters,
                currentChapter = currentChapter,
                hasNextVideo = hasNextVideo,
                skipSettings = skipSettings
            ) ?: return null

            if (skipSettings.modeFor(prompt.type) == ChapterSkipMode.AUTO_SKIP) {
                onSkipExecuted(currentChapter.index, nowElapsedMs)
                return prompt
            }
            return null
        }

        // Subsequent observations: only trigger when playback transitions into a NEW chapter
        if (currentIdx == lastObservedChapterIndex) {
            return null
        }

        lastObservedChapterIndex = currentIdx
        if (manualOrResumeChapterIndex != null && manualOrResumeChapterIndex != currentIdx) {
            manualOrResumeChapterIndex = null
        }

        if (!isPlaying || currentChapter == null) return null
        if (manualOrResumeChapterIndex == currentIdx) return null
        if (isChapterUndoSuppressed(videoUri, currentChapter.index)) return null

        val prompt = ChapterSkipDetector.resolveSkipPrompt(
            chapters = chapters,
            currentChapter = currentChapter,
            hasNextVideo = hasNextVideo,
            skipSettings = skipSettings
        ) ?: return null

        return if (skipSettings.modeFor(prompt.type) == ChapterSkipMode.AUTO_SKIP) {
            onSkipExecuted(currentChapter.index, nowElapsedMs)
            prompt
        } else {
            null
        }
    }

    companion object {
        const val INITIAL_FRESH_START_AUTO_SKIP_WINDOW_MS = 3_000L
        private const val SKIP_GUARD_WINDOW_MS = 1_200L
    }
}
