package com.zykrave.yorune.data.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class FileEntry(
    val uri: Uri,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val mimeType: String
)

data class StorageOverview(
    val totalBytes: Long,
    val freeBytes: Long,
    val usedBytes: Long
) {
    val usedFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

class FileManagerRepository(private val context: Context) {

    fun getInternalStorageOverview(): StorageOverview {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.totalBytes
            val free = stat.availableBytes
            StorageOverview(totalBytes = total, freeBytes = free, usedBytes = (total - free).coerceAtLeast(0L))
        }.getOrDefault(StorageOverview(0L, 0L, 0L))
    }

    fun getPersistedTreeUris(): List<Uri> {
        return context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri }
    }

    fun persistTreePermission(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }.onFailure {
            runCatching {
                context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    suspend fun listDirectory(dirUri: Uri): List<FileEntry> = withContext(Dispatchers.IO) {
        val doc = DocumentFile.fromTreeUri(context, dirUri)
            ?: DocumentFile.fromSingleUri(context, dirUri)
            ?: return@withContext emptyList()
        doc.listFiles()
            .filter { it.name != null }
            .map { file ->
                FileEntry(
                    uri = file.uri,
                    name = file.name ?: "Unnamed",
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isDirectory) 0L else file.length(),
                    lastModified = file.lastModified(),
                    mimeType = file.type ?: if (file.isDirectory) "inode/directory" else "*/*"
                )
            }
            .sortedWith(compareByDescending<FileEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    suspend fun createFolder(parentDirUri: Uri, folderName: String): Boolean = withContext(Dispatchers.IO) {
        val cleanName = folderName.trim()
        if (cleanName.isBlank()) return@withContext false
        val parent = DocumentFile.fromTreeUri(context, parentDirUri) ?: return@withContext false
        parent.createDirectory(cleanName) != null
    }

    suspend fun renameEntry(fileUri: Uri, newName: String): Boolean = withContext(Dispatchers.IO) {
        val cleanName = newName.trim()
        if (cleanName.isBlank()) return@withContext false
        val target = DocumentFile.fromSingleUri(context, fileUri) ?: return@withContext false
        target.renameTo(cleanName)
    }

    suspend fun deleteEntry(fileUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val target = DocumentFile.fromSingleUri(context, fileUri)
            ?: DocumentFile.fromTreeUri(context, fileUri)
            ?: return@withContext false
        target.delete()
    }

    suspend fun copyOrMoveFile(
        sourceUri: Uri,
        sourceName: String,
        sourceMime: String,
        targetDirUri: Uri,
        move: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        val targetDir = DocumentFile.fromTreeUri(context, targetDirUri) ?: return@withContext false
        val created = targetDir.createFile(sourceMime.ifBlank { "application/octet-stream" }, sourceName)
            ?: return@withContext false
        val copied = runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                context.contentResolver.openOutputStream(created.uri)?.use { output ->
                    input.copyTo(output)
                }
            }
            true
        }.getOrDefault(false)

        if (copied && move) {
            DocumentFile.fromSingleUri(context, sourceUri)?.delete()
        }
        copied
    }

    fun buildShareIntent(uri: Uri, mimeType: String): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun canWriteSystemSettings(): Boolean = Settings.System.canWrite(context)

    fun buildWriteSettingsIntent(): Intent {
        return Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    data class TrackFolderLocation(
        val documentUri: Uri?,
        val displayPath: String
    )

    fun resolveTrackFolderLocation(trackUri: String, folderPath: String): TrackFolderLocation {
        val parsed = runCatching { Uri.parse(trackUri) }.getOrNull()

        // 1. SAF / externalstorage document URI
        if (parsed != null && DocumentsContract.isDocumentUri(context, parsed)) {
            val docId = runCatching { DocumentsContract.getDocumentId(parsed) }.getOrNull()
            if (!docId.isNullOrBlank() && docId.contains(':')) {
                val volume = docId.substringBefore(':')
                val relFile = docId.substringAfter(':')
                val relDir = relFile.substringBeforeLast('/', "").trim('/')
                val parentDocId = if (relDir.isEmpty()) "$volume:" else "$volume:$relDir"
                val dirUri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", parentDocId)
                val display = if (volume == "primary") {
                    if (relDir.isEmpty()) "/storage/emulated/0" else "/storage/emulated/0/$relDir"
                } else {
                    if (relDir.isEmpty()) "/storage/$volume" else "/storage/$volume/$relDir"
                }
                return TrackFolderLocation(dirUri, display)
            }
        }

        // 2. Direct file:// path
        if (parsed?.scheme == "file" && !parsed.path.isNullOrBlank()) {
            val parent = File(parsed.path!!).parent ?: folderPath
            return buildFromAbsoluteDirPath(parent)
        }

        // 3. MediaStore content:// URI — query DATA column if available for exact volume + path
        if (parsed != null && parsed.scheme == "content") {
            val dataPath = runCatching {
                context.contentResolver.query(
                    parsed,
                    arrayOf(MediaStore.MediaColumns.DATA),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull()
            if (!dataPath.isNullOrBlank()) {
                val parent = File(dataPath).parent
                if (!parent.isNullOrBlank()) {
                    return buildFromAbsoluteDirPath(parent)
                }
            }
        }

        // 4. Fallback to stored folderPath on primary external storage
        val cleanRel = folderPath.trim().trim('/')
        if (cleanRel.isNotEmpty()) {
            if (cleanRel.startsWith("storage/")) {
                return buildFromAbsoluteDirPath("/$cleanRel")
            }
            val docId = "primary:$cleanRel"
            val dirUri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", docId)
            return TrackFolderLocation(dirUri, "/storage/emulated/0/$cleanRel")
        }

        return TrackFolderLocation(null, folderPath.ifBlank { "Unknown location" })
    }

    private fun buildFromAbsoluteDirPath(absDirPath: String): TrackFolderLocation {
        val cleanDir = absDirPath.trimEnd('/')
        val primaryRoot = "/storage/emulated/0"
        if (cleanDir == primaryRoot || cleanDir.startsWith("$primaryRoot/")) {
            val rel = cleanDir.removePrefix(primaryRoot).trim('/')
            val docId = if (rel.isEmpty()) "primary:" else "primary:$rel"
            val dirUri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", docId)
            return TrackFolderLocation(dirUri, cleanDir)
        }
        val storagePrefix = "/storage/"
        if (cleanDir.startsWith(storagePrefix)) {
            val rest = cleanDir.removePrefix(storagePrefix)
            val volume = rest.substringBefore('/')
            val rel = rest.substringAfter('/', "").trim('/')
            if (volume.isNotBlank() && volume != "emulated") {
                val docId = if (rel.isEmpty()) "$volume:" else "$volume:$rel"
                val dirUri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", docId)
                return TrackFolderLocation(dirUri, cleanDir)
            }
        }
        return TrackFolderLocation(null, cleanDir.ifBlank { "Unknown location" })
    }

    fun buildOpenFolderIntent(documentUri: Uri): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(documentUri, "vnd.android.document/directory")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
