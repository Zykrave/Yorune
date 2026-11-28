package com.zykrave.yorune.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Immutable
@Entity(
    tableName = "audio_tracks",
    indices = [
        Index("lastPlayedAt"),
        Index("isFavorite"),
        Index("dateAddedSec"),
        Index("album"),
        Index("artist"),
        Index("folderPath")
    ]
)
data class AudioTrackEntity(
    @PrimaryKey val uri: String,
    val mediaStoreId: Long = 0L,
    val displayName: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long = 0L,
    val genre: String = "Unknown",
    val year: Int = 0,
    val trackNumber: Int = 0,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val bitrateKbps: Int = 0,
    val mimeType: String = "audio/mpeg",
    val folderPath: String = "",
    val artworkUri: String? = null,
    val dateAddedSec: Long = 0L,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val lastPositionMs: Long = 0L,
    val isFavorite: Boolean = false
)

@Immutable
@Entity(
    tableName = "video_items",
    indices = [
        Index("lastWatchedAt"),
        Index("folderPath"),
        Index("dateAddedSec"),
        Index("isFavorite")
    ]
)
data class VideoItemEntity(
    @PrimaryKey val uri: String,
    val mediaStoreId: Long = 0L,
    val displayName: String,
    val title: String,
    val folderPath: String = "",
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
    val mimeType: String = "video/mp4",
    val dateAddedSec: Long = 0L,
    val dateModifiedSec: Long = 0L,
    val watchCount: Int = 0,
    val lastWatchedAt: Long = 0L,
    val lastPositionMs: Long = 0L,
    val isFavorite: Boolean = false
) {
    val isPortrait: Boolean get() = height > width && width > 0
    val progressFraction: Float
        get() = if (durationMs > 0L) (lastPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@Immutable
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val coverUri: String? = null,
    val isSmart: Boolean = false,
    val smartRule: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Immutable
@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "position"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("playlistId"), Index("trackUri")]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackUri: String,
    val position: Int,
    val addedAt: Long = System.currentTimeMillis()
)

@Immutable
@Entity(tableName = "playback_queue")
data class PlaybackQueueItemEntity(
    @PrimaryKey val queuePosition: Int,
    val trackUri: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Immutable
@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val trackUri: String,
    val rawLrc: String,
    val isSynced: Boolean = false,
    val offsetMs: Long = 0L,
    val source: String = "local",
    val updatedAt: Long = System.currentTimeMillis()
)

@Immutable
@Entity(tableName = "video_bookmarks", indices = [Index("videoUri")])
data class VideoBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val videoUri: String,
    val timestampMs: Long,
    val label: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Immutable
@Entity(tableName = "playback_profiles")
data class PlaybackProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val eqEnabled: Boolean = false,
    val bandLevelsCsv: String = "0,0,0,0,0,0,0,0,0,0",
    val bassBoost: Int = 0,
    val trebleBoost: Int = 0,
    val playbackSpeed: Float = 1.0f,
    val crossfadeSeconds: Int = 3,
    val normalizeVolume: Boolean = false,
    val isBuiltIn: Boolean = false
)

@Immutable
@Entity(tableName = "playback_history", indices = [Index("startedAt"), Index("mediaType")])
data class PlaybackHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaUri: String,
    val title: String,
    val subtitle: String,
    val mediaType: String, // "AUDIO" or "VIDEO"
    val startedAt: Long = System.currentTimeMillis(),
    val durationListenedMs: Long = 0L
)

@Immutable
@Entity(tableName = "achievements")
data class AchievementEntity(
    @PrimaryKey val code: String,
    val title: String,
    val description: String,
    val category: String,
    val progress: Long = 0L,
    val target: Long = 1L,
    val unlockedAt: Long? = null
) {
    val isUnlocked: Boolean get() = unlockedAt != null || progress >= target
    val progressFraction: Float
        get() = if (target > 0L) (progress.toFloat() / target.toFloat()).coerceIn(0f, 1f) else 1f
}

@Immutable
@Entity(tableName = "scan_folders")
data class ScanFolderEntity(
    @PrimaryKey val folderUriOrPath: String,
    val displayName: String,
    val storageType: String = "INTERNAL", // INTERNAL, SD_CARD, USB, SAF
    val isExcluded: Boolean = false,
    val includeAudio: Boolean = true,
    val includeVideo: Boolean = true,
    val addedAt: Long = System.currentTimeMillis()
)

@Immutable
@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val scope: String = "UNIFIED",
    val searchedAt: Long = System.currentTimeMillis()
)

// Aggregated lightweight projections for library sections
@Immutable
data class AlbumSummary(
    val album: String,
    val artist: String,
    val albumId: Long,
    val year: Int,
    val trackCount: Int,
    val totalDurationMs: Long,
    val artworkUri: String?
)

@Immutable
data class ArtistSummary(
    val artist: String,
    val albumCount: Int,
    val trackCount: Int,
    val artworkUri: String?
)

@Immutable
data class GenreSummary(
    val genre: String,
    val trackCount: Int
)

@Immutable
data class FolderSummary(
    val folderPath: String,
    val itemCount: Int,
    val totalDurationMs: Long
)
