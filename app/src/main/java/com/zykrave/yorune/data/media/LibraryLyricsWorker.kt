package com.zykrave.yorune.data.media

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.zykrave.yorune.BuildConfig
import com.zykrave.yorune.YoruneApplication
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.data.local.LyricsEntity
import com.zykrave.yorune.data.media.LibraryLyricsSyncPolicy.LibraryLyricsProgress
import com.zykrave.yorune.data.media.LibraryLyricsSyncPolicy.LibraryLyricsStatus
import com.zykrave.yorune.data.media.LibraryLyricsSyncPolicy.NotFoundRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Persists background library lyrics progress, backoff count, and 30-day / app-version-scoped
 * "not found" cache without altering the Room database schema.
 */
class LibraryLyricsStateStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _progress = MutableStateFlow(loadProgress())
    val progress: StateFlow<LibraryLyricsProgress> = _progress.asStateFlow()

    fun getNotFound(trackUri: String): NotFoundRecord? = synchronized(lock) {
        val map = loadNotFoundMapLocked()
        return map[trackUri]
    }

    fun getNotFoundSnapshot(): Map<String, NotFoundRecord> = synchronized(lock) {
        return loadNotFoundMapLocked()
    }

    fun markNotFound(trackUri: String, nowMs: Long, appVersionCode: Long) = synchronized(lock) {
        val root = try {
            JSONObject(prefs.getString(KEY_NOT_FOUND_JSON, "{}") ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
        val entry = JSONObject().apply {
            put("t", nowMs)
            put("v", appVersionCode)
        }
        root.put(trackUri, entry)
        prefs.edit().putString(KEY_NOT_FOUND_JSON, root.toString()).apply()
    }

    fun getConsecutiveFailures(): Int = prefs.getInt(KEY_CONSECUTIVE_FAILURES, 0)

    fun incrementFailures(): Int {
        val next = getConsecutiveFailures() + 1
        prefs.edit().putInt(KEY_CONSECUTIVE_FAILURES, next).apply()
        return next
    }

    fun resetFailures() {
        prefs.edit().putInt(KEY_CONSECUTIVE_FAILURES, 0).apply()
    }

    fun updateProgress(done: Int, found: Int, total: Int, status: LibraryLyricsStatus) {
        val next = LibraryLyricsProgress(
            done = done.coerceAtLeast(0),
            found = found.coerceAtLeast(0),
            total = total.coerceAtLeast(0),
            status = status
        )
        prefs.edit()
            .putInt(KEY_DONE, next.done)
            .putInt(KEY_FOUND, next.found)
            .putInt(KEY_TOTAL, next.total)
            .putString(KEY_STATUS, next.status.name)
            .apply()
        _progress.value = next
    }

    private fun loadProgress(): LibraryLyricsProgress {
        val statusName = prefs.getString(KEY_STATUS, LibraryLyricsStatus.IDLE.name)
        val status = runCatching { LibraryLyricsStatus.valueOf(statusName.orEmpty()) }
            .getOrDefault(LibraryLyricsStatus.IDLE)
        return LibraryLyricsProgress(
            done = prefs.getInt(KEY_DONE, 0),
            found = prefs.getInt(KEY_FOUND, 0),
            total = prefs.getInt(KEY_TOTAL, 0),
            status = status
        )
    }

    private fun loadNotFoundMapLocked(): Map<String, NotFoundRecord> {
        val raw = prefs.getString(KEY_NOT_FOUND_JSON, null) ?: return emptyMap()
        return try {
            val root = JSONObject(raw)
            val result = HashMap<String, NotFoundRecord>(root.length())
            val keys = root.keys()
            while (keys.hasNext()) {
                val uri = keys.next()
                val obj = root.optJSONObject(uri) ?: continue
                result[uri] = NotFoundRecord(
                    checkedAtMs = obj.optLong("t", 0L),
                    appVersionCode = obj.optLong("v", -1L)
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    companion object {
        private const val PREFS_NAME = "yorune_library_lyrics_state"
        private const val KEY_NOT_FOUND_JSON = "not_found_json"
        private const val KEY_CONSECUTIVE_FAILURES = "consecutive_failures"
        private const val KEY_DONE = "progress_done"
        private const val KEY_FOUND = "progress_found"
        private const val KEY_TOTAL = "progress_total"
        private const val KEY_STATUS = "progress_status"
    }
}

/**
 * Shared local lyrics lookup used by both the active-track observer and [LibraryLyricsWorker]
 * so matching and priority rules stay in one place.
 */
object LocalLyricsResolver {
    data class LocalLyricsMatch(
        val rawLrc: String,
        val source: String
    )

    suspend fun findLocalLyrics(
        context: Context,
        track: AudioTrackEntity,
        folderUri: String?
    ): LocalLyricsMatch? {
        if (!folderUri.isNullOrBlank()) {
            LrcFolderIndex.ensureBuilt(context, folderUri)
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
            val matchedLrcUri = LrcFolderIndex.lookup(context, folderUri, candidates)
            if (matchedLrcUri != null) {
                val lrcText = LrcFolderIndex.readLrcText(context, matchedLrcUri)
                if (!lrcText.isNullOrBlank()) {
                    return LocalLyricsMatch(
                        rawLrc = lrcText,
                        source = LyricsSourcePriority.SOURCE_LRC_FOLDER
                    )
                }
            }
        }

        val embedded = EmbeddedLyricsReader.readLyrics(context, Uri.parse(track.uri))
        if (!embedded.isNullOrBlank()) {
            return LocalLyricsMatch(
                rawLrc = embedded,
                source = LyricsSourcePriority.SOURCE_EMBEDDED
            )
        }
        return null
    }
}

object LibraryLyricsScheduler {
    const val UNIQUE_WORK_NAME = "library_lyrics_download"

    fun enqueueIfEnabled(
        context: Context,
        onlineEnabled: Boolean,
        libraryEnabled: Boolean,
        wifiOnly: Boolean,
        replaceExisting: Boolean = false
    ) {
        if (!onlineEnabled || !libraryEnabled) {
            cancel(context)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<LibraryLyricsWorker>()
            .setConstraints(constraints)
            .build()
        val policy = if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_WORK_NAME, policy, request)
    }

    fun scheduleRetry(
        context: Context,
        wifiOnly: Boolean,
        delayMs: Long
    ) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<LibraryLyricsWorker>()
            .setConstraints(constraints)
            .setInitialDelay(delayMs.coerceAtLeast(1_000L), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(UNIQUE_WORK_NAME)
        val app = context.applicationContext as? YoruneApplication ?: return
        val prev = app.libraryLyricsStateStore.progress.value
        if (prev.status == LibraryLyricsStatus.RUNNING || prev.status == LibraryLyricsStatus.PAUSED_WAITING) {
            app.libraryLyricsStateStore.updateProgress(
                done = prev.done,
                found = prev.found,
                total = prev.total,
                status = LibraryLyricsStatus.IDLE
            )
        }
    }
}

class LibraryLyricsWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as YoruneApplication
        val db = app.database
        val prefs = app.preferences
        val stateStore = app.libraryLyricsStateStore
        val appVersionCode = BuildConfig.VERSION_CODE.toLong()

        val initialSettings = prefs.settingsFlow.first()
        if (!initialSettings.onlineLyricsEnabled || !initialSettings.libraryLyricsDownloadEnabled) {
            val prev = stateStore.progress.value
            stateStore.updateProgress(prev.done, prev.found, prev.total, LibraryLyricsStatus.IDLE)
            return Result.success()
        }

        val tracks = db.audioTrackDao().getAllSnapshot()
            .sortedBy { it.uri }
        val total = tracks.size
        if (total == 0) {
            stateStore.resetFailures()
            stateStore.updateProgress(0, 0, 0, LibraryLyricsStatus.COMPLETED)
            return Result.success()
        }

        var done = 0
        var found = 0
        var didSendNetworkRequest = false
        val nowMs = System.currentTimeMillis()
        val existingLyricsByUri = db.lyricsDao().getAllSnapshot().associateBy { it.trackUri }
        val notFoundSnapshot = stateStore.getNotFoundSnapshot()

        // Count already-finished tracks upfront so progress reflects resume position immediately.
        val pendingTracks = mutableListOf<AudioTrackEntity>()
        for (track in tracks) {
            val existing = existingLyricsByUri[track.uri]
            if (LibraryLyricsSyncPolicy.shouldSkipExistingDbLyrics(existing)) {
                done++
                continue
            }
            if (LibraryLyricsSyncPolicy.shouldSkipNotFound(notFoundSnapshot[track.uri], nowMs, appVersionCode)) {
                done++
                continue
            }
            pendingTracks.add(track)
        }

        stateStore.updateProgress(
            done = done,
            found = found,
            total = total,
            status = if (pendingTracks.isEmpty()) LibraryLyricsStatus.COMPLETED else LibraryLyricsStatus.RUNNING
        )

        if (pendingTracks.isEmpty()) {
            stateStore.resetFailures()
            return Result.success()
        }

        for (track in pendingTracks) {
            if (isStopped) {
                stateStore.updateProgress(done, found, total, LibraryLyricsStatus.IDLE)
                return Result.success()
            }

            val currentSettings = prefs.settingsFlow.first()
            if (!currentSettings.onlineLyricsEnabled || !currentSettings.libraryLyricsDownloadEnabled) {
                stateStore.updateProgress(done, found, total, LibraryLyricsStatus.IDLE)
                return Result.success()
            }

            // Re-check DB right before processing in case playback or user added lyrics meanwhile.
            val existingNow = db.lyricsDao().getLyricsForTrack(track.uri)
            if (LibraryLyricsSyncPolicy.shouldSkipExistingDbLyrics(existingNow)) {
                done++
                stateStore.updateProgress(done, found, total, LibraryLyricsStatus.RUNNING)
                continue
            }

            // Check local .lrc folder and embedded tags using the shared resolver.
            val localMatch = LocalLyricsResolver.findLocalLyrics(
                context = app,
                track = track,
                folderUri = currentSettings.lyricsFolderUri
            )
            if (localMatch != null) {
                val latestBeforeSave = db.lyricsDao().getLyricsForTrack(track.uri)
                if (LyricsSourcePriority.canReplace(latestBeforeSave?.source, localMatch.source)) {
                    val synced = LyricsParser.isSynced(LyricsParser.parse(localMatch.rawLrc))
                    db.lyricsDao().upsert(
                        LyricsEntity(
                            trackUri = track.uri,
                            rawLrc = localMatch.rawLrc,
                            isSynced = synced,
                            offsetMs = latestBeforeSave?.offsetMs ?: 0L,
                            source = localMatch.source
                        )
                    )
                }
                done++
                stateStore.updateProgress(done, found, total, LibraryLyricsStatus.RUNNING)
                continue
            }

            // Polite delay between consecutive LRCLIB requests.
            if (didSendNetworkRequest) {
                delay(LibraryLyricsSyncPolicy.REQUEST_DELAY_MS)
            }
            didSendNetworkRequest = true

            val result = try {
                app.lrclibClient.fetchLyrics(track)
            } catch (ce: CancellationException) {
                throw ce
            }

            when (result) {
                is LrclibResult.Found -> {
                    val latest = db.lyricsDao().getLyricsForTrack(track.uri)
                    if (LyricsSourcePriority.canReplace(latest?.source, LyricsSourcePriority.SOURCE_LRCLIB)) {
                        val synced = LyricsParser.isSynced(LyricsParser.parse(result.rawLyrics))
                        db.lyricsDao().upsert(
                            LyricsEntity(
                                trackUri = track.uri,
                                rawLrc = result.rawLyrics,
                                isSynced = synced,
                                offsetMs = latest?.offsetMs ?: 0L,
                                source = LyricsSourcePriority.SOURCE_LRCLIB
                            )
                        )
                        found++
                    }
                    stateStore.resetFailures()
                    done++
                    stateStore.updateProgress(done, found, total, LibraryLyricsStatus.RUNNING)
                }

                is LrclibResult.NotFound, is LrclibResult.Instrumental -> {
                    stateStore.markNotFound(track.uri, System.currentTimeMillis(), appVersionCode)
                    stateStore.resetFailures()
                    done++
                    stateStore.updateProgress(done, found, total, LibraryLyricsStatus.RUNNING)
                }

                is LrclibResult.Error -> {
                    if (LibraryLyricsSyncPolicy.isRetryableError(result.kind)) {
                        val failures = stateStore.incrementFailures()
                        val delayMs = LibraryLyricsSyncPolicy.computeRetryDelayMs(failures)
                        if (BuildConfig.DEBUG) {
                            Log.d(
                                "LrclibLibrary",
                                "pausing after error=${result.kind} (${result.message}); retry #$failures in ${delayMs / 1000}s"
                            )
                        }
                        stateStore.updateProgress(done, found, total, LibraryLyricsStatus.PAUSED_WAITING)
                        LibraryLyricsScheduler.scheduleRetry(
                            context = app,
                            wifiOnly = currentSettings.libraryLyricsWifiOnly,
                            delayMs = delayMs
                        )
                        return Result.success()
                    } else {
                        // Non-retryable error: skip this track without blocking the rest of the library.
                        done++
                        stateStore.updateProgress(done, found, total, LibraryLyricsStatus.RUNNING)
                    }
                }
            }
        }

        stateStore.resetFailures()
        stateStore.updateProgress(done, found, total, LibraryLyricsStatus.COMPLETED)
        return Result.success()
    }
}
