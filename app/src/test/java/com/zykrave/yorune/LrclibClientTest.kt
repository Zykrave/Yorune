package com.zykrave.yorune

import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.data.local.YoruneSettings
import com.zykrave.yorune.data.media.LrclibApi
import com.zykrave.yorune.data.media.LrclibClient
import com.zykrave.yorune.data.media.LrclibErrorKind
import com.zykrave.yorune.data.media.LrclibManualSearchResult
import com.zykrave.yorune.data.media.LrclibRecordDto
import com.zykrave.yorune.data.media.LrclibResult
import com.zykrave.yorune.data.media.LyricsParser
import com.zykrave.yorune.data.media.LyricsSourcePriority
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException

class LrclibClientTest {

    // --- Title Cleaning ---

    @Test
    fun cleanSearchTitle_stripsTrackNumbersExtensionsAndNoiseTags() {
        assertEquals("Midnight Rain", LrclibClient.cleanSearchTitle("01 - Midnight Rain.mp3"))
        assertEquals("Midnight Rain", LrclibClient.cleanSearchTitle("02. Midnight Rain [FLAC]"))
        assertEquals("Midnight Rain", LrclibClient.cleanSearchTitle("1-03 - Midnight Rain (Official Audio)"))
        assertEquals("Midnight Rain", LrclibClient.cleanSearchTitle("04) Midnight Rain [Official Music Video]"))
        assertEquals("Midnight Rain", LrclibClient.cleanSearchTitle("Midnight Rain (Official Video) [320kbps].flac"))
        assertEquals("Midnight Rain", LrclibClient.cleanSearchTitle("01_Midnight_Rain.m4a"))
        assertEquals("Midnight Rain", LrclibClient.cleanSearchTitle("Midnight Rain - Official Audio"))
        assertEquals("Midnight Rain", LrclibClient.cleanSearchTitle("Midnight Rain (Lyrics) [HD]"))
    }

    @Test
    fun cleanSearchTitle_preservesVersionIdentifyingWordsAndNumericTitles() {
        assertEquals("Creep (Acoustic)", LrclibClient.cleanSearchTitle("01 - Creep (Acoustic) [FLAC].flac"))
        assertEquals("Blinding Lights (Live)", LrclibClient.cleanSearchTitle("Blinding Lights (Live) (Official Video)"))
        assertEquals("Stay (Remix)", LrclibClient.cleanSearchTitle("03. Stay (Remix) [320kbps]"))
        assertEquals("Hotel California (Remastered 2013)", LrclibClient.cleanSearchTitle("Hotel California (Remastered 2013)"))
        assertEquals("Time (Instrumental)", LrclibClient.cleanSearchTitle("Time (Instrumental)"))
        assertEquals("7 Rings", LrclibClient.cleanSearchTitle("7 Rings.mp3"))
        assertEquals("1999", LrclibClient.cleanSearchTitle("1999 (Official Audio)"))
        assertEquals("24K Magic", LrclibClient.cleanSearchTitle("24K Magic [Hi-Res]"))
        assertEquals("", LrclibClient.cleanSearchTitle("Unknown Audio"))
    }

    @Test
    fun buildUserAgent_containsAppNameVersionAndRepoUrl() {
        val ua = LrclibClient.buildUserAgent(versionName = "1.4.7", owner = "Zykrave", repo = "Yorune")
        assertTrue(ua.contains("Yorune"))
        assertTrue(ua.contains("1.4.7"))
        assertTrue(ua.contains("https://github.com/Zykrave/Yorune"))
    }

    // --- Result Matching ---

    @Test
    fun selectBestMatch_prefersSyncedOverPlainOverInstrumental() {
        val plain = LrclibRecordDto(
            id = 1L,
            trackName = "Song",
            artistName = "Artist",
            albumName = "Album",
            duration = 200.0,
            plainLyrics = "Plain line"
        )
        val synced = LrclibRecordDto(
            id = 2L,
            trackName = "Song",
            artistName = "Artist",
            albumName = "Album",
            duration = 201.0,
            syncedLyrics = "[00:01.00]Synced line",
            plainLyrics = "Plain line"
        )
        val instrumental = LrclibRecordDto(
            id = 3L,
            trackName = "Song",
            artistName = "Artist",
            albumName = "Album",
            duration = 200.0,
            instrumental = true
        )

        val result = LrclibClient.selectBestMatch(
            candidates = listOf(instrumental, plain, synced),
            queryTitle = "Song",
            knownArtist = "Artist",
            durationMs = 200_000L,
            knownAlbum = "Album"
        )
        assertTrue(result is LrclibResult.Found)
        val found = result as LrclibResult.Found
        assertEquals(2L, found.recordId)
        assertTrue(found.isSynced)
        assertEquals("[00:01.00]Synced line", found.rawLyrics)

        val plainOnly = LrclibClient.selectBestMatch(
            candidates = listOf(instrumental, plain),
            queryTitle = "Song",
            knownArtist = "Artist",
            durationMs = 200_000L
        )
        assertTrue(plainOnly is LrclibResult.Found)
        assertFalse((plainOnly as LrclibResult.Found).isSynced)

        val instrOnly = LrclibClient.selectBestMatch(
            candidates = listOf(instrumental),
            queryTitle = "Song",
            knownArtist = "Artist",
            durationMs = 200_000L
        )
        assertTrue(instrOnly is LrclibResult.Instrumental)
        assertEquals(3L, (instrOnly as LrclibResult.Instrumental).recordId)
    }

