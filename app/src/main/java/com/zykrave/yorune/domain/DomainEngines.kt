package com.zykrave.yorune.domain

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Immutable
import com.zykrave.yorune.data.local.AchievementEntity
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.data.local.PlaybackHistoryEntity
import com.zykrave.yorune.data.local.PerformanceMode
import com.zykrave.yorune.data.local.VideoItemEntity
import java.util.Calendar

@Immutable
data class EffectivePerformanceTier(
    val tier: PerformanceMode,
    val enableBlur: Boolean,
    val maxArtworkPx: Int,
    val isLowRamDevice: Boolean,
    val enableWaveEffects: Boolean = true,
    val enableComplexAnimations: Boolean = true,
    val enableShadows: Boolean = true,
    val thumbnailDecodeScale: Float = 0.85f,
    val imageCrossfadeMs: Int = 120,
    val maxConcurrentThumbnailDecodes: Int = 2
)

object PerformanceGovernor {
    fun evaluate(
        context: Context,
        requestedMode: PerformanceMode,
        lowRamToggle: Boolean
    ): EffectivePerformanceTier {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice == true || lowRamToggle
        val memClassMb = am?.memoryClass ?: 256
        val supportsRuntimeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

        val resolved = when {
            lowRamToggle -> PerformanceMode.LOW
            requestedMode != PerformanceMode.AUTOMATIC -> requestedMode
            isLowRam || memClassMb <= 128 -> PerformanceMode.LOW
            memClassMb <= 256 -> PerformanceMode.BALANCED
            else -> PerformanceMode.HIGH
        }

        return when (resolved) {
            PerformanceMode.LOW -> EffectivePerformanceTier(
                tier = PerformanceMode.LOW,
                enableBlur = false,
                maxArtworkPx = 256,
                isLowRamDevice = isLowRam,
                enableWaveEffects = false,
                enableComplexAnimations = false,
                enableShadows = false,
                thumbnailDecodeScale = 0.65f,
                imageCrossfadeMs = 0,
                maxConcurrentThumbnailDecodes = 1
            )
            PerformanceMode.BALANCED -> EffectivePerformanceTier(
                tier = PerformanceMode.BALANCED,
                enableBlur = supportsRuntimeBlur,
                maxArtworkPx = 512,
                isLowRamDevice = isLowRam,
                enableWaveEffects = true,
                enableComplexAnimations = true,
                enableShadows = true,
                thumbnailDecodeScale = 0.85f,
                imageCrossfadeMs = 120,
                maxConcurrentThumbnailDecodes = 2
            )
            PerformanceMode.HIGH, PerformanceMode.AUTOMATIC -> EffectivePerformanceTier(
                tier = PerformanceMode.HIGH,
                enableBlur = supportsRuntimeBlur,
                maxArtworkPx = 1024,
                isLowRamDevice = isLowRam,
                enableWaveEffects = true,
                enableComplexAnimations = true,
                enableShadows = true,
                thumbnailDecodeScale = 1.0f,
                imageCrossfadeMs = 160,
                maxConcurrentThumbnailDecodes = 3
            )
        }
    }
}

object AchievementEngine {
    fun computeAchievements(
        audioTracks: List<AudioTrackEntity>,
        videos: List<VideoItemEntity>,
        history: List<PlaybackHistoryEntity>,
        existing: Map<String, AchievementEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): List<AchievementEntity> {
        val totalAudioMinutes = history.filter { it.mediaType == "AUDIO" }.sumOf { it.durationListenedMs } / 60_000L
        val totalVideoMinutes = history.filter { it.mediaType == "VIDEO" }.sumOf { it.durationListenedMs } / 60_000L
        val uniqueArtistsPlayed = audioTracks.filter { it.playCount > 0 }.map { it.artist }.distinct().size.toLong()
        val favoritesCount = (audioTracks.count { it.isFavorite } + videos.count { it.isFavorite }).toLong()
        val streakDays = computeActiveStreakDays(history)
        val completedAlbums = audioTracks.groupBy { it.album }
            .count { (_, tracks) -> tracks.size >= 3 && tracks.all { it.playCount > 0 } }.toLong()

        val defs = listOf(
            AchievementEntity("first_note", "First Note", "Listen to 5 minutes of local music", "Listening", totalAudioMinutes, 5L),
            AchievementEntity("night_owl", "Night Owl Listener", "Reach 60 minutes of listening time", "Listening", totalAudioMinutes, 60L),
            AchievementEntity("audiophile_10h", "Ink & Vinyl", "Reach 600 minutes of listening time", "Listening", totalAudioMinutes, 600L),
            AchievementEntity("artist_scout", "Artist Explorer", "Play tracks from 5 different artists", "Discovery", uniqueArtistsPlayed, 5L),
            AchievementEntity("album_devotee", "Full Album Listener", "Play every track in an album (3+ songs)", "Discovery", completedAlbums, 1L),
            AchievementEntity("curator", "Personal Curator", "Mark 10 tracks or videos as favorites", "Collection", favoritesCount, 10L),
            AchievementEntity("streak_3", "Three-Day Rhythm", "Listen or watch on 3 consecutive days", "Streak", streakDays, 3L),
            AchievementEntity("cinema_starter", "Quiet Cinema", "Watch 30 minutes of offline video", "Video", totalVideoMinutes, 30L)
        )

        return defs.map { def ->
            val prev = existing[def.code]
            val unlockedAt = when {
                prev?.unlockedAt != null -> prev.unlockedAt
                def.progress >= def.target -> nowMs
                else -> null
            }
            def.copy(unlockedAt = unlockedAt)
        }
    }

