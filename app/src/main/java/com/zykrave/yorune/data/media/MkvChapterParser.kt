package com.zykrave.yorune.data.media

import com.zykrave.yorune.data.media.ChannelBinaryReader.Companion.safeEnd
import java.util.Locale

/**
 * Lightweight EBML / Matroska (MKV / WebM) chapter parser.
 *
 * Reads only the EBML header, Segment SeekHead(s), and Chapters element — skipping Clusters
 * and media payloads strictly by size without reading their content.
 */
internal object MkvChapterParser {

    private const val UNKNOWN_SIZE = -1L
    private const val MAX_TOP_LEVEL_ELEMENTS = 200_000
    private const val MAX_SEEK_HEAD_DEPTH = 4
    private const val MAX_CHAPTER_ATOMS = 5_000

    // EBML & Matroska Element IDs
    private const val ID_EBML = 0x1A45DFA3L
    private const val ID_SEGMENT = 0x18538067L
    private const val ID_SEEK_HEAD = 0x114D9B74L
    private const val ID_SEEK = 0x4DBBL
    private const val ID_SEEK_ID = 0x53ABL
    private const val ID_SEEK_POSITION = 0x53ACL
    private const val ID_INFO = 0x1549A966L
    private const val ID_TRACKS = 0x1654AE6BL
    private const val ID_CHAPTERS = 0x1043A770L
    private const val ID_CLUSTER = 0x1F43B675L
    private const val ID_CUES = 0x1C53BB6BL
    private const val ID_ATTACHMENTS = 0x1941A469L
    private const val ID_TAGS = 0x1254C367L
    private const val ID_VOID = 0xECL

    // Chapters hierarchy IDs
    private const val ID_EDITION_ENTRY = 0x45B9L
    private const val ID_EDITION_FLAG_DEFAULT = 0x45DBL
    private const val ID_EDITION_FLAG_ORDERED = 0x45DDL
    private const val ID_CHAPTER_ATOM = 0xB6L
    private const val ID_CHAPTER_TIME_START = 0x91L
    private const val ID_CHAPTER_TIME_END = 0x92L
    private const val ID_CHAPTER_FLAG_HIDDEN = 0x98L
    private const val ID_CHAPTER_FLAG_ENABLED = 0x4598L
    private const val ID_CHAPTER_SEGMENT_UID = 0x6E67L
    private const val ID_CHAPTER_DISPLAY = 0x80L
    private const val ID_CHAP_STRING = 0x85L
    private const val ID_CHAP_LANGUAGE = 0x437CL
    private const val ID_CHAP_LANGUAGE_IETF = 0x437DL

    // Common ISO 639-2 bibliographic <-> terminologic equivalence groups
    private val ISO_639_ALIASES: Map<String, Set<String>> = buildMap {
        val groups = listOf(
            setOf("en", "eng"),
            setOf("ja", "jpn"),
            setOf("fr", "fra", "fre"),
            setOf("de", "deu", "ger"),
            setOf("es", "spa"),
            setOf("zh", "zho", "chi"),
            setOf("nl", "nld", "dut"),
            setOf("cs", "ces", "cze"),
            setOf("el", "ell", "gre"),
            setOf("ro", "ron", "rum"),
            setOf("sk", "slk", "slo"),
            setOf("fa", "fas", "per"),
            setOf("ms", "msa", "may"),
            setOf("my", "mya", "bur"),
            setOf("hy", "hye", "arm"),
            setOf("ka", "kat", "geo"),
            setOf("is", "isl", "ice"),
            setOf("mk", "mkd", "mac"),
            setOf("sq", "sqi", "alb"),
            setOf("cy", "cym", "wel"),
            setOf("eu", "eus", "baq"),
            setOf("bo", "bod", "tib"),
            setOf("mi", "mri", "mao"),
            setOf("ko", "kor"),
            setOf("pt", "por"),
            setOf("ru", "rus"),
            setOf("it", "ita"),
            setOf("ar", "ara"),
            setOf("hi", "hin"),
            setOf("pl", "pol"),
            setOf("tr", "tur"),
            setOf("vi", "vie"),
            setOf("th", "tha"),
            setOf("id", "ind"),
            setOf("uk", "ukr"),
            setOf("sv", "swe"),
            setOf("da", "dan"),
            setOf("fi", "fin"),
            setOf("no", "nor", "nob", "nno"),
            setOf("he", "heb"),
            setOf("hu", "hun")
        )
        for (group in groups) {
            for (code in group) {
                put(code, group)
            }
        }
    }