    @Test
    fun selectBestMatch_enforcesTitleDurationAndArtistStrictness() {
        val base = LrclibRecordDto(
            id = 10L,
            trackName = "Song",
            artistName = "Artist A",
            duration = 180.0,
            syncedLyrics = "[00:00.00]Hi"
        )

        // Within ±2.0s succeeds
        val within = LrclibClient.selectBestMatch(listOf(base), "Song", "Artist A", 182_000L)
        assertTrue(within is LrclibResult.Found)

        // Outside ±2.0s but within ±5.0s: accepted as synced when artist is known, rejected when artist is unknown
        val outsideKnown = LrclibClient.selectBestMatch(listOf(base), "Song", "Artist A", 182_500L)
        assertTrue(outsideKnown is LrclibResult.Found && outsideKnown.isSynced)
        val outsideUnknown = LrclibClient.selectBestMatch(listOf(base), "Song", null, 182_500L)
        assertEquals(LrclibResult.NotFound, outsideUnknown)

        // Missing track duration rejected
        val noDuration = LrclibClient.selectBestMatch(listOf(base), "Song", "Artist A", 0L)
        assertEquals(LrclibResult.NotFound, noDuration)

        // Missing candidate duration rejected
        val noCandDuration = LrclibClient.selectBestMatch(
            listOf(base.copy(duration = null)),
            "Song",
            "Artist A",
            180_000L
        )
        assertEquals(LrclibResult.NotFound, noCandDuration)

        // Wrong artist rejected when artist is known
        val wrongArtist = LrclibClient.selectBestMatch(listOf(base), "Song", "Artist B", 180_000L)
        assertEquals(LrclibResult.NotFound, wrongArtist)

        // Unknown artist (null) allows match on title + duration
        val unknownArtist = LrclibClient.selectBestMatch(listOf(base), "Song", null, 180_000L)
        assertTrue(unknownArtist is LrclibResult.Found)

        // Version mismatch (Live vs studio) rejected
        val live = base.copy(trackName = "Song (Live)")
        assertEquals(
            LrclibResult.NotFound,
            LrclibClient.selectBestMatch(listOf(live), "Song", "Artist A", 180_000L)
        )
        assertTrue(
            LrclibClient.selectBestMatch(listOf(live), "Song (Live)", "Artist A", 180_000L) is LrclibResult.Found
        )
    }

    // --- API Fallback & Error Handling (Fake API, no real network) ---

    @Test
    fun fetchLyrics_callsGetFirstAndFallsBackToSearchOn404() = runTest {
        val fake = FakeLrclibApi(
            getHandler = { _, _, _, _ -> Response.error(404, "".toResponseBody("application/json".toMediaType())) },
            searchHandler = { _, _, _ ->
                Response.success(
                    listOf(
                        LrclibRecordDto(
                            id = 77L,
                            trackName = "Night Walk",
                            artistName = "Haruka",
                            albumName = "City",
                            duration = 210.0,
                            syncedLyrics = "[00:02.00]Walking"
                        )
                    )
                )
            }
        )
        val client = LrclibClient(apiProvider = { fake })
        val track = AudioTrackEntity(
            uri = "content://media/1",
            displayName = "01 - Night Walk [FLAC].flac",
            title = "01 - Night Walk [FLAC]",
            artist = "Haruka",
            album = "City",
            durationMs = 210_000L
        )

        val result = client.fetchLyrics(track)
        assertEquals(1, fake.getCalls)
        assertEquals(1, fake.searchCalls)
        assertEquals("Night Walk", fake.lastGetTitle)
        assertTrue(result is LrclibResult.Found)
        assertEquals(77L, (result as LrclibResult.Found).recordId)
    }

    @Test
    fun fetchLyrics_skipsGetAndNeverSendsUnknownArtistOrAlbum() = runTest {
        val fake = FakeLrclibApi(
            searchHandler = { _, _, _ -> Response.success(emptyList()) }
        )
        val client = LrclibClient(apiProvider = { fake })
        val track = AudioTrackEntity(
            uri = "content://media/2",
            displayName = "Mystery.mp3",
            title = "Mystery (Official Audio)",
            artist = "Unknown Artist",
            album = "Unknown Album",
            durationMs = 150_000L
        )

        val result = client.fetchLyrics(track)
        assertEquals(0, fake.getCalls)
        assertEquals(1, fake.searchCalls)
        assertEquals("Mystery", fake.lastSearchTitle)
        assertNull(fake.lastSearchArtist)
        assertNull(fake.lastSearchAlbum)
        assertEquals(LrclibResult.NotFound, result)
    }

    @Test
    fun fetchLyrics_mapsErrorsCorrectlyAndDoesNotFallbackOnError() = runTest {
        val rateLimitApi = FakeLrclibApi(
            getHandler = { _, _, _, _ -> Response.error(429, "".toResponseBody(null)) }
        )
        val rateLimit = LrclibClient(apiProvider = { rateLimitApi }).fetchLyrics("S", "A", "Al", 100_000L)
        assertEquals(0, rateLimitApi.searchCalls)
        assertTrue(rateLimit is LrclibResult.Error && rateLimit.kind == LrclibErrorKind.RATE_LIMIT)

        val serverApi = FakeLrclibApi(
            getHandler = { _, _, _, _ -> Response.error(503, "".toResponseBody(null)) }
        )
        val server = LrclibClient(apiProvider = { serverApi }).fetchLyrics("S", "A", "Al", 100_000L)
        assertTrue(server is LrclibResult.Error && server.kind == LrclibErrorKind.SERVER)

        val timeoutApi = FakeLrclibApi(
            getHandler = { _, _, _, _ -> throw SocketTimeoutException("timeout") },
            searchHandler = { _, _, _ -> throw SocketTimeoutException("timeout") },
            queryHandler = { throw SocketTimeoutException("timeout") }
        )
        val timeout = LrclibClient(apiProvider = { timeoutApi }).fetchLyrics("S", "A", "Al", 100_000L)
        assertEquals(2, timeoutApi.getCalls) // retried once
        assertTrue(timeoutApi.searchCalls >= 1) // still tried search after /api/get timeout
        assertEquals(LrclibResult.NotFound, timeout)

        val networkApi = FakeLrclibApi(
            getHandler = { _, _, _, _ -> throw IOException("no internet") }
        )
        val network = LrclibClient(apiProvider = { networkApi }).fetchLyrics("S", "A", "Al", 100_000L)
        assertTrue(network is LrclibResult.Error && network.kind == LrclibErrorKind.NETWORK)
    }