    fun computeActiveStreakDays(history: List<PlaybackHistoryEntity>): Long {
        if (history.isEmpty()) return 0L
        val days = history.map { ts ->
            val cal = Calendar.getInstance().apply { timeInMillis = ts.startedAt }
            cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
        }.distinct().sortedDescending()

        var streak = 1L
        for (i in 1 until days.size) {
            if (days[i - 1] - days[i] == 1) streak++ else break
        }
        return streak
    }
}

enum class SearchScope(val label: String) {
    UNIFIED("All"),
    MUSIC("Music"),
    VIDEO("Videos")
}

@Immutable
data class UnifiedSearchResults(
    val audioTracks: List<AudioTrackEntity> = emptyList(),
    val videos: List<VideoItemEntity> = emptyList(),
    val folders: List<String> = emptyList()
)

object SearchEngine {
    fun search(
        query: String,
        scope: SearchScope,
        formatFilter: String?,
        audioTracks: List<AudioTrackEntity>,
        videos: List<VideoItemEntity>
    ): UnifiedSearchResults {
        val q = query.trim().lowercase()
        val extFilter = formatFilter?.trim()?.lowercase()?.takeIf { it.isNotBlank() && it != "all" }

        val matchedAudio = if (scope == SearchScope.VIDEO) {
            emptyList()
        } else {
            audioTracks.filter { track ->
                val matchesFormat = extFilter == null || track.displayName.lowercase().endsWith(".$extFilter")
                matchesFormat && (q.isEmpty() || matchesAnyField(q, track.title, track.artist, track.album, track.genre, track.displayName, track.folderPath))
            }
        }

        val matchedVideos = if (scope == SearchScope.MUSIC) {
            emptyList()
        } else {
            videos.filter { video ->
                val matchesFormat = extFilter == null || video.displayName.lowercase().endsWith(".$extFilter")
                matchesFormat && (q.isEmpty() || matchesAnyField(q, video.title, video.displayName, video.folderPath))
            }
        }

        val folders = (matchedAudio.map { it.folderPath } + matchedVideos.map { it.folderPath })
            .filter { it.isNotBlank() }
            .distinct()
            .filter { q.isEmpty() || fuzzyContains(it.lowercase(), q) }
            .sorted()

        return UnifiedSearchResults(
            audioTracks = matchedAudio,
            videos = matchedVideos,
            folders = folders
        )
    }

    private fun matchesAnyField(query: String, vararg fields: String): Boolean {
        return fields.any { field ->
            val lower = field.lowercase()
            lower.contains(query) || (query.length >= 3 && fuzzyContains(lower, query))
        }
    }

    /**
     * Lightweight typo tolerance (edit distance <= 1 for short tokens, <= 2 for longer words).
     */
    fun fuzzyContains(haystack: String, needle: String): Boolean {
        if (haystack.contains(needle)) return true
        val maxDist = if (needle.length >= 6) 2 else 1
        val tokens = haystack.split(' ', '_', '-', '.', '/')
        return tokens.any { token ->
            token.isNotBlank() &&
                kotlin.math.abs(token.length - needle.length) <= maxDist &&
                levenshtein(token, needle) <= maxDist
        }
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
