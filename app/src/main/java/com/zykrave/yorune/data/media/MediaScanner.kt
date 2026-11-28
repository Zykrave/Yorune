package com.zykrave.yorune.data.media

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import androidx.documentfile.provider.DocumentFile
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.data.local.YoruneDatabase
import com.zykrave.yorune.domain.VideoFolderTree
import com.zykrave.yorune.playback.VideoPlaybackResourceGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Immutable
data class ScanStatus(
    val isScanning: Boolean = false,
    val scannedAudioCount: Int = 0,
    val scannedVideoCount: Int = 0,
    val duplicateCount: Int = 0,
    val lastScanMessage: String = ""
)

class MediaScanner(
    private val context: Context,
    private val db: YoruneDatabase
) {
    private val _status = MutableStateFlow(ScanStatus())
    val status: StateFlow<ScanStatus> = _status.asStateFlow()
    private val scanMutex = Mutex()

    companion object {
        val SUPPORTED_AUDIO_EXTENSIONS = setOf("mp3", "flac", "wav", "aac", "ogg", "m4a", "opus", "wma")
        val SUPPORTED_VIDEO_EXTENSIONS = setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "ts")

        fun isAudioFileName(name: String): Boolean {
            val ext = name.substringAfterLast('.', "").lowercase()
            return ext in SUPPORTED_AUDIO_EXTENSIONS
        }

        fun isVideoFileName(name: String): Boolean {
            val ext = name.substringAfterLast('.', "").lowercase()
            return ext in SUPPORTED_VIDEO_EXTENSIONS
        }

        fun detectDuplicatesByKey(tracks: List<AudioTrackEntity>): List<AudioTrackEntity> {
            val grouped = tracks.groupBy { "${it.title.lowercase().trim()}|${it.artist.lowercase().trim()}|${it.durationMs / 1000}" }
            return grouped.values.filter { it.size > 1 }.flatten()
        }

        fun resolveVideoFolderPath(relativePath: String?, bucketDisplayName: String?): String {
            val cleanRel = relativePath
                ?.replace('\\', '/')
                ?.trim()
                ?.trim('/')
                ?.split('/')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && it != "." }
                ?.joinToString("/")
                .orEmpty()
            if (cleanRel.isNotBlank()) return cleanRel

            val cleanBucket = bucketDisplayName
                ?.replace('\\', '/')
                ?.trim()
                ?.trim('/')
                .orEmpty()
            if (cleanBucket.isNotBlank() && cleanBucket != "0") return cleanBucket

            return VideoFolderTree.ROOT_FALLBACK_NAME
        }

        private fun normalizeForExclusion(path: String): String {
            if (path.isBlank()) return ""
            return VideoFolderTree.normalizeFolderPath(path).lowercase()
        }

        fun isExcludedPath(folderPath: String, excludedFolders: Set<String>): Boolean {
            if (excludedFolders.isEmpty()) return false
            val normalized = normalizeForExclusion(folderPath)
            if (normalized.isEmpty()) return false
            return excludedFolders.any { ex ->
                val cleanEx = normalizeForExclusion(ex)
                cleanEx.isNotBlank() && (normalized == cleanEx || normalized.startsWith("$cleanEx/"))
            }
        }
    }

    suspend fun scanAll(): ScanStatus = scanMutex.withLock {
        withContext(Dispatchers.IO) {
            VideoPlaybackResourceGate.awaitIdle()
            _status.value = _status.value.copy(isScanning = true, lastScanMessage = "Scanning local media...")
            val existingAudio = db.audioTrackDao().getAllSnapshot().associateBy { it.uri }
            val existingVideos = db.videoItemDao().getAllSnapshot().associateBy { it.uri }
            val folders = db.scanFolderDao().getAllSnapshot()
            val excludedPaths = folders.filter { it.isExcluded }.map { it.folderUriOrPath }.toSet()
            val safIncludeFolders = folders.filter { !it.isExcluded && it.folderUriOrPath.startsWith("content://") }

            val discoveredAudio = linkedMapOf<String, AudioTrackEntity>()
            val discoveredVideos = linkedMapOf<String, VideoItemEntity>()
            val mediaStoreVideoFingerprints = hashSetOf<String>()
            var videoQuerySucceeded = false

            // 1. MediaStore Audio
            runCatching {
                queryMediaStoreAudio(existingAudio, excludedPaths).forEach { track ->
                    discoveredAudio[track.uri] = track
                }
            }

            // 2. MediaStore Video
            runCatching {
                queryMediaStoreVideo(existingVideos, excludedPaths).forEach { video ->
                    discoveredVideos[video.uri] = video
                    mediaStoreVideoFingerprints.add(videoFingerprint(video.folderPath, video.displayName, video.sizeBytes))
                }
                videoQuerySucceeded = true
            }

            // 3. SAF Granted Folders (Internal / SD Card / USB OTG)
            safIncludeFolders.forEach { folder ->
                runCatching {
                    val treeUri = Uri.parse(folder.folderUriOrPath)
                    val root = DocumentFile.fromTreeUri(context, treeUri)
                    if (root != null && root.canRead()) {
                        val rootLabel = VideoFolderTree.normalizeFolderPath(folder.displayName)
                        walkSafFolder(
                            dir = root,
                            folderLabel = rootLabel,
                            includeAudio = folder.includeAudio,
                            includeVideo = folder.includeVideo,
                            excludedPaths = excludedPaths,
                            existingAudio = existingAudio,
                            existingVideos = existingVideos,
                            mediaStoreVideoFingerprints = mediaStoreVideoFingerprints,
                            audioOut = discoveredAudio,
                            videoOut = discoveredVideos,
                            depth = 0
                        )
                        videoQuerySucceeded = true
                    }
                }
            }

            VideoPlaybackResourceGate.awaitIdle()
            val audioList = discoveredAudio.values.toList()
            val videoList = discoveredVideos.values.toList()

            // Only mutate Room when entries were actually added, updated, or removed
            if (audioList.isNotEmpty()) {
                val changedAudio = audioList.filter { existingAudio[it.uri] != it }
                if (changedAudio.isNotEmpty()) {
                    db.audioTrackDao().upsertAll(changedAudio)
                }
                val hasRemovedAudio = existingAudio.keys.any { it !in discoveredAudio }
                if (hasRemovedAudio) {
                    db.audioTrackDao().pruneMissing(discoveredAudio.keys.toList())
                }
            }
            if (videoList.isNotEmpty()) {
                val changedVideos = videoList.filter { existingVideos[it.uri] != it }
                if (changedVideos.isNotEmpty()) {
                    db.videoItemDao().upsertAll(changedVideos)
                }
                val hasRemovedVideos = existingVideos.keys.any { it !in discoveredVideos }
                if (hasRemovedVideos) {
                    db.videoItemDao().pruneMissing(discoveredVideos.keys.toList())
                }
            } else if (videoQuerySucceeded && existingVideos.isNotEmpty()) {
                db.videoItemDao().clearAll()
            }

            val duplicates = detectDuplicatesByKey(audioList).size
            val result = ScanStatus(
                isScanning = false,
                scannedAudioCount = audioList.size,
                scannedVideoCount = videoList.size,
                duplicateCount = duplicates,
                lastScanMessage = "Indexed ${audioList.size} songs and ${videoList.size} videos"
            )
            _status.value = result
            result
        }
    }

    /**
     * Rescans only the videos belonging to [targetFolderPath] and its nested subfolders
     * (covering both MediaStore and any granted SAF folder matching that path).
     */
    suspend fun scanVideoFolder(targetFolderPath: String): Int = withContext(Dispatchers.IO) {
        VideoPlaybackResourceGate.awaitIdle()
        val cleanTarget = VideoFolderTree.normalizeFolderPath(targetFolderPath)
        val cleanTargetLower = cleanTarget.lowercase()
        val existingVideosList = db.videoItemDao().getAllSnapshot()
        val existingVideos = existingVideosList.associateBy { it.uri }
        val folders = db.scanFolderDao().getAllSnapshot()
        val excludedPaths = folders.filter { it.isExcluded }.map { it.folderUriOrPath }.toSet()
        val safIncludeFolders = folders.filter { !it.isExcluded && it.folderUriOrPath.startsWith("content://") }

        val discoveredInSubtree = linkedMapOf<String, VideoItemEntity>()
        val mediaStoreFingerprints = hashSetOf<String>()

        fun matchesSubtree(path: String): Boolean {
            val p = VideoFolderTree.normalizeFolderPath(path).lowercase()
            return p == cleanTargetLower || p.startsWith("$cleanTargetLower/")
        }

        runCatching {
            queryMediaStoreVideo(existingVideos, excludedPaths)
                .filter { matchesSubtree(it.folderPath) }
                .forEach { video ->
                    discoveredInSubtree[video.uri] = video
                    mediaStoreFingerprints.add(videoFingerprint(video.folderPath, video.displayName, video.sizeBytes))
                }
        }

        val dummyAudio = linkedMapOf<String, AudioTrackEntity>()
        safIncludeFolders.forEach { folder ->
            val rootLabel = VideoFolderTree.normalizeFolderPath(folder.displayName)
            val rootLower = rootLabel.lowercase()
            val overlaps = rootLower == cleanTargetLower ||
                cleanTargetLower.startsWith("$rootLower/") ||
                rootLower.startsWith("$cleanTargetLower/")
            if (overlaps && folder.includeVideo) {
                runCatching {
                    val treeUri = Uri.parse(folder.folderUriOrPath)
                    val root = DocumentFile.fromTreeUri(context, treeUri)
                    if (root != null && root.canRead()) {
                        val safDiscovered = linkedMapOf<String, VideoItemEntity>()
                        walkSafFolder(
                            dir = root,
                            folderLabel = rootLabel,
                            includeAudio = false,
                            includeVideo = true,
                            excludedPaths = excludedPaths,
                            existingAudio = emptyMap(),
                            existingVideos = existingVideos,
                            mediaStoreVideoFingerprints = mediaStoreFingerprints,
                            audioOut = dummyAudio,
                            videoOut = safDiscovered,
                            depth = 0
                        )
                        safDiscovered.values
                            .filter { matchesSubtree(it.folderPath) }
                            .forEach { discoveredInSubtree[it.uri] = it }
                    }
                }
            }
        }

        val previousInSubtree = existingVideosList.filter { matchesSubtree(it.folderPath) }
        val activeUris = discoveredInSubtree.keys
        if (discoveredInSubtree.isNotEmpty()) {
            db.videoItemDao().upsertAll(discoveredInSubtree.values.toList())
        }
        previousInSubtree.forEach { old ->
            if (old.uri !in activeUris) {
                db.videoItemDao().deleteByUri(old.uri)
            }
        }
        discoveredInSubtree.size
    }

    private fun videoFingerprint(folderPath: String, displayName: String, sizeBytes: Long): String {
        val normFolder = VideoFolderTree.normalizeFolderPath(folderPath).lowercase()
        return "$normFolder/${displayName.lowercase()}|$sizeBytes"
    }

    private fun queryMediaStoreAudio(
        existing: Map<String, AudioTrackEntity>,
        excludedPaths: Set<String>
    ): List<AudioTrackEntity> {
        val result = mutableListOf<AudioTrackEntity>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.YEAR)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.RELATIVE_PATH)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.GENRE)
                add(MediaStore.Audio.Media.BITRATE)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= 10000"
        context.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            "${MediaStore.Audio.Media.TITLE} ASC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val titleIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val yearIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val trackIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val relPathIdx = cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            val genreIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) cursor.getColumnIndex(MediaStore.Audio.Media.GENRE) else -1
            val bitrateIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE) else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val uri = ContentUris.withAppendedId(collection, id).toString()
                val folderPath = if (relPathIdx >= 0) cursor.getString(relPathIdx)?.trimEnd('/') ?: "Music" else "Music"
                if (isExcludedPath(folderPath, excludedPaths)) continue

                val displayName = cursor.getString(nameIdx) ?: "Unknown Audio"
                val albumId = cursor.getLong(albumIdIdx)
                val artUri = if (albumId > 0L) {
                    ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId).toString()
                } else null
                val prev = existing[uri]
                val rawArtist = cursor.getString(artistIdx)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist"
                val rawAlbum = cursor.getString(albumIdx)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Album"
                val rawTitle = cursor.getString(titleIdx)?.takeIf { it.isNotBlank() } ?: displayName.substringBeforeLast('.')
                val rawGenre = if (genreIdx >= 0) cursor.getString(genreIdx)?.takeIf { it.isNotBlank() } ?: "Unknown" else "Unknown"
                val rawBitrate = if (bitrateIdx >= 0) cursor.getInt(bitrateIdx) / 1000 else 0

                result.add(
                    AudioTrackEntity(
                        uri = uri,
                        mediaStoreId = id,
                        displayName = displayName,
                        title = prev?.title?.takeIf { it.isNotBlank() } ?: rawTitle,
                        artist = prev?.artist?.takeIf { it.isNotBlank() } ?: rawArtist,
                        album = prev?.album?.takeIf { it.isNotBlank() } ?: rawAlbum,
                        albumId = albumId,
                        genre = prev?.genre?.takeIf { it != "Unknown" } ?: rawGenre,
                        year = prev?.year?.takeIf { it > 0 } ?: cursor.getInt(yearIdx),
                        trackNumber = cursor.getInt(trackIdx) % 1000,
                        durationMs = cursor.getLong(durationIdx).coerceAtLeast(0L),
                        sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L),
                        bitrateKbps = rawBitrate,
                        mimeType = cursor.getString(mimeIdx) ?: "audio/mpeg",
                        folderPath = folderPath,
                        artworkUri = artUri,
                        dateAddedSec = cursor.getLong(dateIdx),
                        playCount = prev?.playCount ?: 0,
                        lastPlayedAt = prev?.lastPlayedAt ?: 0L,
                        lastPositionMs = prev?.lastPositionMs ?: 0L,
                        isFavorite = prev?.isFavorite ?: false
                    )
                )
            }
        }
        return result
    }

    private fun queryMediaStoreVideo(
        existing: Map<String, VideoItemEntity>,
        excludedPaths: Set<String>
    ): List<VideoItemEntity> {
        val result = mutableListOf<VideoItemEntity>()
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.RELATIVE_PATH,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME
        )
        context.contentResolver.query(
            collection,
            projection,
            null,
            null,
            "${MediaStore.Video.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val titleIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
            val durationIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val widthIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
            val heightIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
            val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
            val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            val modIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
            val relPathIdx = cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            val bucketIdx = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val uri = ContentUris.withAppendedId(collection, id).toString()
                val rawRelPath = if (relPathIdx >= 0) cursor.getString(relPathIdx) else null
                val rawBucket = if (bucketIdx >= 0) cursor.getString(bucketIdx) else null
                val folderPath = resolveVideoFolderPath(rawRelPath, rawBucket)
                if (isExcludedPath(folderPath, excludedPaths)) continue

                val displayName = cursor.getString(nameIdx) ?: "Video"
                val prev = existing[uri]
                val dateAdded = cursor.getLong(dateIdx)
                val dateModified = if (modIdx >= 0) cursor.getLong(modIdx).takeIf { it > 0L } ?: dateAdded else dateAdded
                result.add(
                    VideoItemEntity(
                        uri = uri,
                        mediaStoreId = id,
                        displayName = displayName,
                        title = prev?.title?.takeIf { it.isNotBlank() }
                            ?: cursor.getString(titleIdx)?.takeIf { it.isNotBlank() }
                            ?: displayName.substringBeforeLast('.'),
                        folderPath = folderPath,
                        durationMs = cursor.getLong(durationIdx).coerceAtLeast(0L),
                        width = cursor.getInt(widthIdx),
                        height = cursor.getInt(heightIdx),
                        sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L),
                        mimeType = cursor.getString(mimeIdx) ?: "video/mp4",
                        dateAddedSec = dateAdded,
                        dateModifiedSec = dateModified,
                        watchCount = prev?.watchCount ?: 0,
                        lastWatchedAt = prev?.lastWatchedAt ?: 0L,
                        lastPositionMs = prev?.lastPositionMs ?: 0L,
                        isFavorite = prev?.isFavorite ?: false
                    )
                )
            }
        }
        return result
    }

    private suspend fun walkSafFolder(
        dir: DocumentFile,
        folderLabel: String,
        includeAudio: Boolean,
        includeVideo: Boolean,
        excludedPaths: Set<String>,
        existingAudio: Map<String, AudioTrackEntity>,
        existingVideos: Map<String, VideoItemEntity>,
        mediaStoreVideoFingerprints: Set<String>,
        audioOut: MutableMap<String, AudioTrackEntity>,
        videoOut: MutableMap<String, VideoItemEntity>,
        depth: Int
    ) {
        if (depth > 8 || isExcludedPath(folderLabel, excludedPaths)) return
        VideoPlaybackResourceGate.awaitIdle()
        for (file in dir.listFiles()) {
            VideoPlaybackResourceGate.awaitIdle()
            val name = file.name ?: continue
            if (name.startsWith(".")) continue
            if (file.isDirectory) {
                walkSafFolder(
                    dir = file,
                    folderLabel = "$folderLabel/$name",
                    includeAudio = includeAudio,
                    includeVideo = includeVideo,
                    excludedPaths = excludedPaths,
                    existingAudio = existingAudio,
                    existingVideos = existingVideos,
                    mediaStoreVideoFingerprints = mediaStoreVideoFingerprints,
                    audioOut = audioOut,
                    videoOut = videoOut,
                    depth = depth + 1
                )
            } else if (file.isFile) {
                val uriStr = file.uri.toString()
                if (includeAudio && isAudioFileName(name) && uriStr !in audioOut) {
                    val prev = existingAudio[uriStr]
                    val meta = extractMetadataQuick(file.uri)
                    audioOut[uriStr] = AudioTrackEntity(
                        uri = uriStr,
                        displayName = name,
                        title = prev?.title ?: meta.title ?: name.substringBeforeLast('.'),
                        artist = prev?.artist ?: meta.artist ?: "Unknown Artist",
                        album = prev?.album ?: meta.album ?: folderLabel.substringAfterLast('/'),
                        genre = prev?.genre ?: meta.genre ?: "Unknown",
                        durationMs = meta.durationMs,
                        sizeBytes = file.length(),
                        mimeType = file.type ?: "audio/*",
                        folderPath = folderLabel,
                        dateAddedSec = file.lastModified() / 1000L,
                        playCount = prev?.playCount ?: 0,
                        lastPlayedAt = prev?.lastPlayedAt ?: 0L,
                        lastPositionMs = prev?.lastPositionMs ?: 0L,
                        isFavorite = prev?.isFavorite ?: false
                    )
                } else if (includeVideo && isVideoFileName(name) && uriStr !in videoOut) {
                    val fileSize = file.length()
                    val fp = videoFingerprint(folderLabel, name, fileSize)
                    if (fileSize > 0L && fp in mediaStoreVideoFingerprints) {
                        continue
                    }
                    val prev = existingVideos[uriStr]
                    val meta = extractMetadataQuick(file.uri)
                    val modifiedSec = (file.lastModified() / 1000L).coerceAtLeast(0L)
                    videoOut[uriStr] = VideoItemEntity(
                        uri = uriStr,
                        displayName = name,
                        title = prev?.title ?: name.substringBeforeLast('.'),
                        folderPath = folderLabel,
                        durationMs = meta.durationMs,
                        width = meta.width,
                        height = meta.height,
                        sizeBytes = fileSize,
                        mimeType = file.type ?: "video/*",
                        dateAddedSec = modifiedSec,
                        dateModifiedSec = modifiedSec,
                        watchCount = prev?.watchCount ?: 0,
                        lastWatchedAt = prev?.lastWatchedAt ?: 0L,
                        lastPositionMs = prev?.lastPositionMs ?: 0L,
                        isFavorite = prev?.isFavorite ?: false
                    )
                }
            }
        }
    }

    private data class QuickMeta(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val genre: String? = null,
        val durationMs: Long = 0L,
        val width: Int = 0,
        val height: Int = 0
    )

    private fun extractMetadataQuick(uri: Uri): QuickMeta {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            QuickMeta(
                title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                genre = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE),
                durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
                width = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0,
                height = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            )
        } catch (_: Exception) {
            QuickMeta()
        } finally {
            runCatching { mmr.release() }
        }
    }
}