    @Test(expected = CancellationException::class)
    fun fetchLyrics_rethrowsCancellationException() = runTest {
        val cancellingApi = FakeLrclibApi(
            getHandler = { _, _, _, _ -> throw CancellationException("cancelled") }
        )
        LrclibClient(apiProvider = { cancellingApi }).fetchLyrics("S", "A", "Al", 100_000L)
    }

    // --- Lyrics Priority & Default Setting Rules ---

    @Test
    fun lyricsSourcePriority_lrclibIsLowestAndNeverOverwritesExisting() {
        val allSources = listOf(
            LyricsSourcePriority.SOURCE_LRCLIB,
            LyricsSourcePriority.SOURCE_EMBEDDED,
            LyricsSourcePriority.SOURCE_LRC_FOLDER,
            LyricsSourcePriority.SOURCE_IMPORTED,
            LyricsSourcePriority.SOURCE_EDITOR,
            "local"
        )

        // lrclib may only insert when no row exists
        assertTrue(LyricsSourcePriority.canReplace(null, LyricsSourcePriority.SOURCE_LRCLIB))
        for (existing in allSources) {
            assertFalse(
                "lrclib must not replace $existing",
                LyricsSourcePriority.canReplace(existing, LyricsSourcePriority.SOURCE_LRCLIB)
            )
        }

        // Every other source can replace lrclib
        for (incoming in listOf(
            LyricsSourcePriority.SOURCE_EMBEDDED,
            LyricsSourcePriority.SOURCE_LRC_FOLDER,
            LyricsSourcePriority.SOURCE_IMPORTED,
            LyricsSourcePriority.SOURCE_EDITOR
        )) {
            assertTrue(
                "$incoming must replace lrclib",
                LyricsSourcePriority.canReplace(LyricsSourcePriority.SOURCE_LRCLIB, incoming)
            )
        }

        // lrc_folder replaces embedded, but not imported/editor/local
        assertTrue(LyricsSourcePriority.canReplace(LyricsSourcePriority.SOURCE_EMBEDDED, LyricsSourcePriority.SOURCE_LRC_FOLDER))
        assertFalse(LyricsSourcePriority.canReplace(LyricsSourcePriority.SOURCE_IMPORTED, LyricsSourcePriority.SOURCE_LRC_FOLDER))
        assertFalse(LyricsSourcePriority.canReplace(LyricsSourcePriority.SOURCE_EDITOR, LyricsSourcePriority.SOURCE_LRC_FOLDER))
        assertFalse(LyricsSourcePriority.canReplace("local", LyricsSourcePriority.SOURCE_LRC_FOLDER))

        // embedded does not replace embedded/lrc_folder/imported/editor/local
        assertFalse(LyricsSourcePriority.canReplace(LyricsSourcePriority.SOURCE_EMBEDDED, LyricsSourcePriority.SOURCE_EMBEDDED))
        assertFalse(LyricsSourcePriority.canReplace(LyricsSourcePriority.SOURCE_LRC_FOLDER, LyricsSourcePriority.SOURCE_EMBEDDED))
        assertFalse(LyricsSourcePriority.canReplace(LyricsSourcePriority.SOURCE_IMPORTED, LyricsSourcePriority.SOURCE_EMBEDDED))
        assertFalse(LyricsSourcePriority.canReplace(LyricsSourcePriority.SOURCE_EDITOR, LyricsSourcePriority.SOURCE_EMBEDDED))
        assertFalse(LyricsSourcePriority.canReplace("local", LyricsSourcePriority.SOURCE_EMBEDDED))
    }

    @Test
    fun lyricsSourcePriority_shouldRunLocalAutoDetectAllowsReplacingLrclibAndEmbeddedOnly() {
        assertTrue(LyricsSourcePriority.shouldRunLocalAutoDetect(null))
        assertTrue(LyricsSourcePriority.shouldRunLocalAutoDetect(LyricsSourcePriority.SOURCE_LRCLIB))
        assertTrue(LyricsSourcePriority.shouldRunLocalAutoDetect(LyricsSourcePriority.SOURCE_EMBEDDED))
        assertFalse(LyricsSourcePriority.shouldRunLocalAutoDetect(LyricsSourcePriority.SOURCE_LRC_FOLDER))
        assertFalse(LyricsSourcePriority.shouldRunLocalAutoDetect(LyricsSourcePriority.SOURCE_IMPORTED))
        assertFalse(LyricsSourcePriority.shouldRunLocalAutoDetect(LyricsSourcePriority.SOURCE_EDITOR))
        assertFalse(LyricsSourcePriority.shouldRunLocalAutoDetect("local"))
    }

    @Test
    fun onlineLyricsEnabled_defaultsToFalse() {
        assertFalse(YoruneSettings().onlineLyricsEnabled)
    }

    // --- Artist - Title Prefix Splitting & Multi-Artist Matching ---

    @Test
    fun resolveSearchQuery_splitsArtistTitleWhenArtistUnknown() {
        val q = LrclibClient.resolveSearchQuery(
            title = "Alan Walker & Ava Max - Alone, Pt. II",
            artist = "Unknown Artist",
            album = "Unknown Album"
        )
        assertTrue(q.didSplitArtistPrefix)
        assertEquals("Alone, Pt. II", q.searchTitle)
        assertEquals("Alan Walker & Ava Max", q.searchArtist)
        assertNull(q.knownAlbum)
    }

