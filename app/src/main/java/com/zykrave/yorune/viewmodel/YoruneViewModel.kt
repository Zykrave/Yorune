package com.zykrave.yorune.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.palette.graphics.Palette
import com.zykrave.yorune.BuildConfig
import com.zykrave.yorune.YoruneApplication
import com.zykrave.yorune.data.local.AchievementEntity
import com.zykrave.yorune.data.local.AlbumSummary
import com.zykrave.yorune.data.local.ArtistSummary
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.data.local.ChapterSkipMode
import com.zykrave.yorune.data.local.FolderSummary
import com.zykrave.yorune.data.local.GenreSummary
import com.zykrave.yorune.data.local.HomeSection
import com.zykrave.yorune.data.local.LyricsDisplayMode
import com.zykrave.yorune.data.local.LyricsEntity
import com.zykrave.yorune.data.local.NavTab
import com.zykrave.yorune.data.local.PerformanceMode
import com.zykrave.yorune.data.local.PlaybackHistoryEntity
import com.zykrave.yorune.data.local.PlaybackProfileEntity
import com.zykrave.yorune.data.local.PlayerLayoutStyle
import com.zykrave.yorune.data.local.SongViewStyle
import com.zykrave.yorune.data.local.PlaylistEntity
import com.zykrave.yorune.data.local.PlaylistTrackCrossRef
import com.zykrave.yorune.data.local.ScanFolderEntity
import com.zykrave.yorune.data.local.SearchHistoryEntity
import com.zykrave.yorune.data.local.VideoBookmarkEntity
import com.zykrave.yorune.data.local.VideoGestureAction
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.data.local.VideoSortOption
import com.zykrave.yorune.data.local.YoruneSettings
import com.zykrave.yorune.data.media.AvailableRelease
import com.zykrave.yorune.data.media.ChapterNavigation
import com.zykrave.yorune.data.media.ChapterRepository
import com.zykrave.yorune.data.media.EmbeddedLyricsReader
import com.zykrave.yorune.data.media.GitHubUpdateChecker
import com.zykrave.yorune.data.media.LrcFolderIndex
import com.zykrave.yorune.data.media.LrclibResult
import com.zykrave.yorune.data.media.LyricsParser
import com.zykrave.yorune.data.media.LyricsSourcePriority
import com.zykrave.yorune.data.media.RestoreMode
import com.zykrave.yorune.data.media.RestoreSummary
import com.zykrave.yorune.data.media.ScanStatus
import com.zykrave.yorune.data.media.SmartVideoThumbnailFetcher
import com.zykrave.yorune.data.media.SuggestedLyricsFolder
import com.zykrave.yorune.data.media.SuggestedLyricsFolderResolver
import com.zykrave.yorune.data.media.UpdateCheckResult
import com.zykrave.yorune.data.media.VideoChapter
import com.zykrave.yorune.domain.AchievementEngine
import com.zykrave.yorune.domain.EffectivePerformanceTier
import com.zykrave.yorune.domain.PerformanceGovernor
import com.zykrave.yorune.domain.SearchEngine
import com.zykrave.yorune.domain.SearchScope
import com.zykrave.yorune.domain.UnifiedSearchResults
import com.zykrave.yorune.domain.VideoFolderTree
import com.zykrave.yorune.playback.EqualizerState
import com.zykrave.yorune.playback.PlaybackUiState
import com.zykrave.yorune.playback.StoppedPlaybackSnapshot
import com.zykrave.yorune.playback.VideoEngine
import com.zykrave.yorune.playback.VideoPlaybackResourceGate
import com.zykrave.yorune.playback.VideoPlayerHolder
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.common.formatMinutesReadable
import com.zykrave.yorune.ui.video.ChapterSkipSessionTracker
import com.zykrave.yorune.widget.WidgetArtworkLoader
import com.zykrave.yorune.widget.WidgetStateStore
import com.zykrave.yorune.widget.YoruneWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

@Immutable
data class StoppedPlaybackSnackbar(
    val id: Long,
    val message: String
)

@Immutable
data class ActiveVideoSession(
    val video: VideoItemEntity,
    val initialPositionOverrideMs: Long? = null,
    val playlistOverride: List<VideoItemEntity>? = null
)

@Immutable
data class PlaylistListItemUi(
    val playlist: PlaylistEntity,
    val trackCount: Int,
    val coverUri: String?
)

@Immutable
data class VideoBookmarkUi(
    val bookmark: VideoBookmarkEntity,
    val video: VideoItemEntity?,
    val formattedTimestamp: String
)

