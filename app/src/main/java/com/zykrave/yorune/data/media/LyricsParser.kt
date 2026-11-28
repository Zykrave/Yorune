package com.zykrave.yorune.data.media

import java.util.Locale

data class LyricLine(
    val timestampMs: Long?,
    val text: String
)

object LyricsParser {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parse(raw: String): List<LyricLine> {
        if (raw.isBlank()) return emptyList()
        val lines = mutableListOf<LyricLine>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val matches = TIMESTAMP_REGEX.findAll(trimmed).toList()
            if (matches.isEmpty()) {
                // Skip pure metadata header tags like [ar:...], [ti:...]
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
                    lines.add(
                        LyricLine(
                            timestampMs = (minutes * 60_000L) + (seconds * 1_000L) + millis,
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