    @Test
    fun resolveSearchQuery_stripsPrefixOnlyWhenMatchingKnownArtist() {
        val matching = LrclibClient.resolveSearchQuery(
            title = "Alan Walker & Ava Max - Alone, Pt. II",
            artist = "Alan Walker",
            album = "World of Walker"
        )
        assertTrue(matching.didSplitArtistPrefix)
        assertEquals("Alone, Pt. II", matching.searchTitle)
        assertEquals("Alan Walker", matching.searchArtist)

        val nonMatching = LrclibClient.resolveSearchQuery(
            title = "Part One - Part Two",
            artist = "Completely Different Artist",
            album = "Some Album"
        )
        assertFalse(nonMatching.didSplitArtistPrefix)
        assertEquals("Part One - Part Two", nonMatching.searchTitle)
        assertEquals("Completely Different Artist", nonMatching.searchArtist)
    }

    @Test
    fun artistsMatch_supportsMultiArtistSeparatorsAndPreservesSafety() {
        assertTrue(LrclibClient.artistsMatch("Alan Walker & Ava Max", "Alan Walker, Ava Max"))
        assertTrue(LrclibClient.artistsMatch("Alan Walker & Ava Max", "Alan Walker feat. Ava Max"))
        assertTrue(LrclibClient.artistsMatch("Alan Walker & Ava Max", "Alan Walker"))
        assertTrue(LrclibClient.artistsMatch("Alan Walker", "Alan Walker, Ava Max"))
        assertTrue(LrclibClient.artistsMatch("Alan Walker x Ava Max", "Alan Walker"))
        assertFalse(LrclibClient.artistsMatch("Alan Walker", "Ava Max"))
        assertFalse(LrclibClient.artistsMatch("Coldplay", "Radiohead"))
    }

    @Test
    fun fetchLyrics_alonePtII_unknownAndKnownArtistCases() = runTest {
        val candidate = LrclibRecordDto(
            id = 9001L,
            trackName = "Alone, Pt. II",
            artistName = "Alan Walker, Ava Max",
            albumName = "Alone, Pt. II",
            duration = 179.0,
            syncedLyrics = "[00:08.00]We were young"
        )
        val fake = FakeLrclibApi(
            getHandler = { _, _, _, _ -> Response.error(404, "".toResponseBody(null)) },
            searchHandler = { _, _, _ -> Response.success(listOf(candidate)) }
        )
        val logs = mutableListOf<String>()
        val client = LrclibClient(apiProvider = { fake }, debugLogger = { logs.add(it) })

        // Case 1: Title has "Artist - ", artist tag is unknown
        val unknownResult = client.fetchLyrics(
            title = "Alan Walker & Ava Max - Alone, Pt. II",
            artist = "Unknown Artist",
            album = "Unknown Album",
            durationMs = 179_000L
        )
        assertEquals(0, fake.getCalls)
        assertEquals("Alone, Pt. II", fake.lastSearchTitle)
        assertEquals("Alan Walker", fake.lastSearchArtist)
        assertTrue(unknownResult is LrclibResult.Found)
        assertEquals(9001L, (unknownResult as LrclibResult.Found).recordId)

        // Case 2: Title has "Artist - ", artist tag is known ("Alan Walker & Ava Max"), album differs
        val knownResult = client.fetchLyrics(
            title = "Alan Walker & Ava Max - Alone, Pt. II",
            artist = "Alan Walker & Ava Max",
            album = "World of Walker",
            durationMs = 180_500L
        )
        assertTrue(knownResult is LrclibResult.Found)

        // Case 3: Duration outside ±5s with known artist downgrades to plain (timestamps stripped);
        // with unknown artist it is rejected and logs rejection reason.
        val plainDowngrade = LrclibClient.selectBestMatch(
            candidates = listOf(candidate),
            queryTitle = "Alone, Pt. II",
            knownArtist = "Alan Walker & Ava Max",
            durationMs = 185_000L
        )
        assertTrue(plainDowngrade is LrclibResult.Found && !plainDowngrade.isSynced)

        val rejections = mutableListOf<String>()
        val rejectedUnknown = LrclibClient.selectBestMatch(
            candidates = listOf(candidate),
            queryTitle = "Alone, Pt. II",
            knownArtist = null,
            durationMs = 185_000L,
            onReject = { _, reason -> rejections.add(reason) }
        )
        assertEquals(LrclibResult.NotFound, rejectedUnknown)
        assertTrue(rejections.any { it.contains("duration diff") })
    }

    // --- Prefer Synced Over Plain / Instrumental ---

    @Test
    fun fetchLyrics_plainFromGetStillSearchesForSynced() = runTest {
        val plainGet = LrclibRecordDto(
            id = 1L,
            trackName = "Song",
            artistName = "Artist",
            albumName = "Album",
            duration = 200.0,
            plainLyrics = "Plain words"
        )
        val syncedSearch = LrclibRecordDto(
            id = 2L,
            trackName = "Song",
            artistName = "Artist",
            albumName = "Album",
            duration = 200.5,
            syncedLyrics = "[00:05.00]Synced words"
        )
        val fake = FakeLrclibApi(
            getHandler = { _, _, _, _ -> Response.success(plainGet) },
            searchHandler = { _, _, _ -> Response.success(listOf(plainGet, syncedSearch)) }
        )
        val result = LrclibClient(apiProvider = { fake }).fetchLyrics("Song", "Artist", "Album", 200_000L)
        assertEquals(1, fake.getCalls)
        assertEquals(1, fake.searchCalls)
        assertTrue(result is LrclibResult.Found && result.isSynced && result.recordId == 2L)
    }

