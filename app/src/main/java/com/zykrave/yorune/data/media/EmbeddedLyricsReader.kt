package com.zykrave.yorune.data.media

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.charset.Charset

/**
 * Lightweight, bounded tag-only reader for embedded audio lyrics.
 * Supports ID3v2.3/2.4 (USLT/SYLT), FLAC Vorbis comments, OGG Vorbis/Opus comments,
 * and MP4/M4A (moov/udta/meta/ilst/©lyr) without loading whole audio files.
 */
object EmbeddedLyricsReader {

    private const val MAX_TAG_BYTES = 2 * 1024 * 1024
    private const val MAX_LYRICS_BYTES = 200 * 1024
    private const val MAX_OGG_PAGES = 24

    suspend fun readLyrics(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching { readInternal(context, uri) }.getOrNull()
    }

    private fun readInternal(context: Context, uri: Uri): String? {
        val header = context.contentResolver.openInputStream(uri)?.use { input ->
            readAtMost(input, 12)
        } ?: return null

        if (header.size < 4) return null

        return when {
            header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte() -> {
                context.contentResolver.openInputStream(uri)?.use { readId3v2Lyrics(it) }
            }
            header[0] == 'f'.code.toByte() && header[1] == 'L'.code.toByte() && header[2] == 'a'.code.toByte() && header[3] == 'C'.code.toByte() -> {
                context.contentResolver.openInputStream(uri)?.use { readFlacLyrics(it) }
            }
            header[0] == 'O'.code.toByte() && header[1] == 'g'.code.toByte() && header[2] == 'g'.code.toByte() && header[3] == 'S'.code.toByte() -> {
                context.contentResolver.openInputStream(uri)?.use { readOggLyrics(it) }
            }
            header.size >= 8 && header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() && header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte() -> {
                readMp4Lyrics(context, uri)
            }
            else -> null
        }
    }

    // --- ID3v2.3 / ID3v2.4 (USLT & SYLT) ---

    private fun readId3v2Lyrics(input: InputStream): String? {
        val header = readExact(input, 10) ?: return null
        if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) return null
        val major = header[3].toInt() and 0xFF
        if (major != 3 && major != 4) return null
        val flags = header[5].toInt() and 0xFF
        val globalUnsync = (flags and 0x80) != 0
        val hasExtendedHeader = (flags and 0x40) != 0
        val tagSize = readSynchsafeInt(header, 6)
        if (tagSize <= 0 || tagSize > MAX_TAG_BYTES) return null

        val rawTag = readExact(input, tagSize) ?: return null
        val tagBytes = if (globalUnsync && major == 3) removeUnsync(rawTag) else rawTag

        var pos = 0
        if (hasExtendedHeader && pos + 4 <= tagBytes.size) {
            val extSize = if (major == 4) {
                readSynchsafeInt(tagBytes, pos)
            } else {
                4 + readIntBE(tagBytes, pos)
            }
            if (extSize < 4 || pos + extSize > tagBytes.size) return null
            pos += extSize
        }

        var plainCandidate: String? = null
        var syncedCandidate: String? = null

        while (pos + 10 <= tagBytes.size) {
            if (tagBytes[pos] == 0.toByte()) break
            val frameId = String(tagBytes, pos, 4, Charsets.ISO_8859_1)
            val frameSize = if (major == 4) {
                readSynchsafeInt(tagBytes, pos + 4)
            } else {
                readIntBE(tagBytes, pos + 4)
            }
            val frameFlags = ((tagBytes[pos + 8].toInt() and 0xFF) shl 8) or (tagBytes[pos + 9].toInt() and 0xFF)
            pos += 10
            if (frameSize <= 0 || frameSize > tagBytes.size - pos) break

            if (frameId == "USLT" || frameId == "SYLT") {
                var frameData = tagBytes.copyOfRange(pos, pos + frameSize)
                if (major == 4 && (frameFlags and 0x0002) != 0) {
                    frameData = removeUnsync(frameData)
                }
                if (frameId == "SYLT") {
                    val sylt = parseSyltFrame(frameData)
                    if (!sylt.isNullOrBlank()) {
                        syncedCandidate = sylt
                    }
                } else {
                    val uslt = parseUsltFrame(frameData)
                    if (!uslt.isNullOrBlank()) {
                        if (LyricsParser.isSynced(LyricsParser.parse(uslt))) {
                            if (syncedCandidate == null) syncedCandidate = uslt
                        } else if (plainCandidate == null) {
                            plainCandidate = uslt
                        }
                    }
                }
            }
            pos += frameSize
        }

