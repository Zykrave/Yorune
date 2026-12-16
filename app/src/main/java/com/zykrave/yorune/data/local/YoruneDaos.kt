package com.zykrave.yorune.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AudioTrackDao {
    @Query("SELECT * FROM audio_tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracks(): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks ORDER BY dateAddedSec DESC LIMIT :limit")
    fun observeRecentlyAdded(limit: Int = 30): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT :limit")
    fun observeRecentlyPlayed(limit: Int = 30): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks WHERE isFavorite = 1 ORDER BY title COLLATE NOCASE ASC")
    fun observeFavorites(): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks WHERE playCount > 0 ORDER BY playCount DESC, lastPlayedAt DESC LIMIT :limit")
    fun observeMostPlayed(limit: Int = 30): Flow<List<AudioTrackEntity>>

    @Query(
        """
        SELECT album, artist, albumId, MAX(year) AS year, COUNT(*) AS trackCount,
               SUM(durationMs) AS totalDurationMs, MAX(artworkUri) AS artworkUri
        FROM audio_tracks
        GROUP BY album, artist
        ORDER BY album COLLATE NOCASE ASC
        """
    )
    fun observeAlbums(): Flow<List<AlbumSummary>>

    @Query(
        """
        SELECT artist, COUNT(DISTINCT album) AS albumCount, COUNT(*) AS trackCount,
               MAX(artworkUri) AS artworkUri
        FROM audio_tracks
        GROUP BY artist
        ORDER BY artist COLLATE NOCASE ASC
        """
    )
    fun observeArtists(): Flow<List<ArtistSummary>>

    @Query(
        """
        SELECT genre, COUNT(*) AS trackCount
        FROM audio_tracks
        GROUP BY genre
        ORDER BY genre COLLATE NOCASE ASC
        """
    )
    fun observeGenres(): Flow<List<GenreSummary>>

    @Query(
        """
        SELECT folderPath, COUNT(*) AS itemCount, SUM(durationMs) AS totalDurationMs
        FROM audio_tracks
        GROUP BY folderPath
        ORDER BY folderPath COLLATE NOCASE ASC
        """
    )
    fun observeFolders(): Flow<List<FolderSummary>>

    @Query("SELECT * FROM audio_tracks")
    suspend fun getAllSnapshot(): List<AudioTrackEntity>

    @Query("SELECT * FROM audio_tracks WHERE uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): AudioTrackEntity?

    @Query("SELECT * FROM audio_tracks WHERE uri = :uri LIMIT 1")
    fun observeTrackByUri(uri: String): Flow<AudioTrackEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tracks: List<AudioTrackEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(track: AudioTrackEntity)

    @Query("UPDATE audio_tracks SET isFavorite = :favorite WHERE uri = :uri")
    suspend fun setFavorite(uri: String, favorite: Boolean)

    @Query("UPDATE audio_tracks SET lastPositionMs = :positionMs WHERE uri = :uri")
    suspend fun updatePosition(uri: String, positionMs: Long)

    @Query(
        """
        UPDATE audio_tracks
        SET playCount = playCount + 1, lastPlayedAt = :playedAt
        WHERE uri = :uri
        """
    )
    suspend fun recordPlay(uri: String, playedAt: Long = System.currentTimeMillis())

    @Query(
        """
        UPDATE audio_tracks
        SET title = :title, artist = :artist, album = :album, genre = :genre, year = :year
        WHERE uri = :uri
        """
    )
    suspend fun updateMetadata(
        uri: String,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: Int
    )

    @Query("DELETE FROM audio_tracks WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("DELETE FROM audio_tracks WHERE uri NOT IN (:activeUris)")
    suspend fun pruneMissing(activeUris: List<String>)

    @Query("DELETE FROM audio_tracks")
    suspend fun clearAll()
}

@Dao
interface VideoItemDao {
    @Query("SELECT * FROM video_items ORDER BY title COLLATE NOCASE ASC")
    fun observeAllVideos(): Flow<List<VideoItemEntity>>

    @Query("SELECT * FROM video_items WHERE lastPositionMs > 2000 AND (durationMs = 0 OR lastPositionMs < durationMs - 3000) ORDER BY lastWatchedAt DESC LIMIT :limit")
    fun observeContinueWatching(limit: Int = 20): Flow<List<VideoItemEntity>>

    @Query("SELECT * FROM video_items WHERE lastWatchedAt > 0 ORDER BY lastWatchedAt DESC LIMIT :limit")
    fun observeRecentlyWatched(limit: Int = 20): Flow<List<VideoItemEntity>>

    @Query("SELECT * FROM video_items ORDER BY dateAddedSec DESC LIMIT :limit")
    fun observeRecentlyAdded(limit: Int = 25): Flow<List<VideoItemEntity>>

    @Query("SELECT * FROM video_items WHERE isFavorite = 1 ORDER BY title COLLATE NOCASE ASC")
    fun observeFavorites(): Flow<List<VideoItemEntity>>

    @Query(
        """
        SELECT folderPath, COUNT(*) AS itemCount, SUM(durationMs) AS totalDurationMs
        FROM video_items
        GROUP BY folderPath
        ORDER BY folderPath COLLATE NOCASE ASC
        """
    )
    fun observeVideoFolders(): Flow<List<FolderSummary>>

    @Query("SELECT * FROM video_items")
    suspend fun getAllSnapshot(): List<VideoItemEntity>

    @Query("SELECT * FROM video_items WHERE uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): VideoItemEntity?

    @Query("SELECT * FROM video_items WHERE lastPositionMs > 2000 AND (durationMs = 0 OR lastPositionMs < durationMs - 3000) ORDER BY lastWatchedAt DESC LIMIT 1")
    suspend fun getLatestContinueWatching(): VideoItemEntity?

    @Query("SELECT * FROM video_items WHERE lastWatchedAt > 0 ORDER BY lastWatchedAt DESC LIMIT 1")
    suspend fun getLatestWatched(): VideoItemEntity?

    @Query("SELECT * FROM video_items WHERE lastWatchedAt > 0 ORDER BY lastWatchedAt DESC")
    fun observeAllWatchedVideos(): Flow<List<VideoItemEntity>>

    @Query("SELECT * FROM video_items WHERE lastWatchedAt > 0 ORDER BY lastWatchedAt DESC")
    suspend fun getWatchedVideosSnapshot(): List<VideoItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(videos: List<VideoItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(video: VideoItemEntity)

    @Query("UPDATE video_items SET isFavorite = :favorite WHERE uri = :uri")
    suspend fun setFavorite(uri: String, favorite: Boolean)

    @Query(
        """
        UPDATE video_items
        SET lastPositionMs = :positionMs, lastWatchedAt = :watchedAt
        WHERE uri = :uri
        """
    )
    suspend fun saveWatchPosition(uri: String, positionMs: Long, watchedAt: Long = System.currentTimeMillis())

    @Query(
        """
        UPDATE video_items
        SET watchCount = watchCount + 1, lastWatchedAt = :watchedAt
        WHERE uri = :uri
        """
    )
    suspend fun incrementWatchCount(uri: String, watchedAt: Long = System.currentTimeMillis())

    @Query("UPDATE video_items SET title = :newTitle, displayName = :newTitle WHERE uri = :uri")
    suspend fun renameLocalTitle(uri: String, newTitle: String)

    @Query("DELETE FROM video_items WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("DELETE FROM video_items WHERE uri NOT IN (:activeUris)")
    suspend fun pruneMissing(activeUris: List<String>)

    @Query("DELETE FROM video_items")
    suspend fun clearAll()
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY isSmart DESC, updatedAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId ASC, position ASC")
    fun observeAllPlaylistTracks(): Flow<List<PlaylistTrackCrossRef>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observeTracksForPlaylist(playlistId: Long): Flow<List<PlaylistTrackCrossRef>>

    @Query("SELECT * FROM playlists")
    suspend fun getAllPlaylistsSnapshot(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId ASC, position ASC")
    suspend fun getAllPlaylistTracksSnapshot(): List<PlaylistTrackCrossRef>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getTracksForPlaylistSnapshot(playlistId: Long): List<PlaylistTrackCrossRef>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Update
    suspend fun updatePlaylist(playlist: PlaylistEntity)

    @Delete
    suspend fun deletePlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTracks(items: List<PlaylistTrackCrossRef>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: Long)

    @Transaction
    suspend fun replacePlaylistTracks(playlistId: Long, orderedTrackUris: List<String>) {
        clearPlaylistTracks(playlistId)
        val refs = orderedTrackUris.mapIndexed { idx, uri ->
            PlaylistTrackCrossRef(playlistId = playlistId, trackUri = uri, position = idx)
        }
        if (refs.isNotEmpty()) insertPlaylistTracks(refs)
    }

    @Query("DELETE FROM playlists")
    suspend fun clearAllPlaylists()
}

@Dao
interface QueueDao {
    @Query("SELECT * FROM playback_queue ORDER BY queuePosition ASC")
    fun observeQueue(): Flow<List<PlaybackQueueItemEntity>>

    @Query("SELECT * FROM playback_queue ORDER BY queuePosition ASC")
    suspend fun getQueueSnapshot(): List<PlaybackQueueItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<PlaybackQueueItemEntity>)

    @Query("DELETE FROM playback_queue")
    suspend fun clearQueue()

    @Transaction
    suspend fun replaceQueue(trackUris: List<String>) {
        clearQueue()
        if (trackUris.isNotEmpty()) {
            insertAll(
                trackUris.mapIndexed { idx, uri ->
                    PlaybackQueueItemEntity(queuePosition = idx, trackUri = uri)
                }
            )
        }
    }
}

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE trackUri = :trackUri LIMIT 1")
    fun observeLyrics(trackUri: String): Flow<LyricsEntity?>

    @Query("SELECT * FROM lyrics WHERE trackUri = :trackUri LIMIT 1")
    suspend fun getLyricsForTrack(trackUri: String): LyricsEntity?

    @Query("SELECT * FROM lyrics")
    suspend fun getAllSnapshot(): List<LyricsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(lyrics: LyricsEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<LyricsEntity>)

    @Query("DELETE FROM lyrics WHERE trackUri = :trackUri")
    suspend fun deleteForTrack(trackUri: String)

    @Query("DELETE FROM lyrics")
    suspend fun clearAll()
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM video_bookmarks ORDER BY createdAt DESC")
    fun observeAllBookmarks(): Flow<List<VideoBookmarkEntity>>

    @Query("SELECT * FROM video_bookmarks WHERE videoUri = :videoUri ORDER BY timestampMs ASC")
    fun observeBookmarksForVideo(videoUri: String): Flow<List<VideoBookmarkEntity>>

    @Query("SELECT * FROM video_bookmarks")
    suspend fun getAllSnapshot(): List<VideoBookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: VideoBookmarkEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(bookmarks: List<VideoBookmarkEntity>)

    @Query("DELETE FROM video_bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM video_bookmarks")
    suspend fun clearAll()
}

@Dao
interface PlaybackProfileDao {
    @Query("SELECT * FROM playback_profiles ORDER BY isBuiltIn DESC, name COLLATE NOCASE ASC")
    fun observeProfiles(): Flow<List<PlaybackProfileEntity>>

    @Query("SELECT * FROM playback_profiles")
    suspend fun getAllSnapshot(): List<PlaybackProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: PlaybackProfileEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(profiles: List<PlaybackProfileEntity>)

    @Query("DELETE FROM playback_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM playback_profiles")
    suspend fun clearAll()
}

@Dao
interface StatsAndHistoryDao {
    @Query("SELECT * FROM playback_history ORDER BY startedAt DESC LIMIT :limit")
    fun observeRecentHistory(limit: Int = 100): Flow<List<PlaybackHistoryEntity>>

    @Query("SELECT COALESCE(SUM(durationListenedMs), 0) FROM playback_history WHERE mediaType = 'AUDIO'")
    fun observeTotalAudioListeningMs(): Flow<Long>

    @Query("SELECT COALESCE(SUM(durationListenedMs), 0) FROM playback_history WHERE mediaType = 'VIDEO'")
    fun observeTotalVideoWatchMs(): Flow<Long>

    @Query("SELECT COALESCE(SUM(durationListenedMs), 0) FROM playback_history WHERE mediaType = 'AUDIO' AND startedAt >= :sinceMillis")
    fun observeAudioListeningSince(sinceMillis: Long): Flow<Long>

    @Query("SELECT * FROM playback_history")
    suspend fun getAllHistorySnapshot(): List<PlaybackHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: PlaybackHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoryAll(entries: List<PlaybackHistoryEntity>)

    @Query("DELETE FROM playback_history")
    suspend fun clearHistory()

    @Query("SELECT * FROM achievements ORDER BY category ASC, target ASC")
    fun observeAchievements(): Flow<List<AchievementEntity>>

    @Query("SELECT * FROM achievements")
    suspend fun getAllAchievementsSnapshot(): List<AchievementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAchievements(items: List<AchievementEntity>)

    @Query("DELETE FROM achievements")
    suspend fun clearAchievements()
}

@Dao
interface ScanFolderDao {
    @Query("SELECT * FROM scan_folders ORDER BY isExcluded ASC, displayName COLLATE NOCASE ASC")
    fun observeScanFolders(): Flow<List<ScanFolderEntity>>

    @Query("SELECT * FROM scan_folders")
    suspend fun getAllSnapshot(): List<ScanFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: ScanFolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(folders: List<ScanFolderEntity>)

    @Query("DELETE FROM scan_folders WHERE folderUriOrPath = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM scan_folders")
    suspend fun clearAll()
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 20")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE `query` = :query")
    suspend fun deleteQuery(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}
