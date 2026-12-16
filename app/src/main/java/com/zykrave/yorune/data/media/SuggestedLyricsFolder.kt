package com.zykrave.yorune.data.media

import android.net.Uri
import android.provider.DocumentsContract
import com.zykrave.yorune.data.local.AudioTrackEntity

data class SuggestedLyricsFolder(
    val displayName: String,
    val initialUri: Uri
)

object SuggestedLyricsFolderResolver {

    private val VOLUME_PATH_REGEX = Regex("^/storage/([^/]+)/(.+)$")

    fun resolve(tracks: List<AudioTrackEntity>): SuggestedLyricsFolder? {
        if (tracks.isEmpty()) return null

        val parsed = tracks.mapNotNull { parseTrackFolder(it.folderPath) }
        if (parsed.isEmpty()) return null

        val primaryVolume = parsed.groupingBy { it.first }.eachCount().maxByOrNull { it.value }?.key ?: return null
        val volumePaths = parsed.filter { it.first == primaryVolume }.map { it.second }
        if (volumePaths.isEmpty()) return null

        var commonSegments = longestCommonPrefix(volumePaths)
        if (commonSegments.isEmpty()) {
            val topLevel = volumePaths.groupingBy { it.first() }.eachCount().maxByOrNull { it.value }?.key ?: return null
            val inTopLevel = volumePaths.filter { it.first() == topLevel }
            commonSegments = longestCommonPrefix(inTopLevel)
        }
        if (commonSegments.isEmpty()) return null

        val relativePath = commonSegments.joinToString("/")
        val displayName = commonSegments.lastOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val docId = "$primaryVolume:$relativePath"
        val uri = runCatching {
            DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", docId)
        }.getOrNull() ?: return null

        return SuggestedLyricsFolder(displayName = displayName, initialUri = uri)
    }

    private fun parseTrackFolder(rawPath: String): Pair<String, List<String>>? {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty() || trimmed.equals("Unknown", ignoreCase = true)) return null

        val (volume, rel) = if (trimmed.startsWith("/storage/emulated/0/")) {
            "primary" to trimmed.removePrefix("/storage/emulated/0/")
        } else {
            val match = VOLUME_PATH_REGEX.matchEntire(trimmed)
            if (match != null) {
                val vol = match.groupValues[1]
                val sub = match.groupValues[2]
                if (vol == "emulated") return null
                vol to sub
            } else {
                if (trimmed.startsWith("/")) return null
                "primary" to trimmed
            }
        }

        val segments = rel.trim('/').split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) return null
        return volume to segments
    }

    private fun longestCommonPrefix(paths: List<List<String>>): List<String> {
        if (paths.isEmpty()) return emptyList()
        var prefix = paths.first()
        for (i in 1 until paths.size) {
            val current = paths[i]
            val maxLen = minOf(prefix.size, current.size)
            var matched = 0
            while (matched < maxLen && prefix[matched].equals(current[matched], ignoreCase = true)) {
                matched++
            }
            prefix = prefix.subList(0, matched)
            if (prefix.isEmpty()) break
        }
        return prefix
    }
}
