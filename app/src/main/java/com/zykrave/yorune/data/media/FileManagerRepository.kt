package com.zykrave.yorune.data.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
}