    @Test
    fun fetchLyrics_keepsPlainFromGetWhenSearchErrorsOrHasNoSynced() = runTest {
        val plainGet = LrclibRecordDto(
            id = 1L,
            trackName = "Song",
            artistName = "Artist",
            albumName = "Album",
            duration = 200.0,
            plainLyrics = "Plain words"
        )
        val errorApi = FakeLrclibApi(
            getHandler = { _, _, _, _ -> Response.success(plainGet) },
            searchHandler = { _, _, _ -> throw IOException("search offline") }
        )
        val resultOnError = LrclibClient(apiProvider = { errorApi }).fetchLyrics("Song", "Artist", "Album", 200_000L)
        assertTrue(resultOnError is LrclibResult.Found && !resultOnError.isSynced && resultOnError.recordId == 1L)

        val emptyApi = FakeLrclibApi(
            getHandler = { _, _, _, _ -> Response.success(plainGet) },
            searchHandler = { _, _, _ -> Response.success(emptyList()) }
        )
        val resultOnEmpty = LrclibClient(apiProvider = { emptyApi }).fetchLyrics("Song", "Artist", "Album", 200_000L)
        assertTrue(resultOnEmpty is LrclibResult.Found && !resultOnEmpty.isSynced && resultOnEmpty.recordId == 1L)
    }

    @Test
    fun fetchLyrics_instrumentalFromGetStillSearchesForSynced() = runTest {
        val instrGet = LrclibRecordDto(
            id = 10L,
            trackName = "Track",
            artistName = "Artist",
            albumName = "Album",
            duration = 180.0,
            instrumental = true
        )
        val syncedSearch = LrclibRecordDto(
            id = 11L,
            trackName = "Track",
            artistName = "Artist",
            albumName = "Album",
            duration = 180.0,
            syncedLyrics = "[00:01.00]Actually has lyrics"
        )
        val fake = FakeLrclibApi(
            getHandler = { _, _, _, _ -> Response.success(instrGet) },
            searchHandler = { _, _, _ -> Response.success(listOf(syncedSearch)) }
        )
        val result = LrclibClient(apiProvider = { fake }).fetchLyrics("Track", "Artist", "Album", 180_000L)
        assertEquals(1, fake.getCalls)
        assertEquals(1, fake.searchCalls)
        assertTrue(result is LrclibResult.Found && result.isSynced && result.recordId == 11L)
    }

    // --- LyricsParser Timing, Fractions & [offset:] ---

    @Test
    fun lyricsParser_parsesFractionsAndOffsetTagCorrectly() {
        val raw = """
            [offset:+500]
            [00:01.5]One digit
            [00:02.05]Two digits
            [00:03.123]Three digits
        """.trimIndent()
        assertEquals(500L, LyricsParser.parseOffsetTagMs(raw))
        val parsed = LyricsParser.parse(raw)
        assertTrue(LyricsParser.isSynced(parsed))
        assertEquals(3, parsed.size)
        // Positive [offset:+500] shifts lines 500ms earlier
        assertEquals(1000L, parsed[0].timestampMs)
        assertEquals(1550L, parsed[1].timestampMs)
        assertEquals(2623L, parsed[2].timestampMs)

        // Negative [offset:-500] shifts lines 500ms later
        val delayed = LyricsParser.parse("[offset:-500]\n[00:01.00]Delayed")
        assertEquals(1500L, delayed[0].timestampMs)

        // Offset sign in activeLineIndex: +250 shows earlier, -250 shows later
        val simple = LyricsParser.parse("[00:10.00]Line")
        assertEquals(-1, LyricsParser.activeLineIndex(simple, positionMs = 9800L, offsetMs = 0L))
        assertEquals(0, LyricsParser.activeLineIndex(simple, positionMs = 9800L, offsetMs = 250L))
        assertEquals(-1, LyricsParser.activeLineIndex(simple, positionMs = 10100L, offsetMs = -250L))
    }

    // --- Messy Metadata Cleanup, Filename Parsing & Fallback Sequence ---

    @Test
    fun cleanSearchTitle_andArtist_stripWebsitesUnderscoresQualityAndTopicSuffix() {
        assertEquals("Midnight Rain", LrclibClient.cleanSearchTitle("Midnight_Rain [www.mp3juices.cc] (1080p)"))
        assertEquals("Midnight Rain", LrclibClient.cleanSearchTitle("Midnight Rain (y2mate.com) [60fps]"))
        assertEquals("Midnight Rain", LrclibClient.cleanSearchTitle("Midnight Rain www.example.com - Free Download"))
        assertEquals("Alan Walker", LrclibClient.normalizeKnownTag("Alan Walker - Topic"))
        assertEquals("Alan Walker", LrclibClient.normalizeKnownTag("Alan Walker – Topic"))
        assertEquals("Alone", LrclibClient.stripFeaturing("Alone (feat. Ava Max)"))
        assertEquals("Alone", LrclibClient.stripFeaturing("Alone ft. Ava Max"))
    }

    @Test
    fun parseFilenameCandidates_handlesArtistTitleAndTitleArtist() {
        val unknownArtist = LrclibClient.parseFilenameCandidates("Artist A - Song Name.mp3", null)
        assertEquals(listOf("Song Name" to "Artist A", "Artist A" to "Song Name"), unknownArtist)

        val reversedKnownArtist = LrclibClient.parseFilenameCandidates("Song Name - Artist A.flac", "Artist A")
        assertEquals(listOf("Song Name" to "Artist A"), reversedKnownArtist)
    }

