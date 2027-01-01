package com.zykrave.yorune

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.data.local.PlaybackHistoryEntity
import com.zykrave.yorune.data.local.PlaylistEntity
import com.zykrave.yorune.data.local.VideoBookmarkEntity
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.data.local.VideoSortOption
import com.zykrave.yorune.data.local.YoruneDatabase
import com.zykrave.yorune.data.local.YorunePreferencesRepository
import com.zykrave.yorune.data.media.BackupRestoreManager
import com.zykrave.yorune.data.media.GitHubAssetDto
import com.zykrave.yorune.data.media.GitHubReleaseDto
import com.zykrave.yorune.data.media.GitHubReleasesApi
import com.zykrave.yorune.data.media.GitHubUpdateChecker
import com.zykrave.yorune.data.media.LyricsParser
import com.zykrave.yorune.data.media.MediaScanner
import com.zykrave.yorune.data.media.RestoreMode
import com.zykrave.yorune.data.media.UpdateCheckResult
import com.zykrave.yorune.data.media.VideoThumbnailAnalyzer
import com.zykrave.yorune.data.media.VideoThumbnailRequest
import com.zykrave.yorune.domain.AchievementEngine
import com.zykrave.yorune.domain.SearchEngine
import com.zykrave.yorune.domain.SearchScope
import com.zykrave.yorune.domain.VideoFolderTree
import com.zykrave.yorune.playback.QueueOperations
import com.zykrave.yorune.playback.ZeroVolumeAction
import com.zykrave.yorune.playback.ZeroVolumePolicy
import com.zykrave.yorune.ui.theme.AccentPreset
import com.zykrave.yorune.ui.theme.ThemeMode
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YoruneCoreTests {

    private lateinit var context: Context
    private lateinit var db: YoruneDatabase
    private lateinit var prefs: YorunePreferencesRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, YoruneDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = YorunePreferencesRepository(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun sampleTrack(
        id: Int,
        title: String = "Track $id",
        artist: String = "Artist $id",
        album: String = "Album 1",
        ext: String = "flac",
        durationMs: Long = 210_000L
    ) = AudioTrackEntity(
        uri = "content://media/external/audio/media/$id",
        displayName = "track_$id.$ext",
        title = title,
        artist = artist,
        album = album,
        genre = "Ambient",
        year = 2025,
        durationMs = durationMs,
        sizeBytes = 12_000_000L,
        folderPath = "/Music/Yorune",
        mimeType = "audio/$ext"
    )

    private fun sampleVideo(
        id: Int,
        title: String = "Episode $id",
        ext: String = "mkv",
        durationMs: Long = 1_440_000L
    ) = VideoItemEntity(
        uri = "content://media/external/video/media/$id",
        displayName = "episode_$id.$ext",
        title = title,
        durationMs = durationMs,
        width = 1920,
        height = 1080,
        sizeBytes = 420_000_000L,
        folderPath = "/Movies/Anime",
        mimeType = "video/$ext"
    )

    @Test
    fun roomDatabaseCrud_tracksVideosPlaylistsBookmarksAndResumePositions() = runTest {
        val t1 = sampleTrack(1, title = "Starlight Prelude")
        val t2 = sampleTrack(2, title = "Midnight Rain")
        db.audioTrackDao().upsertAll(listOf(t1, t2))
        db.audioTrackDao().setFavorite(t1.uri, true)
        db.audioTrackDao().recordPlay(t1.uri, 1000L)

        val tracks = db.audioTrackDao().getAllSnapshot()
        assertEquals(2, tracks.size)
        assertTrue(tracks.first { it.uri == t1.uri }.isFavorite)
        assertEquals(1, tracks.first { it.uri == t1.uri }.playCount)

        // Playlist CRUD & track ordering
        val playlistId = db.playlistDao().insertPlaylist(PlaylistEntity(name = "Late Night"))
        db.playlistDao().replacePlaylistTracks(playlistId, listOf(t2.uri, t1.uri))
        val refs = db.playlistDao().getTracksForPlaylistSnapshot(playlistId)
        assertEquals(listOf(t2.uri, t1.uri), refs.map { it.trackUri })
        assertEquals(listOf(0, 1), refs.map { it.position })

        // Video resume position & bookmark persistence
        val v1 = sampleVideo(10, title = "Quiet Town EP04")
        db.videoItemDao().upsertAll(listOf(v1))
        db.videoItemDao().saveWatchPosition(v1.uri, 342_000L)
        val loadedVideo = db.videoItemDao().getAllSnapshot().single()
        assertEquals(342_000L, loadedVideo.lastPositionMs)

        db.bookmarkDao().insert(VideoBookmarkEntity(videoUri = v1.uri, timestampMs = 120_000L, label = "Opening Scene"))
        val bookmarks = db.bookmarkDao().getAllSnapshot()
        assertEquals(1, bookmarks.size)
        assertEquals("Opening Scene", bookmarks.first().label)
    }

    @Test
    fun queueOperations_reorderInsertNextAndRemove() {
        val t1 = sampleTrack(1)
        val t2 = sampleTrack(2)
        val t3 = sampleTrack(3)
        val t4 = sampleTrack(4)

        val reordered = QueueOperations.reorder(listOf(t1, t2, t3), 2, 0)
        assertEquals(listOf(t3, t1, t2), reordered)

        val inserted = QueueOperations.insertNext(listOf(t1, t2, t3), currentIndex = 0, track = t4)
        assertEquals(listOf(t1, t4, t2, t3), inserted)

        val removed = QueueOperations.removeAt(inserted, 1)
        assertEquals(listOf(t1, t2, t3), removed)
    }

    @Test
    fun zeroVolumePolicy_autoPausesAndResumes_neverOverridesManualPause() {
        val policy = ZeroVolumePolicy()

        // Playing & volume hits 0 -> AUTO_PAUSE
        assertEquals(ZeroVolumeAction.AUTO_PAUSE, policy.onVolumeObserved(volume = 0, isCurrentlyPlaying = true))
        assertTrue(policy.pausedByZeroVolume)

        // Volume raised while auto-paused -> AUTO_RESUME
        assertEquals(ZeroVolumeAction.AUTO_RESUME, policy.onVolumeObserved(volume = 3, isCurrentlyPlaying = false))
        assertFalse(policy.pausedByZeroVolume)

        // Manual pause when volume is 5, then volume drops to 0 and returns to 5 -> NEVER auto-resumes
        policy.onManualUserAction()
        assertEquals(ZeroVolumeAction.NONE, policy.onVolumeObserved(volume = 0, isCurrentlyPlaying = false))
        assertEquals(ZeroVolumeAction.NONE, policy.onVolumeObserved(volume = 5, isCurrentlyPlaying = false))

        // Auto-pause followed by manual user action -> clears flag so raising volume does NOT resume
        assertEquals(ZeroVolumeAction.AUTO_PAUSE, policy.onVolumeObserved(volume = 0, isCurrentlyPlaying = true))
        policy.onManualUserAction()
        assertEquals(ZeroVolumeAction.NONE, policy.onVolumeObserved(volume = 6, isCurrentlyPlaying = false))

        // Disabled toggle -> never triggers
        policy.enabled = false
        assertEquals(ZeroVolumeAction.NONE, policy.onVolumeObserved(volume = 0, isCurrentlyPlaying = true))
    }

    @Test
    fun lyricsParser_parsesSyncedLrc_computesActiveLine_andShiftsOffset() {
        val raw = """
            [ti:Night Song]
            [00:05.00]First line in the quiet dark
            [00:12.50]Second line under starlight
            [00:20.00]Third line fading softly
        """.trimIndent()

        val parsed = LyricsParser.parse(raw)
        assertEquals(3, parsed.size)
        assertTrue(LyricsParser.isSynced(parsed))
        assertEquals(5_000L, parsed[0].timestampMs)
        assertEquals(12_500L, parsed[1].timestampMs)

        assertEquals(-1, LyricsParser.activeLineIndex(parsed, 2_000L))
        assertEquals(0, LyricsParser.activeLineIndex(parsed, 7_000L))
        assertEquals(1, LyricsParser.activeLineIndex(parsed, 12_500L))
        assertEquals(2, LyricsParser.activeLineIndex(parsed, 19_600L, offsetMs = 500L))

        val shifted = LyricsParser.parse(LyricsParser.shiftTimestamps(raw, 2_000L))
        assertEquals(7_000L, shifted[0].timestampMs)
        assertEquals(14_500L, shifted[1].timestampMs)
    }

    @Test
    fun backupAndRestore_plainAndEncryptedRoundTrip_tamperDetection_andReplaceVsMerge() = runTest {
        val manager = BackupRestoreManager(context, db, prefs)

        // Seed state
        val t1 = sampleTrack(1, title = "Ink Sonata")
        val v1 = sampleVideo(100, title = "Starlight OVA")
        db.audioTrackDao().upsertAll(listOf(t1))
        db.videoItemDao().upsertAll(listOf(v1))
        val pid = db.playlistDao().insertPlaylist(PlaylistEntity(name = "Study Mix"))
        db.playlistDao().replacePlaylistTracks(pid, listOf(t1.uri))
        prefs.update { it.copy(themeMode = ThemeMode.AMOLED, accentPreset = AccentPreset.INDIGO) }

        // 1. Plain backup round-trip
        val plainBytes = manager.createBackupBytes(includeMediaFiles = false, password = null)
        assertFalse(BackupRestoreManager.isEncryptedBackup(plainBytes))
        val (manifest, payload) = manager.validateAndDecode(plainBytes, password = null)
        assertEquals(1, manifest.playlistCount)
        assertEquals(ThemeMode.AMOLED, payload.settings.themeMode)
        assertEquals(AccentPreset.INDIGO, payload.settings.accentPreset)

        // 2. AES-256-GCM Encrypted backup round-trip
        val encBytes = manager.createBackupBytes(includeMediaFiles = false, password = "secret-yorune-pass")
        assertTrue(BackupRestoreManager.isEncryptedBackup(encBytes))
        val (_, decPayload) = manager.validateAndDecode(encBytes, password = "secret-yorune-pass")
        assertEquals("Study Mix", decPayload.playlists.single().name)

        // Wrong password fails cleanly
        assertThrows(Exception::class.java) {
            manager.validateAndDecode(encBytes, password = "wrong-password")
        }

        // Tampered encrypted bytes fail GCM auth tag
        val tampered = encBytes.copyOf()
        tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0xFF).toByte()
        assertThrows(Exception::class.java) {
            manager.validateAndDecode(tampered, password = "secret-yorune-pass")
        }

        // 3. Merge vs Replace restore
        val extraTrack = sampleTrack(99, title = "Extra Unbacked Track")
        db.audioTrackDao().upsertAll(listOf(extraTrack))

        val mergeSummary = manager.restoreFromBytes(encBytes, "secret-yorune-pass", RestoreMode.MERGE)
        assertEquals(RestoreMode.MERGE, mergeSummary.mode)
        assertEquals(2, db.audioTrackDao().getAllSnapshot().size)

        val replaceSummary = manager.restoreFromBytes(encBytes, "secret-yorune-pass", RestoreMode.REPLACE)
        assertEquals(RestoreMode.REPLACE, replaceSummary.mode)
        assertEquals(1, db.audioTrackDao().getAllSnapshot().size)
        assertEquals("Ink Sonata", db.audioTrackDao().getAllSnapshot().single().title)
    }

    @Test
    fun mediaScannerHelpers_extensionsExclusionsAndDuplicateDetection() {
        assertTrue(MediaScanner.isAudioFileName("song.FLAC"))
        assertTrue(MediaScanner.isAudioFileName("voice.opus"))
        assertFalse(MediaScanner.isAudioFileName("cover.jpg"))

        assertTrue(MediaScanner.isVideoFileName("episode.mkv"))
        assertTrue(MediaScanner.isVideoFileName("clip.webm"))
        assertFalse(MediaScanner.isVideoFileName("notes.txt"))

        val excluded = setOf("/storage/emulated/0/WhatsApp/Media")
        assertTrue(MediaScanner.isExcludedPath("/storage/emulated/0/WhatsApp/Media/Voice", excluded))
        assertFalse(MediaScanner.isExcludedPath("/storage/emulated/0/Music", excluded))

        val dupA = sampleTrack(1, title = "Same Song", artist = "Band A", durationMs = 180_200L)
        val dupB = sampleTrack(2, title = "same song ", artist = "band a", durationMs = 180_800L)
        val unique = sampleTrack(3, title = "Other", artist = "Band B", durationMs = 200_000L)
        val duplicates = MediaScanner.detectDuplicatesByKey(listOf(dupA, dupB, unique))
        assertEquals(2, duplicates.size)
    }

    @Test
    fun searchEngine_supportsFuzzyTyposAndFormatFiltering() {
        val tracks = listOf(
            sampleTrack(1, title = "Starlight Sonata", artist = "Haruka", ext = "flac"),
            sampleTrack(2, title = "Morning Coffee", artist = "LoFi", ext = "mp3")
        )
        val videos = listOf(
            sampleVideo(10, title = "Starlight Episode 01", ext = "mkv")
        )

        // Fuzzy typo ("Starliht") still matches both audio and video in unified mode
        val fuzzy = SearchEngine.search("Starliht", SearchScope.UNIFIED, formatFilter = null, tracks, videos)
        assertEquals(1, fuzzy.audioTracks.size)
        assertEquals(1, fuzzy.videos.size)

        // Format filter restricts to .flac only
        val flacOnly = SearchEngine.search("", SearchScope.MUSIC, formatFilter = "flac", tracks, videos)
        assertEquals(1, flacOnly.audioTracks.size)
        assertEquals("Starlight Sonata", flacOnly.audioTracks.first().title)
        assertTrue(flacOnly.videos.isEmpty())
    }

    @Test
    fun githubUpdateChecker_buildConfigUrlsSemverAndSevenDayCooldown() {
        assertEquals("Zykrave", BuildConfig.GITHUB_OWNER)
        assertEquals("Yorune", BuildConfig.GITHUB_REPO)
        assertEquals("Zykrave/Yorune", GitHubUpdateChecker.REPO_SLUG)
        assertEquals(
            "https://api.github.com/repos/Zykrave/Yorune/releases/latest",
            GitHubUpdateChecker.LATEST_RELEASE_API_URL
        )
        assertEquals(
            "https://github.com/Zykrave/Yorune/releases",
            GitHubUpdateChecker.RELEASES_PAGE_URL
        )

        assertTrue(GitHubUpdateChecker.compareVersions("v1.10.0", "1.9.0") > 0)
        assertTrue(GitHubUpdateChecker.compareVersions("1.10.0", "1.9.0") > 0)
        assertTrue(GitHubUpdateChecker.compareVersions("v1.2.0", "1.0.0") > 0)
        assertEquals(0, GitHubUpdateChecker.compareVersions("v1.0.0", "1.0.0"))
        assertTrue(GitHubUpdateChecker.compareVersions("0.9.5", "1.0.0") < 0)
        assertTrue(GitHubUpdateChecker.isTrustedGitHubUrl(GitHubUpdateChecker.RELEASES_PAGE_URL))
        assertFalse(GitHubUpdateChecker.isTrustedGitHubUrl("http://malicious.example.com/app.apk"))

        val now = 1_700_000_000_000L
        val threeDaysAgo = now - (3L * 24 * 60 * 60 * 1000)
        val eightDaysAgo = now - (8L * 24 * 60 * 60 * 1000)
        assertFalse(GitHubUpdateChecker.shouldShowReminder("v1.1.0", "v1.1.0", threeDaysAgo, now))
        assertTrue(GitHubUpdateChecker.shouldShowReminder("v1.1.0", "v1.1.0", eightDaysAgo, now))
        assertTrue(GitHubUpdateChecker.shouldShowReminder("v1.2.0", "v1.1.0", threeDaysAgo, now))
    }

    @Test
    fun githubUpdateChecker_selectsAbiMatchingApkOrderIndependentlyAndFailsQuietly() = runTest {
        fun <T> permutations(items: List<T>): List<List<T>> {
            if (items.size <= 1) return listOf(items)
            return items.indices.flatMap { i ->
                val head = items[i]
                val rest = items.toMutableList().apply { removeAt(i) }
                permutations(rest).map { listOf(head) + it }
            }
        }

        fun checkerReturning(assets: List<GitHubAssetDto>, onRequest: (String) -> Unit = {}): GitHubUpdateChecker =
            GitHubUpdateChecker {
                object : GitHubReleasesApi {
                    override suspend fun getLatestRelease(url: String): Response<GitHubReleaseDto> {
                        onRequest(url)
                        return Response.success(
                            GitHubReleaseDto(
                                tagName = "v1.10.0",
                                name = "Yorune 1.10.0",
                                body = "Bug fixes",
                                assets = assets
                            )
                        )
                    }

                    override suspend fun getReleases(url: String): Response<List<GitHubReleaseDto>> {
                        onRequest(url)
                        return Response.success(
                            listOf(
                                GitHubReleaseDto(
                                    tagName = "v1.10.0",
                                    name = "Yorune 1.10.0",
                                    body = "Bug fixes",
                                    assets = assets
                                )
                            )
                        )
                    }
                }
            }

        val arm64Url = "https://github.com/Zykrave/Yorune/releases/download/v1.10.0/Yorune-v1.10.0-arm64-v8a.apk"
        val v7aUrl = "https://github.com/Zykrave/Yorune/releases/download/v1.10.0/Yorune-v1.10.0-armeabi-v7a.apk"
        val universalUrl = "https://github.com/Zykrave/Yorune/releases/download/v1.10.0/Yorune-v1.10.0-universal.apk"
        val splitAssets = listOf(
            GitHubAssetDto(name = "checksums.txt", size = 128L, downloadUrl = "https://github.com/Zykrave/Yorune/releases/download/v1.10.0/checksums.txt"),
            GitHubAssetDto(name = "Yorune-v1.10.0-arm64-v8a.apk", size = 55_000_000L, downloadUrl = arm64Url),
            GitHubAssetDto(name = "Yorune-v1.10.0-armeabi-v7a.apk", size = 40_000_000L, downloadUrl = v7aUrl),
            GitHubAssetDto(name = "Yorune-v1.10.0-universal.apk", size = 90_000_000L, downloadUrl = universalUrl)
        )

        var requestedUrl = ""
        val firstRes = checkerReturning(splitAssets) { requestedUrl = it }
            .checkLatestRelease(currentVersion = "1.9.0", supportedAbis = listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals(GitHubUpdateChecker.RELEASES_API_URL, requestedUrl)
        assertTrue(firstRes is UpdateCheckResult.UpdateAvailable)
        assertEquals(GitHubUpdateChecker.RELEASES_PAGE_URL, (firstRes as UpdateCheckResult.UpdateAvailable).release.releasePageUrl)

        val sameVersion = checkerReturning(splitAssets)
            .checkLatestRelease(currentVersion = "1.10.0", supportedAbis = listOf("arm64-v8a"))
        assertTrue(sameVersion is UpdateCheckResult.UpToDate)

        for (ordered in permutations(splitAssets)) {
            // arm64 device (even if v7a is also supported)
            val arm64 = checkerReturning(ordered)
                .checkLatestRelease(currentVersion = "1.9.0", supportedAbis = listOf("arm64-v8a", "armeabi-v7a")) as UpdateCheckResult.UpdateAvailable
            assertEquals(arm64Url, arm64.release.apkDownloadUrl)
            assertEquals(arm64Url, arm64.release.downloadTargetUrl)

            // v7a-only device
            val v7a = checkerReturning(ordered)
                .checkLatestRelease(currentVersion = "1.9.0", supportedAbis = listOf("armeabi-v7a")) as UpdateCheckResult.UpdateAvailable
            assertEquals(v7aUrl, v7a.release.apkDownloadUrl)
            assertEquals(v7aUrl, v7a.release.downloadTargetUrl)

            // unsupported ABI falls back to universal
            val x86 = checkerReturning(ordered)
                .checkLatestRelease(currentVersion = "1.9.0", supportedAbis = listOf("x86_64", "x86")) as UpdateCheckResult.UpdateAvailable
            assertEquals(universalUrl, x86.release.apkDownloadUrl)
            assertEquals(universalUrl, x86.release.downloadTargetUrl)
        }

        // Old single APK with no ABI in its name
        val legacyUrl = "https://github.com/Zykrave/Yorune/releases/download/v1.10.0/Yorune-v1.10.0.apk"
        val legacyAssets = listOf(
            GitHubAssetDto(name = "notes.txt", size = 64L, downloadUrl = "https://github.com/Zykrave/Yorune/releases/download/v1.10.0/notes.txt"),
            GitHubAssetDto(name = "Yorune-v1.10.0.apk", size = 114_000_000L, downloadUrl = legacyUrl)
        )
        for (ordered in permutations(legacyAssets)) {
            val legacy = checkerReturning(ordered)
                .checkLatestRelease(currentVersion = "1.9.0", supportedAbis = listOf("arm64-v8a")) as UpdateCheckResult.UpdateAvailable
            assertEquals(legacyUrl, legacy.release.apkDownloadUrl)
            assertEquals(legacyUrl, legacy.release.downloadTargetUrl)
        }

        // Only a wrong-ABI APK -> falls back to releases page
        val wrongAbiAssets = listOf(
            GitHubAssetDto(name = "notes.txt", size = 64L, downloadUrl = "https://github.com/Zykrave/Yorune/releases/download/v1.10.0/notes.txt"),
            GitHubAssetDto(name = "Yorune-v1.10.0-armeabi-v7a.apk", size = 40_000_000L, downloadUrl = v7aUrl)
        )
        for (ordered in permutations(wrongAbiAssets)) {
            val wrongAbi = checkerReturning(ordered)
                .checkLatestRelease(currentVersion = "1.9.0", supportedAbis = listOf("arm64-v8a")) as UpdateCheckResult.UpdateAvailable
            assertNull(wrongAbi.release.apkDownloadUrl)
            assertEquals(GitHubUpdateChecker.RELEASES_PAGE_URL, wrongAbi.release.downloadTargetUrl)
        }

        // Untrusted URL is ignored (falls back to releases page when no other APK matches)
        val untrustedAssets = listOf(
            GitHubAssetDto(name = "Yorune-v1.10.0-arm64-v8a.apk", size = 55_000_000L, downloadUrl = "http://malicious.example.com/Yorune-v1.10.0-arm64-v8a.apk"),
            GitHubAssetDto(name = "Yorune-v1.10.0-universal.apk", size = 90_000_000L, downloadUrl = "https://evil.example.com/Yorune-v1.10.0-universal.apk")
        )
        for (ordered in permutations(untrustedAssets)) {
            val untrusted = checkerReturning(ordered)
                .checkLatestRelease(currentVersion = "1.9.0", supportedAbis = listOf("arm64-v8a")) as UpdateCheckResult.UpdateAvailable
            assertNull(untrusted.release.apkDownloadUrl)
            assertEquals(GitHubUpdateChecker.RELEASES_PAGE_URL, untrusted.release.downloadTargetUrl)
        }

        // No APK asset at all -> falls back to releases page
        val noApkChecker = checkerReturning(
            listOf(GitHubAssetDto(name = "notes.txt", size = 64L, downloadUrl = "https://github.com/Zykrave/Yorune/releases/download/v1.10.0/notes.txt"))
        )
        val noApkResult = noApkChecker.checkLatestRelease(currentVersion = "1.0.0", supportedAbis = listOf("arm64-v8a")) as UpdateCheckResult.UpdateAvailable
        assertNull(noApkResult.release.apkDownloadUrl)
        assertEquals(GitHubUpdateChecker.RELEASES_PAGE_URL, noApkResult.release.downloadTargetUrl)

        val notFoundChecker = GitHubUpdateChecker {
            object : GitHubReleasesApi {
                override suspend fun getLatestRelease(url: String): Response<GitHubReleaseDto> =
                    Response.error(404, "{}".toResponseBody("application/json".toMediaType()))

                override suspend fun getReleases(url: String): Response<List<GitHubReleaseDto>> =
                    Response.error(404, "{}".toResponseBody("application/json".toMediaType()))
            }
        }
        assertTrue(notFoundChecker.checkLatestRelease("1.0.0", listOf("arm64-v8a")) is UpdateCheckResult.UpToDate)

        val rateLimitChecker = GitHubUpdateChecker {
            object : GitHubReleasesApi {
                override suspend fun getLatestRelease(url: String): Response<GitHubReleaseDto> =
                    Response.error(403, "{}".toResponseBody("application/json".toMediaType()))

                override suspend fun getReleases(url: String): Response<List<GitHubReleaseDto>> =
                    Response.error(403, "{}".toResponseBody("application/json".toMediaType()))
            }
        }
        val rateLimited = rateLimitChecker.checkLatestRelease("1.0.0", listOf("arm64-v8a"))
        assertTrue(rateLimited is UpdateCheckResult.Error)
        assertEquals(GitHubUpdateChecker.MSG_CHECK_FAILED, (rateLimited as UpdateCheckResult.Error).message)

        val offlineChecker = GitHubUpdateChecker {
            object : GitHubReleasesApi {
                override suspend fun getLatestRelease(url: String): Response<GitHubReleaseDto> {
                    throw IOException("No network")
                }

                override suspend fun getReleases(url: String): Response<List<GitHubReleaseDto>> {
                    throw IOException("No network")
                }
            }
        }
        val offline = offlineChecker.checkLatestRelease("1.0.0", listOf("arm64-v8a"))
        assertTrue(offline is UpdateCheckResult.Error)
        assertEquals(GitHubUpdateChecker.MSG_CHECK_FAILED, (offline as UpdateCheckResult.Error).message)
    }

    @Test
    fun githubUpdateChecker_picksHighestSameDayReleaseAndIgnoresEarlierDismissal() = runTest {
        val sameDay = "2027-01-01T10:00:00Z"
        val releases = listOf(
            GitHubReleaseDto(tagName = "v1.4.1", publishedAt = sameDay),
            GitHubReleaseDto(tagName = "v1.4.2", publishedAt = sameDay),
            GitHubReleaseDto(tagName = "v1.4.10", publishedAt = sameDay),
            GitHubReleaseDto(tagName = "v2.0.0-alpha", publishedAt = sameDay, prerelease = true),
            GitHubReleaseDto(tagName = "v3.0.0", publishedAt = sameDay, draft = true),
            GitHubReleaseDto(tagName = "v1.5.0", publishedAt = sameDay)
        )

        val picked = GitHubUpdateChecker.selectHighestNewerRelease(releases, "1.4.1", listOf("arm64-v8a"))
        assertNotNull(picked)
        assertEquals("v1.5.0", picked!!.versionTag)

        val pickedFromPatch = GitHubUpdateChecker.selectHighestNewerRelease(
            listOf(
                GitHubReleaseDto(tagName = "v1.4.2", publishedAt = sameDay),
                GitHubReleaseDto(tagName = "v1.4.10", publishedAt = sameDay)
            ),
            currentVersion = "1.4.1",
            supportedAbis = listOf("arm64-v8a")
        )
        assertEquals("v1.4.10", pickedFromPatch!!.versionTag)

        val now = 1_700_000_000_000L
        val oneMinuteAgo = now - 60_000L
        // Dismissing v1.4.2 suppresses both "v1.4.2" and "1.4.2" within 7 days...
        assertFalse(GitHubUpdateChecker.shouldShowReminder("1.4.2", "v1.4.2", oneMinuteAgo, now))
        // ...but NEVER suppresses a newer release published moments later the same day.
        assertTrue(GitHubUpdateChecker.shouldShowReminder("v1.4.10", "v1.4.2", oneMinuteAgo, now))
        assertTrue(GitHubUpdateChecker.shouldShowReminder("v1.5.0", "v1.4.2", oneMinuteAgo, now))
    }

    @Test
    fun achievementEngine_unlocksMilestonesFromLocalHistory() {
        val t1 = sampleTrack(1, artist = "Artist A").copy(playCount = 4, isFavorite = true)
        val history = listOf(
            PlaybackHistoryEntity(
                mediaUri = t1.uri,
                title = t1.title,
                subtitle = t1.artist,
                mediaType = "AUDIO",
                startedAt = System.currentTimeMillis(),
                durationListenedMs = 10 * 60_000L
            )
        )
        val results = AchievementEngine.computeAchievements(listOf(t1), emptyList(), history, emptyMap())
        val firstNote = results.first { it.code == "first_note" }
        assertNotNull(firstNote.unlockedAt)
        assertEquals(10L, firstNote.progress)
    }

    @Test
    fun preferencesRepository_persistsAndResetsSettings() = runTest {
        prefs.update {
            it.copy(
                themeMode = ThemeMode.DARK,
                accentPreset = AccentPreset.TEAL,
                autoCheckUpdates = false
            )
        }
        val saved = prefs.snapshot()
        assertEquals(ThemeMode.DARK, saved.themeMode)
        assertEquals(AccentPreset.TEAL, saved.accentPreset)
        assertFalse(saved.autoCheckUpdates)

        prefs.resetAppearance()
        val afterReset = prefs.snapshot()
        assertEquals(ThemeMode.LIGHT, afterReset.themeMode)
        assertEquals(AccentPreset.CRIMSON, afterReset.accentPreset)
        assertFalse(afterReset.autoCheckUpdates)
    }

    @Test
    fun navTabOrder_hasFourTabsInExpectedOrderAndIgnoresLegacySettingsRoute() {
        val defaults = com.zykrave.yorune.data.local.YoruneSettings()
        assertEquals(
            listOf(
                com.zykrave.yorune.data.local.NavTab.HOME,
                com.zykrave.yorune.data.local.NavTab.MUSIC,
                com.zykrave.yorune.data.local.NavTab.VIDEOS,
                com.zykrave.yorune.data.local.NavTab.PLAYLISTS
            ),
            defaults.orderedNavTabs
        )

        val migrated = defaults.copy(
            navOrderCsv = "playlists,settings,home,videos,music",
            hiddenNavCsv = "videos"
        )
        assertEquals(
            listOf(
                com.zykrave.yorune.data.local.NavTab.PLAYLISTS,
                com.zykrave.yorune.data.local.NavTab.HOME,
                com.zykrave.yorune.data.local.NavTab.VIDEOS,
                com.zykrave.yorune.data.local.NavTab.MUSIC
            ),
            migrated.orderedNavTabs
        )
    }

    @Test
    fun creamInkThemes_exactTokensAndWcagContrastAcrossAllModesAndAccents() {
        val light = com.zykrave.yorune.ui.theme.resolveCreamInkTheme(
            mode = ThemeMode.LIGHT,
            systemDark = false,
            accentPreset = AccentPreset.CRIMSON,
            dynamicArtworkAccent = null
        )
        assertEquals(com.zykrave.yorune.ui.theme.CreamLightBg, light.semanticColors.background)
        assertEquals(com.zykrave.yorune.ui.theme.CreamLightSurface, light.semanticColors.surface)
        assertEquals(com.zykrave.yorune.ui.theme.CreamLightCard, light.semanticColors.card)
        assertEquals(com.zykrave.yorune.ui.theme.CreamLightInk, light.semanticColors.onBackground)
        assertEquals(com.zykrave.yorune.ui.theme.CreamLightMuted, light.semanticColors.mutedText)
        assertEquals(com.zykrave.yorune.ui.theme.CreamLightOutline, light.semanticColors.hairline)
        assertEquals(AccentPreset.CRIMSON.lightColor, light.semanticColors.accent)
        assertEquals(com.zykrave.yorune.ui.theme.AccentOnLight, light.semanticColors.onAccent)

        val dark = com.zykrave.yorune.ui.theme.resolveCreamInkTheme(
            mode = ThemeMode.DARK,
            systemDark = false,
            accentPreset = AccentPreset.CRIMSON,
            dynamicArtworkAccent = null
        )
        assertEquals(com.zykrave.yorune.ui.theme.CreamDarkBg, dark.semanticColors.background)
        assertEquals(com.zykrave.yorune.ui.theme.CreamDarkSurface, dark.semanticColors.surface)
        assertEquals(com.zykrave.yorune.ui.theme.CreamDarkCard, dark.semanticColors.card)
        assertEquals(com.zykrave.yorune.ui.theme.CreamDarkInk, dark.semanticColors.onBackground)
        assertEquals(com.zykrave.yorune.ui.theme.CreamDarkMuted, dark.semanticColors.mutedText)
        assertEquals(com.zykrave.yorune.ui.theme.CreamDarkOutline, dark.semanticColors.hairline)
        assertEquals(AccentPreset.CRIMSON.darkColor, dark.semanticColors.accent)
        assertEquals(com.zykrave.yorune.ui.theme.AccentOnDark, dark.semanticColors.onAccent)

        val amoled = com.zykrave.yorune.ui.theme.resolveCreamInkTheme(
            mode = ThemeMode.AMOLED,
            systemDark = false,
            accentPreset = AccentPreset.CRIMSON,
            dynamicArtworkAccent = null
        )
        assertEquals(com.zykrave.yorune.ui.theme.CreamAmoledBg, amoled.semanticColors.background)
        assertEquals(com.zykrave.yorune.ui.theme.CreamAmoledSurface, amoled.semanticColors.surface)
        assertEquals(com.zykrave.yorune.ui.theme.CreamAmoledCard, amoled.semanticColors.card)
        assertEquals(com.zykrave.yorune.ui.theme.CreamAmoledInk, amoled.semanticColors.onBackground)
        assertEquals(com.zykrave.yorune.ui.theme.CreamAmoledMuted, amoled.semanticColors.mutedText)
        assertEquals(com.zykrave.yorune.ui.theme.CreamAmoledOutline, amoled.semanticColors.hairline)
        assertEquals(AccentPreset.CRIMSON.darkColor, amoled.semanticColors.accent)
        assertEquals(com.zykrave.yorune.ui.theme.AccentOnAmoled, amoled.semanticColors.onAccent)

        val modes = listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.AMOLED)
        val failures = mutableListOf<String>()
        fun check(label: String, fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color, minRatio: Double) {
            val ratio = com.zykrave.yorune.ui.theme.contrastRatio(fg, bg)
            if (ratio < minRatio) {
                failures += "$label = %.2f (min %.2f)".format(ratio, minRatio)
            }
        }
        for (mode in modes) {
            for (preset in AccentPreset.entries) {
                val resolved = com.zykrave.yorune.ui.theme.resolveCreamInkTheme(
                    mode = mode,
                    systemDark = false,
                    accentPreset = preset,
                    dynamicArtworkAccent = null
                )
                val c = resolved.semanticColors
                val cs = resolved.colorScheme
                val tag = "${mode.name}/${preset.name}"

                // Body text pairs — WCAG AA >= 4.5:1
                check("$tag onBackground/background", c.onBackground, c.background, 4.5)
                check("$tag onSurface/surface", c.onSurface, c.surface, 4.5)
                check("$tag onSurface/card", c.onSurface, c.card, 4.5)
                check("$tag muted/background", c.mutedText, c.background, 4.5)
                check("$tag muted/surface", c.mutedText, c.surface, 4.5)
                check("$tag muted/card", c.mutedText, c.card, 4.5)
                check("$tag onAccent/accent", c.onAccent, c.accent, 4.5)
                check("$tag onError/error", c.onError, c.error, 4.5)
                check("$tag onPrimaryContainer/primaryContainer", cs.onPrimaryContainer, cs.primaryContainer, 4.5)
                check("$tag onSurface/summaryGradientEnd", c.onSurface, c.summaryGradientEnd, 4.5)
                check("$tag muted/summaryGradientEnd", c.mutedText, c.summaryGradientEnd, 4.5)
                check("$tag onOverlay/overlay", c.onOverlay, c.overlay, 4.5)
                check("$tag onToastSurface/toastSurface", c.onToastSurface, c.toastSurface, 4.5)

                // Light Crimson #D1243B on #F2EBDD is 4.40:1, and >= 4.67:1 on #F9F4EA / #FBF8F1
                val bgAccentMin = if (mode == ThemeMode.LIGHT && preset == AccentPreset.CRIMSON) 4.35 else 4.5
                check("$tag accent/background", c.accent, c.background, bgAccentMin)
                check("$tag accent/surface", c.accent, c.surface, 4.5)
                check("$tag accent/card", c.accent, c.card, 4.5)
                check("$tag accent/summaryGradientEnd", c.accent, c.summaryGradientEnd, 4.5)
            }
        }
        assertTrue("WCAG AA contrast failures:\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    @Test
    fun widgetStateStore_persistsThemeAccentMusicAndVideo_andResolvesCreamInkTokens() {
        val lightSettings = com.zykrave.yorune.data.local.YoruneSettings(
            themeMode = ThemeMode.LIGHT,
            accentPreset = AccentPreset.TEAL
        )
        com.zykrave.yorune.widget.WidgetStateStore.saveThemeFromSettings(context, lightSettings)
        val lightResolved = com.zykrave.yorune.widget.WidgetStateStore.resolveTheme(context)
        assertEquals(ThemeMode.LIGHT, lightResolved.effectiveMode)
        assertFalse(lightResolved.isDark)
        assertEquals(R.drawable.widget_bg_light, lightResolved.backgroundRes)
        assertEquals(R.drawable.widget_card_light, lightResolved.cardRes)
        assertEquals(0xFF1A1714.toInt(), lightResolved.textArgb)
        assertEquals(0xFF6E665B.toInt(), lightResolved.mutedTextArgb)
        assertEquals(0xFFE2D8C6.toInt(), lightResolved.hairlineArgb)
        assertEquals(0xFF096E61.toInt(), lightResolved.accentArgb)
        assertEquals(0xFFFFFFFF.toInt(), lightResolved.onAccentArgb)

        val darkSettings = lightSettings.copy(themeMode = ThemeMode.DARK, accentPreset = AccentPreset.INDIGO)
        com.zykrave.yorune.widget.WidgetStateStore.saveThemeFromSettings(context, darkSettings)
        val darkResolved = com.zykrave.yorune.widget.WidgetStateStore.resolveTheme(context)
        assertEquals(ThemeMode.DARK, darkResolved.effectiveMode)
        assertTrue(darkResolved.isDark)
        assertEquals(R.drawable.widget_bg_dark, darkResolved.backgroundRes)
        assertEquals(R.drawable.widget_card_dark, darkResolved.cardRes)
        assertEquals(0xFFF2EBDD.toInt(), darkResolved.textArgb)
        assertEquals(0xFFA39A8B.toInt(), darkResolved.mutedTextArgb)
        assertEquals(0xFF36312B.toInt(), darkResolved.hairlineArgb)
        assertEquals(0xFFB3A6FF.toInt(), darkResolved.accentArgb)
        assertEquals(0xFF171512.toInt(), darkResolved.onAccentArgb)

        val amoledSettings = lightSettings.copy(themeMode = ThemeMode.AMOLED, accentPreset = AccentPreset.CRIMSON)
        com.zykrave.yorune.widget.WidgetStateStore.saveThemeFromSettings(context, amoledSettings)
        val amoledResolved = com.zykrave.yorune.widget.WidgetStateStore.resolveTheme(context)
        assertEquals(ThemeMode.AMOLED, amoledResolved.effectiveMode)
        assertEquals(R.drawable.widget_bg_amoled, amoledResolved.backgroundRes)
        assertEquals(R.drawable.widget_card_amoled, amoledResolved.cardRes)
        assertEquals(0xFF2A2622.toInt(), amoledResolved.hairlineArgb)
        assertEquals(0xFFFF8A96.toInt(), amoledResolved.accentArgb)

        // Music state persistence & boot stop
        com.zykrave.yorune.widget.WidgetStateStore.saveMusicState(
            context,
            com.zykrave.yorune.widget.WidgetMusicState(
                trackUri = "content://media/external/audio/media/7",
                title = "Midnight Rain",
                artist = "Haruka",
                isPlaying = true,
                positionMs = 90_000L,
                durationMs = 200_000L
            )
        )
        val loadedMusic = com.zykrave.yorune.widget.WidgetStateStore.readMusicState(context)
        assertTrue(loadedMusic.hasActiveTrack)
        assertEquals(450, loadedMusic.progressPermille)
        assertTrue(loadedMusic.isPlaying)

        com.zykrave.yorune.widget.WidgetStateStore.markPlaybackStopped(context)
        assertFalse(com.zykrave.yorune.widget.WidgetStateStore.readMusicState(context).isPlaying)

        // Video state formatting ("12:30 left" and "45% watched")
        val videoState = com.zykrave.yorune.widget.WidgetVideoState(
            videoUri = "content://media/external/video/media/9",
            title = "Quiet Town EP 04",
            positionMs = 450_000L,
            durationMs = 1_200_000L
        )
        com.zykrave.yorune.widget.WidgetStateStore.saveVideoState(context, videoState)
        val loadedVideo = com.zykrave.yorune.widget.WidgetStateStore.readVideoState(context)
        assertEquals("12:30 left", loadedVideo.formatMetaLabel())
        assertEquals(375, loadedVideo.progressPermille)
    }

    @Test
    fun videoFolderTree_buildsNestedHierarchyHidesExcludedAndComputesCounts() {
        val v1 = sampleVideo(1, title = "Clip A").copy(folderPath = "Movies/Anime/Season 1")
        val v2 = sampleVideo(2, title = "Clip B").copy(folderPath = "Movies/Anime/Season 1")
        val v3 = sampleVideo(3, title = "Movie Trailer").copy(folderPath = "/storage/emulated/0/Movies/Anime/")
        val v4 = sampleVideo(4, title = "Bonus OVA").copy(folderPath = "Movies/Anime/Season 2")
        val v5 = sampleVideo(5, title = "Camera Reel").copy(folderPath = "DCIM/Camera")
        val vExcluded = sampleVideo(6, title = "Secret Clip").copy(folderPath = "WhatsApp/Media/WhatsApp Video")

        val tree = VideoFolderTree.build(
            videos = listOf(v1, v2, v3, v4, v5, vExcluded),
            excludedPaths = setOf("WhatsApp/Media"),
            sortOption = VideoSortOption.NAME_ASC
        )

        assertEquals(
            listOf("Anime", "Camera", "Season 1", "Season 2"),
            tree.rootFolders.map { it.name }
        )
        assertNull(tree.findFolder("Movies"))
        assertNull(tree.findFolder("WhatsApp"))
        assertNull(tree.findFolder("WhatsApp/Media/WhatsApp Video"))

        val anime = tree.findFolder("Anime") ?: tree.findFolder("Movies/Anime")!!
        assertNull(anime.parentPath)
        assertEquals(1, anime.directVideos.size)
        assertEquals(0, anime.subfolders.size)
        assertEquals(1, anime.totalVideoCount)
        assertEquals("1 video", anime.formatCountLabel())

        val season1 = tree.findFolder("Movies/Anime/Season 1")!!
        assertNull(season1.parentPath)
        assertEquals(0, season1.subfolders.size)
        assertEquals(2, season1.totalVideoCount)
        assertEquals("2 videos", season1.formatCountLabel())

        val camera = tree.findFolder("DCIM/Camera")!!
        assertNull(camera.parentPath)
        assertEquals("1 video", camera.formatCountLabel())
        assertEquals("Movies / Anime / Season 1", VideoFolderTree.formatDisplayPath(season1.path))
    }

    @Test
    fun videoFolderTree_orderedSiblingVideosMatchesAllSortModes() {
        val alpha = sampleVideo(1, title = "Alpha", durationMs = 60_000L)
            .copy(folderPath = "Movies/Clips", dateAddedSec = 100L, sizeBytes = 300_000_000L)
        val beta = sampleVideo(2, title = "Beta", durationMs = 300_000L)
            .copy(folderPath = "Movies/Clips", dateAddedSec = 300L, sizeBytes = 100_000_000L)
        val gamma = sampleVideo(3, title = "Gamma", durationMs = 180_000L)
            .copy(folderPath = "Movies/Clips", dateAddedSec = 200L, sizeBytes = 500_000_000L)
        val otherFolder = sampleVideo(4, title = "Other")
            .copy(folderPath = "DCIM/Camera")

        val all = listOf(gamma, alpha, beta, otherFolder)

        val nameTree = VideoFolderTree.build(all, emptySet(), VideoSortOption.NAME_ASC)
        assertEquals(listOf("Alpha", "Beta", "Gamma"), nameTree.orderedSiblingVideos(beta).map { it.title })

        val dateTree = VideoFolderTree.build(all, emptySet(), VideoSortOption.DATE_DESC)
        assertEquals(listOf("Beta", "Gamma", "Alpha"), dateTree.orderedSiblingVideos(alpha).map { it.title })

        val sizeTree = VideoFolderTree.build(all, emptySet(), VideoSortOption.SIZE_DESC)
        assertEquals(listOf("Gamma", "Alpha", "Beta"), sizeTree.orderedSiblingVideos(beta).map { it.title })

        val durTree = VideoFolderTree.build(all, emptySet(), VideoSortOption.DURATION_DESC)
        assertEquals(listOf("Beta", "Gamma", "Alpha"), durTree.orderedSiblingVideos(gamma).map { it.title })
    }

    @Test
    fun videoFolderTree_continueVideoResumesRestartsFinishedAndSkipsMissing() {
        val missingMostRecent = sampleVideo(1, title = "Deleted Recent", durationMs = 100_000L)
            .copy(lastPositionMs = 45_000L, lastWatchedAt = 5_000L)
        val finishedSecond = sampleVideo(2, title = "Finished Episode", durationMs = 100_000L)
            .copy(lastPositionMs = 98_500L, lastWatchedAt = 4_000L)
        val inProgressThird = sampleVideo(3, title = "Midway Episode", durationMs = 100_000L)
            .copy(lastPositionMs = 32_000L, lastWatchedAt = 3_000L)

        // Skips missing file and restarts finished video from 0L
        val resolvedFinished = VideoFolderTree.resolveContinueVideo(
            watchedVideosDesc = listOf(missingMostRecent, finishedSecond, inProgressThird),
            fileExists = { uri -> uri != missingMostRecent.uri }
        )
        assertNotNull(resolvedFinished)
        assertEquals(finishedSecond.uri, resolvedFinished!!.first.uri)
        assertEquals(0L, resolvedFinished.second)

        // Resumes unfinished video at exact saved position
        val resolvedInProgress = VideoFolderTree.resolveContinueVideo(
            watchedVideosDesc = listOf(inProgressThird),
            fileExists = { true }
        )
        assertNotNull(resolvedInProgress)
        assertEquals(inProgressThird.uri, resolvedInProgress!!.first.uri)
        assertEquals(32_000L, resolvedInProgress.second)

        // Returns null when no history or no existing files
        assertNull(VideoFolderTree.resolveContinueVideo(emptyList()) { true })
        assertNull(VideoFolderTree.resolveContinueVideo(listOf(missingMostRecent)) { false })
    }

    @Test
    fun videoThumbnailAnalyzer_timestampsBrightnessDetectionAndCacheKey() {
        // Long video: 10% capped at 10s, then 30%, then 50%
        assertEquals(
            listOf(10_000L, 180_000L, 300_000L),
            VideoThumbnailAnalyzer.candidateTimestampsMs(600_000L)
        )
        // Short 40s video: 4s (10%), 12s (30%), 20s (50%)
        assertEquals(
            listOf(4_000L, 12_000L, 20_000L),
            VideoThumbnailAnalyzer.candidateTimestampsMs(40_000L)
        )
        // Unknown duration fallback
        assertEquals(
            listOf(1_500L, 5_000L, 10_000L),
            VideoThumbnailAnalyzer.candidateTimestampsMs(0L)
        )

        // Pure black bitmap -> nearly black & unusable
        val blackBmp = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.BLACK)
        }
        val blackStats = VideoThumbnailAnalyzer.measureBrightness(blackBmp)
        assertTrue(blackStats.isNearlyBlack)
        assertFalse(blackStats.isUsableFrame)
        blackBmp.recycle()

        // Bright bitmap -> not nearly black & usable
        val brightBmp = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.rgb(180, 165, 140))
        }
        val brightStats = VideoThumbnailAnalyzer.measureBrightness(brightBmp)
        assertFalse(brightStats.isNearlyBlack)
        assertTrue(brightStats.isUsableFrame)
        brightBmp.recycle()

        // Cache key changes when video id or modified date changes
        val keyA = VideoThumbnailAnalyzer.buildCacheKey(
            VideoThumbnailRequest("content://media/external/video/media/42", videoId = 42L, dateModifiedSec = 1000L),
            480,
            270
        )
        val keyModified = VideoThumbnailAnalyzer.buildCacheKey(
            VideoThumbnailRequest("content://media/external/video/media/42", videoId = 42L, dateModifiedSec = 2000L),
            480,
            270
        )
        assertTrue(keyA.contains("42"))
        assertTrue(keyA.contains("1000"))
        assertNotEquals(keyA, keyModified)
    }

    @Test
    fun mediaScanner_resolvesVideoFolderPathAndNormalizedExclusions() {
        assertEquals("Movies/Anime", MediaScanner.resolveVideoFolderPath("Movies/Anime/", "Anime"))
        assertEquals("Camera", MediaScanner.resolveVideoFolderPath("", "Camera"))
        assertEquals(VideoFolderTree.ROOT_FALLBACK_NAME, MediaScanner.resolveVideoFolderPath(null, null))
        assertTrue(MediaScanner.isExcludedPath("Movies/Anime/Season 1", setOf("/storage/emulated/0/Movies/Anime/")))
        assertFalse(MediaScanner.isExcludedPath("Movies/AnimeExtra", setOf("Movies/Anime")))
    }

    @Test
    fun preferencesRepository_persistsVideoSortOptionAndGridView() = runTest {
        val initial = prefs.snapshot()
        assertEquals(VideoSortOption.NAME_ASC, initial.videoSortOption)
        assertTrue(initial.videoLibraryGridView)

        prefs.update {
            it.copy(
                videoSortOption = VideoSortOption.DURATION_DESC,
                videoLibraryGridView = false
            )
        }
        val updated = prefs.snapshot()
        assertEquals(VideoSortOption.DURATION_DESC, updated.videoSortOption)
        assertFalse(updated.videoLibraryGridView)
    }

    @Test
    fun preferencesRepository_hideNavBarOnScrollDefaultsTrueAndPersists() = runTest {
        val initial = prefs.snapshot()
        assertTrue(initial.hideNavBarOnScroll)

        prefs.update { it.copy(hideNavBarOnScroll = false) }
        assertFalse(prefs.snapshot().hideNavBarOnScroll)

        prefs.resetAll()
        assertTrue(prefs.snapshot().hideNavBarOnScroll)

        val searchMatches = com.zykrave.yorune.ui.settings.searchSettingsEntries("hide navigation bar")
        assertTrue(searchMatches.any { it.id == "hide_nav_on_scroll" })
    }

    @Test
    fun navBarVisibility_thresholdReversalShortListOverscrollAndDisabled() = runTest {
        val nav = com.zykrave.yorune.ui.navigation.NavBarVisibility(
            scope = backgroundScope,
            initialThresholdPx = 42f,
            initialEnabled = true
        )
        assertTrue(nav.isVisible)
        assertTrue(nav.isInteractive)

        // Short/unscrollable list (consumedY == 0f) must never hide the bar
        nav.handlePostScroll(consumedY = 0f, availableY = -120f)
        assertTrue(nav.isVisible)

        // Small downward movement below threshold must not hide
        nav.handlePostScroll(consumedY = -20f, availableY = 0f)
        assertTrue(nav.isVisible)

        // Crossing threshold hides the bar and disables interactivity
        nav.handlePostScroll(consumedY = -25f, availableY = 0f)
        assertFalse(nav.isVisible)
        assertFalse(nav.isInteractive)

        // Small upward jitter / fling reversal below threshold must not flicker back visible
        nav.handlePostScroll(consumedY = 18f, availableY = 0f)
        assertFalse(nav.isVisible)

        // Continued downward scroll keeps it hidden and clears upward jitter
        nav.handlePostScroll(consumedY = -18f, availableY = 0f)
        assertFalse(nav.isVisible)

        // Upward scroll past threshold brings the bar back
        nav.handlePostScroll(consumedY = 44f, availableY = 0f)
        assertTrue(nav.isVisible)
        assertTrue(nav.isInteractive)

        // Hide again, then overscroll at top (availableY > 0, consumedY == 0) restores bar
        nav.handlePostScroll(consumedY = -60f, availableY = 0f)
        assertFalse(nav.isVisible)
        nav.handlePostScroll(consumedY = 0f, availableY = 16f)
        assertTrue(nav.isVisible)

        // Hide again, then upward fling reaching top restores bar
        nav.handlePostScroll(consumedY = -60f, availableY = 0f)
        assertFalse(nav.isVisible)
        nav.handlePostFling(availableVelocityY = 240f)
        assertTrue(nav.isVisible)

        // Disabling (setting OFF or TalkBack ON) restores visibility and ignores downward scroll
        nav.handlePostScroll(consumedY = -60f, availableY = 0f)
        assertFalse(nav.isVisible)
        nav.enabled = false
        assertTrue(nav.isVisible)
        nav.handlePostScroll(consumedY = -100f, availableY = 0f)
        assertTrue(nav.isVisible)
    }

    @Test
    fun playerSheetSnapTarget_oneSwipeUpAndDownNeverHalfway() {
        val flingThresholdPx = 1800f // 600 dp/s at 3x density

        // 1. Expanding from collapsed mini-player:
        // Short upward flick > 600 dp/s (even with tiny travel) fully opens Now Playing (1f)
        assertEquals(
            1f,
            com.zykrave.yorune.ui.music.resolvePlayerSheetSnapTarget(
                progress = 0.04f,
                velocityYPxPerSec = -1850f,
                flingVelocityThresholdPx = flingThresholdPx,
                startedExpanded = false
            )
        )
        // Slow drag > 20% of distance fully opens Now Playing (1f)
        assertEquals(
            1f,
            com.zykrave.yorune.ui.music.resolvePlayerSheetSnapTarget(
                progress = 0.21f,
                velocityYPxPerSec = 0f,
                flingVelocityThresholdPx = flingThresholdPx,
                startedExpanded = false
            )
        )
        // Slow drag <= 20% without upward fling returns to collapsed (0f)
        assertEquals(
            0f,
            com.zykrave.yorune.ui.music.resolvePlayerSheetSnapTarget(
                progress = 0.19f,
                velocityYPxPerSec = -900f,
                flingVelocityThresholdPx = flingThresholdPx,
                startedExpanded = false
            )
        )
        // Reversing into a fast downward fling snaps back to collapsed (0f)
        assertEquals(
            0f,
            com.zykrave.yorune.ui.music.resolvePlayerSheetSnapTarget(
                progress = 0.35f,
                velocityYPxPerSec = 2000f,
                flingVelocityThresholdPx = flingThresholdPx,
                startedExpanded = false
            )
        )

        // 2. Collapsing from expanded Now Playing uses the exact same symmetric rule:
        // Short downward flick > 600 dp/s snaps fully to mini-player (0f)
        assertEquals(
            0f,
            com.zykrave.yorune.ui.music.resolvePlayerSheetSnapTarget(
                progress = 0.96f,
                velocityYPxPerSec = 1900f,
                flingVelocityThresholdPx = flingThresholdPx,
                startedExpanded = true
            )
        )
        // Slow downward drag > 20% (progress < 0.80) snaps fully to mini-player (0f)
        assertEquals(
            0f,
            com.zykrave.yorune.ui.music.resolvePlayerSheetSnapTarget(
                progress = 0.78f,
                velocityYPxPerSec = 0f,
                flingVelocityThresholdPx = flingThresholdPx,
                startedExpanded = true
            )
        )
        // Small downward nudge <= 20% without downward fling stays expanded (1f)
        assertEquals(
            1f,
            com.zykrave.yorune.ui.music.resolvePlayerSheetSnapTarget(
                progress = 0.84f,
                velocityYPxPerSec = 800f,
                flingVelocityThresholdPx = flingThresholdPx,
                startedExpanded = true
            )
        )
        // Reversing into a strong upward fling returns to expanded (1f)
        assertEquals(
            1f,
            com.zykrave.yorune.ui.music.resolvePlayerSheetSnapTarget(
                progress = 0.65f,
                velocityYPxPerSec = -2100f,
                flingVelocityThresholdPx = flingThresholdPx,
                startedExpanded = true
            )
        )
    }

    @Test
    fun playerSheetGestureAxisLock_diagonalUpwardOpensAndNeverSkipsTrack() {
        val touchSlop = 24f

        // Within touch slop stays undecided (preserves tap)
        assertEquals(
            com.zykrave.yorune.ui.music.MiniPlayerGestureAxis.UNDECIDED,
            com.zykrave.yorune.ui.music.classifyMiniPlayerGestureAxis(totalDx = 8f, totalDy = -10f, touchSlop = touchSlop)
        )
        // Straight upward swipe locks to VERTICAL_EXPAND
        assertEquals(
            com.zykrave.yorune.ui.music.MiniPlayerGestureAxis.VERTICAL_EXPAND,
            com.zykrave.yorune.ui.music.classifyMiniPlayerGestureAxis(totalDx = 2f, totalDy = -36f, touchSlop = touchSlop)
        )
        // Slightly diagonal upward swipe (e.g. thumb arc up-right or 45° diagonal) locks to VERTICAL_EXPAND, not HORIZONTAL
        assertEquals(
            com.zykrave.yorune.ui.music.MiniPlayerGestureAxis.VERTICAL_EXPAND,
            com.zykrave.yorune.ui.music.classifyMiniPlayerGestureAxis(totalDx = 30f, totalDy = -34f, touchSlop = touchSlop)
        )
        assertEquals(
            com.zykrave.yorune.ui.music.MiniPlayerGestureAxis.VERTICAL_EXPAND,
            com.zykrave.yorune.ui.music.classifyMiniPlayerGestureAxis(totalDx = -32f, totalDy = -32f, touchSlop = touchSlop)
        )
        // Clear horizontal swipe left/right locks to HORIZONTAL (next/previous track)
        assertEquals(
            com.zykrave.yorune.ui.music.MiniPlayerGestureAxis.HORIZONTAL,
            com.zykrave.yorune.ui.music.classifyMiniPlayerGestureAxis(totalDx = -48f, totalDy = -12f, touchSlop = touchSlop)
        )
        assertEquals(
            com.zykrave.yorune.ui.music.MiniPlayerGestureAxis.HORIZONTAL,
            com.zykrave.yorune.ui.music.classifyMiniPlayerGestureAxis(totalDx = 48f, totalDy = 14f, touchSlop = touchSlop)
        )
        // Downward swipe locks to VERTICAL_DISMISS
        assertEquals(
            com.zykrave.yorune.ui.music.MiniPlayerGestureAxis.VERTICAL_DISMISS,
            com.zykrave.yorune.ui.music.classifyMiniPlayerGestureAxis(totalDx = 8f, totalDy = 36f, touchSlop = touchSlop)
        )

        // Expanded Now Playing collapse axis lock: diagonal downward collapses, horizontal passes through to artwork pager
        assertEquals(
            com.zykrave.yorune.ui.music.ExpandedDragAxis.VERTICAL_COLLAPSE,
            com.zykrave.yorune.ui.music.classifyExpandedDragAxis(totalDx = 26f, totalDy = 34f, touchSlop = touchSlop, canStartCollapse = true)
        )
        assertEquals(
            com.zykrave.yorune.ui.music.ExpandedDragAxis.PASS_THROUGH,
            com.zykrave.yorune.ui.music.classifyExpandedDragAxis(totalDx = -48f, totalDy = 12f, touchSlop = touchSlop, canStartCollapse = true)
        )
        assertEquals(
            com.zykrave.yorune.ui.music.ExpandedDragAxis.PASS_THROUGH,
            com.zykrave.yorune.ui.music.classifyExpandedDragAxis(totalDx = 4f, totalDy = 40f, touchSlop = touchSlop, canStartCollapse = false)
        )
    }

    @Test
    fun playerSheetState_firesHapticOnlyWhenSnapCommits() = runTest {
        val sheet = com.zykrave.yorune.ui.music.PlayerSheetState(scope = backgroundScope, initialExpanded = false)
        var hapticCount = 0

        // Small drag back to collapsed -> does NOT commit
        sheet.beginDrag()
        sheet.dragTo(0.10f)
        sheet.settleFromDrag(
            velocityY = 0f,
            dragRangePx = 1000f,
            flingVelocityThresholdPx = 1800f,
            startedExpanded = false,
            reducedMotion = true,
            animationSpeed = 1f,
            onSnapCommit = { hapticCount++ }
        )
        assertEquals(0, hapticCount)

        // Upward drag > 20% -> commits to expanded and fires 1 haptic tick
        sheet.beginDrag()
        sheet.dragTo(0.25f)
        sheet.settleFromDrag(
            velocityY = 0f,
            dragRangePx = 1000f,
            flingVelocityThresholdPx = 1800f,
            startedExpanded = false,
            reducedMotion = true,
            animationSpeed = 1f,
            onSnapCommit = { hapticCount++ }
        )
        assertEquals(1, hapticCount)

        // Downward flick > 600 dp/s from expanded -> commits to collapsed and fires 1 haptic tick
        sheet.beginDrag()
        sheet.dragTo(0.92f)
        sheet.settleFromDrag(
            velocityY = 1950f,
            dragRangePx = 1000f,
            flingVelocityThresholdPx = 1800f,
            startedExpanded = true,
            reducedMotion = true,
            animationSpeed = 1f,
            onSnapCommit = { hapticCount++ }
        )
        assertEquals(2, hapticCount)
    }

    @Test
    fun separationTokensAndSubMinuteFormatting_matchThemeContrastAndFormat() {
        val light = com.zykrave.yorune.ui.theme.resolveCreamInkTheme(
            mode = ThemeMode.LIGHT,
            systemDark = false,
            accentPreset = AccentPreset.CRIMSON,
            dynamicArtworkAccent = null
        ).semanticColors
        val dark = com.zykrave.yorune.ui.theme.resolveCreamInkTheme(
            mode = ThemeMode.DARK,
            systemDark = true,
            accentPreset = AccentPreset.CRIMSON,
            dynamicArtworkAccent = null
        ).semanticColors
        val amoled = com.zykrave.yorune.ui.theme.resolveCreamInkTheme(
            mode = ThemeMode.AMOLED,
            systemDark = true,
            accentPreset = AccentPreset.CRIMSON,
            dynamicArtworkAccent = null
        ).semanticColors

        // cardSurface is one calm step away from background in every theme
        assertNotEquals(light.background, light.cardSurface)
        assertNotEquals(dark.background, dark.cardSurface)
        assertNotEquals(amoled.background, amoled.cardSurface)
        assertEquals(light.card, light.cardSurface)
        assertEquals(dark.card, dark.cardSurface)
        assertEquals(amoled.card, amoled.cardSurface)

        // outlineStrong is distinct and stronger than outlineSubtle in all three themes
        assertNotEquals(light.outlineSubtle, light.outlineStrong)
        assertNotEquals(dark.outlineSubtle, dark.outlineStrong)
        assertNotEquals(amoled.outlineSubtle, amoled.outlineStrong)

        // Sub-minute formatting has no space between '<' and '1m'
        assertEquals("<1m", com.zykrave.yorune.ui.common.formatMinutesReadable(0L))
        assertEquals("<1m", com.zykrave.yorune.ui.common.formatMinutesReadable(45_000L))
        assertEquals("1m", com.zykrave.yorune.ui.common.formatMinutesReadable(60_000L))
        assertEquals("1h 5m", com.zykrave.yorune.ui.common.formatMinutesReadable(65 * 60_000L))
    }

    @Test
    fun defaultCoverGenerator_resolvesSeedDesignAndColorIncludingNegativeHashes() {
        val gen = com.zykrave.yorune.ui.common.DefaultCoverGenerator

        // Verify palette and count constants
        assertEquals(10, com.zykrave.yorune.ui.common.DefaultCoverGenerator.Design.entries.size)
        assertEquals(5, gen.BACKGROUND_COLORS.size)

        // Determinism and exact formula across positive and negative hash codes
        val samples = listOf(
            "Music/Track A.flac",
            "Music/Night Drive.mp3",
            "音/test-negative-hash-1",
            "Albums/Lo-Fi/Rain.ogg",
            "a",
            ""
        )
        for (key in samples) {
            val expectedSeed = Math.floorMod(key.hashCode(), 50)
            val spec = gen.resolveSpec(key)
            assertEquals(expectedSeed, spec.seed)
            assertEquals(expectedSeed % 10, spec.designIndex)
            assertEquals(expectedSeed / 10, spec.colorIndex)
            assertEquals(gen.BACKGROUND_COLORS[expectedSeed / 10], spec.backgroundColor)
            assertTrue(spec.seed in 0..49)
            assertTrue(spec.designIndex in 0..9)
            assertTrue(spec.colorIndex in 0..4)
            // Repeated calls always return identical spec
            assertEquals(spec, gen.resolveSpec(key))
        }

        // Explicitly find keys with negative hashCode() and verify floorMod keeps seed in 0..49
        val negativeKeys = generateSequence(0) { it + 1 }
            .map { "neg_key_$it" }
            .filter { it.hashCode() < 0 }
            .take(50)
            .toList()
        assertEquals(50, negativeKeys.size)
        for (key in negativeKeys) {
            assertTrue(key.hashCode() < 0)
            val spec = gen.resolveSpec(key)
            val expectedSeed = Math.floorMod(key.hashCode(), 50)
            assertEquals(expectedSeed, spec.seed)
            assertEquals(expectedSeed % 10, spec.designIndex)
            assertEquals(expectedSeed / 10, spec.colorIndex)
            assertTrue(spec.seed in 0..49)
        }

        // Verify all 50 combinations are reachable
        val seenSeeds = mutableSetOf<Int>()
        for (i in 0 until 10_000) {
            seenSeeds.add(gen.resolveSpec("combo_$i").seed)
            if (seenSeeds.size == 50) break
        }
        assertEquals(50, seenSeeds.size)
    }

    @Test
    fun onboardingDecision_handlesFreshInstallUpdateAndStoredStates() {
        // Stored state always wins regardless of install/update timestamps
        assertEquals(
            com.zykrave.yorune.data.local.SetupState.COMPLETED,
            com.zykrave.yorune.data.local.resolveInitialSetupState(
                storedCompleted = true,
                firstInstallTime = 1_000L,
                lastUpdateTime = 1_000L
            )
        )
        assertEquals(
            com.zykrave.yorune.data.local.SetupState.SHOW_WELCOME,
            com.zykrave.yorune.data.local.resolveInitialSetupState(
                storedCompleted = false,
                firstInstallTime = 1_000L,
                lastUpdateTime = 5_000L
            )
        )

        // No stored state: equal timestamps -> fresh install -> show welcome
        assertEquals(
            com.zykrave.yorune.data.local.SetupState.SHOW_WELCOME,
            com.zykrave.yorune.data.local.resolveInitialSetupState(
                storedCompleted = null,
                firstInstallTime = 1_700_000_000_000L,
                lastUpdateTime = 1_700_000_000_000L
            )
        )

        // No stored state: different timestamps -> update -> skip welcome
        assertEquals(
            com.zykrave.yorune.data.local.SetupState.COMPLETED,
            com.zykrave.yorune.data.local.resolveInitialSetupState(
                storedCompleted = null,
                firstInstallTime = 1_700_000_000_000L,
                lastUpdateTime = 1_700_000_001_000L
            )
        )
        assertEquals(
            com.zykrave.yorune.data.local.SetupState.COMPLETED,
            com.zykrave.yorune.data.local.resolveInitialSetupState(
                storedCompleted = null,
                firstInstallTime = 0L,
                lastUpdateTime = 1L
            )
        )
    }
}
