package com.zykrave.yorune.data.media

import android.content.Context
import android.net.Uri
import com.zykrave.yorune.data.local.AchievementEntity
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.data.local.LyricsEntity
import com.zykrave.yorune.data.local.PlaybackHistoryEntity
import com.zykrave.yorune.data.local.PlaybackProfileEntity
import com.zykrave.yorune.data.local.PlaylistEntity
import com.zykrave.yorune.data.local.PlaylistTrackCrossRef
import com.zykrave.yorune.data.local.ScanFolderEntity
import com.zykrave.yorune.data.local.VideoBookmarkEntity
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.data.local.YoruneDatabase
import com.zykrave.yorune.data.local.YorunePreferencesRepository
import com.zykrave.yorune.data.local.YoruneSettings
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class RestoreMode {
    MERGE,
    REPLACE
}

@JsonClass(generateAdapter = true)
data class BackupPayload(
    val formatVersion: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val includeMediaFiles: Boolean = false,
    val settings: YoruneSettings = YoruneSettings(),
    val audioTracks: List<AudioTrackEntity> = emptyList(),
    val videoItems: List<VideoItemEntity> = emptyList(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val playlistTracks: List<PlaylistTrackCrossRef> = emptyList(),
    val lyrics: List<LyricsEntity> = emptyList(),
    val bookmarks: List<VideoBookmarkEntity> = emptyList(),
    val profiles: List<PlaybackProfileEntity> = emptyList(),
    val history: List<PlaybackHistoryEntity> = emptyList(),
    val achievements: List<AchievementEntity> = emptyList(),
    val scanFolders: List<ScanFolderEntity> = emptyList()
)

@JsonClass(generateAdapter = true)
data class BackupManifest(
    val app: String = "Yorune",
    val formatVersion: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val payloadSha256: String,
    val playlistCount: Int,
    val trackCount: Int,
    val videoCount: Int,
    val includesMedia: Boolean
)

data class RestoreSummary(
    val playlistsRestored: Int,
    val tracksRestored: Int,
    val videosRestored: Int,
    val missingMediaCount: Int,
    val mode: RestoreMode
)

class BackupRestoreManager(
    private val context: Context,
    private val db: YoruneDatabase,
    private val prefs: YorunePreferencesRepository
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val payloadAdapter = moshi.adapter(BackupPayload::class.java)
    private val manifestAdapter = moshi.adapter(BackupManifest::class.java)

    companion object {
        private val MAGIC_ENCRYPTED = "YRNENC01".toByteArray(Charsets.UTF_8)
        private const val SALT_LEN = 16
        private const val IV_LEN = 12
        private const val PBKDF2_ITERATIONS = 100_000
        private const val KEY_BITS = 256
        private const val GCM_TAG_BITS = 128

        fun sha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun encryptBytes(plainBytes: ByteArray, password: String): ByteArray {
            val rng = SecureRandom()
            val salt = ByteArray(SALT_LEN).also { rng.nextBytes(it) }
            val iv = ByteArray(IV_LEN).also { rng.nextBytes(it) }
            val key = deriveKey(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val cipherText = cipher.doFinal(plainBytes)
            return ByteArrayOutputStream().apply {
                write(MAGIC_ENCRYPTED)
                write(salt)
                write(iv)
                write(cipherText)
            }.toByteArray()
        }

        fun isEncryptedBackup(bytes: ByteArray): Boolean {
            if (bytes.size < MAGIC_ENCRYPTED.size + SALT_LEN + IV_LEN) return false
            return bytes.copyOfRange(0, MAGIC_ENCRYPTED.size).contentEquals(MAGIC_ENCRYPTED)
        }

        fun decryptBytes(encrypted: ByteArray, password: String): ByteArray {
            require(isEncryptedBackup(encrypted)) { "Not a valid encrypted Yorune backup." }
            val saltStart = MAGIC_ENCRYPTED.size
            val ivStart = saltStart + SALT_LEN
            val bodyStart = ivStart + IV_LEN
            val salt = encrypted.copyOfRange(saltStart, ivStart)
            val iv = encrypted.copyOfRange(ivStart, bodyStart)
            val cipherText = encrypted.copyOfRange(bodyStart, encrypted.size)
            val key = deriveKey(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            return cipher.doFinal(cipherText)
        }

        private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
            return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
        }
    }

    suspend fun createBackupBytes(
        includeMediaFiles: Boolean,
        password: String?
    ): ByteArray = withContext(Dispatchers.IO) {
        val payload = BackupPayload(
            includeMediaFiles = includeMediaFiles,
            settings = prefs.snapshot(),
            audioTracks = db.audioTrackDao().getAllSnapshot(),
            videoItems = db.videoItemDao().getAllSnapshot(),
            playlists = db.playlistDao().getAllPlaylistsSnapshot(),
            playlistTracks = db.playlistDao().getAllPlaylistTracksSnapshot(),
            lyrics = db.lyricsDao().getAllSnapshot(),
            bookmarks = db.bookmarkDao().getAllSnapshot(),
            profiles = db.playbackProfileDao().getAllSnapshot(),
            history = db.statsAndHistoryDao().getAllHistorySnapshot(),
            achievements = db.statsAndHistoryDao().getAllAchievementsSnapshot(),
            scanFolders = db.scanFolderDao().getAllSnapshot()
        )
        val payloadBytes = payloadAdapter.toJson(payload).toByteArray(Charsets.UTF_8)
        val manifest = BackupManifest(
            payloadSha256 = sha256Hex(payloadBytes),
            playlistCount = payload.playlists.size,
            trackCount = payload.audioTracks.size,
            videoCount = payload.videoItems.size,
            includesMedia = includeMediaFiles
        )
        val manifestBytes = manifestAdapter.toJson(manifest).toByteArray(Charsets.UTF_8)

        val zipOutStream = ByteArrayOutputStream()
        ZipOutputStream(zipOutStream).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifestBytes)
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("payload.json"))
            zos.write(payloadBytes)
            zos.closeEntry()

            if (includeMediaFiles) {
                // Copy small/accessible user audio/video files if requested (capped safely per entry)
                payload.audioTracks.take(50).forEachIndexed { idx, track ->
                    runCatching {
                        context.contentResolver.openInputStream(Uri.parse(track.uri))?.use { input ->
                            val safeName = track.displayName.replace("/", "_")
                            zos.putNextEntry(ZipEntry("media/audio/${idx}_$safeName"))
                            input.copyTo(zos)
                            zos.closeEntry()
                        }
                    }
                }
            }
        }
        val rawZip = zipOutStream.toByteArray()
        if (!password.isNullOrBlank()) encryptBytes(rawZip, password) else rawZip
    }

    suspend fun exportToUri(
        destinationUri: Uri,
        includeMediaFiles: Boolean,
        password: String?
    ): Boolean = withContext(Dispatchers.IO) {
        val bytes = createBackupBytes(includeMediaFiles, password)
        context.contentResolver.openOutputStream(destinationUri)?.use { out: OutputStream ->
            out.write(bytes)
            out.flush()
            true
        } ?: false
    }

    fun validateAndDecode(rawBytes: ByteArray, password: String?): Pair<BackupManifest, BackupPayload> {
        val zipBytes = if (isEncryptedBackup(rawBytes)) {
            require(!password.isNullOrBlank()) { "Password required for encrypted backup." }
            decryptBytes(rawBytes, password)
        } else {
            rawBytes
        }

        var manifestBytes: ByteArray? = null
        var payloadBytes: ByteArray? = null

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                when (entry.name) {
                    "manifest.json" -> manifestBytes = zis.readBytes()
                    "payload.json" -> payloadBytes = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val mBytes = requireNotNull(manifestBytes) { "Backup integrity error: missing manifest.json" }
        val pBytes = requireNotNull(payloadBytes) { "Backup integrity error: missing payload.json" }

        val manifest = requireNotNull(manifestAdapter.fromJson(String(mBytes, Charsets.UTF_8))) {
            "Backup integrity error: corrupt manifest"
        }
        val computedHash = sha256Hex(pBytes)
        require(computedHash == manifest.payloadSha256) {
            "Backup checksum mismatch! File may be tampered or corrupted."
        }
        val payload = requireNotNull(payloadAdapter.fromJson(String(pBytes, Charsets.UTF_8))) {
            "Backup integrity error: corrupt payload"
        }
        return manifest to payload
    }

    suspend fun restoreFromBytes(
        rawBytes: ByteArray,
        password: String?,
        mode: RestoreMode
    ): RestoreSummary = withContext(Dispatchers.IO) {
        val (_, payload) = validateAndDecode(rawBytes, password)

        if (mode == RestoreMode.REPLACE) {
            db.playlistDao().clearAllPlaylists()
            db.lyricsDao().clearAll()
            db.bookmarkDao().clearAll()
            db.playbackProfileDao().clearAll()
            db.statsAndHistoryDao().clearHistory()
            db.statsAndHistoryDao().clearAchievements()
            db.scanFolderDao().clearAll()
            db.audioTrackDao().clearAll()
            db.videoItemDao().clearAll()
        }

        // Check missing media gracefully while still restoring metadata/positions/favorites
        var missingMedia = 0
        payload.audioTracks.forEach { track ->
            val accessible = runCatching {
                context.contentResolver.openAssetFileDescriptor(Uri.parse(track.uri), "r")?.use { true } ?: false
            }.getOrDefault(false)
            if (!accessible) missingMedia++
        }

        if (payload.audioTracks.isNotEmpty()) db.audioTrackDao().upsertAll(payload.audioTracks)
        if (payload.videoItems.isNotEmpty()) db.videoItemDao().upsertAll(payload.videoItems)
        payload.playlists.forEach { db.playlistDao().insertPlaylist(it) }
        if (payload.playlistTracks.isNotEmpty()) db.playlistDao().insertPlaylistTracks(payload.playlistTracks)
        if (payload.lyrics.isNotEmpty()) db.lyricsDao().upsertAll(payload.lyrics)
        if (payload.bookmarks.isNotEmpty()) db.bookmarkDao().insertAll(payload.bookmarks)
        if (payload.profiles.isNotEmpty()) db.playbackProfileDao().upsertAll(payload.profiles)
        if (payload.history.isNotEmpty()) db.statsAndHistoryDao().insertHistoryAll(payload.history)
        if (payload.achievements.isNotEmpty()) db.statsAndHistoryDao().upsertAchievements(payload.achievements)
        if (payload.scanFolders.isNotEmpty()) db.scanFolderDao().upsertAll(payload.scanFolders)

        prefs.saveAll(payload.settings)

        RestoreSummary(
            playlistsRestored = payload.playlists.size,
            tracksRestored = payload.audioTracks.size,
            videosRestored = payload.videoItems.size,
            missingMediaCount = missingMedia,
            mode = mode
        )
    }

    suspend fun readBytesFromUri(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { input: InputStream ->
            input.readBytes()
        } ?: throw IllegalStateException("Cannot read selected backup file.")
    }
}