    private data class EbmlElement(
        val id: Long,
        val size: Long,
        val dataStart: Long
    )

    private data class SeekHeadResult(
        val chaptersPositions: List<Long>,
        val seekHeadPositions: List<Long>
    )

    private data class ChapterDisplayEntry(
        val text: String,
        val languages: List<String>
    )

    private data class ParsedChapterAtom(
        val timeStartNs: Long?,
        val timeEndNs: Long?,
        val flagHidden: Boolean,
        val flagEnabled: Boolean,
        val hasSegmentUid: Boolean,
        val displays: List<ChapterDisplayEntry>
    )

    private data class ParsedEdition(
        val flagDefault: Boolean,
        val flagOrdered: Boolean,
        val usesSegmentUid: Boolean,
        val atoms: List<ParsedChapterAtom>
    )

    fun looksLikeEbml(reader: ChannelBinaryReader): Boolean {
        if (reader.size < 4L) return false
        reader.seek(0L)
        val b0 = reader.readByte()
        val b1 = reader.readByte()
        val b2 = reader.readByte()
        val b3 = reader.readByte()
        reader.seek(0L)
        return b0 == 0x1A && b1 == 0x45 && b2 == 0xDF && b3 == 0xA3
    }

    fun parse(
        reader: ChannelBinaryReader,
        deviceLocale: Locale = Locale.getDefault()
    ): List<RawChapter> {
        if (!looksLikeEbml(reader)) return emptyList()
        reader.seek(0L)

        // 1. Read and skip the EBML header
        val ebmlHeader = readElementHeader(reader, reader.size) ?: return emptyList()
        if (ebmlHeader.id != ID_EBML) return emptyList()
        if (ebmlHeader.size == UNKNOWN_SIZE) return emptyList()
        reader.seek(safeEnd(ebmlHeader.dataStart, ebmlHeader.size, reader.size))

        // 2. Find the Segment element (skipping any leading Void / padding)
        var segment: EbmlElement? = null
        var headerSkips = 0
        while (reader.position < reader.size && headerSkips < 32) {
            headerSkips++
            val elem = readElementHeader(reader, reader.size) ?: break
            if (elem.id == ID_SEGMENT) {
                segment = elem
                break
            }
            if (elem.size == UNKNOWN_SIZE) break
            val next = safeEnd(elem.dataStart, elem.size, reader.size)
            if (next <= elem.dataStart && elem.size > 0L) break
            reader.seek(next)
        }
        val seg = segment ?: return emptyList()

        val segmentDataOffset = seg.dataStart
        val segmentEnd = if (seg.size == UNKNOWN_SIZE) {
            reader.size
        } else {
            safeEnd(segmentDataOffset, seg.size, reader.size)
        }

        // 3. Scan top-level Segment elements: use SeekHead to jump straight to Chapters if present,
        //    otherwise scan by skipping elements (including Clusters) by size.
        val visitedSeekHeads = HashSet<Long>()
        var iterations = 0
        reader.seek(segmentDataOffset)

        while (reader.position < segmentEnd && iterations < MAX_TOP_LEVEL_ELEMENTS) {
            iterations++
            val elemStart = reader.position
            val elem = readElementHeader(reader, segmentEnd) ?: break

            when (elem.id) {
                ID_CHAPTERS -> {
                    return parseChaptersElement(reader, elem, segmentEnd, deviceLocale)
                }
                ID_SEEK_HEAD -> {
                    visitedSeekHeads.add(elemStart)
                    val chaptersFromSeek = resolveChaptersViaSeekHead(
                        reader = reader,
                        seekHeadElem = elem,
                        segmentDataOffset = segmentDataOffset,
                        segmentEnd = segmentEnd,
                        visitedSeekHeads = visitedSeekHeads,
                        depth = 0,
                        deviceLocale = deviceLocale
                    )
                    if (chaptersFromSeek != null) {
                        return chaptersFromSeek
                    }
                    // No Chapters entry in SeekHead(s); resume top-level scan after this SeekHead
                    if (elem.size == UNKNOWN_SIZE) {
                        // Reader was left at the element terminating the unknown-size SeekHead
                        // only if we hadn't jumped; if unknown-size SeekHead didn't have Chapters, stop safely.
                        break
                    }
                    reader.seek(safeEnd(elem.dataStart, elem.size, segmentEnd))
                }
                else -> {
                    // Skip Clusters and any other top-level elements strictly by size
                    if (elem.size == UNKNOWN_SIZE) {
                        // Cannot skip an unknown-size Cluster without reading media data
                        break
                    }
                    val nextPos = safeEnd(elem.dataStart, elem.size, segmentEnd)
                    if (nextPos <= elemStart) break
                    reader.seek(nextPos)
                }
            }
        }

        return emptyList()
    }

