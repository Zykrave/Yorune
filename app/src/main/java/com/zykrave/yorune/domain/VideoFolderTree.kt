package com.zykrave.yorune.domain

import androidx.compose.runtime.Immutable
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.data.local.VideoSortOption
import com.zykrave.yorune.data.media.MediaScanner

/**
 * Immutable folder node mirroring real device & SAF directory hierarchies.
 * Empty folders and folders excluded in scan settings are omitted during build.
 */
@Immutable
data class VideoFolderNode(
    val path: String,
    val parentPath: String?,
    val name: String,
    val subfolders: List<VideoFolderNode>,
    val directVideos: List<VideoItemEntity>,
    val totalVideoCount: Int,
    val totalSizeBytes: Long,
    val totalDurationMs: Long,
    val latestDateAddedSec: Long
) {
    /**
     * Formatted muted subtitle count: e.g. "13 videos" or "13 videos · 2 folders".
     */
    fun formatCountLabel(): String {
        val videoText = if (totalVideoCount == 1) "1 video" else "$totalVideoCount videos"
        return if (subfolders.isNotEmpty()) {
            val folderText = if (subfolders.size == 1) "1 folder" else "${subfolders.size} folders"
            "$videoText · $folderText"
        } else {
            videoText
        }
    }

    /**
     * Returns all videos inside this folder and its nested subfolders in display order
     * (direct videos first, then subfolders recursively).
     */
    fun allVideosRecursive(): List<VideoItemEntity> {
        if (subfolders.isEmpty()) return directVideos
        val out = ArrayList<VideoItemEntity>(totalVideoCount)
        out.addAll(directVideos)
        subfolders.forEach { child ->
            out.addAll(child.allVideosRecursive())
        }
        return out
    }
}

/**
 * Cached hierarchical folder index built on a background dispatcher from the video library.
 */
