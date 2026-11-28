package com.zykrave.yorune.data.media

import com.zykrave.yorune.data.media.ChannelBinaryReader.Companion.safeEnd

/**
 * Lightweight MP4 / M4V / MOV (ISO BMFF & QuickTime) chapter parser.
 *
 * Supports both:
 * - QuickTime chapter tracks referenced via video track's `tref > chap` (preferred when both exist).
 * - Nero chapters stored at `moov > udta > chpl`.
 *
 * Walks the atom tree strictly by box size (supporting 32-bit, 64-bit, and EOF-sized atoms)
 * and reads `stbl` tables only for the referenced chapter track, keeping I/O minimal.
 */
internal object Mp4ChapterParser {

    private const val MAX_BOX_ITERATIONS = 10_000
    private const val MAX_CHAPTER_SAMPLES = 5_000

    private val VALID_TOP_LEVEL_TYPES = setOf(
        "ftyp", "moov", "mdat", "free", "skip", "wide", "pnot", "moof", "styp", "pdin", "meta", "uuid"
    )

    private data class Box(
        val type: String,
        val start: Long,
        val payloadStart: Long,
        val end: Long
    )

    private data class TrakSummary(
        val trackId: Long?,
        val handlerType: String?,
        val timescale: Long,
        val chapRefTrackIds: List<Long>,
        val stblStart: Long?,
        val stblEnd: Long?
    )

    private data class SttsEntry(val sampleCount: Long, val sampleDelta: Long)
    private data class StscEntry(val firstChunk: Int, val samplesPerChunk: Int)

    fun parse(reader: ChannelBinaryReader): List<RawChapter> {
        if (reader.size < 8L) return emptyList()
        reader.seek(0L)

        // Validate that the file starts with a plausible ISO BMFF / QuickTime atom
        val firstBox = readBoxHeader(reader, reader.size) ?: return emptyList()
        if (firstBox.type !in VALID_TOP_LEVEL_TYPES) return emptyList()

        // Find `moov` (may be at the start or at the end of the file after a large 64-bit `mdat`)
        val moovBox = findTopLevelMoov(reader, firstBox) ?: return emptyList()

        // Inspect `moov` direct children: collect `trak` summaries and locate `udta`
        val tracks = mutableListOf<TrakSummary>()
        var udtaBox: Box? = null

        reader.seek(moovBox.payloadStart)
        var guard = 0
        while (reader.position < moovBox.end && guard < MAX_BOX_ITERATIONS) {
            guard++
            val box = readBoxHeader(reader, moovBox.end) ?: break
            when (box.type) {
                "trak" -> tracks.add(parseTrakSummary(reader, box))
                "udta" -> if (udtaBox == null) udtaBox = box
            }
            if (box.end <= box.start) break
            reader.seek(box.end)
        }

        // 1. QuickTime chapters (preferred if present and valid)
        val qtChapters = parseQuickTimeChapters(reader, tracks)
        if (ChapterSanitizer.finalizeChapters(qtChapters).isNotEmpty()) {
            return qtChapters
        }

        // 2. Nero chapters: moov > udta > chpl
        val neroChapters = udtaBox?.let { parseNeroChapters(reader, it) }.orEmpty()
        if (neroChapters.isNotEmpty()) {
            return neroChapters
        }

        return qtChapters
    }

    private fun findTopLevelMoov(reader: ChannelBinaryReader, firstBox: Box): Box? {
        if (firstBox.type == "moov") return firstBox
        if (firstBox.end <= firstBox.start) return null
        reader.seek(firstBox.end)

        var guard = 0
        while (reader.position < reader.size && guard < MAX_BOX_ITERATIONS) {
            guard++
            val box = readBoxHeader(reader, reader.size) ?: break
            if (box.type == "moov") return box
            if (box.end <= box.start) break
            reader.seek(box.end)
        }
        return null
    }

    private fun parseTrakSummary(reader: ChannelBinaryReader, trakBox: Box): TrakSummary {
        var trackId: Long? = null
        var handlerType: String? = null
        var timescale = 0L
        val chapRefs = mutableListOf<Long>()
        var stblStart: Long? = null
        var stblEnd: Long? = null

        reader.seek(trakBox.payloadStart)
        var guard = 0
        while (reader.position < trakBox.end && guard < 256) {
            guard++
            val box = readBoxHeader(reader, trakBox.end) ?: break
            when (box.type) {
                "tkhd" -> trackId = parseTkhdTrackId(reader, box)
                "tref" -> chapRefs.addAll(parseTrefChapTrackIds(reader, box))
                "mdia" -> {
                    val mdia = parseMdiaSummary(reader, box)
                    handlerType = mdia.handlerType
                    timescale = mdia.timescale
                    stblStart = mdia.stblStart
                    stblEnd = mdia.stblEnd
                }
            }
            if (box.end <= box.start) break
            reader.seek(box.end)
        }

        return TrakSummary(
            trackId = trackId,
            handlerType = handlerType,
            timescale = timescale,
            chapRefTrackIds = chapRefs,
            stblStart = stblStart,
            stblEnd = stblEnd
        )
    }