    private fun resolveChaptersViaSeekHead(
        reader: ChannelBinaryReader,
        seekHeadElem: EbmlElement,
        segmentDataOffset: Long,
        segmentEnd: Long,
        visitedSeekHeads: MutableSet<Long>,
        depth: Int,
        deviceLocale: Locale
    ): List<RawChapter>? {
        if (depth > MAX_SEEK_HEAD_DEPTH) return null
        val seekResult = parseSeekHead(reader, seekHeadElem, segmentEnd)

        // Direct pointer(s) to Chapters element
        for (relPos in seekResult.chaptersPositions) {
            if (relPos < 0L || relPos > segmentEnd - segmentDataOffset) continue
            val absPos = segmentDataOffset + relPos
            reader.seek(absPos)
            val target = readElementHeader(reader, segmentEnd) ?: continue
            if (target.id == ID_CHAPTERS) {
                return parseChaptersElement(reader, target, segmentEnd, deviceLocale)
            }
        }

        // Secondary SeekHead pointer(s) (common in anime MKVs muxed with mkvmerge)
        for (relPos in seekResult.seekHeadPositions) {
            if (relPos < 0L || relPos > segmentEnd - segmentDataOffset) continue
            val absPos = segmentDataOffset + relPos
            if (!visitedSeekHeads.add(absPos)) continue
            reader.seek(absPos)
            val target = readElementHeader(reader, segmentEnd) ?: continue
            if (target.id == ID_SEEK_HEAD) {
                val found = resolveChaptersViaSeekHead(
                    reader = reader,
                    seekHeadElem = target,
                    segmentDataOffset = segmentDataOffset,
                    segmentEnd = segmentEnd,
                    visitedSeekHeads = visitedSeekHeads,
                    depth = depth + 1,
                    deviceLocale = deviceLocale
                )
                if (found != null) return found
            }
        }

        return null
    }