@Immutable
data class HomeUiState(
    val recentPlayed: List<AudioTrackEntity> = emptyList(),
    val favorites: List<AudioTrackEntity> = emptyList(),
    val recentAdded: List<AudioTrackEntity> = emptyList(),
    val mostPlayed: List<AudioTrackEntity> = emptyList(),
    val continueWatching: List<VideoItemEntity> = emptyList(),
    val recentlyWatched: List<VideoItemEntity> = emptyList(),
    val allVideos: List<VideoItemEntity> = emptyList(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val audioFolders: List<FolderSummary> = emptyList(),
    val totalTracksCount: Int = 0,
    val totalVideosCount: Int = 0,
    val totalAudioMs: Long = 0L,
    val totalVideoMs: Long = 0L,
    val formattedAudioTime: String = "<1m",
    val formattedVideoTime: String = "<1m",
    val unlockedAchievementsCount: Int = 0,
    val totalAchievementsCount: Int = 0,
    val scanStatus: ScanStatus = ScanStatus()
)

private val CALL_RECORDING_FOLDER_SEGMENTS = setOf(
    "call",
    "calls",
    "call recording",
    "call recordings",
    "callrecording",
    "callrecordings",
    "call_recording",
    "call_recordings",
    "call_rec"
)

private val CALL_RECORDING_FILE_PREFIXES = listOf(
    "call recording",
    "call_recording",
    "callrecording"
)

@OptIn(FlowPreview::class)
class YoruneViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as YoruneApplication
    val db = app.database
    val prefs = app.preferences
    val scanner = app.mediaScanner
    val fileManager get() = app.fileManager
    val customCoverStore get() = app.customCoverStore
    val backupManager get() = app.backupRestoreManager
    val updateChecker get() = app.updateChecker
    val lrclibClient get() = app.lrclibClient
    val libraryLyricsProgress: StateFlow<com.zykrave.yorune.data.media.LibraryLyricsSyncPolicy.LibraryLyricsProgress>
        get() = app.libraryLyricsStateStore.progress
    val chapterRepository: ChapterRepository get() = app.chapterRepository
    val playback = app.audioPlaybackManager
    val equalizer = app.equalizerController
    val videoPlayerHolder = VideoPlayerHolder(app.applicationContext)
    val chapterSkipTracker = ChapterSkipSessionTracker()
    private val postFirstFrameStarted = AtomicBoolean(false)

    private val _activeVideoSession = MutableStateFlow<ActiveVideoSession?>(null)
    val activeVideoSession: StateFlow<ActiveVideoSession?> = _activeVideoSession.asStateFlow()

    // Embedded Video Chapters (Engine)
    private val _videoChapters = MutableStateFlow<List<VideoChapter>>(emptyList())
    val videoChapters: StateFlow<List<VideoChapter>> = _videoChapters.asStateFlow()

    private val _currentChapter = MutableStateFlow<VideoChapter?>(null)
    val currentChapter: StateFlow<VideoChapter?> = _currentChapter.asStateFlow()

    private var activeChaptersVideoUri: String? = null
    private var activeChaptersDurationMs: Long = 0L
    private var chapterLoadJob: Job? = null
    private var lastChapterPositionCheckElapsedMs: Long = 0L

    private val initialThemeSnapshot = if (WidgetStateStore.isThemeInitialized(app)) {
        WidgetStateStore.readThemeState(app)
    } else {
        null
    }

    private val _settings = MutableStateFlow(
        if (initialThemeSnapshot != null) {
            YoruneSettings(
                themeMode = initialThemeSnapshot.themeMode,
                accentPreset = initialThemeSnapshot.accentPreset,
                lightAccentPreset = initialThemeSnapshot.lightAccentPreset,
                darkAccentPreset = initialThemeSnapshot.darkAccentPreset,
                usePerThemeAccent = initialThemeSnapshot.usePerThemeAccent,
                reducedMotion = initialThemeSnapshot.reducedMotion
            )
        } else {
            YoruneSettings()
        }
    )
    val settings: StateFlow<YoruneSettings> = _settings.asStateFlow()

    private val _isSettingsLoaded = MutableStateFlow(false)
    val isSettingsLoaded: StateFlow<Boolean> = _isSettingsLoaded.asStateFlow()
    private val _isInitialStateReady = MutableStateFlow(false)
    val isInitialStateReady: StateFlow<Boolean> = _isInitialStateReady.asStateFlow()

    val performanceTier: StateFlow<EffectivePerformanceTier> = settings
        .map { PerformanceGovernor.evaluate(app, it.performanceMode, it.lowRamMode) }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            PerformanceGovernor.evaluate(app, _settings.value.performanceMode, false)
        )

    val playbackState: StateFlow<PlaybackUiState> = playback.state
    val playbackPositionMs: StateFlow<Long> = playback.positionMs
    val equalizerState: StateFlow<EqualizerState> = equalizer.state
    val scanStatus: StateFlow<ScanStatus> = scanner.status
    val customCoverVersion: StateFlow<Long> = app.customCoverStore.version

    private data class LibraryTrackFilter(
        val hideShortEnabled: Boolean,
        val shortMinutes: Int,
        val shortSeconds: Int,
        val hideCallRecordings: Boolean
    )

    private val libraryFilterFlow = settings
        .map {
            LibraryTrackFilter(
                hideShortEnabled = it.hideShortSongsEnabled,
                shortMinutes = it.hideShortSongsMinutes.coerceIn(0, 999),
                shortSeconds = it.hideShortSongsSeconds.coerceIn(0, 59),
                hideCallRecordings = it.hideCallRecordingsEnabled
            )
        }
        .distinctUntilChanged()

    private fun AudioTrackEntity.isCallRecording(): Boolean {
        val folderSegments = folderPath.split('/', '\\')
        for (segment in folderSegments) {
            val normalized = segment.trim().lowercase()
            if (normalized.isNotEmpty() && normalized in CALL_RECORDING_FOLDER_SEGMENTS) {
                return true
            }
        }
        val fileNameLower = displayName.trim().lowercase()
        return CALL_RECORDING_FILE_PREFIXES.any { fileNameLower.startsWith(it) }
    }

    private fun List<AudioTrackEntity>.filterShortSongs(enabled: Boolean, minutes: Int, seconds: Int): List<AudioTrackEntity> {
        if (!enabled) return this
        val thresholdMs = minutes.coerceIn(0, 999) * 60_000L + seconds.coerceIn(0, 59) * 1_000L
        if (thresholdMs <= 0L) return this
        return filter { it.durationMs <= 0L || it.durationMs >= thresholdMs }
    }

    // Music Library Flows (30s keep-alive prevents Room re-query on rapid tab switches)
    val allTracks: StateFlow<List<AudioTrackEntity>> = combine(
        db.audioTrackDao().observeAllTracks(),
        libraryFilterFlow,
        customCoverVersion
    ) { tracks, filter, _ ->
        val withoutCallRecordings = if (filter.hideCallRecordings) {
            tracks.filterNot { it.isCallRecording() }
        } else {
            tracks
        }
        withoutCallRecordings
            .filterShortSongs(filter.hideShortEnabled, filter.shortMinutes, filter.shortSeconds)
            .map { customCoverStore.applyToTrack(it) }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val recentAddedTracks: StateFlow<List<AudioTrackEntity>> = allTracks
        .map { tracks -> tracks.sortedByDescending { it.dateAddedSec }.take(30) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val recentPlayedTracks: StateFlow<List<AudioTrackEntity>> = allTracks
        .map { tracks ->
            tracks.filter { it.lastPlayedAt > 0L }
                .sortedByDescending { it.lastPlayedAt }
                .take(30)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val favoriteTracks: StateFlow<List<AudioTrackEntity>> = allTracks
        .map { tracks -> tracks.filter { it.isFavorite } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val mostPlayedTracks: StateFlow<List<AudioTrackEntity>> = allTracks
        .map { tracks ->
            tracks.filter { it.playCount > 0 }
                .sortedWith(compareByDescending<AudioTrackEntity> { it.playCount }.thenByDescending { it.lastPlayedAt })
                .take(30)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val albums: StateFlow<List<AlbumSummary>> = allTracks
        .map { tracks ->
            tracks.groupBy { it.album to it.artist }
                .map { (key, group) ->
                    AlbumSummary(
                        album = key.first,
                        artist = key.second,
                        albumId = group.first().albumId,
                        year = group.maxOf { it.year },
                        trackCount = group.size,
                        totalDurationMs = group.sumOf { it.durationMs },
                        artworkUri = group.mapNotNull { it.artworkUri }.maxOrNull()
                    )
                }
                .sortedBy { it.album.lowercase() }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val artists: StateFlow<List<ArtistSummary>> = allTracks
        .map { tracks ->
            tracks.groupBy { it.artist }
                .map { (artist, group) ->
                    ArtistSummary(
                        artist = artist,
                        albumCount = group.map { it.album }.distinct().size,
                        trackCount = group.size,
                        artworkUri = group.mapNotNull { it.artworkUri }.maxOrNull()
                    )
                }
                .sortedBy { it.artist.lowercase() }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val genres: StateFlow<List<GenreSummary>> = allTracks
        .map { tracks ->
            tracks.groupBy { it.genre }
                .map { (genre, group) ->
                    GenreSummary(
                        genre = genre,
                        trackCount = group.size
                    )
                }
                .sortedBy { it.genre.lowercase() }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val audioFolders: StateFlow<List<FolderSummary>> = allTracks
        .map { tracks ->
            tracks.groupBy { it.folderPath }
                .map { (path, group) ->
                    FolderSummary(
                        folderPath = path,
                        itemCount = group.size,
                        totalDurationMs = group.sumOf { it.durationMs }
                    )
                }
                .sortedBy { it.folderPath.lowercase() }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())

    private data class ShortVideoFilter(
        val enabled: Boolean,
        val minutes: Int,
        val seconds: Int
    )

    private val shortVideoFilterFlow = settings
        .map {
            ShortVideoFilter(
                enabled = it.hideShortVideosEnabled,
                minutes = it.hideShortVideosMinutes.coerceIn(0, 999),
                seconds = it.hideShortVideosSeconds.coerceIn(0, 59)
            )
        }
        .distinctUntilChanged()

    private fun List<VideoItemEntity>.filterShortVideos(enabled: Boolean, minutes: Int, seconds: Int): List<VideoItemEntity> {
        if (!enabled) return this
        val thresholdMs = minutes.coerceIn(0, 999) * 60_000L + seconds.coerceIn(0, 59) * 1_000L
        if (thresholdMs <= 0L) return this
        return filter { it.durationMs <= 0L || it.durationMs >= thresholdMs }
    }

    // Video Library Flows
    val allVideos: StateFlow<List<VideoItemEntity>> = combine(
        db.videoItemDao().observeAllVideos(),
        shortVideoFilterFlow
    ) { videos, filter ->
        videos.filterShortVideos(filter.enabled, filter.minutes, filter.seconds)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val continueWatchingVideos: StateFlow<List<VideoItemEntity>> = allVideos
        .map { videos ->
            videos.filter { it.lastPositionMs > 2_000L && (it.durationMs == 0L || it.lastPositionMs < it.durationMs - 3_000L) }
                .sortedByDescending { it.lastWatchedAt }
                .take(20)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val recentlyWatchedVideos: StateFlow<List<VideoItemEntity>> = allVideos
        .map { videos ->
            videos.filter { it.lastWatchedAt > 0L }
                .sortedByDescending { it.lastWatchedAt }
                .take(20)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val recentAddedVideos: StateFlow<List<VideoItemEntity>> = allVideos
        .map { videos -> videos.sortedByDescending { it.dateAddedSec }.take(25) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val favoriteVideos: StateFlow<List<VideoItemEntity>> = allVideos
        .map { videos -> videos.filter { it.isFavorite } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val allBookmarks: StateFlow<List<VideoBookmarkEntity>> = db.bookmarkDao().observeAllBookmarks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())

    // Playlists, Profiles, Stats, Folders, Search History
    val playlists: StateFlow<List<PlaylistEntity>> = db.playlistDao().observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val allPlaylistTracks: StateFlow<List<PlaylistTrackCrossRef>> = db.playlistDao().observeAllPlaylistTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val playbackProfiles: StateFlow<List<PlaybackProfileEntity>> = db.playbackProfileDao().observeProfiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val history: StateFlow<List<PlaybackHistoryEntity>> = db.statsAndHistoryDao().observeRecentHistory(200)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val totalAudioMs: StateFlow<Long> = db.statsAndHistoryDao().observeTotalAudioListeningMs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), 0L)
    val totalVideoMs: StateFlow<Long> = db.statsAndHistoryDao().observeTotalVideoWatchMs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), 0L)
    val achievements: StateFlow<List<AchievementEntity>> = db.statsAndHistoryDao().observeAchievements()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val scanFolders: StateFlow<List<ScanFolderEntity>> = db.scanFolderDao().observeScanFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())
    val searchHistory: StateFlow<List<SearchHistoryEntity>> = db.searchHistoryDao().observeSearchHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())

    // Single combined Home snapshot derived off main thread (replaces 14 separate Home collectors/Room queries)
    private val homeBaseMediaFlow = combine(
        allTracks,
        allVideos,
        playlists
    ) { tracks, videos, pls ->
        Triple(tracks, videos, pls)
    }.debounce(60L)

    private val homeStatsFlow = combine(
        totalAudioMs,
        totalVideoMs,
        achievements,
        scanStatus
    ) { audioMs, videoMs, ach, scan ->
        HomeStatsBundle(audioMs, videoMs, ach, scan)
    }

    val homeUiState: StateFlow<HomeUiState> = combine(
        homeBaseMediaFlow,
        homeStatsFlow
    ) { (tracks, videos, pls), stats ->
        val recentPlayed = tracks
            .filter { it.lastPlayedAt > 0L }
            .sortedByDescending { it.lastPlayedAt }
            .take(15)
        val favorites = tracks.filter { it.isFavorite }
        val recentAdded = tracks
            .sortedByDescending { it.dateAddedSec }
            .take(15)
        val mostPlayed = tracks
            .filter { it.playCount > 0 }
            .sortedWith(compareByDescending<AudioTrackEntity> { it.playCount }.thenByDescending { it.lastPlayedAt })
            .take(15)
        val continueWatching = videos
            .filter { it.lastPositionMs > 2_000L && (it.durationMs == 0L || it.lastPositionMs < it.durationMs - 3_000L) }
            .sortedByDescending { it.lastWatchedAt }
            .take(12)
        val recentlyWatched = videos
            .filter { it.lastWatchedAt > 0L }
            .sortedByDescending { it.lastWatchedAt }
            .take(12)
        val folders = tracks
            .groupBy { it.folderPath }
            .entries
            .map { (path, list) ->
                FolderSummary(
                    folderPath = path,
                    itemCount = list.size,
                    totalDurationMs = list.sumOf { it.durationMs }
                )
            }
            .sortedBy { it.folderPath.lowercase() }
            .take(15)

        HomeUiState(
            recentPlayed = recentPlayed,
            favorites = favorites,
            recentAdded = recentAdded,
            mostPlayed = mostPlayed,
            continueWatching = continueWatching,
            recentlyWatched = recentlyWatched,
            allVideos = videos.take(12),
            playlists = pls,
            audioFolders = folders,
            totalTracksCount = tracks.size,
            totalVideosCount = videos.size,
            totalAudioMs = stats.audioMs,
            totalVideoMs = stats.videoMs,
            formattedAudioTime = formatMinutesReadable(stats.audioMs),
            formattedVideoTime = formatMinutesReadable(stats.videoMs),
            unlockedAchievementsCount = stats.achievements.count { it.isUnlocked },
            totalAchievementsCount = stats.achievements.size,
            scanStatus = stats.scan
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), HomeUiState())

    // Precomputed Playlist summaries & resolved tracks map (eliminates O(N*M) filtering in PlaylistsScreen)
    val playlistListItems: StateFlow<List<PlaylistListItemUi>> = combine(
        playlists,
        allPlaylistTracks,
        allTracks
    ) { pls, refs, tracks ->
        val tracksByUri = tracks.associateBy { it.uri }
        val refsByPlaylist = refs.groupBy { it.playlistId }
        pls.map { pl ->
            val plRefs = refsByPlaylist[pl.id].orEmpty()
            val cover = pl.coverUri ?: plRefs.firstOrNull()?.let { tracksByUri[it.trackUri]?.artworkUri }
            PlaylistListItemUi(
                playlist = pl,
                trackCount = plRefs.size,
                coverUri = cover
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())

    val playlistTracksMap: StateFlow<Map<Long, List<AudioTrackEntity>>> = combine(
        allPlaylistTracks,
        allTracks
    ) { refs, tracks ->
        val tracksByUri = tracks.associateBy { it.uri }
        refs.groupBy { it.playlistId }
            .mapValues { (_, list) ->
                list.sortedBy { it.position }.mapNotNull { tracksByUri[it.trackUri] }
            }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyMap())

    // Precomputed Video Bookmarks joined with VideoItemEntity off main thread
    val videoBookmarkItems: StateFlow<List<VideoBookmarkUi>> = combine(
        allBookmarks,
        allVideos
    ) { bookmarks, videos ->
        val videosByUri = videos.associateBy { it.uri }
        bookmarks.map { bm ->
            VideoBookmarkUi(
                bookmark = bm,
                video = videosByUri[bm.videoUri],
                formattedTimestamp = formatDuration(bm.timestampMs)
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())

    // Debounced off-main-thread search pipeline
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    private val _searchScope = MutableStateFlow(SearchScope.UNIFIED)
    val searchScope: StateFlow<SearchScope> = _searchScope.asStateFlow()
    private val _searchFormatFilter = MutableStateFlow("All")
    val searchFormatFilter: StateFlow<String> = _searchFormatFilter.asStateFlow()

    val searchResults: StateFlow<UnifiedSearchResults> = combine(
        _searchQuery.debounce(180L),
        _searchScope,
        _searchFormatFilter,
        allTracks,
        allVideos
    ) { q, scope, fmt, tracks, videos ->
        SearchEngine.search(
            query = q,
            scope = scope,
            formatFilter = fmt.takeIf { it != "All" },
            audioTracks = tracks,
            videos = videos
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(15_000), UnifiedSearchResults())

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateSearchScope(scope: SearchScope) {
        _searchScope.value = scope
    }

    fun updateSearchFormatFilter(format: String) {
        _searchFormatFilter.value = format
    }

    fun observeTrackByUri(uri: String): Flow<AudioTrackEntity?> =
        combine(
            db.audioTrackDao().observeTrackByUri(uri).distinctUntilChanged(),
            customCoverVersion
        ) { track, _ ->
            track?.let { customCoverStore.applyToTrack(it) }
        }

    fun setCustomCover(track: AudioTrackEntity, imageUri: Uri) {
        viewModelScope.launch {
            val saved = customCoverStore.saveCover(track, imageUri)
            if (saved) {
                playback.refreshTrackArtwork(track)
                showToast("Cover updated")
            } else {
                showToast("Could not save cover image")
            }
        }
    }

    fun removeCustomCover(track: AudioTrackEntity) {
        viewModelScope.launch {
            val removed = customCoverStore.removeCover(track)
            if (removed) {
                playback.refreshTrackArtwork(track)
                showToast("Custom cover removed")
            }
        }
    }

    // Cached hierarchical Video Folder Tree built on Dispatchers.Default (debounced on rapid progress updates)
    val videoFolderTree: StateFlow<VideoFolderTree> = combine(
        allVideos.debounce(60L),
        scanFolders,
        settings.map { it.videoSortOption }.distinctUntilChanged()
    ) { videos, folders, sortOption ->
        val excludedPaths = folders.filter { it.isExcluded }.map { it.folderUriOrPath }.toSet()
        VideoFolderTree.build(
            videos = videos,
            excludedPaths = excludedPaths,
            sortOption = sortOption
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), VideoFolderTree.EMPTY)

    // Most recent existing watched video for the Videos tab floating Continue button
    val continuePlayingCandidate: StateFlow<VideoItemEntity?> = combine(
        db.videoItemDao().observeAllWatchedVideos().debounce(120L),
        shortVideoFilterFlow
    ) { watchedList, filter ->
        val filtered = watchedList.filterShortVideos(filter.enabled, filter.minutes, filter.seconds)
        VideoFolderTree.resolveContinueVideo(
            watchedVideosDesc = filtered,
            fileExists = { uri -> WidgetArtworkLoader.isMediaReadable(app, uri) }
        )?.first
    }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), null)

    // Dynamic Artwork Accent Color
    private val _dynamicArtworkColor = MutableStateFlow<Color?>(null)
    val dynamicArtworkColor: StateFlow<Color?> = _dynamicArtworkColor.asStateFlow()

    private val _ambientGlowColor = MutableStateFlow<Color?>(null)
    val ambientGlowColor: StateFlow<Color?> = _ambientGlowColor.asStateFlow()

    // Cream Ink Pill Toast
    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    // Mini-player swipe-down dismiss snackbar ("Playback stopped" + 5s Undo)
    private val _stoppedSnackbar = MutableStateFlow<StoppedPlaybackSnackbar?>(null)
    val stoppedSnackbar: StateFlow<StoppedPlaybackSnackbar?> = _stoppedSnackbar.asStateFlow()
    private var pendingUndoSnapshot: StoppedPlaybackSnapshot? = null
    private var stoppedSnackbarJob: Job? = null

    // GitHub Update Popup
    private val _availableUpdate = MutableStateFlow<AvailableRelease?>(null)
    val availableUpdate: StateFlow<AvailableRelease?> = _availableUpdate.asStateFlow()
    private val _updateStatusMessage = MutableStateFlow("")
    val updateStatusMessage: StateFlow<String> = _updateStatusMessage.asStateFlow()

    // Local Cache Size (bytes)
    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    init {
        observePersistedSettings()
        warmInitialAppState()
        observeSettingsSync()
        observePerformanceTierSync()
        observeStoppedSnackbarAutoClear()
    }

    /**
     * Triggered right after the first frame is posted so startup stays snappy and
     * non-essential services (playback controller restore, achievements sync, widget sync,
     * cache inspection, update checks) never contend with initial frame rendering.
     */
    fun onFirstFrameRendered() {
        if (!postFirstFrameStarted.compareAndSet(false, true)) return
        viewModelScope.launch {
            runCatching { playback.initialize() }
            observeArtworkPalette()
        observeEmbeddedLyrics()
            delay(350L)
            observeAchievementsSync()
            observeWidgetSettingsSync()
            delay(650L)
            refreshCacheSize()
            checkUpdatesOnStartupIfConfigured()
        }
    }

    private fun observePersistedSettings() {
        viewModelScope.launch {
            prefs.settingsFlow.collect { loaded ->
                _settings.value = loaded
                if (!_isSettingsLoaded.value) {
                    _isSettingsLoaded.value = true
                }
            }
        }
    }

    private fun warmInitialAppState() {
        viewModelScope.launch {
            try {
                // Only wait for DataStore settings so splash does not block on full Room scans
                _isSettingsLoaded.first { it }
            } catch (_: Exception) {
                // Never block app startup indefinitely on IO warmup failure
            } finally {
                _isInitialStateReady.value = true
            }
        }
    }

    private fun observePerformanceTierSync() {
        viewModelScope.launch {
            performanceTier
                .map { it.maxConcurrentThumbnailDecodes }
                .distinctUntilChanged()
                .collect { concurrency ->
                    SmartVideoThumbnailFetcher.setMaxConcurrentDecodes(concurrency)
                }
        }
    }

    private fun observeStoppedSnackbarAutoClear() {
        viewModelScope.launch {
            playbackState
                .map { it.currentTrack?.uri }
                .distinctUntilChanged()
                .collect { activeUri ->
                    if (activeUri != null && _stoppedSnackbar.value != null) {
                        stoppedSnackbarJob?.cancel()
                        _stoppedSnackbar.value = null
                        pendingUndoSnapshot = null
                    }
                }
        }
    }

    private fun observeSettingsSync() {
        viewModelScope.launch {
            settings.collect { s ->
                playback.syncSettings(
                    zeroVolumeEnabled = s.zeroVolumeAutoPause,
                    defaultSpeed = s.defaultPlaybackSpeed,
                    crossfadeEnabled = s.crossfadeEnabled,
                    crossfadeSeconds = s.crossfadeSeconds,
                    lowRamMode = s.lowRamMode || s.performanceMode == PerformanceMode.LOW
                )
                equalizer.setLoudnessNormalization(s.volumeNormalization)
            }
        }
    }

    private fun observeWidgetSettingsSync() {
        viewModelScope.launch {
            _isSettingsLoaded.first { it }
            settings
                .map { s ->
                    listOf(
                        s.themeMode,
                        s.accentPreset,
                        s.lightAccentPreset,
                        s.darkAccentPreset,
                        s.customAccentArgb,
                        s.lightCustomAccentArgb,
                        s.darkCustomAccentArgb,
                        s.usePerThemeAccent,
                        s.reducedMotion
                    ) to s
                }
                .distinctUntilChanged { old, new -> old.first == new.first }
                .collect { (_, s) ->
                    withContext(Dispatchers.IO) {
                        YoruneWidgetUpdater.onSettingsChanged(app, s)
                    }
                }
        }
    }

    private val _lyricsFolderAvailable = MutableStateFlow(true)
    val lyricsFolderAvailable: StateFlow<Boolean> = _lyricsFolderAvailable.asStateFlow()

    private val _lyricsFolderCount = MutableStateFlow(-1)
    val lyricsFolderCount: StateFlow<Int> = _lyricsFolderCount.asStateFlow()

    val suggestedLyricsFolder: StateFlow<SuggestedLyricsFolder?> = allTracks
        .map { tracks -> SuggestedLyricsFolderResolver.resolve(tracks) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val lyricsFolderRevision = MutableStateFlow(0)
    private val attemptedEmbeddedLyricsUris = java.util.Collections.synchronizedSet(HashSet<String>())
    private val lrclibFinalAttemptedUris = java.util.Collections.synchronizedSet(HashSet<String>())
    private val lrclibUpgradeAttemptedUris = java.util.Collections.synchronizedSet(HashSet<String>())
    private var embeddedLyricsJob: Job? = null

    fun dismissLyricsFolderPrompt() {
        updateSettings { it.copy(lyricsFolderPromptDismissed = true) }
    }

    fun setLyricsFolder(treeUri: Uri) {
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                treeUri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        attemptedEmbeddedLyricsUris.clear()
        updateSettings { it.copy(lyricsFolderUri = treeUri.toString()) }
        viewModelScope.launch(Dispatchers.IO) {
            val available = LrcFolderIndex.ensureBuilt(
                context = app,
                treeUriStr = treeUri.toString(),
                forceRebuild = true
            )
            _lyricsFolderAvailable.value = available
            _lyricsFolderCount.value = LrcFolderIndex.indexedCount
            attemptedEmbeddedLyricsUris.clear()
            lyricsFolderRevision.value++
        }
    }

    fun clearLyricsFolder() {
        val currentUri = settings.value.lyricsFolderUri
        if (!currentUri.isNullOrBlank()) {
            runCatching {
                app.contentResolver.releasePersistableUriPermission(
                    Uri.parse(currentUri),
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        attemptedEmbeddedLyricsUris.clear()
        updateSettings { it.copy(lyricsFolderUri = null, lyricsFolderPromptDismissed = false) }
        _lyricsFolderAvailable.value = true
        _lyricsFolderCount.value = -1
        viewModelScope.launch(Dispatchers.IO) {
            LrcFolderIndex.ensureBuilt(app, null)
            lyricsFolderRevision.value++
        }
    }

    private fun observeEmbeddedLyrics() {
        viewModelScope.launch {
            settings.map { it.lyricsFolderUri }.distinctUntilChanged().collect { folderUri ->
                attemptedEmbeddedLyricsUris.clear()
                if (folderUri.isNullOrBlank()) {
                    _lyricsFolderAvailable.value = true
                    _lyricsFolderCount.value = -1
                    LrcFolderIndex.ensureBuilt(app, null)
                } else {
                    val available = LrcFolderIndex.ensureBuilt(app, folderUri)
                    _lyricsFolderAvailable.value = available
                    _lyricsFolderCount.value = LrcFolderIndex.indexedCount
                }
                lyricsFolderRevision.value++
            }
        }

        viewModelScope.launch {
            var lastWifiOnly: Boolean? = null
            settings.map { Triple(it.onlineLyricsEnabled, it.libraryLyricsDownloadEnabled, it.libraryLyricsWifiOnly) }
                .distinctUntilChanged()
                .collect { (onlineEnabled, libraryEnabled, wifiOnly) ->
                    val wifiChanged = lastWifiOnly != null && lastWifiOnly != wifiOnly
                    lastWifiOnly = wifiOnly
                    com.zykrave.yorune.data.media.LibraryLyricsScheduler.enqueueIfEnabled(
                        context = app,
                        onlineEnabled = onlineEnabled,
                        libraryEnabled = libraryEnabled,
                        wifiOnly = wifiOnly,
                        replaceExisting = wifiChanged
                    )
                }
        }

        viewModelScope.launch {
            combine(
                settings.map { Triple(it.autoDetectLyrics, it.lyricsFolderUri, it.onlineLyricsEnabled) }.distinctUntilChanged(),
                playbackState.map { it.currentTrack }.distinctUntilChanged { a, b -> a?.uri == b?.uri },
                lyricsFolderRevision
            ) { (autoDetect, folderUri, onlineEnabled), track, _ ->
                Quad(autoDetect, folderUri, onlineEnabled, track)
            }.collect { (autoDetect, folderUri, onlineEnabled, track) ->
                embeddedLyricsJob?.cancel()
                val trackUri = track?.uri ?: return@collect
                if (!autoDetect && !onlineEnabled) return@collect

                embeddedLyricsJob = viewModelScope.launch(Dispatchers.IO) {
                    val existing = db.lyricsDao().getLyricsForTrack(trackUri)
                    if (BuildConfig.DEBUG) {
                        android.util.Log.d(
                            "LrclibLyrics",
                            "track title='${track.title}' artist='${track.artist}' album='${track.album}' durationMs=${track.durationMs} displayName='${track.displayName}' existingSource=${existing?.source} autoDetect=$autoDetect onlineEnabled=$onlineEnabled"
                        )
                    }

                    if (autoDetect && trackUri !in attemptedEmbeddedLyricsUris) {
                        if (!LyricsSourcePriority.shouldRunLocalAutoDetect(existing?.source)) {
                            attemptedEmbeddedLyricsUris.add(trackUri)
                        } else {
                            if (!folderUri.isNullOrBlank()) {
                                // Ensure index is ready before lookup so we never miss due to startup race.
                                val available = LrcFolderIndex.ensureBuilt(app, folderUri)
                                _lyricsFolderAvailable.value = available
                                _lyricsFolderCount.value = LrcFolderIndex.indexedCount

                                val fileBase = track.displayName.substringBeforeLast('.').trim()
                                val artist = track.artist.trim()
                                val title = track.title.trim()
                                val artistTitleRaw = if (
                                    artist.isNotEmpty() &&
                                    !artist.equals("Unknown Artist", ignoreCase = true) &&
                                    title.isNotEmpty()
                                ) {
                                    "$artist - $title"
                                } else {
                                    null
                                }
                                val candidates = listOfNotNull(
                                    fileBase.takeIf { it.isNotEmpty() },
                                    artistTitleRaw
                                )
                                val matchedLrcUri = LrcFolderIndex.lookup(app, folderUri, candidates)
                                _lyricsFolderAvailable.value = LrcFolderIndex.isAvailable
                                _lyricsFolderCount.value = LrcFolderIndex.indexedCount
                                if (matchedLrcUri != null) {
                                    val lrcText = LrcFolderIndex.readLrcText(app, matchedLrcUri)
                                    if (!lrcText.isNullOrBlank()) {
                                        attemptedEmbeddedLyricsUris.add(trackUri)
                                        if (!isActive || playbackState.value.currentTrack?.uri != trackUri) return@launch
                                        val latestExisting = db.lyricsDao().getLyricsForTrack(trackUri)
                                        if (!LyricsSourcePriority.canReplace(latestExisting?.source, LyricsSourcePriority.SOURCE_LRC_FOLDER)) {
                                            return@launch
                                        }
                                        val synced = LyricsParser.isSynced(LyricsParser.parse(lrcText))
                                        db.lyricsDao().upsert(
                                            LyricsEntity(
                                                trackUri = trackUri,
                                                rawLrc = lrcText,
                                                isSynced = synced,
                                                offsetMs = latestExisting?.offsetMs ?: 0L,
                                                source = LyricsSourcePriority.SOURCE_LRC_FOLDER
                                            )
                                        )
                                        return@launch
                                    }
                                }
                            }

                            val currentAfterFolder = db.lyricsDao().getLyricsForTrack(trackUri)
                            if (LyricsSourcePriority.canReplace(currentAfterFolder?.source, LyricsSourcePriority.SOURCE_EMBEDDED)) {
                                val extracted = EmbeddedLyricsReader.readLyrics(app, Uri.parse(trackUri))
                                // Only mark as tried if no folder is set or the folder index is ready & available.
                                if (folderUri.isNullOrBlank() || LrcFolderIndex.isAvailable) {
                                    attemptedEmbeddedLyricsUris.add(trackUri)
                                }
                                if (!extracted.isNullOrBlank()) {
                                    if (!isActive || playbackState.value.currentTrack?.uri != trackUri) return@launch
                                    val latestBeforeSave = db.lyricsDao().getLyricsForTrack(trackUri)
                                    if (LyricsSourcePriority.canReplace(latestBeforeSave?.source, LyricsSourcePriority.SOURCE_EMBEDDED)) {
                                        val synced = LyricsParser.isSynced(LyricsParser.parse(extracted))
                                        db.lyricsDao().upsert(
                                            LyricsEntity(
                                                trackUri = trackUri,
                                                rawLrc = extracted,
                                                isSynced = synced,
                                                offsetMs = latestBeforeSave?.offsetMs ?: 0L,
                                                source = LyricsSourcePriority.SOURCE_EMBEDDED
                                            )
                                        )
                                        return@launch
                                    }
                                }
                            } else {
                                attemptedEmbeddedLyricsUris.add(trackUri)
                            }
                        }
                    }

                    // Online LRCLIB fallback: only after all local sources have been checked and no lyrics exist.
                    if (!onlineEnabled) {
                        if (BuildConfig.DEBUG) {
                            android.util.Log.d("LrclibLyrics", "skip fetch: onlineLyricsEnabled=false for '${track.title}'")
                        }
                        return@launch
                    }
                    if (trackUri in lrclibFinalAttemptedUris) {
                        if (BuildConfig.DEBUG) {
                            android.util.Log.d("LrclibLyrics", "skip fetch: already marked final this session for '${track.title}'")
                        }
                        return@launch
                    }
                    val existingAfterLocal = db.lyricsDao().getLyricsForTrack(trackUri)
                    val canUpgradePlainLrclib = existingAfterLocal != null &&
                        existingAfterLocal.source == LyricsSourcePriority.SOURCE_LRCLIB &&
                        !existingAfterLocal.isSynced &&
                        trackUri !in lrclibUpgradeAttemptedUris

                    if (existingAfterLocal != null && !canUpgradePlainLrclib) {
                        if (BuildConfig.DEBUG) {
                            android.util.Log.d(
                                "LrclibLyrics",
                                "skip fetch: lyrics exist (source=${existingAfterLocal.source}, synced=${existingAfterLocal.isSynced}) for '${track.title}'"
                            )
                        }
                        return@launch
                    }
                    if (!isActive || playbackState.value.currentTrack?.uri != trackUri) return@launch

                    if (canUpgradePlainLrclib) {
                        lrclibUpgradeAttemptedUris.add(trackUri)
                        if (BuildConfig.DEBUG) {
                            android.util.Log.d("LrclibLyrics", "attempting one-time synced upgrade for plain lrclib '${track.title}'")
                        }
                    } else if (BuildConfig.DEBUG) {
                        android.util.Log.d("LrclibLyrics", "starting online fetch for '${track.title}'")
                    }

                    when (val result = lrclibClient.fetchLyrics(track)) {
                        is LrclibResult.Found -> {
                            if (!isActive || playbackState.value.currentTrack?.uri != trackUri) {
                                if (BuildConfig.DEBUG) {
                                    android.util.Log.d("LrclibLyrics", "discarding stale result for '${track.title}' (track changed)")
                                }
                                return@launch
                            }
                            val synced = LyricsParser.isSynced(LyricsParser.parse(result.rawLyrics))
                            val latest = db.lyricsDao().getLyricsForTrack(trackUri)

                            if (canUpgradePlainLrclib) {
                                if (synced && latest != null && latest.source == LyricsSourcePriority.SOURCE_LRCLIB && !latest.isSynced) {
                                    db.lyricsDao().upsert(
                                        LyricsEntity(
                                            trackUri = trackUri,
                                            rawLrc = result.rawLyrics,
                                            isSynced = true,
                                            offsetMs = latest.offsetMs,
                                            source = LyricsSourcePriority.SOURCE_LRCLIB
                                        )
                                    )
                                    if (BuildConfig.DEBUG) {
                                        android.util.Log.d("LrclibLyrics", "upgraded plain lrclib to synced for '${track.title}' id=${result.recordId}")
                                    }
                                } else if (BuildConfig.DEBUG) {
                                    android.util.Log.d("LrclibLyrics", "keeping existing plain lrclib for '${track.title}' (result synced=$synced)")
                                }
                                return@launch
                            }

                            // Re-check database before saving so no local/user lyrics are ever overwritten.
                            if (!LyricsSourcePriority.canReplace(latest?.source, LyricsSourcePriority.SOURCE_LRCLIB)) {
                                if (BuildConfig.DEBUG) {
                                    android.util.Log.d("LrclibLyrics", "discarding online result: existing source=${latest?.source}")
                                }
                                return@launch
                            }
                            db.lyricsDao().upsert(
                                LyricsEntity(
                                    trackUri = trackUri,
                                    rawLrc = result.rawLyrics,
                                    isSynced = synced,
                                    offsetMs = 0L,
                                    source = LyricsSourcePriority.SOURCE_LRCLIB
                                )
                            )
                            if (BuildConfig.DEBUG) {
                                val localSec = track.durationMs / 1000.0
                                val diffStr = result.durationSeconds?.let { "%.2fs".format(it - localSec) } ?: "n/a"
                                android.util.Log.d(
                                    "LrclibLyrics",
                                    "saved lrclib lyrics for '${track.title}' synced=$synced id=${result.recordId} localDur=${"%.2f".format(localSec)}s lrclibDur=${result.durationSeconds}s diff=$diffStr"
                                )
                            }
                        }
                        LrclibResult.NotFound,
                        is LrclibResult.Instrumental -> {
                            if (!canUpgradePlainLrclib) {
                                lrclibFinalAttemptedUris.add(trackUri)
                            }
                            if (BuildConfig.DEBUG) {
                                android.util.Log.d("LrclibLyrics", "marked final ($result) for '${track.title}' (upgrade=$canUpgradePlainLrclib)")
                            }
                        }
                        is LrclibResult.Error -> {
                            if (BuildConfig.DEBUG) {
                                android.util.Log.d("LrclibLyrics", "fetch error (${result.kind}, http=${result.httpCode}): ${result.message}")
                            }
                            // Failures stay silent and may retry next time the track plays (no retry loop).
                        }
                    }
                }
            }
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private fun observeArtworkPalette() {
        viewModelScope.launch {
            combine(
                settings.map { it.dynamicArtworkColors to it.ambientGlow }.distinctUntilChanged(),
                playbackState.map { it.currentTrack?.artworkUri }.distinctUntilChanged()
            ) { (dynamicEnabled, glowEnabled), artUri ->
                Triple(dynamicEnabled, glowEnabled, artUri)
            }.collect { (dynamicEnabled, glowEnabled, artUri) ->
                if ((!dynamicEnabled && !glowEnabled) || artUri.isNullOrBlank()) {
                    _dynamicArtworkColor.value = null
                    _ambientGlowColor.value = null
                } else {
                    val extracted = extractAccentFromArtwork(artUri)
                    _dynamicArtworkColor.value = if (dynamicEnabled) extracted else null
                    _ambientGlowColor.value = if (glowEnabled) extracted else null
                }
            }
        }
    }

    private fun observeAchievementsSync() {
        viewModelScope.launch {
            combine(allTracks, allVideos, history) { tracks, videos, hist ->
                Triple(tracks, videos, hist)
            }
                .debounce(600L)
                .collect { (tracks, videos, hist) ->
                    VideoPlaybackResourceGate.awaitIdle()
                    withContext(Dispatchers.IO) {
                        val existingList = db.statsAndHistoryDao().getAllAchievementsSnapshot()
                        val existing = existingList.associateBy { it.code }
                        val computed = AchievementEngine.computeAchievements(tracks, videos, hist, existing)
                        if (computed.size != existingList.size || computed.any { existing[it.code] != it }) {
                            db.statsAndHistoryDao().upsertAchievements(computed)
                        }
                    }
                }
        }
    }

    private suspend fun extractAccentFromArtwork(artUri: String): Color? = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(artUri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            app.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            var sampleSize = 1
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                while ((bounds.outWidth / sampleSize) > 160 && (bounds.outHeight / sampleSize) > 160) {
                    sampleSize *= 2
                }
            } else {
                sampleSize = 4
            }
            app.contentResolver.openInputStream(uri)?.use { stream ->
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val bmp: Bitmap = BitmapFactory.decodeStream(stream, null, opts) ?: return@withContext null
                val palette = Palette.from(bmp).maximumColorCount(12).generate()
                bmp.recycle()
                val rgb = palette.vibrantSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb
                    ?: palette.mutedSwatch?.rgb
                    ?: return@withContext null
                Color(rgb)
            }
        }.getOrNull()
    }

    fun showToast(message: String) {
        viewModelScope.launch {
            _toastMessage.value = message
            delay(2400L)
            if (_toastMessage.value == message) _toastMessage.value = null
        }
    }

    fun dismissMiniPlayerWithUndo() {
        val snapshot = playback.stopAndDismissMiniPlayer() ?: return
        pendingUndoSnapshot = snapshot
        _toastMessage.value = null
        val snackbarId = System.currentTimeMillis()
        _stoppedSnackbar.value = StoppedPlaybackSnackbar(
            id = snackbarId,
            message = "Playback stopped"
        )
        stoppedSnackbarJob?.cancel()
        stoppedSnackbarJob = viewModelScope.launch {
            delay(5_000L)
            if (_stoppedSnackbar.value?.id == snackbarId) {
                _stoppedSnackbar.value = null
                pendingUndoSnapshot = null
            }
        }
    }

    fun undoStoppedPlayback() {
        stoppedSnackbarJob?.cancel()
        _stoppedSnackbar.value = null
        val snapshot = pendingUndoSnapshot ?: playback.lastStoppedSnapshot ?: return
        pendingUndoSnapshot = null
        playback.restoreFromSnapshot(snapshot, autoPlay = true)
    }

    fun scanLibrary(showNotification: Boolean = true) {
        viewModelScope.launch {
            val res = scanner.scanAll()
            val s = settings.value
            com.zykrave.yorune.data.media.LibraryLyricsScheduler.enqueueIfEnabled(
                context = app,
                onlineEnabled = s.onlineLyricsEnabled,
                libraryEnabled = s.libraryLyricsDownloadEnabled,
                wifiOnly = s.libraryLyricsWifiOnly,
                replaceExisting = false
            )
            if (showNotification) showToast(res.lastScanMessage)
        }
    }

    fun updateSettings(transform: (YoruneSettings) -> YoruneSettings) {
        viewModelScope.launch { prefs.update(transform) }
    }

    fun resetAppearanceSettings() {
        viewModelScope.launch {
            prefs.resetAppearance()
            showToast("Appearance reset to Cream Ink defaults")
        }
    }

    fun resetAllSettings() {
        viewModelScope.launch {
            prefs.resetAll()
            equalizer.reset()
            equalizer.setEnabled(false)
            playback.setSleepTimer(0)
            showToast("All settings restored to defaults")
        }
    }

    fun resetHomeScreenSettings() {
        viewModelScope.launch {
            prefs.update {
                it.copy(
                    homeOrderCsv = HomeSection.entries.joinToString(",") { sec -> sec.id },
                    hiddenHomeCsv = "",
                    homeCompactGrid = false
                )
            }
            showToast("Home screen settings reset")
        }
    }

    fun resetNavigationSettings() {
        viewModelScope.launch {
            prefs.update {
                it.copy(
                    navOrderCsv = NavTab.entries.joinToString(",") { tab -> tab.route },
                    hiddenNavCsv = "",
                    miniPlayerMusicOnly = true,
                    miniPlayerLiquidFill = true,
                    hideNavBarOnScroll = true
                )
            }
            showToast("Navigation settings reset")
        }
    }

    fun resetMusicPlaybackSettings() {
        viewModelScope.launch {
            playback.setSleepTimer(0)
            playback.setPlaybackSpeed(1.0f)
            equalizer.setLoudnessNormalization(false)
            prefs.update {
                it.copy(
                    zeroVolumeAutoPause = true,
                    pauseOnHeadphoneDisconnect = true,
                    autoResumeOnBluetoothReconnect = false,
                    stopPlaybackOnAppClose = true,
                    persistentQueue = true,
                    crossfadeEnabled = true,
                    crossfadeSeconds = 3,
                    volumeNormalization = false,
                    defaultPlaybackSpeed = 1.0f,
                    artworkRotation = false,
                    artworkParallax = true,
                    ambientGlow = false,
                    playerLayout = PlayerLayoutStyle.CREAM_BALANCED
                )
            }
            showToast("Music playback settings reset")
        }
    }

    fun resetEqualizerAndAudioSettings() {
        viewModelScope.launch {
            equalizer.reset()
            equalizer.setEnabled(false)
            equalizer.setLoudnessNormalization(false)
            playback.refreshAudioOutputs()
            prefs.update { it.copy(volumeNormalization = false) }
            showToast("Equalizer & audio settings reset")
        }
    }

    fun resetPlaybackProfilesSettings() {
        viewModelScope.launch(Dispatchers.IO) {
            val customProfiles = db.playbackProfileDao().getAllSnapshot().filterNot { it.isBuiltIn }
            customProfiles.forEach { db.playbackProfileDao().deleteById(it.id) }
            prefs.update { it.copy(activeProfileId = 0L, defaultPlaybackSpeed = 1.0f) }
            withContext(Dispatchers.Main.immediate) {
                equalizer.reset()
                playback.setPlaybackSpeed(1.0f)
            }
            showToast("Playback profiles reset to built-in presets")
        }
    }

    fun resetVideoPlaybackSettings() {
        viewModelScope.launch {
            prefs.update {
                it.copy(
                    zeroVolumeAutoPause = true,
                    videoDefaultHwDecode = true,
                    videoAutoPlayNext = true,
                    videoSkipOpening = ChapterSkipMode.SHOW_BUTTON,
                    videoSkipEnding = ChapterSkipMode.SHOW_BUTTON,
                    videoSkipPreview = ChapterSkipMode.SHOW_BUTTON,
                    videoAutoOrientation = true,
                    videoGyroRotation = true,
                    subtitleFontSizeSp = 18,
                    subtitleColorHex = "#FFFFFF",
                    subtitleBgOpacity = 0.55f
                )
            }
            showToast("Video playback settings reset")
        }
    }

    fun resetGestureSettings() {
        viewModelScope.launch {
            prefs.update {
                it.copy(
                    videoPinchZoom = true,
                    videoDoubleTapLeft = VideoGestureAction.SEEK_BACKWARD,
                    videoDoubleTapRight = VideoGestureAction.SEEK_FORWARD,
                    videoLeftVerticalSwipe = VideoGestureAction.BRIGHTNESS,
                    videoRightVerticalSwipe = VideoGestureAction.VOLUME,
                    videoHorizontalSwipe = VideoGestureAction.SEEK_SCRUB,
                    videoLongPress = VideoGestureAction.SPEED_BOOST
                )
            }
            showToast("Gesture settings reset")
        }
    }

    fun resetLyricsSettings() {
        viewModelScope.launch {
            prefs.update {
                it.copy(
                    lyricsDisplayMode = LyricsDisplayMode.SEPARATE_VIEW,
                    onlineLyricsEnabled = false,
                    libraryLyricsDownloadEnabled = false
                )
            }
            com.zykrave.yorune.data.media.LibraryLyricsScheduler.cancel(app)
            showToast("Lyrics settings reset")
        }
    }

    fun resetLibraryScanSettings() {
        viewModelScope.launch(Dispatchers.IO) {
            db.scanFolderDao().clearAll()
            scanner.scanAll()
            showToast("Folder exclusions cleared & library rescanned")
        }
    }

    fun resetFileManagerSettings() {
        viewModelScope.launch(Dispatchers.IO) {
            val safFolders = db.scanFolderDao().getAllSnapshot().filter { it.storageType == "SAF" }
            safFolders.forEach { db.scanFolderDao().delete(it.folderUriOrPath) }
            showToast("Linked SAF folders reset")
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            val total = computeDirSize(app.cacheDir)
            _cacheSizeBytes.value = total
        }
    }

    fun clearAppCache() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                app.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            }
            _cacheSizeBytes.value = computeDirSize(app.cacheDir)
            showToast("Temporary cache cleared")
        }
    }

    fun resetStorageAndCacheSettings() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                app.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            }
            db.searchHistoryDao().clearAll()
            _cacheSizeBytes.value = computeDirSize(app.cacheDir)
            showToast("Cache and search history cleared")
        }
    }

    fun clearPlaybackHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            db.statsAndHistoryDao().clearHistory()
            showToast("Playback history cleared")
        }
    }

    fun resetNotificationSettings() {
        viewModelScope.launch {
            prefs.update { it.copy(stopPlaybackOnAppClose = true) }
            showToast("Notification settings reset")
        }
    }

    fun resetPerformanceSettings() {
        viewModelScope.launch {
            prefs.update {
                it.copy(
                    performanceMode = PerformanceMode.AUTOMATIC,
                    lowRamMode = false
                )
            }
            showToast("Performance settings reset")
        }
    }

    fun resetAccessibilitySettings() {
        viewModelScope.launch {
            prefs.update {
                it.copy(
                    reducedMotion = false,
                    animationSpeed = 1.0f,
                    subtitleFontSizeSp = 18
                )
            }
            showToast("Accessibility settings reset")
        }
    }

    fun resetLanguageSettings() {
        viewModelScope.launch {
            prefs.update { it.copy(languageCode = "en") }
            showToast("Language reset to English")
        }
    }

    fun resetGitHubUpdateSettings() {
        viewModelScope.launch {
            prefs.update {
                it.copy(
                    autoCheckUpdates = true,
                    lastDismissedReleaseTag = "",
                    lastDismissedReleaseAt = 0L
                )
            }
            _updateStatusMessage.value = ""
            showToast("GitHub update settings reset")
        }
    }

    private fun computeDirSize(dir: java.io.File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { computeDirSize(it) } ?: 0L
    }

    fun toggleTrackFavorite(track: AudioTrackEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val next = !track.isFavorite
            db.audioTrackDao().setFavorite(track.uri, next)
            showToast(if (next) "Added to favorites" else "Removed from favorites")
        }
    }

    fun updateTrackMetadata(
        uri: String,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: Int
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            db.audioTrackDao().updateMetadata(uri, title, artist, album, genre, year)
            showToast("Track metadata updated")
        }
    }

    fun removeTrackFromLibrary(track: AudioTrackEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            db.audioTrackDao().deleteByUri(track.uri)
            YoruneWidgetUpdater.refreshMusicWidgetsAsync(app)
            showToast("Removed from library")
        }
    }

    fun toggleVideoFavorite(video: VideoItemEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val next = !video.isFavorite
            db.videoItemDao().setFavorite(video.uri, next)
            showToast(if (next) "Video favorited" else "Removed from favorites")
        }
    }

    fun saveVideoProgress(video: VideoItemEntity, positionMs: Long, watchedDurationDeltaMs: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.videoItemDao().saveWatchPosition(video.uri, positionMs)
            if (watchedDurationDeltaMs >= 3_000L) {
                db.statsAndHistoryDao().insertHistory(
                    PlaybackHistoryEntity(
                        mediaUri = video.uri,
                        title = video.title,
                        subtitle = video.folderPath.substringAfterLast('/'),
                        mediaType = "VIDEO",
                        startedAt = System.currentTimeMillis(),
                        durationListenedMs = watchedDurationDeltaMs
                    )
                )
            }
            YoruneWidgetUpdater.updateVideoState(
                context = app,
                videoUri = video.uri,
                title = video.title,
                positionMs = positionMs,
                durationMs = video.durationMs
            )
        }
    }

    fun recordVideoOpened(video: VideoItemEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            db.videoItemDao().incrementWatchCount(video.uri)
        }
    }

    fun renameVideoLocally(uri: String, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            db.videoItemDao().renameLocalTitle(uri, newTitle.trim())
            YoruneWidgetUpdater.refreshVideoWidgetsAsync(app)
            showToast("Video renamed")
        }
    }

    fun deleteVideoFromLibrary(uri: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.videoItemDao().deleteByUri(uri)
            YoruneWidgetUpdater.refreshVideoWidgetsAsync(app)
            showToast("Video removed from library")
        }
    }

    fun addVideoBookmark(videoUri: String, timestampMs: Long, label: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.bookmarkDao().insert(
                VideoBookmarkEntity(
                    videoUri = videoUri,
                    timestampMs = timestampMs,
                    label = label.ifBlank { "Bookmark ${formatDuration(timestampMs)}" }
                )
            )
            showToast("Bookmark saved at ${formatDuration(timestampMs)}")
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { db.bookmarkDao().deleteById(id) }
    }

    fun observeBookmarksForVideo(videoUri: String): Flow<List<VideoBookmarkEntity>> =
        db.bookmarkDao().observeBookmarksForVideo(videoUri)

    /**
     * Returns the ordered sibling videos in [video]'s folder using the same sort order
     * the folder page shows. Used by the video player for next/previous navigation.
     */
    fun getOrderedSiblingVideos(video: VideoItemEntity): List<VideoItemEntity> {
        val sortOption = settings.value.videoSortOption
        val tree = videoFolderTree.value
        val fromTree = tree.orderedSiblingVideos(video, sortOption)
        if (fromTree.any { it.uri == video.uri } && (fromTree.size > 1 || tree.findFolder(video.folderPath) != null)) {
            return fromTree
        }
        val normalizedTarget = VideoFolderTree.normalizeFolderPath(video.folderPath)
        val fallbackSiblings = allVideos.value.filter {
            VideoFolderTree.normalizeFolderPath(it.folderPath) == normalizedTarget
        }.let { list ->
            if (list.any { it.uri == video.uri }) list else list + video
        }
        return VideoFolderTree.sortVideos(fallbackSiblings, sortOption)
    }

    fun setVideoSortOption(option: VideoSortOption) {
        updateSettings { it.copy(videoSortOption = option) }
        showToast("Sorted by ${option.label}")
    }

    fun setVideoLibraryGridView(isGrid: Boolean) {
        updateSettings { it.copy(videoLibraryGridView = isGrid) }
    }

    fun setSongViewStyle(style: SongViewStyle) {
        val safeStyle = if (style.isAvailable) style else SongViewStyle.LIST
        viewModelScope.launch { prefs.setSongViewStyle(safeStyle) }
    }

    fun rescanVideoFolder(folderPath: String) {
        val folderName = VideoFolderTree.normalizeFolderPath(folderPath).substringAfterLast('/')
        viewModelScope.launch {
            val count = scanner.scanVideoFolder(folderPath)
            val label = if (count == 1) "1 video" else "$count videos"
            showToast("Rescanned \"$folderName\" ($label)")
        }
    }

    /**
     * Resolves the most recently watched existing video on Dispatchers.IO.
     * Resumes at its saved position, restarts from 0ms if finished, and falls back
     * to the next most recent existing video if a file was deleted externally.
     */
    fun resolveContinueLastVideo(onResolved: (VideoItemEntity, Long) -> Unit) {
        viewModelScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                val watched = db.videoItemDao().getWatchedVideosSnapshot()
                VideoFolderTree.resolveContinueVideo(
                    watchedVideosDesc = watched,
                    fileExists = { uri -> WidgetArtworkLoader.isMediaReadable(app, uri) }
                )
            }
            if (resolved != null) {
                onResolved(resolved.first, resolved.second)
            } else {
                showToast("No recently watched videos available")
            }
        }
    }

    fun observeLyrics(trackUri: String): Flow<LyricsEntity?> = db.lyricsDao().observeLyrics(trackUri)

    fun saveLyrics(trackUri: String, rawLrc: String, offsetMs: Long = 0L, source: String = "editor") {
        viewModelScope.launch(Dispatchers.IO) {
            val synced = LyricsParser.isSynced(LyricsParser.parse(rawLrc))
            db.lyricsDao().upsert(
                LyricsEntity(
                    trackUri = trackUri,
                    rawLrc = rawLrc,
                    isSynced = synced,
                    offsetMs = offsetMs,
                    source = source
                )
            )
            showToast(if (source == "imported") "Lyrics imported" else "Lyrics saved")
        }
    }

    fun createPlaylist(name: String, description: String = "", coverUri: String? = null, initialTracks: List<String> = emptyList()) {
        val clean = name.trim()
        if (clean.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val id = db.playlistDao().insertPlaylist(
                PlaylistEntity(name = clean, description = description.trim(), coverUri = coverUri)
            )
            if (initialTracks.isNotEmpty()) {
                db.playlistDao().replacePlaylistTracks(id, initialTracks)
            }
            showToast("Playlist \"$clean\" created")
        }
    }

    fun updatePlaylist(playlist: PlaylistEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            db.playlistDao().updatePlaylist(playlist.copy(updatedAt = System.currentTimeMillis()))
            showToast("Playlist updated")
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.playlistDao().deletePlaylistById(playlistId)
            showToast("Playlist deleted")
        }
    }

    fun addTracksToPlaylist(playlistId: Long, trackUris: List<String>, skipDuplicates: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = db.playlistDao().getTracksForPlaylistSnapshot(playlistId).map { it.trackUri }
            val toAdd = if (skipDuplicates) trackUris.filterNot { it in existing } else trackUris
            if (toAdd.isEmpty()) {
                showToast("Tracks already in playlist")
                return@launch
            }
            db.playlistDao().replacePlaylistTracks(playlistId, existing + toAdd)
            showToast("Added ${toAdd.size} track(s) to playlist")
        }
    }

    fun replacePlaylistTrackOrder(playlistId: Long, orderedUris: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            db.playlistDao().replacePlaylistTracks(playlistId, orderedUris)
        }
    }

    fun saveQueueAsPlaylist(name: String) {
        val uris = playbackState.value.queue.map { it.uri }
        if (uris.isEmpty()) {
            showToast("Queue is empty")
            return
        }
        createPlaylist(name = name, description = "Saved from active queue", initialTracks = uris)
    }

    fun exportPlaylistAsM3u(playlist: PlaylistEntity): String {
        val trackMap = allTracks.value.associateBy { it.uri }
        val refs = allPlaylistTracks.value.filter { it.playlistId == playlist.id }.sortedBy { it.position }
        return buildString {
            appendLine("#EXTM3U")
            appendLine("#PLAYLIST:${playlist.name}")
            refs.forEach { ref ->
                val t = trackMap[ref.trackUri]
                val sec = (t?.durationMs ?: 0L) / 1000L
                appendLine("#EXTINF:$sec,${t?.artist ?: "Unknown"} - ${t?.title ?: ref.trackUri}")
                appendLine(ref.trackUri)
            }
        }
    }

    fun importM3uPlaylist(name: String, m3uContent: String) {
        val allUris = allTracks.value.map { it.uri }.toSet()
        val matched = m3uContent.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .filter { it in allUris }
            .toList()
        createPlaylist(name = name, description = "Imported M3U (${matched.size} matched)", initialTracks = matched)
    }

    fun applyPlaybackProfile(profile: PlaybackProfileEntity) {
        equalizer.loadFromProfile(
            enabled = profile.eqEnabled,
            bandsCsv = profile.bandLevelsCsv,
            bass = profile.bassBoost,
            treble = profile.trebleBoost,
            normalize = profile.normalizeVolume,
            profileName = profile.name
        )
        playback.setPlaybackSpeed(profile.playbackSpeed)
        updateSettings {
            it.copy(
                activeProfileId = profile.id,
                defaultPlaybackSpeed = profile.playbackSpeed,
                crossfadeSeconds = profile.crossfadeSeconds,
                volumeNormalization = profile.normalizeVolume
            )
        }
        showToast("Profile \"${profile.name}\" active")
    }

    fun saveCurrentAsProfile(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val eq = equalizer.state.value
            val s = settings.value
            db.playbackProfileDao().upsert(
                PlaybackProfileEntity(
                    name = clean,
                    eqEnabled = eq.enabled,
                    bandLevelsCsv = equalizer.serializeBandsCsv(),
                    bassBoost = eq.bassBoostStrength,
                    trebleBoost = (eq.trebleBoostDb * 100f).toInt(),
                    playbackSpeed = playbackState.value.playbackSpeed,
                    crossfadeSeconds = s.crossfadeSeconds,
                    normalizeVolume = eq.loudnessNormalizeEnabled,
                    isBuiltIn = false
                )
            )
            showToast("Saved playback profile \"$clean\"")
        }
    }

    fun deletePlaybackProfile(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.playbackProfileDao().deleteById(id)
            showToast("Profile deleted")
        }
    }

    fun addSafScanFolder(treeUri: Uri, displayName: String) {
        fileManager.persistTreePermission(treeUri)
        viewModelScope.launch(Dispatchers.IO) {
            db.scanFolderDao().upsert(
                ScanFolderEntity(
                    folderUriOrPath = treeUri.toString(),
                    displayName = displayName,
                    storageType = "SAF",
                    isExcluded = false
                )
            )
            scanner.scanAll()
            showToast("Added folder \"$displayName\" & scanned")
        }
    }

    fun toggleFolderExclusion(folderPath: String, exclude: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (exclude) {
                db.scanFolderDao().upsert(
                    ScanFolderEntity(
                        folderUriOrPath = folderPath,
                        displayName = folderPath.substringAfterLast('/'),
                        storageType = "INTERNAL",
                        isExcluded = true
                    )
                )
            } else {
                db.scanFolderDao().delete(folderPath)
            }
            scanner.scanAll()
            showToast(if (exclude) "Folder excluded from library" else "Folder restored to library")
        }
    }

    fun recordSearchQuery(query: String, scope: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        viewModelScope.launch(Dispatchers.IO) {
            db.searchHistoryDao().upsert(SearchHistoryEntity(query = clean, scope = scope))
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            db.searchHistoryDao().clearAll()
            showToast("Search history cleared")
        }
    }

    fun exportBackup(destinationUri: Uri, includeMedia: Boolean, password: String?) {
        viewModelScope.launch {
            runCatching {
                backupManager.exportToUri(destinationUri, includeMedia, password)
            }.onSuccess { ok ->
                showToast(if (ok) "Backup exported successfully" else "Could not write backup file")
            }.onFailure { err ->
                showToast("Backup failed: ${err.localizedMessage ?: "error"}")
            }
        }
    }

    fun restoreBackup(
        sourceUri: Uri,
        password: String?,
        mode: RestoreMode,
        onComplete: (Result<RestoreSummary>) -> Unit
    ) {
        viewModelScope.launch {
            val result = runCatching {
                val bytes = backupManager.readBytesFromUri(sourceUri)
                backupManager.restoreFromBytes(bytes, password, mode)
            }
            result.onSuccess { summary ->
                showToast("Restored ${summary.playlistsRestored} playlists (${summary.mode.name.lowercase()})")
            }.onFailure { err ->
                showToast("Restore failed: ${err.localizedMessage ?: "invalid file or password"}")
            }
            onComplete(result)
        }
    }

    private fun checkUpdatesOnStartupIfConfigured() {
        viewModelScope.launch {
            runCatching {
                delay(2500L)
                val s = prefs.snapshot()
                if (!s.autoCheckUpdates) return@runCatching
                when (val res = updateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        if (GitHubUpdateChecker.shouldShowReminder(
                                releaseTag = res.release.versionTag,
                                lastDismissedTag = s.lastDismissedReleaseTag,
                                lastDismissedAt = s.lastDismissedReleaseAt
                            )
                        ) {
                            _availableUpdate.value = res.release
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    fun checkUpdatesManually() {
        viewModelScope.launch {
            _updateStatusMessage.value = "Checking GitHub Releases..."
            when (val res = updateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _updateStatusMessage.value = "New version ${res.release.versionTag} available"
                    _availableUpdate.value = res.release
                }
                is UpdateCheckResult.UpToDate -> {
                    _updateStatusMessage.value = GitHubUpdateChecker.MSG_UP_TO_DATE
                    showToast(GitHubUpdateChecker.MSG_UP_TO_DATE)
                }
                is UpdateCheckResult.Error -> {
                    _updateStatusMessage.value = res.message
                    showToast(res.message)
                }
            }
        }
    }

    fun dismissUpdateForOneWeek() {
        val rel = _availableUpdate.value ?: return
        _availableUpdate.value = null
        viewModelScope.launch {
            prefs.update {
                it.copy(
                    lastDismissedReleaseTag = rel.versionTag,
                    lastDismissedReleaseAt = System.currentTimeMillis()
                )
            }
        }
    }

    fun openVideoSession(
        video: VideoItemEntity,
        initialPositionOverrideMs: Long? = null,
        playlistOverride: List<VideoItemEntity>? = null
    ) {
        _activeVideoSession.value = ActiveVideoSession(
            video = video,
            initialPositionOverrideMs = initialPositionOverrideMs,
            playlistOverride = playlistOverride
        )
    }

    fun selectSiblingVideoInSession(
        sibling: VideoItemEntity,
        initialPositionOverrideMs: Long? = null
    ) {
        val current = _activeVideoSession.value ?: return
        _activeVideoSession.value = current.copy(
            video = sibling,
            initialPositionOverrideMs = initialPositionOverrideMs
        )
    }

    fun loadChaptersForVideo(videoUri: String, knownDurationMs: Long = 0L) {
        val safeDuration = knownDurationMs.coerceAtLeast(0L)
        if (activeChaptersVideoUri == videoUri) {
            if (safeDuration > 0L && safeDuration != activeChaptersDurationMs) {
                updateVideoDurationForChapters(videoUri, safeDuration)
            }
            return
        }

        chapterLoadJob?.cancel()
        activeChaptersVideoUri = videoUri
        activeChaptersDurationMs = safeDuration
        lastChapterPositionCheckElapsedMs = 0L
        _videoChapters.value = emptyList()
        _currentChapter.value = null

        val parsedUri = runCatching { Uri.parse(videoUri) }.getOrNull() ?: return
        chapterLoadJob = viewModelScope.launch {
            val loaded = chapterRepository.getChapters(parsedUri, activeChaptersDurationMs)
            if (activeChaptersVideoUri != videoUri) return@launch
            _videoChapters.value = loaded
            val pos = videoPlayerHolder.currentPlaybackPositionMs()
            _currentChapter.value = ChapterNavigation.findChapterAtPosition(loaded, pos)
        }
    }

    fun updateVideoDurationForChapters(videoUri: String, durationMs: Long) {
        if (durationMs <= 0L || activeChaptersVideoUri != videoUri) return
        if (activeChaptersDurationMs == durationMs) return
        activeChaptersDurationMs = durationMs

        val parsedUri = runCatching { Uri.parse(videoUri) }.getOrNull() ?: return
        val updated = chapterRepository.applyDurationToCachedChapters(parsedUri, durationMs)
        if (updated != null) {
            _videoChapters.value = updated
            val pos = videoPlayerHolder.currentPlaybackPositionMs()
            _currentChapter.value = ChapterNavigation.findChapterAtPosition(updated, pos)
        }
    }

    /**
     * Updates [currentChapter] from the playback position, throttled to at most ~4 times/sec
     * unless [force] is true (e.g., on explicit seek or chapter jump).
     */
    fun updateCurrentChapterForPosition(positionMs: Long, force: Boolean = false) {
        val chapters = _videoChapters.value
        if (chapters.isEmpty()) {
            if (_currentChapter.value != null) _currentChapter.value = null
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (!force && (now - lastChapterPositionCheckElapsedMs) < CHAPTER_UPDATE_MIN_INTERVAL_MS) {
            return
        }
        lastChapterPositionCheckElapsedMs = now
        val matched = ChapterNavigation.findChapterAtPosition(chapters, positionMs)
        if (_currentChapter.value != matched) {
            _currentChapter.value = matched
        }
    }

    fun seekToChapter(index: Int): Boolean {
        val chapter = _videoChapters.value.getOrNull(index) ?: return false
        if (videoPlayerHolder.engine.value == VideoEngine.VLC) {
            val vlc = videoPlayerHolder.vlcController ?: return false
            vlc.seekTo(chapter.startMs)
        } else {
            val player = videoPlayerHolder.player ?: return false
            player.seekTo(chapter.startMs)
        }
        lastChapterPositionCheckElapsedMs = SystemClock.elapsedRealtime()
        _currentChapter.value = chapter
        return true
    }

    fun nextChapter(): Boolean {
        val chapters = _videoChapters.value
        if (chapters.isEmpty()) return false
        if (videoPlayerHolder.engine.value == VideoEngine.VLC) {
            if (videoPlayerHolder.vlcController == null) return false
        } else if (videoPlayerHolder.player == null) {
            return false
        }
        val pos = videoPlayerHolder.currentPlaybackPositionMs()
        val nextIndex = ChapterNavigation.resolveNextChapterIndex(chapters, pos) ?: return false
        return seekToChapter(nextIndex)
    }

    fun previousChapter(): Boolean {
        val chapters = _videoChapters.value
        if (chapters.isEmpty()) return false
        if (videoPlayerHolder.engine.value == VideoEngine.VLC) {
            if (videoPlayerHolder.vlcController == null) return false
        } else if (videoPlayerHolder.player == null) {
            return false
        }
        val pos = videoPlayerHolder.currentPlaybackPositionMs()
        val targetIndex = ChapterNavigation.resolvePreviousChapterIndex(chapters, pos) ?: return false
        return seekToChapter(targetIndex)
    }

    private fun clearChapterState() {
        chapterLoadJob?.cancel()
        chapterLoadJob = null
        activeChaptersVideoUri = null
        activeChaptersDurationMs = 0L
        lastChapterPositionCheckElapsedMs = 0L
        _videoChapters.value = emptyList()
        _currentChapter.value = null
    }

    fun closeVideoSession() {
        _activeVideoSession.value = null
        clearChapterState()
        chapterSkipTracker.clearSession()
        videoPlayerHolder.releaseSession()
    }

    fun clearUpdateDialog() {
        _availableUpdate.value = null
    }

    override fun onCleared() {
        clearChapterState()
        videoPlayerHolder.releaseSession()
        super.onCleared()
    }

    private data class HomeStatsBundle(
        val audioMs: Long,
        val videoMs: Long,
        val achievements: List<AchievementEntity>,
        val scan: ScanStatus
    )

    companion object {
        private const val CHAPTER_UPDATE_MIN_INTERVAL_MS = 250L
    }
}
