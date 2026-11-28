package com.zykrave.yorune.data.media

/**
 * Represents a single cleaned, playback-ready chapter embedded inside a video file.
 */
data class VideoChapter(
    val index: Int,
    val title: String,
    val startMs: Long,
    val endMs: Long
)

/**
 * Internal pre-cleanup chapter emitted by format-specific parsers (MKV/EBML, MP4 Nero/QuickTime).
 */
internal data class RawChapter(
    val startMs: Long,
    val endMs: Long?,
    val title: String
)

/**
 * Cleans, sorts, deduplicates, bounds, and titles raw parsed chapters.
 *
 * Rules:
 * - Sort by startMs.
 * - Remove duplicates sharing the same startMs (preferring a non-blank title when colliding).
 * - Drop chapters that start after (or at) the video duration once duration is known.
 * - endMs = next chapter's start; last chapter ends at videoDurationMs once known.
 * - Blank titles become "Chapter N" (1-based).
 * - Only treat a video as having chapters when there are 2 or more.
 */
internal object ChapterSanitizer {

    fun finalizeChapters(
        rawChapters: List<RawChapter>,
        videoDurationMs: Long = 0L
    ): List<VideoChapter> {
        if (rawChapters.isEmpty()) return emptyList()

        val sorted = rawChapters
            .asSequence()
            .filter { it.startMs >= 0L }
            .filter { videoDurationMs <= 0L || it.startMs < videoDurationMs }
            .sortedBy { it.startMs }
            .toList()

        if (sorted.isEmpty()) return emptyList()

        val deduped = ArrayList<RawChapter>(sorted.size)
        for (item in sorted) {
            val prev = deduped.lastOrNull()
            if (prev != null && prev.startMs == item.startMs) {
                if (prev.title.isBlank() && item.title.isNotBlank()) {
                    deduped[deduped.lastIndex] = prev.copy(title = item.title)
                }
            } else {
                deduped.add(item)
            }
        }

        if (deduped.size < 2) return emptyList()

        return deduped.mapIndexed { idx, raw ->
            val nextStartMs = if (idx < deduped.lastIndex) {
                deduped[idx + 1].startMs
            } else if (videoDurationMs > 0L) {
                videoDurationMs.coerceAtLeast(raw.startMs)
            } else {
                raw.endMs?.takeIf { it >= raw.startMs } ?: raw.startMs
            }

            val cleanTitle = raw.title
                .replace('\u0000', ' ')
                .trim()
                .ifBlank { "Chapter ${idx + 1}" }

            VideoChapter(
                index = idx,
                title = cleanTitle,
                startMs = raw.startMs,
                endMs = nextStartMs.coerceAtLeast(raw.startMs)
            )
        }
    }
}

/**
 * Pure chapter lookup and navigation helpers shared by the ViewModel and unit tests.
 */
object ChapterNavigation {
    const val PREVIOUS_CHAPTER_RESTART_THRESHOLD_MS = 3_000L

    /**
     * Returns the active chapter at [positionMs], or null if there are no chapters
     * or playback is before the first chapter's start time.
     */
    fun findChapterAtPosition(
        chapters: List<VideoChapter>,
        positionMs: Long
    ): VideoChapter? {
        if (chapters.isEmpty()) return null
        val safePos = positionMs.coerceAtLeast(0L)
        if (safePos < chapters.first().startMs) return null

        var low = 0
        var high = chapters.lastIndex
        var result = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (chapters[mid].startMs <= safePos) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return chapters[result]
    }

    /**
     * Returns the index of the next chapter after [positionMs], or null if already in the last chapter.
     */
    fun resolveNextChapterIndex(
        chapters: List<VideoChapter>,
        positionMs: Long
    ): Int? {
        if (chapters.isEmpty()) return null
        val safePos = positionMs.coerceAtLeast(0L)
        return chapters.firstOrNull { it.startMs > safePos }?.index
    }

    /**
     * Resolves the target chapter index for "previous chapter":
     * - If more than 3 seconds into the current chapter, returns the current chapter's index
     *   (jumps to start of current chapter).
     * - Otherwise returns the previous chapter's index (or 0 if already in the first chapter).
     * - Returns null if there are no chapters or playback is before the first chapter.
     */
    fun resolvePreviousChapterIndex(
        chapters: List<VideoChapter>,
        positionMs: Long
    ): Int? {
        if (chapters.isEmpty()) return null
        val safePos = positionMs.coerceAtLeast(0L)
        val current = findChapterAtPosition(chapters, safePos) ?: return null
        val intoChapterMs = safePos - current.startMs
        return when {
            intoChapterMs > PREVIOUS_CHAPTER_RESTART_THRESHOLD_MS -> current.index
            current.index > 0 -> current.index - 1
            else -> 0
        }
    }
}