    private fun parseSeekHead(
        reader: ChannelBinaryReader,
        seekHeadElem: EbmlElement,
        segmentEnd: Long
    ): SeekHeadResult {
        val chaptersPositions = mutableListOf<Long>()
        val seekHeadPositions = mutableListOf<Long>()
        val isUnknown = seekHeadElem.size == UNKNOWN_SIZE
        val end = if (isUnknown) segmentEnd else safeEnd(seekHeadElem.dataStart, seekHeadElem.size, segmentEnd)

        reader.seek(seekHeadElem.dataStart)
        var guard = 0
        while (reader.position < end && guard < 1_000) {
            guard++
            val elemStart = reader.position
            val child = readElementHeader(reader, end) ?: break
            if (isUnknown && isTopLevelSegmentId(child.id)) {
                reader.seek(elemStart)
                break
            }
            if (child.id == ID_SEEK) {
                val seekEnd = if (child.size == UNKNOWN_SIZE) end else safeEnd(child.dataStart, child.size, end)
                var seekId: Long? = null
                var seekPos: Long? = null
                var seekGuard = 0
                while (reader.position < seekEnd && seekGuard < 32) {
                    seekGuard++
                    val subStart = reader.position
                    val sub = readElementHeader(reader, seekEnd) ?: break
                    if (child.size == UNKNOWN_SIZE && (sub.id == ID_SEEK || isTopLevelSegmentId(sub.id))) {
                        reader.seek(subStart)
                        break
                    }
                    when (sub.id) {
                        ID_SEEK_ID -> {
                            seekId = readUintValue(reader, sub.size, seekEnd)
                        }
                        ID_SEEK_POSITION -> {
                            seekPos = readUintValue(reader, sub.size, seekEnd)
                        }
                        else -> {
                            if (!skipElement(reader, sub, seekEnd, subStart)) break
                        }
                    }
                }
                if (seekId != null && seekPos != null) {
                    when (seekId) {
                        ID_CHAPTERS -> chaptersPositions.add(seekPos)
                        ID_SEEK_HEAD -> seekHeadPositions.add(seekPos)
                    }
                }
                if (child.size != UNKNOWN_SIZE) {
                    reader.seek(seekEnd)
                }
            } else {
                if (!skipElement(reader, child, end, elemStart)) break
            }
        }

        return SeekHeadResult(chaptersPositions, seekHeadPositions)
    }

    private fun parseChaptersElement(
        reader: ChannelBinaryReader,
        chaptersElem: EbmlElement,
        segmentEnd: Long,
        deviceLocale: Locale
    ): List<RawChapter> {
        val isUnknown = chaptersElem.size == UNKNOWN_SIZE
        val end = if (isUnknown) segmentEnd else safeEnd(chaptersElem.dataStart, chaptersElem.size, segmentEnd)
        val editions = mutableListOf<ParsedEdition>()

        reader.seek(chaptersElem.dataStart)
        var guard = 0
        while (reader.position < end && guard < 128) {
            guard++
            val elemStart = reader.position
            val child = readElementHeader(reader, end) ?: break
            if (isUnknown && isTopLevelSegmentId(child.id)) {
                reader.seek(elemStart)
                break
            }
            if (child.id == ID_EDITION_ENTRY) {
                editions.add(parseEditionEntry(reader, child, end))
            } else {
                if (!skipElement(reader, child, end, elemStart)) break
            }
        }

        if (editions.isEmpty()) return emptyList()

        // Skip any ordered edition that uses ChapterSegmentUID (linked files are not supported)
        val supportedEditions = editions.filterNot { it.flagOrdered && it.usesSegmentUid }
        if (supportedEditions.isEmpty()) return emptyList()

        // Prefer the edition with EditionFlagDefault = 1, otherwise the first edition
        val chosenEdition = supportedEditions.firstOrNull { it.flagDefault }
            ?: supportedEditions.first()

        val preferredLangCodes = extractPreferredLanguageCodes(deviceLocale)

        return chosenEdition.atoms
            .asSequence()
            .filter { !it.flagHidden && it.flagEnabled && it.timeStartNs != null }
            .map { atom ->
                val startMs = atom.timeStartNs!! / 1_000_000L
                val endMs = atom.timeEndNs?.let { it / 1_000_000L }
                val title = selectPreferredTitle(atom.displays, preferredLangCodes)
                RawChapter(
                    startMs = startMs,
                    endMs = endMs,
                    title = title
                )
            }
            .toList()
    }