    private data class MdiaSummary(
        val handlerType: String?,
        val timescale: Long,
        val stblStart: Long?,
        val stblEnd: Long?
    )

    private fun parseMdiaSummary(reader: ChannelBinaryReader, mdiaBox: Box): MdiaSummary {
        var handlerType: String? = null
        var timescale = 0L
        var stblStart: Long? = null
        var stblEnd: Long? = null

        reader.seek(mdiaBox.payloadStart)
        var guard = 0
        while (reader.position < mdiaBox.end && guard < 128) {
            guard++
            val box = readBoxHeader(reader, mdiaBox.end) ?: break
            when (box.type) {
                "mdhd" -> timescale = parseMdhdTimescale(reader, box)
                "hdlr" -> handlerType = parseHdlrType(reader, box)
                "minf" -> {
                    val stbl = findChildBox(reader, box, "stbl")
                    if (stbl != null) {
                        stblStart = stbl.payloadStart
                        stblEnd = stbl.end
                    }
                }
            }
            if (box.end <= box.start) break
            reader.seek(box.end)
        }

        return MdiaSummary(
            handlerType = handlerType,
            timescale = timescale,
            stblStart = stblStart,
            stblEnd = stblEnd
        )
    }

    private fun parseTkhdTrackId(reader: ChannelBinaryReader, box: Box): Long? {
        reader.seek(box.payloadStart)
        if (reader.remaining(box.end) < 16L) return null
        val version = reader.readByte()
        reader.skip(3L) // flags
        when (version) {
            0 -> {
                if (reader.remaining(box.end) < 12L) return null
                reader.skip(8L) // creation_time(4) + modification_time(4)
                return reader.readUInt32BE().takeIf { it >= 0L }
            }
            1 -> {
                if (reader.remaining(box.end) < 20L) return null
                reader.skip(16L) // creation_time(8) + modification_time(8)
                return reader.readUInt32BE().takeIf { it >= 0L }
            }
            else -> return null
        }
    }

    private fun parseMdhdTimescale(reader: ChannelBinaryReader, box: Box): Long {
        reader.seek(box.payloadStart)
        if (reader.remaining(box.end) < 16L) return 0L
        val version = reader.readByte()
        reader.skip(3L) // flags
        return when (version) {
            0 -> {
                if (reader.remaining(box.end) < 12L) return 0L
                reader.skip(8L) // creation_time(4) + modification_time(4)
                reader.readUInt32BE().coerceAtLeast(0L)
            }
            1 -> {
                if (reader.remaining(box.end) < 20L) return 0L
                reader.skip(16L) // creation_time(8) + modification_time(8)
                reader.readUInt32BE().coerceAtLeast(0L)
            }
            else -> 0L
        }
    }

    private fun parseHdlrType(reader: ChannelBinaryReader, box: Box): String? {
        reader.seek(box.payloadStart)
        if (reader.remaining(box.end) < 12L) return null
        reader.skip(8L) // version(1) + flags(3) + pre_defined/component_type(4)
        return reader.readFourCC()
    }

    private fun parseTrefChapTrackIds(reader: ChannelBinaryReader, trefBox: Box): List<Long> {
        val result = mutableListOf<Long>()
        reader.seek(trefBox.payloadStart)
        var guard = 0
        while (reader.position < trefBox.end && guard < 64) {
            guard++
            val box = readBoxHeader(reader, trefBox.end) ?: break
            if (box.type == "chap") {
                reader.seek(box.payloadStart)
                while (reader.remaining(box.end) >= 4L && result.size < 32) {
                    val id = reader.readUInt32BE()
                    if (id > 0L) result.add(id)
                }
            }
            if (box.end <= box.start) break
            reader.seek(box.end)
        }
        return result
    }