        return capLyrics(syncedCandidate ?: plainCandidate)
    }

    private fun parseUsltFrame(data: ByteArray): String? {
        if (data.size < 5) return null
        val encoding = data[0].toInt() and 0xFF
        val descStart = 4
        val textStart = skipNullTerminated(data, descStart, encoding)
        if (textStart < 0 || textStart >= data.size) return null
        return decodeId3Text(data, textStart, data.size - textStart, encoding)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun parseSyltFrame(data: ByteArray): String? {
        if (data.size < 7) return null
        val encoding = data[0].toInt() and 0xFF
        val tsFormat = data[4].toInt() and 0xFF
        if (tsFormat != 2) return null // Only millisecond timestamps
        var pos = skipNullTerminated(data, 6, encoding)
        if (pos < 0) return null

        val sb = StringBuilder()
        while (pos < data.size) {
            val nextNull = findNullTerminator(data, pos, encoding)
            if (nextNull < 0) break
            val lineText = decodeId3Text(data, pos, nextNull - pos, encoding).orEmpty()
                .replace("\r", "")
                .replace("\n", " ")
                .trim()
            val tsOffset = nextNull + terminatorSize(encoding)
            if (tsOffset + 4 > data.size) break
            val tsMs = readIntBE(data, tsOffset).toLong() and 0xFFFFFFFFL
            pos = tsOffset + 4
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(LyricsParser.formatTimestamp(tsMs)).append(lineText)
            if (sb.length > MAX_LYRICS_BYTES) break
        }
        return sb.toString().trim().takeIf { it.isNotEmpty() }
    }

    private fun terminatorSize(encoding: Int): Int = if (encoding == 1 || encoding == 2) 2 else 1

    private fun findNullTerminator(data: ByteArray, start: Int, encoding: Int): Int {
        var i = start
        if (encoding == 1 || encoding == 2) {
            while (i + 1 < data.size) {
                if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) return i
                i += 2
            }
        } else {
            while (i < data.size) {
                if (data[i] == 0.toByte()) return i
                i++
            }
        }
        return -1
    }

    private fun skipNullTerminated(data: ByteArray, start: Int, encoding: Int): Int {
        val term = findNullTerminator(data, start, encoding)
        return if (term < 0) -1 else term + terminatorSize(encoding)
    }

    private fun decodeId3Text(data: ByteArray, offset: Int, length: Int, encoding: Int): String? {
        if (length <= 0 || offset + length > data.size) return null
        val boundedLen = length.coerceAtMost(MAX_LYRICS_BYTES)
        val charset: Charset = when (encoding) {
            0 -> Charsets.ISO_8859_1
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.UTF_8
        }
        return String(data, offset, boundedLen, charset)
            .replace("\u0000", "")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
    }

    private fun removeUnsync(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(data.size)
        var i = 0
        while (i < data.size) {
            val b = data[i]
            out.write(b.toInt())
            if (b == 0xFF.toByte() && i + 1 < data.size && data[i + 1] == 0x00.toByte()) {
                i += 2
            } else {
                i++
            }
        }
        return out.toByteArray()
    }

    // --- FLAC (VORBIS_COMMENT) ---

    private fun readFlacLyrics(input: InputStream): String? {
        val magic = readExact(input, 4) ?: return null
        if (String(magic, Charsets.ISO_8859_1) != "fLaC") return null

        while (true) {
            val blockHeader = readExact(input, 4) ?: return null
            val isLast = (blockHeader[0].toInt() and 0x80) != 0
            val blockType = blockHeader[0].toInt() and 0x7F
            val blockLen = ((blockHeader[1].toInt() and 0xFF) shl 16) or
                ((blockHeader[2].toInt() and 0xFF) shl 8) or
                (blockHeader[3].toInt() and 0xFF)
            if (blockLen > MAX_TAG_BYTES) return null

            if (blockType == 4) {
                val commentBytes = readExact(input, blockLen) ?: return null
                return parseVorbisCommentBlock(commentBytes, 0)
            } else {
                if (!skipExact(input, blockLen.toLong())) return null
            }
            if (isLast) return null
        }
    }

    // --- OGG Vorbis & Opus ---

    private fun readOggLyrics(input: InputStream): String? {
        var packetIndex = 0
        val currentPacket = ByteArrayOutputStream()
        var pagesRead = 0
        var totalBytesRead = 0

        while (pagesRead < MAX_OGG_PAGES && totalBytesRead < MAX_TAG_BYTES) {
            val pageHeader = readExact(input, 27) ?: break
            if (pageHeader[0] != 'O'.code.toByte() ||
                pageHeader[1] != 'g'.code.toByte() ||
                pageHeader[2] != 'g'.code.toByte() ||
                pageHeader[3] != 'S'.code.toByte()
            ) {
                break
            }
            pagesRead++
            totalBytesRead += 27
            val headerType = pageHeader[5].toInt() and 0xFF
            val isContinued = (headerType and 0x01) != 0
            if (currentPacket.size() > 0 && !isContinued) {
                currentPacket.reset()
            }

            val numSegments = pageHeader[26].toInt() and 0xFF
            val segTable = readExact(input, numSegments) ?: break
            totalBytesRead += numSegments
            var pageBodySize = 0
            for (s in segTable) {
                pageBodySize += (s.toInt() and 0xFF)
            }
            if (pageBodySize > MAX_TAG_BYTES || totalBytesRead + pageBodySize > MAX_TAG_BYTES) break
            val pageBody = readExact(input, pageBodySize) ?: break
            totalBytesRead += pageBodySize

            var offset = 0
            for (seg in segTable) {
                val segLen = seg.toInt() and 0xFF
                if (currentPacket.size() + segLen > MAX_TAG_BYTES) return null
                if (segLen > 0) {
                    currentPacket.write(pageBody, offset, segLen)
                    offset += segLen
                }
                if (segLen < 255) {
                    val packet = currentPacket.toByteArray()
                    currentPacket.reset()
                    if (packetIndex == 0) {
                        val isOpus = packet.size >= 8 &&
                            String(packet, 0, 8, Charsets.ISO_8859_1) == "OpusHead"
                        val isVorbis = packet.size >= 7 && packet[0] == 1.toByte() &&
                            String(packet, 1, 6, Charsets.ISO_8859_1) == "vorbis"
                        if (!isOpus && !isVorbis) return null
                    } else if (packetIndex == 1) {
                        val commentOffset = when {
                            packet.size >= 7 && packet[0] == 3.toByte() &&
                                String(packet, 1, 6, Charsets.ISO_8859_1) == "vorbis" -> 7
                            packet.size >= 8 &&
                                String(packet, 0, 8, Charsets.ISO_8859_1) == "OpusTags" -> 8
                            else -> -1
                        }
                        if (commentOffset >= 0) {
                            return parseVorbisCommentBlock(packet, commentOffset)
                        }
                        return null
                    }
                    packetIndex++
                }
            }
        }
        return null
    }

    private fun parseVorbisCommentBlock(data: ByteArray, startOffset: Int): String? {
        var pos = startOffset
        if (pos + 4 > data.size) return null
        val vendorLen = readIntLE(data, pos)
        pos += 4
        if (vendorLen < 0 || vendorLen > data.size - pos) return null
        pos += vendorLen
        if (pos + 4 > data.size) return null
        val count = readIntLE(data, pos)
        pos += 4
        if (count <= 0 || count > 10_000) return null

        var synced: String? = null
        var plain: String? = null

        for (i in 0 until count) {
            if (pos + 4 > data.size) break
            val len = readIntLE(data, pos)
            pos += 4
            if (len < 0 || len > data.size - pos) break
            if (len <= MAX_LYRICS_BYTES) {
                val entry = String(data, pos, len, Charsets.UTF_8)
                val eq = entry.indexOf('=')
                if (eq > 0) {
                    val key = entry.substring(0, eq).uppercase()
                    if (key == "LYRICS" ||
                        key == "UNSYNCEDLYRICS" ||
                        key == "UNSYNCED LYRICS" ||
                        key == "SYNCEDLYRICS"
                    ) {
                        val value = entry.substring(eq + 1)
                            .replace("\r\n", "\n")
                            .replace("\r", "\n")
                            .trim()
                        if (value.isNotEmpty()) {
                            val isSyncedValue = key == "SYNCEDLYRICS" ||
                                LyricsParser.isSynced(LyricsParser.parse(value))
                            if (isSyncedValue) {
                                if (synced == null) synced = value
                            } else if (plain == null) {
                                plain = value
                            }
                        }
                    }
                }
            }
            pos += len
        }
        return capLyrics(synced ?: plain)
    }

    // --- MP4 / M4A (moov/udta/meta/ilst/©lyr) ---

    private fun readMp4Lyrics(context: Context, uri: Uri): String? {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
        return pfd.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { fis ->
                val ch = fis.channel
                val fileSize = ch.size()
                val moov = findMp4Box(ch, 0L, fileSize, "moov") ?: return@use null
                val udta = findMp4Box(ch, moov.dataStart, moov.end, "udta") ?: return@use null
                val meta = findMp4Box(ch, udta.dataStart, udta.end, "meta") ?: return@use null
                if (meta.dataStart + 4 > meta.end) return@use null
                // meta is a FullBox (4 bytes version + flags before child boxes)
                val ilst = findMp4Box(ch, meta.dataStart + 4, meta.end, "ilst") ?: return@use null
                val lyrKey = byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte())
                val lyrBox = findMp4BoxByBytes(ch, ilst.dataStart, ilst.end, lyrKey) ?: return@use null
                val dataBox = findMp4Box(ch, lyrBox.dataStart, lyrBox.end, "data") ?: return@use null
                val payloadStart = dataBox.dataStart + 8 // 4B type/flags + 4B locale
                val payloadLen = (dataBox.end - payloadStart).toInt()
                if (payloadLen <= 0 || payloadLen > MAX_LYRICS_BYTES) return@use null
                val buf = ByteBuffer.allocate(payloadLen)
                ch.position(payloadStart)
                while (buf.hasRemaining()) {
                    if (ch.read(buf) <= 0) break
                }
                val text = String(buf.array(), 0, buf.position(), Charsets.UTF_8)
                    .replace("\r\n", "\n")
                    .replace("\r", "\n")
                    .trim()
                capLyrics(text.takeIf { it.isNotEmpty() })
            }
        }
    }

    private data class Mp4Box(val dataStart: Long, val end: Long)

    private fun findMp4Box(ch: FileChannel, start: Long, limit: Long, targetType: String): Mp4Box? {
        return findMp4BoxByBytes(ch, start, limit, targetType.toByteArray(Charsets.ISO_8859_1))
    }

    private fun findMp4BoxByBytes(ch: FileChannel, start: Long, limit: Long, targetBytes: ByteArray): Mp4Box? {
        var pos = start
        val header = ByteBuffer.allocate(8)
        val extHeader = ByteBuffer.allocate(8)
        while (pos + 8 <= limit) {
            header.clear()
            ch.position(pos)
            if (readFully(ch, header) < 8) return null
            header.flip()
            val size32 = header.int.toLong() and 0xFFFFFFFFL
            val typeBytes = ByteArray(4)
            header.get(typeBytes)

            var headerSize = 8L
            val boxSize = when (size32) {
                0L -> limit - pos
                1L -> {
                    if (pos + 16 > limit) return null
                    extHeader.clear()
                    if (readFully(ch, extHeader) < 8) return null
                    extHeader.flip()
                    headerSize = 16L
                    extHeader.long
                }
                else -> size32
            }
            if (boxSize < headerSize || pos + boxSize > limit) return null
            if (typeBytes.contentEquals(targetBytes)) {
                return Mp4Box(pos + headerSize, pos + boxSize)
            }
            pos += boxSize
        }
        return null
    }

    private fun readFully(ch: FileChannel, dst: ByteBuffer): Int {
        var total = 0
        while (dst.hasRemaining()) {
            val n = ch.read(dst)
            if (n <= 0) break
            total += n
        }
        return total
    }

    // --- Byte & Stream Helpers ---

    private fun capLyrics(text: String?): String? {
        if (text.isNullOrBlank()) return null
        return if (text.length > MAX_LYRICS_BYTES) text.substring(0, MAX_LYRICS_BYTES) else text
    }

    private fun readAtMost(input: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val n = input.read(buf, offset, count - offset)
            if (n <= 0) break
            offset += n
        }
        return if (offset == count) buf else buf.copyOf(offset)
    }

    private fun readExact(input: InputStream, count: Int): ByteArray? {
        if (count <= 0) return ByteArray(0)
        val buf = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val n = input.read(buf, offset, count - offset)
            if (n <= 0) return null
            offset += n
        }
        return buf
    }

    private fun skipExact(input: InputStream, count: Long): Boolean {
        var remaining = count
        val scratch = ByteArray(4096)
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val n = input.read(scratch, 0, minOf(remaining, scratch.size.toLong()).toInt())
                if (n <= 0) return false
                remaining -= n
            }
        }
        return true
    }

    private fun readSynchsafeInt(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0x7F) shl 21) or
            ((data[offset + 1].toInt() and 0x7F) shl 14) or
            ((data[offset + 2].toInt() and 0x7F) shl 7) or
            (data[offset + 3].toInt() and 0x7F)
    }

    private fun readIntBE(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)
    }

    private fun readIntLE(data: ByteArray, offset: Int): Int {
        return (data[offset].toInt() and 0xFF) or
            ((data[offset + 1].toInt() and 0xFF) shl 8) or
            ((data[offset + 2].toInt() and 0xFF) shl 16) or
            ((data[offset + 3].toInt() and 0xFF) shl 24)
    }
}