    private fun parseEditionEntry(
        reader: ChannelBinaryReader,
        editionElem: EbmlElement,
        parentEnd: Long
    ): ParsedEdition {
        val isUnknown = editionElem.size == UNKNOWN_SIZE
        val end = if (isUnknown) parentEnd else safeEnd(editionElem.dataStart, editionElem.size, parentEnd)

        var flagDefault = false
        var flagOrdered = false
        var usesSegmentUid = false
        val atoms = mutableListOf<ParsedChapterAtom>()

        reader.seek(editionElem.dataStart)
        var guard = 0
        while (reader.position < end && guard < MAX_CHAPTER_ATOMS + 256) {
            guard++
            val elemStart = reader.position
            val child = readElementHeader(reader, end) ?: break
            if (isUnknown && (child.id == ID_EDITION_ENTRY || isTopLevelSegmentId(child.id))) {
                reader.seek(elemStart)
                break
            }
            when (child.id) {
                ID_EDITION_FLAG_DEFAULT -> {
                    flagDefault = readUintValue(reader, child.size, end) == 1L
                }
                ID_EDITION_FLAG_ORDERED -> {
                    flagOrdered = readUintValue(reader, child.size, end) == 1L
                }
                ID_CHAPTER_ATOM -> {
                    if (atoms.size < MAX_CHAPTER_ATOMS) {
                        val atom = parseChapterAtom(reader, child, end)
                        if (atom.hasSegmentUid) {
                            usesSegmentUid = true
                        }
                        atoms.add(atom)
                    } else {
                        if (!skipElement(reader, child, end, elemStart)) break
                    }
                }
                else -> {
                    if (!skipElement(reader, child, end, elemStart)) break
                }
            }
        }

        if (!isUnknown) {
            reader.seek(end)
        }
        return ParsedEdition(
            flagDefault = flagDefault,
            flagOrdered = flagOrdered,
            usesSegmentUid = usesSegmentUid,
            atoms = atoms
        )
    }

    private fun parseChapterAtom(
        reader: ChannelBinaryReader,
        atomElem: EbmlElement,
        parentEnd: Long
    ): ParsedChapterAtom {
        val isUnknown = atomElem.size == UNKNOWN_SIZE
        val end = if (isUnknown) parentEnd else safeEnd(atomElem.dataStart, atomElem.size, parentEnd)

        var timeStartNs: Long? = null
        var timeEndNs: Long? = null
        var flagHidden = false
        var flagEnabled = true
        var hasSegmentUid = false
        val displays = mutableListOf<ChapterDisplayEntry>()

        reader.seek(atomElem.dataStart)
        var guard = 0
        while (reader.position < end && guard < 512) {
            guard++
            val elemStart = reader.position
            val child = readElementHeader(reader, end) ?: break
            if (isUnknown && (
                    child.id == ID_CHAPTER_ATOM ||
                        child.id == ID_EDITION_ENTRY ||
                        isTopLevelSegmentId(child.id)
                    )
            ) {
                reader.seek(elemStart)
                break
            }
            when (child.id) {
                ID_CHAPTER_TIME_START -> {
                    timeStartNs = readUintValue(reader, child.size, end)
                }
                ID_CHAPTER_TIME_END -> {
                    timeEndNs = readUintValue(reader, child.size, end)
                }
                ID_CHAPTER_FLAG_HIDDEN -> {
                    flagHidden = readUintValue(reader, child.size, end) == 1L
                }
                ID_CHAPTER_FLAG_ENABLED -> {
                    val value = readUintValue(reader, child.size, end)
                    if (value != null) {
                        flagEnabled = value != 0L
                    }
                }
                ID_CHAPTER_SEGMENT_UID -> {
                    hasSegmentUid = true
                    if (!skipElement(reader, child, end, elemStart)) break
                }
                ID_CHAPTER_DISPLAY -> {
                    displays.add(parseChapterDisplay(reader, child, end))
                }
                ID_CHAPTER_ATOM -> {
                    // Top-level ChapterAtoms only: skip nested ChapterAtom elements by size
                    if (!skipElement(reader, child, end, elemStart)) break
                }
                else -> {
                    if (!skipElement(reader, child, end, elemStart)) break
                }
            }
        }

        if (!isUnknown) {
            reader.seek(end)
        }
        return ParsedChapterAtom(
            timeStartNs = timeStartNs,
            timeEndNs = timeEndNs,
            flagHidden = flagHidden,
            flagEnabled = flagEnabled,
            hasSegmentUid = hasSegmentUid,
            displays = displays
        )
    }

