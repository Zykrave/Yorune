package com.zykrave.yorune.data.media

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import com.zykrave.yorune.BuildConfig
import com.zykrave.yorune.ui.common.formatDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.channels.FileChannel
import java.util.Locale

/**
 * Extracts embedded chapters from MKV/WebM and MP4/M4V/MOV video files via random-access
 * [FileChannel] reads without loading full files into memory.
 *
 * Results are cached in an in-memory LRU cache (50 entries) keyed by URI + file size + last-modified,
 * and all I/O executes on [Dispatchers.IO] with full error isolation.
 */
class ChapterRepository(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val localeProvider: () -> Locale = { Locale.getDefault() },
    private val maxCacheEntries: Int = DEFAULT_CACHE_SIZE
) {
    private data class CacheKey(
        val uri: String,
        val fileSize: Long,
        val lastModified: Long
    )

    private val cacheLock = Any()
    private val rawChapterCache = object : LinkedHashMap<CacheKey, List<RawChapter>>(
        maxCacheEntries + 1,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, List<RawChapter>>?): Boolean {
            return size > maxCacheEntries
        }
    }

    /**
     * Reads embedded chapters for [uri] on [Dispatchers.IO].
     * Returns an empty list if the file has fewer than 2 valid chapters, is unsupported,
     * or fails to open/parse for any reason. Never throws and never blocks the UI thread.
     */
    suspend fun getChapters(
        uri: Uri,
        videoDurationMs: Long = 0L
    ): List<VideoChapter> = withContext(ioDispatcher) {
        try {
            val fileMeta = queryFileMeta(uri)
            val cacheKey = CacheKey(
                uri = uri.toString(),
                fileSize = fileMeta.sizeBytes,
                lastModified = fileMeta.lastModified
            )

            val cachedRaw = synchronized(cacheLock) { rawChapterCache[cacheKey] }
            if (cachedRaw != null) {
                val finalized = ChapterSanitizer.finalizeChapters(cachedRaw, videoDurationMs)
                logChapters(uri, finalized, fromCache = true)
                return@withContext finalized
            }

            val parsedRaw = parseFromUri(uri, localeProvider())
            val resolvedKey = if (fileMeta.sizeBytes < 0L && parsedRaw.statSize >= 0L) {
                cacheKey.copy(fileSize = parsedRaw.statSize)
            } else {
                cacheKey
            }

            synchronized(cacheLock) {
                rawChapterCache[resolvedKey] = parsedRaw.chapters
                if (resolvedKey != cacheKey) {
                    rawChapterCache[cacheKey] = parsedRaw.chapters
                }
            }

            val finalized = ChapterSanitizer.finalizeChapters(parsedRaw.chapters, videoDurationMs)
            logChapters(uri, finalized, fromCache = false)
            finalized
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (BuildConfig.DEBUG) {
                runCatching {
                    Log.d(TAG, "Failed to read chapters for $uri: ${t.javaClass.simpleName}: ${t.message}")
                }
            }
            emptyList()
        }
    }

    /**
     * Re-finalizes already-cached raw chapters for [uri] once the player reports the exact
     * [videoDurationMs], without performing any disk I/O. Returns null on cache miss.
     */
    fun applyDurationToCachedChapters(
        uri: Uri,
        videoDurationMs: Long
    ): List<VideoChapter>? {
        val uriStr = uri.toString()
        val cachedRaw = synchronized(cacheLock) {
            rawChapterCache.entries.lastOrNull { it.key.uri == uriStr }?.value
        } ?: return null
        val finalized = ChapterSanitizer.finalizeChapters(cachedRaw, videoDurationMs)
        logChapters(uri, finalized, fromCache = true, note = "duration=${videoDurationMs}ms")
        return finalized
    }

    internal fun cacheSize(): Int = synchronized(cacheLock) { rawChapterCache.size }

    private data class FileMeta(
        val sizeBytes: Long,
        val lastModified: Long
    )

    private data class ParseOutcome(
        val chapters: List<RawChapter>,
        val statSize: Long
    )

    private fun parseFromUri(uri: Uri, locale: Locale): ParseOutcome {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: return ParseOutcome(emptyList(), -1L)

        return pfd.use { descriptor ->
            val statSize = runCatching { descriptor.statSize }.getOrDefault(-1L)
            FileInputStream(descriptor.fileDescriptor).use { fis ->
                val channel = fis.channel
                val raw = parseFromChannel(channel, locale)
                ParseOutcome(raw, statSize)
            }
        }
    }

    private fun queryFileMeta(uri: Uri): FileMeta {
        if (uri.scheme == "file") {
            val path = uri.path
            if (!path.isNullOrBlank()) {
                val file = File(path)
                if (file.exists()) {
                    return FileMeta(file.length(), file.lastModified())
                }
            }
        }

        var sizeBytes = -1L
        var lastModified = -1L

        runCatching {
            val projection = arrayOf(
                OpenableColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                    val docModIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    if (docModIdx >= 0 && !cursor.isNull(docModIdx)) {
                        lastModified = cursor.getLong(docModIdx)
                    }
                    if (lastModified < 0L) {
                        val mediaModIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                        if (mediaModIdx >= 0 && !cursor.isNull(mediaModIdx)) {
                            lastModified = cursor.getLong(mediaModIdx)
                        }
                    }
                }
            }
        }.onFailure {
            // Fallback query with only OpenableColumns.SIZE if provider rejects extra columns
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx)
                        }
                    }
                }
            }
        }

        return FileMeta(sizeBytes = sizeBytes, lastModified = lastModified)
    }

    private fun logChapters(
        uri: Uri,
        chapters: List<VideoChapter>,
        fromCache: Boolean,
        note: String? = null
    ) {
        if (!BuildConfig.DEBUG) return
        runCatching {
            val sourceTag = if (fromCache) "cache" else "parsed"
            val suffix = if (note != null) " [$note]" else ""
            if (chapters.isEmpty()) {
                Log.d(TAG, "Chapters ($sourceTag$suffix) for $uri: none")
            } else {
                val summary = chapters.joinToString(separator = " | ") { ch ->
                    "#${ch.index} '${ch.title}' (${formatDuration(ch.startMs)} -> ${formatDuration(ch.endMs)}, ${ch.startMs}..${ch.endMs}ms)"
                }
                Log.d(TAG, "Chapters ($sourceTag$suffix) for $uri [${chapters.size}]: $summary")
            }
        }
    }

    companion object {
        const val TAG = "YoruneChapters"
        const val DEFAULT_CACHE_SIZE = 50

        /**
         * Format-sniffing entry point operating directly on a [FileChannel].
         */
        internal fun parseFromChannel(
            channel: FileChannel,
            locale: Locale = Locale.getDefault()
        ): List<RawChapter> {
            val reader = ChannelBinaryReader(channel)
            if (reader.size < 8L) return emptyList()
            return if (MkvChapterParser.looksLikeEbml(reader)) {
                MkvChapterParser.parse(reader, locale)
            } else {
                Mp4ChapterParser.parse(reader)
            }
        }
    }
}
