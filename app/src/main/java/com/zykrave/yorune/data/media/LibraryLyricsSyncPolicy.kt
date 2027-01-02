package com.zykrave.yorune.data.media

import com.zykrave.yorune.data.local.LyricsEntity

/**
 * Pure policy rules for background library lyrics downloading.
 * Kept free of Android framework dependencies for fast JVM unit testing.
 */
object LibraryLyricsSyncPolicy {
    const val NOT_FOUND_TTL_MS = 30L * 24L * 60L * 60L * 1000L // 30 days
    const val REQUEST_DELAY_MS = 1_500L
    const val INITIAL_RETRY_DELAY_MS = 30_000L // 30 seconds
    const val MAX_RETRY_DELAY_MS = 6L * 60L * 60L * 1000L // 6 hours

    data class NotFoundRecord(
        val checkedAtMs: Long,
        val appVersionCode: Long
    )

    enum class LibraryLyricsStatus {
        IDLE,
        RUNNING,
        PAUSED_WAITING,
        COMPLETED
    }

    data class LibraryLyricsProgress(
        val done: Int = 0,
        val found: Int = 0,
        val total: Int = 0,
        val status: LibraryLyricsStatus = LibraryLyricsStatus.IDLE
    )

    /**
     * Skip any song that already has non-blank lyrics in the database from any source
     * (editor, imported, lrc_folder, embedded, lrclib_manual, or lrclib).
     */
    fun shouldSkipExistingDbLyrics(existing: LyricsEntity?): Boolean {
        return existing != null && existing.rawLrc.isNotBlank()
    }

    /**
     * Remember "not found" results across launches for the background library download.
     * Retry only after an app update ([currentAppVersionCode] changed) or 30 days elapsed.
     */
    fun shouldSkipNotFound(
        record: NotFoundRecord?,
        nowMs: Long,
        currentAppVersionCode: Long
    ): Boolean {
        if (record == null) return false
        if (record.appVersionCode != currentAppVersionCode) return false
        val elapsed = nowMs - record.checkedAtMs
        return elapsed < NOT_FOUND_TTL_MS
    }

    /**
     * True when the LRCLIB error should pause the background download and retry later.
     */
    fun isRetryableError(kind: LrclibErrorKind): Boolean {
        return kind == LrclibErrorKind.RATE_LIMIT ||
            kind == LrclibErrorKind.NETWORK ||
            kind == LrclibErrorKind.TIMEOUT ||
            kind == LrclibErrorKind.SERVER
    }

    /**
     * Exponential backoff delay capped at [MAX_RETRY_DELAY_MS]:
     * 1 -> 30s, 2 -> 60s, 3 -> 2m, 4 -> 4m, ...
     */
    fun computeRetryDelayMs(consecutiveFailures: Int): Long {
        if (consecutiveFailures <= 1) return INITIAL_RETRY_DELAY_MS
        val shift = (consecutiveFailures - 1).coerceAtMost(12)
        val candidate = INITIAL_RETRY_DELAY_MS * (1L shl shift)
        return candidate.coerceAtMost(MAX_RETRY_DELAY_MS)
    }
}