    private fun parseChapterDisplay(
        reader: ChannelBinaryReader,
        displayElem: EbmlElement,
        parentEnd: Long
    ): ChapterDisplayEntry {
        val isUnknown = displayElem.size == UNKNOWN_SIZE
        val end = if (isUnknown) parentEnd else safeEnd(displayElem.dataStart, displayElem.size, parentEnd)

        var text = ""
        val languages = mutableListOf<String>()

        reader.seek(displayElem.dataStart)
        var guard = 0
        while (reader.position < end && guard < 128) {
            guard++
            val elemStart = reader.position
            val child = readElementHeader(reader, end) ?: break
            if (isUnknown && (
                    child.id == ID_CHAPTER_DISPLAY ||
                        child.id == ID_CHAPTER_ATOM ||
                        child.id == ID_EDITION_ENTRY ||
                        isTopLevelSegmentId(child.id)
                    )
            ) {
                reader.seek(elemStart)
                break
            }
            when (child.id) {
                ID_CHAP_STRING -> {
                    text = readStringValue(reader, child.size, end)
                }
                ID_CHAP_LANGUAGE, ID_CHAP_LANGUAGE_IETF -> {
                    val lang = readStringValue(reader, child.size, end).trim()
                    if (lang.isNotEmpty()) {
                        languages.add(lang)
                    }
                }
                else -> {
                    if (!skipElement(reader, child, end, elemStart)) break
                }
            }
        }

        if (!isUnknown) {
            reader.seek(end)
        }
        // Per Matroska spec, default ChapLanguage when omitted is "eng"
        if (languages.isEmpty()) {
            languages.add("eng")
        }
        return ChapterDisplayEntry(text = text, languages = languages)
    }

    private fun selectPreferredTitle(
        displays: List<ChapterDisplayEntry>,
        preferredLangCodes: Set<String>
    ): String {
        if (displays.isEmpty()) return ""

        // 1. Display whose language matches the device language
        if (preferredLangCodes.isNotEmpty()) {
            val deviceMatch = displays.firstOrNull { entry ->
                entry.languages.any { lang -> normalizeLanguageCode(lang) in preferredLangCodes }
            }
            if (deviceMatch != null) return deviceMatch.text
        }

        // 2. Display whose language is "eng" / "en"
        val engMatch = displays.firstOrNull { entry ->
            entry.languages.any { lang ->
                val norm = normalizeLanguageCode(lang)
                norm == "eng" || norm == "en"
            }
        }
        if (engMatch != null) return engMatch.text

        // 3. First display
        return displays.first().text
    }

    private fun extractPreferredLanguageCodes(locale: Locale): Set<String> {
        val codes = LinkedHashSet<String>()
        val iso2 = locale.language.lowercase(Locale.ROOT).trim()
        if (iso2.isNotEmpty()) {
            codes.add(iso2)
            ISO_639_ALIASES[iso2]?.let { codes.addAll(it) }
        }
        val iso3 = runCatching { locale.isO3Language.lowercase(Locale.ROOT).trim() }.getOrNull()
        if (!iso3.isNullOrEmpty()) {
            codes.add(iso3)
            ISO_639_ALIASES[iso3]?.let { codes.addAll(it) }
        }
        return codes
    }

