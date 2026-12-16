package com.zykrave.yorune.data.media

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.Normalizer

/**
 * In-memory index of .lrc files inside a user-picked SAF tree, built via DocumentsContract
 * with depth and file-count bounds so lookups never block the UI or playback.
 */
object LrcFolderIndex {

    // TEMP DEBUG
    private const val TAG = "YoruneLrc"

    private const val MAX_DEPTH = 6
    private const val MAX_FILES = 20_000
    private const val STALE_REBUILD_MS = 5 * 60 * 1000L
    private const val MAX_LRC_BYTES = 1_048_576
    private const val DIR_MIME = DocumentsContract.Document.MIME_TYPE_DIR
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    private val mutex = Mutex()

    @Volatile
    private var indexedTreeUri: String? = null

    @Volatile
    private var entries: Map<String, Uri> = emptyMap()

    @Volatile
    private var builtAtElapsedMs: Long = 0L

    @Volatile
    var isAvailable: Boolean = true
        private set

    @Volatile
    var indexedCount: Int = -1
        private set

    fun normalizeKey(rawName: String): String {
        val base = rawName.substringAfterLast('/').trim()
        val withoutExt = if (base.lowercase().endsWith(".lrc")) {
            base.substring(0, base.length - 4)
        } else {
            base
        }
        val nfc = Normalizer.normalize(withoutExt, Normalizer.Form.NFC)
        return nfc.trim().lowercase().replace(MULTI_SPACE_REGEX, " ")
    }

    suspend fun ensureBuilt(
        context: Context,
        treeUriStr: String?,
        forceRebuild: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        if (treeUriStr.isNullOrBlank()) {
            mutex.withLock {
                indexedTreeUri = null
                entries = emptyMap()
                builtAtElapsedMs = 0L
                isAvailable = true
                indexedCount = -1
            }
            return@withContext false
        }

        mutex.withLock {
            if (!forceRebuild && indexedTreeUri == treeUriStr && builtAtElapsedMs > 0L) {
                return@withContext isAvailable
            }
            rebuildLocked(context, treeUriStr)
        }
    }

    suspend fun lookup(
        context: Context,
        treeUriStr: String?,
        candidateNames: List<String>
    ): Uri? = withContext(Dispatchers.IO) {
        if (treeUriStr.isNullOrBlank() || candidateNames.isEmpty()) return@withContext null

        val normalizedCandidates = candidateNames.mapNotNull { raw ->
            normalizeKey(raw).takeIf { it.isNotEmpty() }
        }
        if (normalizedCandidates.isEmpty()) return@withContext null

        ensureBuilt(context, treeUriStr, forceRebuild = false)
        if (!isAvailable) return@withContext null

        findMatch(normalizedCandidates)?.let { return@withContext it }

        val ageMs = SystemClock.elapsedRealtime() - builtAtElapsedMs
        if (ageMs > STALE_REBUILD_MS) {
            ensureBuilt(context, treeUriStr, forceRebuild = true)
            if (!isAvailable) return@withContext null
            return@withContext findMatch(normalizedCandidates)
        }
        null
    }

    suspend fun readLrcText(context: Context, docUri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = context.contentResolver.openInputStream(docUri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MAX_LRC_BYTES) {
                        // TEMP DEBUG
                        Log.d(TAG, "LRC file too large (>1MB): $docUri")
                        return@runCatching null
                    }
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            } ?: return@runCatching null

            val hasBom = rawBytes.size >= 3 &&
                rawBytes[0] == 0xEF.toByte() &&
                rawBytes[1] == 0xBB.toByte() &&
                rawBytes[2] == 0xBF.toByte()
            val payload = if (hasBom) rawBytes.copyOfRange(3, rawBytes.size) else rawBytes

