package com.zykrave.yorune

import com.zykrave.yorune.data.local.LyricsEntity
import com.zykrave.yorune.data.media.LibraryLyricsSyncPolicy
import com.zykrave.yorune.data.media.LibraryLyricsSyncPolicy.NotFoundRecord
import com.zykrave.yorune.data.media.LrclibErrorKind
import com.zykrave.yorune.data.media.LyricsSourcePriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryLyricsSyncPolicyTest {

    @Test
    fun shouldSkipExistingDbLyrics_skipsAnyNonBlankSource() {
        val sources = listOf(
            LyricsSourcePriority.SOURCE_LRCLIB,
            LyricsSourcePriority.SOURCE_LRCLIB_MANUAL,
            LyricsSourcePriority.SOURCE_EMBEDDED,
            LyricsSourcePriority.SOURCE_LRC_FOLDER,
            LyricsSourcePriority.SOURCE_IMPORTED,
            LyricsSourcePriority.SOURCE_EDITOR
        )
        for (source in sources) {
            val entity = LyricsEntity(
                trackUri = "content://media/external/audio/media/1",
                rawLrc = "Some lyric line",
                isSynced = false,
                offsetMs = 0L,
                source = source
            )
            assertTrue("Expected skip for source=$source", LibraryLyricsSyncPolicy.shouldSkipExistingDbLyrics(entity))
        }
    }

    @Test
    fun shouldSkipExistingDbLyrics_doesNotSkipNullOrBlank() {
        assertFalse(LibraryLyricsSyncPolicy.shouldSkipExistingDbLyrics(null))
        val blank = LyricsEntity(
            trackUri = "content://media/external/audio/media/2",
            rawLrc = "   \n  ",
            isSynced = false,
            offsetMs = 0L,
            source = LyricsSourcePriority.SOURCE_EDITOR
        )
        assertFalse(LibraryLyricsSyncPolicy.shouldSkipExistingDbLyrics(blank))
    }

    @Test
    fun shouldSkipNotFound_skipsWithin30DaysOnSameAppVersion() {
        val baseTime = 1_700_000_000_000L
        val record = NotFoundRecord(checkedAtMs = baseTime, appVersionCode = 10L)

        // Same version, 1 day later -> skip
        val oneDayLater = baseTime + (1L * 24L * 60L * 60L * 1000L)
        assertTrue(LibraryLyricsSyncPolicy.shouldSkipNotFound(record, oneDayLater, currentAppVersionCode = 10L))

        // Same version, 29 days later -> skip
        val twentyNineDaysLater = baseTime + (29L * 24L * 60L * 60L * 1000L)
        assertTrue(LibraryLyricsSyncPolicy.shouldSkipNotFound(record, twentyNineDaysLater, currentAppVersionCode = 10L))
    }

    @Test
    fun shouldSkipNotFound_retriesAfter30DaysOrAppUpdateOrMissingRecord() {
        val baseTime = 1_700_000_000_000L
        val record = NotFoundRecord(checkedAtMs = baseTime, appVersionCode = 10L)

        // Missing record -> retry (do not skip)
        assertFalse(LibraryLyricsSyncPolicy.shouldSkipNotFound(null, baseTime, currentAppVersionCode = 10L))

        // App version updated -> retry immediately
        val oneHourLater = baseTime + 3_600_000L
        assertFalse(LibraryLyricsSyncPolicy.shouldSkipNotFound(record, oneHourLater, currentAppVersionCode = 11L))

        // 30 days elapsed -> retry
        val thirtyDaysLater = baseTime + LibraryLyricsSyncPolicy.NOT_FOUND_TTL_MS
        assertFalse(LibraryLyricsSyncPolicy.shouldSkipNotFound(record, thirtyDaysLater, currentAppVersionCode = 10L))
    }

    @Test
    fun retryDelay_increasesExponentiallyAndCapsAtMax() {
        assertEquals(30_000L, LibraryLyricsSyncPolicy.computeRetryDelayMs(0))
        assertEquals(30_000L, LibraryLyricsSyncPolicy.computeRetryDelayMs(1))
        assertEquals(60_000L, LibraryLyricsSyncPolicy.computeRetryDelayMs(2))
        assertEquals(120_000L, LibraryLyricsSyncPolicy.computeRetryDelayMs(3))
        assertEquals(240_000L, LibraryLyricsSyncPolicy.computeRetryDelayMs(4))
        assertEquals(
            LibraryLyricsSyncPolicy.MAX_RETRY_DELAY_MS,
            LibraryLyricsSyncPolicy.computeRetryDelayMs(20)
        )
    }

    @Test
    fun isRetryableError_matchesRateLimitNetworkTimeoutAndServer() {
        assertTrue(LibraryLyricsSyncPolicy.isRetryableError(LrclibErrorKind.RATE_LIMIT))
        assertTrue(LibraryLyricsSyncPolicy.isRetryableError(LrclibErrorKind.NETWORK))
        assertTrue(LibraryLyricsSyncPolicy.isRetryableError(LrclibErrorKind.TIMEOUT))
        assertTrue(LibraryLyricsSyncPolicy.isRetryableError(LrclibErrorKind.SERVER))
        assertFalse(LibraryLyricsSyncPolicy.isRetryableError(LrclibErrorKind.UNKNOWN))
    }
}