@Immutable
class VideoFolderTree(
    val rootFolders: List<VideoFolderNode>,
    val nodesByPath: Map<String, VideoFolderNode>,
    val sortOption: VideoSortOption
) {
    fun findFolder(path: String): VideoFolderNode? {
        val normalized = normalizeFolderPath(path)
        return nodesByPath[normalized]
    }

    /**
     * Returns the ordered list of sibling videos in the same folder as [video],
     * sorted in the exact order shown on the folder page.
     * Used by the video player to construct its next/previous queue.
     */
    fun orderedSiblingVideos(
        video: VideoItemEntity,
        sort: VideoSortOption = sortOption
    ): List<VideoItemEntity> {
        val folderKey = normalizeFolderPath(video.folderPath)
        val node = nodesByPath[folderKey]
        if (node != null && node.directVideos.isNotEmpty()) {
            val ordered = if (sort == sortOption) {
                node.directVideos
            } else {
                sortVideos(node.directVideos, sort)
            }
            if (ordered.any { it.uri == video.uri }) {
                return ordered
            }
        }
        return listOf(video)
    }

    companion object {
        const val ROOT_FALLBACK_NAME = "Internal Storage"
        private const val FINISHED_REMAINING_THRESHOLD_MS = 3_000L
        private const val FINISHED_PROGRESS_THRESHOLD = 0.96f

        val EMPTY = VideoFolderTree(
            rootFolders = emptyList(),
            nodesByPath = emptyMap(),
            sortOption = VideoSortOption.NAME_ASC
        )

        /**
         * Normalizes any MediaStore relative path, legacy absolute path, or SAF path
         * into a clean slash-separated relative path (e.g. "Movies/Anime/Season 1").
         */
        fun normalizeFolderPath(rawPath: String): String {
            var clean = rawPath.replace('\\', '/').trim()
            // Strip common Android primary storage prefixes if present so MediaStore and legacy paths match
            val prefixes = listOf(
                "/storage/emulated/0/",
                "storage/emulated/0/",
                "/sdcard/",
                "sdcard/"
            )
            val lower = clean.lowercase()
            for (prefix in prefixes) {
                if (lower.startsWith(prefix)) {
                    clean = clean.substring(prefix.length)
                    break
                }
            }
            val segments = clean.split('/')
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != "." }
            return if (segments.isEmpty()) ROOT_FALLBACK_NAME else segments.joinToString("/")
        }

        /**
         * Human-friendly path label shown in muted text on folder pages.
         */
        fun formatDisplayPath(normalizedPath: String): String {
            return normalizeFolderPath(normalizedPath)
                .split('/')
                .joinToString(" / ")
        }

        /**
         * Sorts videos using the single app-wide [VideoSortOption].
         */
        fun sortVideos(
            videos: List<VideoItemEntity>,
            sortOption: VideoSortOption
        ): List<VideoItemEntity> = when (sortOption) {
            VideoSortOption.NAME_ASC -> videos.sortedWith(
                compareBy<VideoItemEntity> { it.title.lowercase() }
                    .thenBy { it.displayName.lowercase() }
            )
            VideoSortOption.DATE_DESC -> videos.sortedWith(
                compareByDescending<VideoItemEntity> { it.dateAddedSec }
                    .thenBy { it.title.lowercase() }
            )
            VideoSortOption.SIZE_DESC -> videos.sortedWith(
                compareByDescending<VideoItemEntity> { it.sizeBytes }
                    .thenBy { it.title.lowercase() }
            )
            VideoSortOption.DURATION_DESC -> videos.sortedWith(
                compareByDescending<VideoItemEntity> { it.durationMs }
                    .thenBy { it.title.lowercase() }
            )
        }

        /**
         * Builds the full nested folder hierarchy from [videos], hiding empty and excluded folders.
         * Safe and fast to invoke on Dispatchers.Default.
         */
        fun build(
            videos: List<VideoItemEntity>,
            excludedPaths: Set<String>,
            sortOption: VideoSortOption
        ): VideoFolderTree {
            if (videos.isEmpty()) {
                return VideoFolderTree(emptyList(), emptyMap(), sortOption)
            }

            val directVideosByPath = LinkedHashMap<String, MutableList<VideoItemEntity>>()
            val childrenByParent = LinkedHashMap<String?, LinkedHashSet<String>>()

            for (video in videos) {
                val normalized = normalizeFolderPath(video.folderPath)
                if (MediaScanner.isExcludedPath(normalized, excludedPaths) ||
                    MediaScanner.isExcludedPath(video.folderPath, excludedPaths)
                ) {
                    continue
                }
                directVideosByPath.getOrPut(normalized) { ArrayList() }.add(video)

                val segments = normalized.split('/')
                var currentPath = ""
                var parentPath: String? = null
                for (segment in segments) {
                    currentPath = if (currentPath.isEmpty()) segment else "$currentPath/$segment"
                    childrenByParent.getOrPut(parentPath) { LinkedHashSet() }.add(currentPath)
                    parentPath = currentPath
                }
            }

            if (directVideosByPath.isEmpty()) {
                return VideoFolderTree(emptyList(), emptyMap(), sortOption)
            }

            val nodesByPath = HashMap<String, VideoFolderNode>(directVideosByPath.size * 2)

            fun buildNode(path: String, parentPath: String?): VideoFolderNode? {
                val childPaths = childrenByParent[path].orEmpty()
                val childNodes = childPaths.mapNotNull { childPath ->
                    buildNode(childPath, path)
                }
                val direct = sortVideos(directVideosByPath[path].orEmpty(), sortOption)

                val totalVideos = direct.size + childNodes.sumOf { it.totalVideoCount }
                if (totalVideos <= 0) return null

                val totalSize = direct.sumOf { it.sizeBytes } + childNodes.sumOf { it.totalSizeBytes }
                val totalDuration = direct.sumOf { it.durationMs } + childNodes.sumOf { it.totalDurationMs }
                val latestDate = maxOf(
                    direct.maxOfOrNull { it.dateAddedSec } ?: 0L,
                    childNodes.maxOfOrNull { it.latestDateAddedSec } ?: 0L
                )
                val sortedChildren = sortFolderNodes(childNodes, sortOption)
                val node = VideoFolderNode(
                    path = path,
                    parentPath = parentPath,
                    name = path.substringAfterLast('/').ifBlank { ROOT_FALLBACK_NAME },
                    subfolders = sortedChildren,
                    directVideos = direct,
                    totalVideoCount = totalVideos,
                    totalSizeBytes = totalSize,
                    totalDurationMs = totalDuration,
                    latestDateAddedSec = latestDate
                )
                nodesByPath[path] = node
                return node
            }

            val topLevelPaths = childrenByParent[null].orEmpty()
            val roots = sortFolderNodes(
                topLevelPaths.mapNotNull { rootPath -> buildNode(rootPath, null) },
                sortOption
            )

            return VideoFolderTree(
                rootFolders = roots,
                nodesByPath = nodesByPath,
                sortOption = sortOption
            )
        }

        private fun sortFolderNodes(
            nodes: List<VideoFolderNode>,
            sortOption: VideoSortOption
        ): List<VideoFolderNode> = when (sortOption) {
            VideoSortOption.NAME_ASC -> nodes.sortedBy { it.name.lowercase() }
            VideoSortOption.DATE_DESC -> nodes.sortedWith(
                compareByDescending<VideoFolderNode> { it.latestDateAddedSec }
                    .thenBy { it.name.lowercase() }
            )
            VideoSortOption.SIZE_DESC -> nodes.sortedWith(
                compareByDescending<VideoFolderNode> { it.totalSizeBytes }
                    .thenBy { it.name.lowercase() }
            )
            VideoSortOption.DURATION_DESC -> nodes.sortedWith(
                compareByDescending<VideoFolderNode> { it.totalDurationMs }
                    .thenBy { it.name.lowercase() }
            )
        }

        /**
         * Determines whether a watched video has reached its end (within 3s or >= 96%).
         */
        fun isVideoFinished(video: VideoItemEntity): Boolean {
            if (video.durationMs <= 0L) return false
            val remainingMs = video.durationMs - video.lastPositionMs
            return remainingMs <= FINISHED_REMAINING_THRESHOLD_MS ||
                video.progressFraction >= FINISHED_PROGRESS_THRESHOLD
        }

        /**
         * Resolves which watched video should open when tapping the Continue button,
         * along with the exact resume timestamp (0L if the video was finished).
         * Skips videos whose backing file no longer exists.
         */
        fun resolveContinueVideo(
            watchedVideosDesc: List<VideoItemEntity>,
            fileExists: (String) -> Boolean
        ): Pair<VideoItemEntity, Long>? {
            for (video in watchedVideosDesc) {
                if (video.lastWatchedAt <= 0L) continue
                if (!fileExists(video.uri)) continue
                val startMs = if (isVideoFinished(video)) {
                    0L
                } else {
                    video.lastPositionMs.coerceAtLeast(0L)
                }
                return video to startMs
            }
            return null
        }
    }
}