    private fun normalizeLanguageCode(raw: String): String {
        return raw
            .lowercase(Locale.ROOT)
            .substringBefore('-')
            .substringBefore('_')
            .trim()
    }

    private fun isTopLevelSegmentId(id: Long): Boolean {
        return id == ID_SEEK_HEAD ||
            id == ID_INFO ||
            id == ID_TRACKS ||
            id == ID_CHAPTERS ||
            id == ID_CLUSTER ||
            id == ID_CUES ||
            id == ID_ATTACHMENTS ||
            id == ID_TAGS ||
            id == ID_VOID
    }

    private fun skipElement(
        reader: ChannelBinaryReader,
        elem: EbmlElement,
        limit: Long,
        elemStart: Long
    ): Boolean {
        if (elem.size == UNKNOWN_SIZE) return false
        val nextPos = safeEnd(elem.dataStart, elem.size, limit)
        if (nextPos <= elemStart) return false
        reader.seek(nextPos)
        return true
    }

    private fun readUintValue(reader: ChannelBinaryReader, size: Long, limit: Long): Long? {
        if (size == UNKNOWN_SIZE || size < 0L || size > 8L) {
            if (size > 8L) {
                reader.seek(safeEnd(reader.position, size, limit))
            }
            return null
        }
        if (reader.remaining(limit) < size) return null
        return reader.readUnsignedIntBE(size.toInt())
    }

    private fun readStringValue(reader: ChannelBinaryReader, size: Long, limit: Long): String {
        if (size == UNKNOWN_SIZE || size <= 0L) return ""
        val avail = reader.remaining(limit)
        val toRead = minOf(size, avail)
        val clamped = minOf(toRead, ChannelBinaryReader.MAX_TITLE_BYTES.toLong()).toInt()
        val str = reader.readString(clamped, Charsets.UTF_8)
        if (toRead > clamped) {
            reader.skip(toRead - clamped)
        }
        return str
    }

    /**
     * Reads an EBML element header (variable-length ID 1..4 bytes + variable-length size 1..8 bytes).
     * Element IDs retain their leading VINT marker bit; element sizes strip it and detect all-1s unknown size.
     */
    private fun readElementHeader(reader: ChannelBinaryReader, limit: Long): EbmlElement? {
        if (reader.position >= limit) return null
        val id = readVintId(reader, limit) ?: return null
        val size = readVintSize(reader, limit) ?: return null
        return EbmlElement(id = id, size = size, dataStart = reader.position)
    }

    private fun readVintId(reader: ChannelBinaryReader, limit: Long): Long? {
        if (reader.position >= limit) return null
        val first = reader.readByte()
        if (first <= 0) return null

        val length = when {
            (first and 0x80) != 0 -> 1
            (first and 0x40) != 0 -> 2
            (first and 0x20) != 0 -> 3
            (first and 0x10) != 0 -> 4
            else -> return null
        }
        if (reader.remaining(limit) < length - 1) return null

        var value = first.toLong()
        for (i in 1 until length) {
            val b = reader.readByte()
            if (b < 0) return null
            value = (value shl 8) or b.toLong()
        }
        return value
    }

    private fun readVintSize(reader: ChannelBinaryReader, limit: Long): Long? {
        if (reader.position >= limit) return null
        val first = reader.readByte()
        if (first <= 0) return null

        var mask = 0x80
        var length = 1
        while (length <= 8 && (first and mask) == 0) {
            mask = mask ushr 1
            length++
        }
        if (length > 8) return null
        if (reader.remaining(limit) < length - 1) return null

        var value = (first and (mask - 1)).toLong()
        for (i in 1 until length) {
            val b = reader.readByte()
            if (b < 0) return null
            value = (value shl 8) or b.toLong()
        }

        // All data bits equal to 1 signals unknown/indeterminate element size
        val unknownSentinel = (1L shl (7 * length)) - 1L
        return if (value == unknownSentinel) UNKNOWN_SIZE else value
    }
}