    @Test
    fun fetchLyrics_triesFallbackOrderAndCapsRequestsAndStopsOnError() = runTest {
        val synced = LrclibRecordDto(
            id = 555L,
            trackName = "Song Name",
            artistName = "Artist A",
            duration = 200.0,
            syncedLyrics = "[00:01.00]Found via q"
        )
        val fake = FakeLrclibApi(
            getHandler = { _, _, _, _ -> Response.error(404, "".toResponseBody(null)) },
            searchHandler = { _, _, _ -> Response.success(emptyList()) },
            queryHandler = { q ->
                assertTrue(q.contains("Song Name"))
                Response.success(listOf(synced))
            }
        )
        val result = LrclibClient(apiProvider = { fake }).fetchLyrics(
            title = "Song Name (feat. Guest)",
            artist = "Artist A - Topic",
            album = "Unknown Album",
            durationMs = 200_000L,
            displayName = "Song Name - Artist A.mp3"
        )
        assertTrue(result is LrclibResult.Found && result.isSynced && result.recordId == 555L)
        assertEquals(1, fake.queryCalls)
        assertTrue(fake.getCalls + fake.searchCalls + fake.queryCalls <= LrclibClient.MAX_REQUESTS_PER_TRACK)

        // Stops immediately on rate limit without running later fallback steps
        val rateLimited = FakeLrclibApi(
            searchHandler = { _, _, _ -> Response.error(429, "".toResponseBody(null)) }
        )
        val err = LrclibClient(apiProvider = { rateLimited }).fetchLyrics(
            title = "Song Name (feat. Guest)",
            artist = "Unknown Artist",
            album = "Unknown Album",
            durationMs = 200_000L,
            displayName = "Song Name - Artist A.mp3"
        )
        assertTrue(err is LrclibResult.Error && err.kind == LrclibErrorKind.RATE_LIMIT)
        assertEquals(1, rateLimited.searchCalls)
        assertEquals(0, rateLimited.queryCalls)
    }

    // --- Real YouTube-Downloaded Track Cases ---

    @Test
    fun fetchLyrics_youtubePlayByAlanWalker_withChannelArtistMatches() = runTest {
        val target = LrclibRecordDto(
            id = 7001L,
            trackName = "Play (feat. Mangoo)",
            artistName = "Alan Walker, K-391 & Martin Tungevaag",
            albumName = "Play",
            duration = 168.0,
            syncedLyrics = "[00:05.00]Play"
        )
        val fake = FakeLrclibApi(
            getHandler = { _, _, _, _ -> Response.error(404, "".toResponseBody(null)) },
            searchHandler = { track, artist, _ ->
                if (track.equals("Play", ignoreCase = true) && artist.equals("Alan Walker", ignoreCase = true)) {
                    Response.success(listOf(target))
                } else {
                    Response.success(emptyList())
                }
            }
        )
        val result = LrclibClient(apiProvider = { fake }).fetchLyrics(
            title = "Alan Walker - Play (Lyrics) ft. K-391, Tungevaag, Mangoo",
            artist = "The Vibe Guide",
            album = "Unknown Album",
            durationMs = 168_000L
        )
        assertTrue(result is LrclibResult.Found && result.isSynced && result.recordId == 7001L)
        assertTrue(fake.getCalls + fake.searchCalls + fake.queryCalls <= LrclibClient.MAX_REQUESTS_PER_TRACK)
    }

    @Test
    fun fetchLyrics_youtubeIgniteByAlanWalkerAndK391_with7cloudsMatches() = runTest {
        val target = LrclibRecordDto(
            id = 7002L,
            trackName = "Ignite",
            artistName = "Alan Walker, K-391, Julie Bergan & Seungri",
            albumName = "Ignite",
            duration = 207.0,
            syncedLyrics = "[00:09.00]Ignite"
        )
        val fake = FakeLrclibApi(
            getHandler = { _, _, _, _ -> Response.error(404, "".toResponseBody(null)) },
            searchHandler = { track, artist, _ ->
                if (track.equals("Ignite", ignoreCase = true) && artist.equals("Alan Walker", ignoreCase = true)) {
                    Response.success(listOf(target))
                } else {
                    Response.success(emptyList())
                }
            }
        )
        val result = LrclibClient(apiProvider = { fake }).fetchLyrics(
            title = "Alan Walker & K-391 - Ignite (Lyrics) ft. Julie Bergan & Seungri",
            artist = "7clouds",
            album = "Unknown Album",
            durationMs = 207_000L
        )
        assertTrue(result is LrclibResult.Found && result.isSynced && result.recordId == 7002L)
    }

    @Test
    fun fetchLyrics_fairytaleWithMojibakeAndFlags_rejects194sLive() = runTest {
        val live194 = LrclibRecordDto(
            id = 8001L,
            trackName = "Fairytale (Live)",
            artistName = "Alexander Rybak",
            duration = 194.0,
            syncedLyrics = "[00:01.00]Live fairytale"
        )
        val calls = mutableListOf<Pair<String, String?>>()
        val fake = FakeLrclibApi(
            searchHandler = { track, artist, _ ->
                calls += track to artist
                Response.success(listOf(live194))
            },
            queryHandler = { Response.success(listOf(live194)) }
        )
        val result = LrclibClient(apiProvider = { fake }).fetchLyrics(
            title = "???Alexander Rybak - Fairytale (Lyrics) Norway ???????? Eurovision Winner 2009",
            artist = "Unknown Artist",
            album = "Unknown Album",
            durationMs = 182_000L
        )
        assertEquals("Fairytale" to "Alexander Rybak", calls.first())
        assertEquals(LrclibResult.NotFound, result)
    }

    @Test
    fun cleanSearchTitle_stripsMp3160kEmojiAndQuestionMarks() {
        assertEquals("Fairytale", LrclibClient.cleanSearchTitle("???Fairytale (MP3_160K) (Lyrics)"))
        assertEquals("Fairytale", LrclibClient.cleanSearchTitle("🇳🇴 Fairytale 🎵"))
    }