    private fun parseQuickTimeChapters(
        reader: ChannelBinaryReader,
        tracks: List<TrakSummary>
    ): List<RawChapter> {
        if (tracks.isEmpty()) return emptyList()

        // Prefer `tref > chap` on a video ("vide") track; fallback to any track with `tref > chap`
        val chapTrackIds = tracks
            .filter { it.handlerType == "vide" && it.chapRefTrackIds.isNotEmpty() }
            .flatMap { it.chapRefTrackIds }
            .ifEmpty { tracks.flatMap { it.chapRefTrackIds } }

        if (chapTrackIds.isEmpty()) return emptyList()

        val trackById = tracks.mapNotNull { t -> t.trackId?.let { it to t } }.toMap()
        for (chapId in chapTrackIds) {
            val chapTrack = trackById[chapId] ?: continue
            val stblStart = chapTrack.stblStart ?: continue
            val stblEnd = chapTrack.stblEnd ?: continue
            if (chapTrack.timescale <= 0L) continue

            val chapters = readQuickTimeChapterTrack(
                reader = reader,
                timescale = chapTrack.timescale,
                stblStart = stblStart,
                stblEnd = stblEnd
            )
            if (chapters.isNotEmpty()) {
                return chapters
            }
        }
        return emptyList()
    }

    private fun readQuickTimeChapterTrack(
        reader: ChannelBinaryReader,
        timescale: Long,
        stblStart: Long,
        stblEnd: Long
    ): List<RawChapter> {
        var sttsEntries: List<SttsEntry> = emptyList()
        var sampleSizes: IntArray = IntArray(0)
        var stscEntries: List<StscEntry> = emptyList()
        var chunkOffsets: LongArray = LongArray(0)

        reader.seek(stblStart)
        var guard = 0
        while (reader.position < stblEnd && guard < 128) {
            guard++
            val box = readBoxHeader(reader, stblEnd) ?: break
            when (box.type) {
                "stts" -> sttsEntries = parseStts(reader, box)
                "stsz" -> sampleSizes = parseStsz(reader, box)
                "stsc" -> stscEntries = parseStsc(reader, box)
                "stco" -> chunkOffsets = parseStco(reader, box)
                "co64" -> chunkOffsets = parseCo64(reader, box)
            }
            if (box.end <= box.start) break
            reader.seek(box.end)
        }

        if (sampleSizes.isEmpty() || chunkOffsets.isEmpty() || stscEntries.isEmpty() || sttsEntries.isEmpty()) {
            return emptyList()
        }

        // Expand sample start/end timestamps from stts
        val sampleCount = minOf(sampleSizes.size, MAX_CHAPTER_SAMPLES)
        val startMsList = LongArray(sampleCount)
        val endMsList = LongArray(sampleCount)
        var timeSampleIdx = 0
        var accumulatedTicks = 0L
        for (entry in sttsEntries) {
            var count = entry.sampleCount
            while (count > 0L && timeSampleIdx < sampleCount) {
                startMsList[timeSampleIdx] = ticksToMs(accumulatedTicks, timescale)
                accumulatedTicks += entry.sampleDelta
                endMsList[timeSampleIdx] = ticksToMs(accumulatedTicks, timescale)
                timeSampleIdx++
                count--
            }
            if (timeSampleIdx >= sampleCount) break
        }
        val validTimedCount = minOf(sampleCount, timeSampleIdx)
        if (validTimedCount == 0) return emptyList()

        // Resolve sample byte offsets using stsc + stco/co64 + stsz
        val sampleOffsets = LongArray(validTimedCount) { -1L }
        var sampleIdx = 0
        for (i in stscEntries.indices) {
            val entry = stscEntries[i]
            val firstChunk = entry.firstChunk.coerceAtLeast(1)
            val lastChunk = if (i + 1 < stscEntries.size) {
                (stscEntries[i + 1].firstChunk - 1).coerceAtMost(chunkOffsets.size)
            } else {
                chunkOffsets.size
            }
            if (entry.samplesPerChunk <= 0) continue
            for (chunkNum in firstChunk..lastChunk) {
                if (chunkNum - 1 !in chunkOffsets.indices) break
                var offset = chunkOffsets[chunkNum - 1]
                for (s in 0 until entry.samplesPerChunk) {
                    if (sampleIdx >= validTimedCount) break
                    sampleOffsets[sampleIdx] = offset
                    offset += sampleSizes[sampleIdx].toLong()
                    sampleIdx++
                }
                if (sampleIdx >= validTimedCount) break
            }
            if (sampleIdx >= validTimedCount) break
        }

        val chapters = ArrayList<RawChapter>(validTimedCount)
        for (i in 0 until validTimedCount) {
            val offset = sampleOffsets[i]
            val sampleSize = sampleSizes[i]
            val title = if (offset >= 0L && offset < reader.size && sampleSize >= 2) {
                readQuickTimeTextSample(reader, offset, sampleSize)
            } else {
                ""
            }
            chapters.add(
                RawChapter(
                    startMs = startMsList[i],
                    endMs = endMsList[i],
                    title = title
                )
            )
        }
        return chapters
    }

