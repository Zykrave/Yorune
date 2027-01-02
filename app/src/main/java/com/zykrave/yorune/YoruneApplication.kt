package com.zykrave.yorune

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.zykrave.yorune.data.local.YoruneDatabase
import com.zykrave.yorune.data.local.YorunePreferencesRepository
import com.zykrave.yorune.data.media.AudioArtworkFetcher
import com.zykrave.yorune.data.media.AudioArtworkKeyer
import com.zykrave.yorune.data.media.BackupRestoreManager
import com.zykrave.yorune.data.media.ChapterRepository
import com.zykrave.yorune.data.media.CustomCoverStore
import com.zykrave.yorune.data.media.FileManagerRepository
import com.zykrave.yorune.data.media.GitHubUpdateChecker
import com.zykrave.yorune.data.media.LibraryLyricsStateStore
import com.zykrave.yorune.data.media.LrclibClient
import com.zykrave.yorune.data.media.MediaScanner
import com.zykrave.yorune.data.media.SmartVideoThumbnailFetcher
import com.zykrave.yorune.data.media.VideoThumbnailKeyer
import com.zykrave.yorune.playback.AudioPlaybackManager
import com.zykrave.yorune.playback.EqualizerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class YoruneApplication : Application(), ImageLoaderFactory {

    lateinit var database: YoruneDatabase
        private set
    lateinit var preferences: YorunePreferencesRepository
        private set
    lateinit var mediaScanner: MediaScanner
        private set
    val fileManager: FileManagerRepository by lazy { FileManagerRepository(this) }
    val customCoverStore: CustomCoverStore by lazy { CustomCoverStore(this) }
    val backupRestoreManager: BackupRestoreManager by lazy {
        BackupRestoreManager(this, database, preferences)
    }
    val updateChecker: GitHubUpdateChecker by lazy { GitHubUpdateChecker() }
    val lrclibClient: LrclibClient by lazy { LrclibClient() }
    val libraryLyricsStateStore: LibraryLyricsStateStore by lazy { LibraryLyricsStateStore(this) }
    val chapterRepository: ChapterRepository by lazy { ChapterRepository(this) }
    lateinit var equalizerController: EqualizerController
        private set
    lateinit var audioPlaybackManager: AudioPlaybackManager
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        database = YoruneDatabase.getInstance(this)
        preferences = YorunePreferencesRepository(this)
        mediaScanner = MediaScanner(this, database)
        equalizerController = EqualizerController()
        audioPlaybackManager = AudioPlaybackManager(
            context = this,
            db = database,
            prefs = preferences,
            equalizerController = equalizerController,
            customCoverStore = customCoverStore
        )

        // Seed built-in playback profiles once on first launch (off main thread)
        appScope.launch {
            if (database.playbackProfileDao().getAllSnapshot().isEmpty()) {
                database.playbackProfileDao().upsertAll(YoruneDatabase.DEFAULT_PROFILES)
            }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun newImageLoader(): ImageLoader {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val lowRam = am?.isLowRamDevice == true
        return ImageLoader.Builder(this)
            .components {
                add(AudioArtworkKeyer())
                add(AudioArtworkFetcher.Factory(lowRam = lowRam))
                add(VideoThumbnailKeyer())
                add(SmartVideoThumbnailFetcher.Factory(lowRam = lowRam))
                add(VideoFrameDecoder.Factory())
            }
            .dispatcher(Dispatchers.IO.limitedParallelism(if (lowRam) 2 else 4))
            .allowRgb565(true)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(if (lowRam) 0.12 else 0.22)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("yorune_artwork_cache"))
                    .maxSizeBytes(if (lowRam) 32L * 1024 * 1024 else 96L * 1024 * 1024)
                    .build()
            }
            .crossfade(if (lowRam) 0 else 120)
            .build()
    }
}
