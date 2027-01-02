package com.zykrave.yorune.data.media

import java.util.Locale

data class LyricLine(
    val timestampMs: Long?,
    val text: String
)

object LyricsParser {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET_TAG_REGEX = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)

    fun parseOffsetTagMs(raw: String): Long {
        if (raw.isBlank()) return 0L
        raw.lineSequence().forEach { line ->
            val match = OFFSET_TAG_REGEX.matchEntire(line.trim())
            if (match != null) {
                return match.groupValues[1].toLongOrNull() ?: 0L
            }
        }
        return 0L
    }

    fun parse(raw: String): List<LyricLine> {
        if (raw.isBlank()) return emptyList()
        val fileOffsetMs = parseOffsetTagMs(raw)
        val lines = mutableListOf<LyricLine>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val matches = TIMESTAMP_REGEX.findAll(trimmed).toList()
            if (matches.isEmpty()) {
                // Skip pure metadata header tags like [ar:...], [ti:...], [offset:...]
                if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
                    lines.add(LyricLine(timestampMs = null, text = trimmed))
                }
            } else {
                val lyricText = trimmed.replace(TIMESTAMP_REGEX, "").trim()
                matches.forEach { m ->
                    val minutes = m.groupValues[1].toLongOrNull() ?: 0L
                    val seconds = m.groupValues[2].toLongOrNull() ?: 0L
                    val fracStr = m.groupValues[3]
                    val millis = when (fracStr.length) {
                        1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                        3 -> fracStr.toLongOrNull() ?: 0L
                        else -> 0L
                    }
                    val rawTs = (minutes * 60_000L) + (seconds * 1_000L) + millis
                    lines.add(
                        LyricLine(
                            timestampMs = (rawTs - fileOffsetMs).coerceAtLeast(0L),
                            text = lyricText.ifEmpty { "···" }
                        )
                    )
                }
            }
        }
        return if (lines.any { it.timestampMs != null }) {
            lines.sortedBy { it.timestampMs ?: Long.MAX_VALUE }
        } else {
            lines
        }
    }

    fun isSynced(lines: List<LyricLine>): Boolean = lines.any { it.timestampMs != null }

    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long, offsetMs: Long = 0L): Int {
        if (lines.isEmpty() || !isSynced(lines)) return -1
        val adjusted = (positionMs + offsetMs).coerceAtLeast(0L)
        var best = -1
        for (i in lines.indices) {
            val ts = lines[i].timestampMs ?: continue
            if (ts <= adjusted) best = i else break
        }
        return best
    }

    fun formatTimestamp(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val minutes = clamped / 60_000L
        val seconds = (clamped % 60_000L) / 1_000L
        val centis = (clamped % 1_000L) / 10L
        return String.format(Locale.US, "[%02d:%02d.%02d]", minutes, seconds, centis)
    }

    fun serialize(lines: List<LyricLine>): String {
        return lines.joinToString("\n") { line ->
            if (line.timestampMs != null) "${formatTimestamp(line.timestampMs)}${line.text}" else line.text
        }
    }

    fun shiftTimestamps(raw: String, deltaMs: Long): String {
        val parsed = parse(raw)
        val shifted = parsed.map { line ->
            if (line.timestampMs != null) {
                line.copy(timestampMs = (line.timestampMs + deltaMs).coerceAtLeast(0L))
            } else {
                line
            }
        }
        return serialize(shifted)
    }
}

object LyricsSourcePriority {
    const val SOURCE_EDITOR = "editor"
    const val SOURCE_IMPORTED = "imported"
    const val SOURCE_LRCLIB_MANUAL = "lrclib_manual"
    const val SOURCE_LRC_FOLDER = "lrc_folder"
    const val SOURCE_EMBEDDED = "embedded"
    const val SOURCE_LRCLIB = "lrclib"

    /**
     * Rank for lyrics sources (higher wins).
     * Unknown/legacy sources (e.g. "local") are treated as highest priority so they are never clobbered.
     */
    fun rank(source: String): Int = when (source) {
        SOURCE_LRCLIB -> 1
        SOURCE_EMBEDDED -> 2
        SOURCE_LRC_FOLDER -> 3
        SOURCE_LRCLIB_MANUAL -> 4
        SOURCE_IMPORTED -> 5
        SOURCE_EDITOR -> 6
        else -> 6
    }

    /**
     * Whether [incomingSource] is allowed to overwrite [existingSource].
     * "lrclib" is the lowest priority and may only insert when no row exists.
     * "lrclib_manual" cannot be overwritten by automatic fetch/embedded/lrc_folder,
     * but can be replaced by editor or file import.
     */
    fun canReplace(existingSource: String?, incomingSource: String): Boolean {
        if (existingSource == null) return true
        if (incomingSource == SOURCE_LRCLIB) return false
        return if (incomingSource == SOURCE_EDITOR || incomingSource == SOURCE_IMPORTED) {
            true
        } else {
            rank(incomingSource) > rank(existingSource)
        }
    }

    /**
     * Whether local auto-detection (lrc_folder / embedded) should still run for [existingSource].
     */
    fun shouldRunLocalAutoDetect(existingSource: String?): Boolean {
        return existingSource == null ||
            existingSource == SOURCE_EMBEDDED ||
            existingSource == SOURCE_LRCLIB
    }
}