    /**
     * Each QuickTime chapter text sample starts with a 2-byte big-endian byte length followed by
     * the chapter title encoded as UTF-8, or UTF-16 if it begins with a UTF-16 BOM.
     */
    private fun readQuickTimeTextSample(
        reader: ChannelBinaryReader,
        offset: Long,
        sampleSize: Int
    ): String {
        reader.seek(offset)
        val available = minOf(sampleSize.toLong(), reader.remaining()).toInt()
        if (available < 2) return ""
        val declaredLen = reader.readUInt16BE()
        if (declaredLen <= 0) return ""
        val byteLen = minOf(declaredLen, available - 2, ChannelBinaryReader.MAX_TITLE_BYTES)
        if (byteLen <= 0) return ""
        val bytes = reader.readBytes(byteLen, ChannelBinaryReader.MAX_TITLE_BYTES) ?: return ""

        val decoded = when {
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> {
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            }
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> {
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            }
            else -> {
                String(bytes, Charsets.UTF_8)
            }
        }
        return decoded.trimEnd('\u0000')
    }

    /**
     * Nero chapters: `moov > udta > chpl`.
     * Layout:
     * - 1 byte version
     * - 3 bytes flags
     * - 4 bytes reserved (when version == 1)
     * - 1 byte chapter count
     * - Per entry: 8-byte start time in 100-nanosecond units, 1-byte title length, UTF-8 title.
     */
    private fun parseNeroChapters(reader: ChannelBinaryReader, udtaBox: Box): List<RawChapter> {
        val chplBox = findChildBox(reader, udtaBox, "chpl") ?: return emptyList()
        reader.seek(chplBox.payloadStart)
        if (reader.remaining(chplBox.end) < 5L) return emptyList()

        val version = reader.readByte()
        if (version < 0) return emptyList()
        reader.skip(3L) // flags
        if (version == 1) {
            if (reader.remaining(chplBox.end) < 5L) return emptyList()
            reader.skip(4L) // reserved
        }
        val count = reader.readByte()
        if (count <= 0) return emptyList()

        val chapters = ArrayList<RawChapter>(count)
        for (i in 0 until count) {
            if (reader.remaining(chplBox.end) < 9L) break
            val start100Ns = reader.readInt64BE()
            if (start100Ns < 0L) break
            val titleLen = reader.readByte()
            if (titleLen < 0) break
            val clampedLen = minOf(titleLen.toLong(), reader.remaining(chplBox.end)).toInt()
            val title = if (clampedLen > 0) {
                reader.readString(clampedLen, Charsets.UTF_8)
            } else {
                ""
            }
            chapters.add(
                RawChapter(
                    startMs = start100Ns / 10_000L,
                    endMs = null,
                    title = title
                )
            )
        }
        return chapters
    }

    private fun parseStts(reader: ChannelBinaryReader, box: Box): List<SttsEntry> {
        reader.seek(box.payloadStart)
        if (reader.remaining(box.end) < 8L) return emptyList()
        reader.skip(4L) // version + flags
        val count = reader.readUInt32BE()
        if (count <= 0L) return emptyList()
        val maxEntries = minOf(count, (reader.remaining(box.end) / 8L), MAX_CHAPTER_SAMPLES.toLong()).toInt()
        val list = ArrayList<SttsEntry>(maxEntries)
        for (i in 0 until maxEntries) {
            val sampleCount = reader.readUInt32BE()
            val sampleDelta = reader.readUInt32BE()
            if (sampleCount < 0L || sampleDelta < 0L) break
            list.add(SttsEntry(sampleCount, sampleDelta))
        }
        return list
    }

