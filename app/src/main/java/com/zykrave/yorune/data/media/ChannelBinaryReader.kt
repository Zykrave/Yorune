package com.zykrave.yorune.data.media

import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.charset.Charset

/**
 * Lightweight, bounded random-access binary reader backed by a [FileChannel].
 * Uses a small sliding byte buffer (16 KB) so sequential reads are fast without syscalls per byte,
 * while random seeks skip directly via [FileChannel] without ever loading the whole file into memory.
 */
internal class ChannelBinaryReader(
    private val channel: FileChannel,
    bufferSize: Int = DEFAULT_BUFFER_SIZE
) {
    val size: Long = runCatching { channel.size() }.getOrDefault(0L).coerceAtLeast(0L)

    private val buffer = ByteArray(bufferSize.coerceAtLeast(1024))
    private var bufStart: Long = -1L
    private var bufLen: Int = 0
    private var cursor: Long = 0L

    val position: Long
        get() = cursor

    fun seek(offset: Long) {
        cursor = offset.coerceIn(0L, size)
    }

    fun skip(bytes: Long) {
        if (bytes <= 0L) return
        cursor = if (cursor > size - bytes) size else cursor + bytes
    }

    fun remaining(limit: Long = size): Long {
        val effectiveLimit = minOf(limit, size)
        return (effectiveLimit - cursor).coerceAtLeast(0L)
    }

    /**
     * Reads one unsigned byte (0..255), or -1 if at EOF.
     */
    fun readByte(): Int {
        if (cursor >= size) return -1
        if (!ensureBuffered(cursor)) return -1
        val idx = (cursor - bufStart).toInt()
        cursor++
        return buffer[idx].toInt() and 0xFF
    }

    /**
     * Reads exactly [count] bytes into a new [ByteArray], or returns null if [count] is invalid,
     * exceeds [maxAllowed], or extends past EOF.
     */
    fun readBytes(count: Int, maxAllowed: Int = MAX_SAFE_ALLOCATION_BYTES): ByteArray? {
        if (count < 0 || count > maxAllowed) return null
        if (count == 0) return ByteArray(0)
        if (cursor > size - count) return null

        val out = ByteArray(count)
        var written = 0
        while (written < count) {
            if (!ensureBuffered(cursor)) return null
            val offsetInBuf = (cursor - bufStart).toInt()
            val availableInBuf = bufLen - offsetInBuf
            val toCopy = minOf(availableInBuf, count - written)
            System.arraycopy(buffer, offsetInBuf, out, written, toCopy)
            cursor += toCopy
            written += toCopy
        }
        return out
    }

    fun readUInt16BE(): Int {
        val b0 = readByte()
        val b1 = readByte()
        if (b0 < 0 || b1 < 0) return -1
        return (b0 shl 8) or b1
    }

    fun readUInt32BE(): Long {
        val b0 = readByte()
        val b1 = readByte()
        val b2 = readByte()
        val b3 = readByte()
        if (b0 < 0 || b1 < 0 || b2 < 0 || b3 < 0) return -1L
        return ((b0.toLong() shl 24) or
            (b1.toLong() shl 16) or
            (b2.toLong() shl 8) or
            b3.toLong())
    }

    fun readInt64BE(): Long {
        val hi = readUInt32BE()
        val lo = readUInt32BE()
        if (hi < 0L || lo < 0L) return -1L
        return (hi shl 32) or (lo and 0xFFFF_FFFFL)
    }

    /**
     * Reads an unsigned big-endian integer of 0..8 bytes (common in EBML).
     * Returns null on EOF or invalid byte count.
     */
    fun readUnsignedIntBE(byteCount: Int): Long? {
        if (byteCount < 0 || byteCount > 8) return null
        if (byteCount == 0) return 0L
        var result = 0L
        for (i in 0 until byteCount) {
            val b = readByte()
            if (b < 0) return null
            result = (result shl 8) or b.toLong()
        }
        return result
    }

    fun readFourCC(): String? {
        val bytes = readBytes(4) ?: return null
        val chars = CharArray(4) { i -> (bytes[i].toInt() and 0xFF).toChar() }
        return String(chars)
    }

    fun readString(
        byteCount: Int,
        charset: Charset = Charsets.UTF_8,
        maxAllowed: Int = MAX_TITLE_BYTES
    ): String {
        if (byteCount <= 0) return ""
        val clamped = minOf(byteCount, maxAllowed)
        val bytes = readBytes(clamped, maxAllowed) ?: return ""
        if (byteCount > clamped) {
            skip((byteCount - clamped).toLong())
        }
        return String(bytes, charset).trimEnd('\u0000')
    }

    private fun ensureBuffered(targetPos: Long): Boolean {
        if (bufStart >= 0L && targetPos >= bufStart && targetPos < bufStart + bufLen) {
            return true
        }
        if (targetPos < 0L || targetPos >= size) return false

        val toRead = minOf(buffer.size.toLong(), size - targetPos).toInt()
        if (toRead <= 0) return false

        val bb = ByteBuffer.wrap(buffer, 0, toRead)
        var readOffset = targetPos
        var totalRead = 0
        while (bb.hasRemaining()) {
            val n = channel.read(bb, readOffset)
            if (n <= 0) break
            readOffset += n
            totalRead += n
        }
        if (totalRead <= 0) return false
        bufStart = targetPos
        bufLen = totalRead
        return true
    }

    companion object {
        const val DEFAULT_BUFFER_SIZE = 16 * 1024
        const val MAX_TITLE_BYTES = 64 * 1024
        const val MAX_SAFE_ALLOCATION_BYTES = 2 * 1024 * 1024

        fun safeEnd(start: Long, length: Long, limit: Long): Long {
            if (length <= 0L) return minOf(start, limit)
            return if (start > limit - length) limit else start + length
        }
    }
}