    @Test
    fun fetchLyrics_timeoutOnGetRetriesOnceAndContinuesToSearch() = runTest {
        val synced = LrclibRecordDto(
            id = 9100L,
            trackName = "Night Sky",
            artistName = "Artist A",
            duration = 180.0,
            syncedLyrics = "[00:01.00]Stars"
        )
        val fake = FakeLrclibApi(
            getHandler = { _, _, _, _ -> throw SocketTimeoutException("get timed out") },
            searchHandler = { _, _, _ -> Response.success(listOf(synced)) }
        )
        val result = LrclibClient(apiProvider = { fake }).fetchLyrics(
            title = "Night Sky",
            artist = "Artist A",
            album = "Sky Album",
            durationMs = 180_000L
        )
        assertEquals(2, fake.getCalls) // initial + 1 retry
        assertEquals(1, fake.searchCalls)
        assertTrue(result is LrclibResult.Found && result.isSynced && result.recordId == 9100L)
    }

    // --- Whole-name artist order, download sites, apostrophes, tiered duration fallback ---

    @Test
    fun artistsMatch_playOrderAndNoSubstringMatch() {
        // Our main artist "Alan Walker" appears second in candidate list
        assertTrue(LrclibClient.artistsMatch("K-391, Alan Walker & Tungevaag", "Alan Walker"))
        assertTrue(LrclibClient.artistsMatch("K-391, Alan Walker & Tungevaag", "Alan Walker & Ava Max"))
        // Substring must never match
        assertFalse(LrclibClient.artistsMatch("Alan Walker", "Al"))
        assertFalse(LrclibClient.artistsMatch("Alan Walker", "Walk"))
    }

    @Test
    fun cleanSearchTitle_andKnownTag_handleDownloadSitesAndApostrophes() {
        assertEquals("Broken Angel", LrclibClient.cleanSearchTitle("Broken Angel(PagalWorld)"))
        assertNull(LrclibClient.normalizeKnownTag("PagalWorld"))
        assertNull(LrclibClient.normalizeKnownTag("PagalWorld.com"))
        assertNull(LrclibClient.normalizeKnownTag("Mp3Juices.cc"))
        assertEquals(
            LrclibClient.normalizeForMatch("You're"),
            LrclibClient.normalizeForMatch("Youre")
        )
        assertEquals(
            LrclibClient.normalizeForMatch("You’re"),
            LrclibClient.normalizeForMatch("Youre")
        )
    }

    @Test
    fun selectBestMatch_theNightsWithin5sAndPlainFallbackWhenOver5s() {
        val theNights = LrclibRecordDto(
            id = 5001L,
            trackName = "The Nights",
            artistName = "Avicii",
            duration = 177.0,
            syncedLyrics = "[00:02.00]Once upon a younger year"
        )

        // Known artist, local 173s vs candidate 177s (diff = 4s <= 5s) -> synced accepted (tier b)
        val within5s = LrclibClient.selectBestMatch(
            candidates = listOf(theNights),
            queryTitle = "The Nights",
            knownArtist = "Avicii",
            durationMs = 173_000L
        )
        assertTrue(within5s is LrclibResult.Found && within5s.isSynced && within5s.recordId == 5001L)

        // Unknown artist, diff = 4s > 2s -> MUST be rejected (keep 2s limit for unknown artist)
        val unknownWithin5s = LrclibClient.selectBestMatch(
            candidates = listOf(theNights),
            queryTitle = "The Nights",
            knownArtist = null,
            durationMs = 173_000L
        )
        assertEquals(LrclibResult.NotFound, unknownWithin5s)

        // Known artist, diff = 10s > 5s -> strip timestamps and return as plain (isSynced = false)
        val over5s = LrclibClient.selectBestMatch(
            candidates = listOf(theNights),
            queryTitle = "The Nights",
            knownArtist = "Avicii",
            durationMs = 167_000L
        )
        assertTrue(over5s is LrclibResult.Found)
        val plain = over5s as LrclibResult.Found
        assertFalse(plain.isSynced)
        assertEquals("Once upon a younger year", plain.rawLyrics)
    }

    // --- General Messy Metadata Rules ---

    @Test
    fun normalizeForMatch_ignoresAccentsCasePunctuationAmpersandAndKeepsNonLatin() {
        assertEquals(
            LrclibClient.normalizeForMatch("Café & Résumé"),
            LrclibClient.normalizeForMatch("cafe and resume")
        )
        assertEquals(
            LrclibClient.normalizeForMatch("  Señorita!!  "),
            LrclibClient.normalizeForMatch("senorita")
        )
        // Non-Latin scripts stay intact (Japanese dakuten preserved)
        val jp1 = LrclibClient.normalizeForMatch("がぎぐげご")
        val jp2 = LrclibClient.normalizeForMatch("かきくけこ")
        assertTrue(jp1.isNotEmpty())
        assertFalse(jp1 == jp2)
    }

    @Test
    fun cleanSearchTitle_stripsHashtagsAndQuotedTaglines() {
        assertEquals(
            "Midnight Rain",
            LrclibClient.cleanSearchTitle("Midnight Rain \"Official Lyric Video\" #lyrics #music #shorts")
        )
        assertEquals(
            "Midnight Rain (Remix)",
            LrclibClient.cleanSearchTitle("Midnight Rain (Remix) 'Free Download' #trending")
        )
    }