    private fun parseStsz(reader: ChannelBinaryReader, box: Box): IntArray {
        reader.seek(box.payloadStart)
        if (reader.remaining(box.end) < 12L) return IntArray(0)
        reader.skip(4L) // version + flags
        val fixedSize = reader.readUInt32BE()
        val sampleCount = reader.readUInt32BE()
        if (fixedSize < 0L || sampleCount <= 0L) return IntArray(0)
        val clampedCount = minOf(sampleCount, MAX_CHAPTER_SAMPLES.toLong()).toInt()
        if (fixedSize > 0L) {
            val safeFixed = fixedSize.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            return IntArray(clampedCount) { safeFixed }
        }
        val readableCount = minOf(clampedCount.toLong(), reader.remaining(box.end) / 4L).toInt()
        val sizes = IntArray(readableCount)
        for (i in 0 until readableCount) {
            val s = reader.readUInt32BE()
            if (s < 0L) return sizes.copyOf(i)
            sizes[i] = s.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
        return sizes
    }

    private fun parseStsc(reader: ChannelBinaryReader, box: Box): List<StscEntry> {
        reader.seek(box.payloadStart)
        if (reader.remaining(box.end) < 8L) return emptyList()
        reader.skip(4L) // version + flags
        val count = reader.readUInt32BE()
        if (count <= 0L) return emptyList()
        val maxEntries = minOf(count, (reader.remaining(box.end) / 12L), MAX_CHAPTER_SAMPLES.toLong()).toInt()
        val list = ArrayList<StscEntry>(maxEntries)
        for (i in 0 until maxEntries) {
            val firstChunk = reader.readUInt32BE()
            val samplesPerChunk = reader.readUInt32BE()
            reader.skip(4L) // sample_description_index
            if (firstChunk <= 0L || samplesPerChunk < 0L) break
            list.add(
                StscEntry(
                    firstChunk = firstChunk.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                    samplesPerChunk = samplesPerChunk.coerceAtMost(MAX_CHAPTER_SAMPLES.toLong()).toInt()
                )
            )
        }
        return list
    }

    private fun parseStco(reader: ChannelBinaryReader, box: Box): LongArray {
        reader.seek(box.payloadStart)
        if (reader.remaining(box.end) < 8L) return LongArray(0)
        reader.skip(4L) // version + flags
        val count = reader.readUInt32BE()
        if (count <= 0L) return LongArray(0)
        val maxEntries = minOf(count, (reader.remaining(box.end) / 4L), MAX_CHAPTER_SAMPLES.toLong()).toInt()
        val offsets = LongArray(maxEntries)
        for (i in 0 until maxEntries) {
            val off = reader.readUInt32BE()
            if (off < 0L) return offsets.copyOf(i)
            offsets[i] = off
        }
        return offsets
    }

    private fun parseCo64(reader: ChannelBinaryReader, box: Box): LongArray {
        reader.seek(box.payloadStart)
        if (reader.remaining(box.end) < 8L) return LongArray(0)
        reader.skip(4L) // version + flags
        val count = reader.readUInt32BE()
        if (count <= 0L) return LongArray(0)
        val maxEntries = minOf(count, (reader.remaining(box.end) / 8L), MAX_CHAPTER_SAMPLES.toLong()).toInt()
        val offsets = LongArray(maxEntries)
        for (i in 0 until maxEntries) {
            val off = reader.readInt64BE()
            if (off < 0L) return offsets.copyOf(i)
            offsets[i] = off
        }
        return offsets
    }

    private fun findChildBox(reader: ChannelBinaryReader, parent: Box, targetType: String): Box? {
        reader.seek(parent.payloadStart)
        var guard = 0
        while (reader.position < parent.end && guard < 256) {
            guard++
            val box = readBoxHeader(reader, parent.end) ?: break
            if (box.type == targetType) return box
            if (box.end <= box.start) break
            reader.seek(box.end)
        }
        return null
    }

    private fun readBoxHeader(reader: ChannelBinaryReader, containerEnd: Long): Box? {
        val start = reader.position
        if (start + 8L > containerEnd) return null

        val size32 = reader.readUInt32BE()
        val type = reader.readFourCC() ?: return null
        if (size32 < 0L) return null

        var headerSize = 8L
        val boxSize: Long = when (size32) {
            0L -> containerEnd - start
            1L -> {
                if (start + 16L > containerEnd) return null
                headerSize = 16L
                val size64 = reader.readInt64BE()
                if (size64 < headerSize) return null
                size64
            }
            else -> {
                if (size32 < headerSize) return null
                size32
            }
        }

        if (type == "uuid") {
            if (boxSize < headerSize + 16L) return null
            headerSize += 16L
            reader.skip(16L)
        }

        val end = safeEnd(start, boxSize, containerEnd)
        val payloadStart = start + headerSize
        if (payloadStart > end) return null

        return Box(
            type = type,
            start = start,
            payloadStart = payloadStart,
            end = end
        )
    }

    private fun ticksToMs(ticks: Long, timescale: Long): Long {
        if (timescale <= 0L || ticks <= 0L) return 0L
        // Avoid Long overflow on huge tick counts while preserving millisecond precision
        val wholeSeconds = ticks / timescale
        val remTicks = ticks % timescale
        return wholeSeconds * 1_000L + (remTicks * 1_000L) / timescale
    }
}