            val utf8Text = String(payload, Charsets.UTF_8)
            val decoded = if ('\uFFFD' in utf8Text) {
                String(payload, Charsets.ISO_8859_1)
            } else {
                utf8Text
            }
            decoded.replace("\r\n", "\n").replace("\r", "\n").trim().takeIf { it.isNotEmpty() }
        }.onFailure { err ->
            // TEMP DEBUG
            Log.d(TAG, "Failed reading LRC $docUri: ${err.message}", err)
        }.getOrNull()
    }

    private fun findMatch(normalizedCandidates: List<String>): Uri? {
        val snapshot = entries
        for (key in normalizedCandidates) {
            snapshot[key]?.let { return it }
        }
        return null
    }

    private fun rebuildLocked(context: Context, treeUriStr: String): Boolean {
        // TEMP DEBUG
        Log.d(TAG, "Index build start: $treeUriStr")
        val treeUri = runCatching { Uri.parse(treeUriStr) }
            .onFailure { Log.d(TAG, "Invalid tree URI: $treeUriStr", it) } // TEMP DEBUG
            .getOrNull()
        if (treeUri == null) {
            indexedTreeUri = treeUriStr
            entries = emptyMap()
            builtAtElapsedMs = SystemClock.elapsedRealtime()
            isAvailable = false
            indexedCount = -1
            return false
        }

        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }
            .onFailure { Log.d(TAG, "getTreeDocumentId failed: $treeUriStr", it) } // TEMP DEBUG
            .getOrNull()
        if (rootDocId.isNullOrBlank()) {
            indexedTreeUri = treeUriStr
            entries = emptyMap()
            builtAtElapsedMs = SystemClock.elapsedRealtime()
            isAvailable = false
            indexedCount = -1
            return false
        }

        val hasPermission = context.contentResolver.persistedUriPermissions.any { perm ->
            perm.uri == treeUri && perm.isReadPermission
        }
        if (!hasPermission) {
            // TEMP DEBUG
            Log.d(TAG, "Missing persistable read permission for: $treeUriStr")
            indexedTreeUri = treeUriStr
            entries = emptyMap()
            builtAtElapsedMs = SystemClock.elapsedRealtime()
            isAvailable = false
            indexedCount = -1
            return false
        }

        val map = LinkedHashMap<String, Uri>()
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(rootDocId to 0)
        var visitedFiles = 0
        var foldersVisited = 0
        var anyQuerySucceeded = false

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )

        while (queue.isNotEmpty() && visitedFiles < MAX_FILES) {
            val (parentDocId, depth) = queue.removeFirst()
            foldersVisited++
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val queried = runCatching {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    anyQuerySucceeded = true
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    if (idIdx < 0 || nameIdx < 0) return@use

                    while (cursor.moveToNext() && visitedFiles < MAX_FILES) {
                        visitedFiles++
                        val docId = cursor.getString(idIdx) ?: continue
                        val name = cursor.getString(nameIdx) ?: continue
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null
                        if (mime == DIR_MIME) {
                            if (depth < MAX_DEPTH) {
                                queue.addLast(docId to (depth + 1))
                            }
                        } else if (name.lowercase().endsWith(".lrc")) {
                            val key = normalizeKey(name)
                            if (key.isNotEmpty() && key !in map) {
                                map[key] = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            }
                        }
                    }
                }
            }.onFailure { err ->
                // TEMP DEBUG
                Log.d(TAG, "Query failed on folder $parentDocId (depth=$depth): ${err.message}", err)
            }
            if (queried.isFailure && depth == 0) {
                indexedTreeUri = treeUriStr
                entries = emptyMap()
                builtAtElapsedMs = SystemClock.elapsedRealtime()
                isAvailable = false
                indexedCount = -1
                return false
            }
        }

        indexedTreeUri = treeUriStr
        entries = map
        builtAtElapsedMs = SystemClock.elapsedRealtime()
        isAvailable = anyQuerySucceeded
        indexedCount = if (anyQuerySucceeded) map.size else -1
        // TEMP DEBUG
        Log.d(
            TAG,
            "Index build end: available=$anyQuerySucceeded, lrcCount=${map.size}, foldersVisited=$foldersVisited, first5=${map.keys.take(5)}"
        )
        return anyQuerySucceeded
    }
}