    @Test
    fun parseArtistTitlePairs_handlesHyphenEnDashPipeAndColon() {
        assertEquals(
            listOf("Alone" to "Alan Walker", "Alan Walker" to "Alone"),
            LrclibClient.parseArtistTitlePairs("Alan Walker – Alone", null)
        )
        assertEquals(
            listOf("Alone" to "Alan Walker", "Alan Walker" to "Alone"),
            LrclibClient.parseArtistTitlePairs("Alan Walker | Alone", null)
        )
        assertEquals(
            listOf("Alone" to "Alan Walker", "Alan Walker" to "Alone"),
            LrclibClient.parseArtistTitlePairs("Alan Walker: Alone", null)
        )
    }

    @Test
    fun resolveSearchQuery_ignoresChannelArtistAndTakesArtistFromTitle() {
        val q1 = LrclibClient.resolveSearchQuery(
            title = "Alan Walker | Faded",
            artist = "7clouds",
            album = "Unknown Album"
        )
        assertTrue(q1.didSplitArtistPrefix)
        assertEquals("Faded", q1.searchTitle)
        assertEquals("Alan Walker", q1.searchArtist)

        val q2 = LrclibClient.resolveSearchQuery(
            title = "Imagine Dragons: Believer",
            artist = "The Vibe Guide",
            album = "Unknown Album"
        )
        assertTrue(q2.didSplitArtistPrefix)
        assertEquals("Believer", q2.searchTitle)
        assertEquals("Imagine Dragons", q2.searchArtist)
    }

    // --- Manual Search & lrclib_manual Priority Rules ---

    @Test
    fun lyricsSourcePriority_lrclibManualBlocksAutoButAllowsEditorAndImport() {
        val manual = LyricsSourcePriority.SOURCE_LRCLIB_MANUAL

        // Auto fetch, embedded, and lrc_folder must never overwrite lrclib_manual
        assertFalse(LyricsSourcePriority.canReplace(manual, LyricsSourcePriority.SOURCE_LRCLIB))
        assertFalse(LyricsSourcePriority.canReplace(manual, LyricsSourcePriority.SOURCE_EMBEDDED))
        assertFalse(LyricsSourcePriority.canReplace(manual, LyricsSourcePriority.SOURCE_LRC_FOLDER))
        assertFalse(LyricsSourcePriority.shouldRunLocalAutoDetect(manual))

        // Editor and file import can still replace lrclib_manual
        assertTrue(LyricsSourcePriority.canReplace(manual, LyricsSourcePriority.SOURCE_EDITOR))
        assertTrue(LyricsSourcePriority.canReplace(manual, LyricsSourcePriority.SOURCE_IMPORTED))

        // Manual can replace lrclib, embedded, and lrc_folder
        assertTrue(LyricsSourcePriority.canReplace(LyricsSourcePriority.SOURCE_LRCLIB, manual))
        assertTrue(LyricsSourcePriority.canReplace(LyricsSourcePriority.SOURCE_EMBEDDED, manual))
        assertTrue(LyricsSourcePriority.canReplace(LyricsSourcePriority.SOURCE_LRC_FOLDER, manual))
    }

    @Test
    fun searchAllVersions_returnsLiveAndRemixSortedClosestDurationFirst() = runTest {
        val live = LrclibRecordDto(
            id = 1L,
            trackName = "Song (Live)",
            artistName = "Artist",
            albumName = "Live Album",
            duration = 210.0,
            syncedLyrics = "[00:01.00]Live"
        )
        val remix = LrclibRecordDto(
            id = 2L,
            trackName = "Song (Remix)",
            artistName = "Artist",
            albumName = "Remixes",
            duration = 181.0,
            plainLyrics = "Remix text"
        )
        val studio = LrclibRecordDto(
            id = 3L,
            trackName = "Song",
            artistName = "Artist",
            albumName = "Album",
            duration = 180.0,
            syncedLyrics = "[00:01.00]Studio"
        )
        val fake = FakeLrclibApi(
            searchHandler = { _, _, _ -> Response.success(listOf(live, remix, studio)) }
        )
        val res = LrclibClient(apiProvider = { fake }).searchAllVersions("Song", "Artist", 180_000L)
        assertTrue(res is LrclibManualSearchResult.Results)
        val entries = (res as LrclibManualSearchResult.Results).entries
        assertEquals(listOf(3L, 2L, 1L), entries.map { it.id })
        assertTrue(entries[0].isSynced)
        assertFalse(entries[1].isSynced)
        assertTrue(entries[2].isSynced)
    }

    private class FakeLrclibApi(
        private val getHandler: suspend (String, String, String, Int) -> Response<LrclibRecordDto> = { _, _, _, _ ->
            Response.error(404, "".toResponseBody(null))
        },
        private val searchHandler: suspend (String, String?, String?) -> Response<List<LrclibRecordDto>> = { _, _, _ ->
            Response.success(emptyList())
        },
        private val queryHandler: suspend (String) -> Response<List<LrclibRecordDto>> = { _ ->
            Response.success(emptyList())
        }
    ) : LrclibApi {
        var getCalls = 0
        var searchCalls = 0
        var queryCalls = 0
        var lastGetTitle: String? = null
        var lastSearchTitle: String? = null
        var lastSearchArtist: String? = null
        var lastSearchAlbum: String? = null

        override suspend fun getLyrics(
            trackName: String,
            artistName: String,
            albumName: String,
            durationSeconds: Int
        ): Response<LrclibRecordDto> {
            getCalls++
            lastGetTitle = trackName
            return getHandler(trackName, artistName, albumName, durationSeconds)
        }

        override suspend fun searchLyrics(
            trackName: String,
            artistName: String?,
            albumName: String?
        ): Response<List<LrclibRecordDto>> {
            searchCalls++
            lastSearchTitle = trackName
            lastSearchArtist = artistName
            lastSearchAlbum = albumName
            return searchHandler(trackName, artistName, albumName)
        }

        override suspend fun searchByQuery(query: String): Response<List<LrclibRecordDto>> {
            queryCalls++
            return queryHandler(query)
        }
    }
}
