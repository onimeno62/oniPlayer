package com.example.data.storage

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import org.json.JSONArray
import java.io.File

/**
 * Durable store for file paths awaiting cleanup after an interrupted or
 * permission-blocked rename/delete operation so stale duplicates do not
 * re-enter the library across process restarts.
 */
class PendingCleanupStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun add(path: String) {
        if (path.isBlank()) return
        synchronized(lock) {
            val current = readAllLocked().toMutableSet()
            if (current.add(path)) {
                writeAllLocked(current)
            }
        }
    }

    fun remove(path: String) {
        synchronized(lock) {
            val current = readAllLocked().toMutableSet()
            if (current.remove(path)) {
                writeAllLocked(current)
            }
        }
    }

    fun contains(path: String): Boolean {
        synchronized(lock) {
            return readAllLocked().contains(path)
        }
    }

    fun all(): Set<String> {
        synchronized(lock) {
            return readAllLocked().toSet()
        }
    }

    fun clear() {
        synchronized(lock) {
            prefs.edit().remove(KEY_PATHS).apply()
        }
    }

    private fun readAllLocked(): Set<String> {
        val raw = prefs.getString(KEY_PATHS, null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet(arr.length()) {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i)
                    if (value.isNotBlank()) add(value)
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun writeAllLocked(paths: Set<String>) {
        val arr = JSONArray()
        paths.forEach { arr.put(it) }
        prefs.edit().putString(KEY_PATHS, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "oni_pending_cleanup"
        private const val KEY_PATHS = "pending_cleanup_paths"
    }
}

sealed interface StorageDeleteResult {
    data object Deleted : StorageDeleteResult
    data object NotFound : StorageDeleteResult
    data class NeedsConsent(val intentSender: IntentSender) : StorageDeleteResult
    data class Failed(val reason: String) : StorageDeleteResult
}

sealed interface StorageRenameResult {
    data class Renamed(val newPath: String, val newDisplayName: String) : StorageRenameResult
    data class NeedsConsent(val intentSender: IntentSender) : StorageRenameResult
    data class Failed(val reason: String) : StorageRenameResult
}

/**
 * SDK-branched MediaStore and storage helper supporting:
 * - API 24–28: Legacy direct file operations with MediaStore sync
 * - API 29 (Q): Scoped storage with RecoverableSecurityException user consent
 * - API 30+ (R+): Scoped storage with MediaStore.createWriteRequest / createDeleteRequest
 */
object MediaStoreStorageHelper {
    private const val TAG = "MediaStoreStorageHelper"
    private const val MAX_FILENAME_BYTES = 255

    fun buildAudioUri(songId: String): Uri? {
        val numericId = songId.toLongOrNull() ?: return null
        return ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, numericId)
    }

    fun sanitizeFileName(rawName: String, extension: String): String {
        val cleanExt = extension.trim().trimStart('.')
            .replace(Regex("[\\u0000-\\u001F\\u007F\\\\/:*?\"<>|]"), "")
        var sanitized = rawName
            .replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace("..", "_")
            .trim()
            .trim('.')
            .trimEnd(' ')
        if (sanitized.isBlank()) return ""
        val extSuffix = if (cleanExt.isNotEmpty()) ".$cleanExt" else ""
        if (extSuffix.isNotEmpty() && sanitized.endsWith(extSuffix, ignoreCase = true)) {
            sanitized = sanitized.dropLast(extSuffix.length).trimEnd(' ', '.')
            if (sanitized.isBlank()) return ""
        }
        val maxBaseBytes = (MAX_FILENAME_BYTES - extSuffix.toByteArray(Charsets.UTF_8).size).coerceAtLeast(1)
        sanitized = truncateUtf8(sanitized, maxBaseBytes).trimEnd(' ', '.')
        if (sanitized.isBlank()) return ""
        return sanitized + extSuffix
    }

    private fun truncateUtf8(value: String, maxBytes: Int): String {
        if (value.toByteArray(Charsets.UTF_8).size <= maxBytes) return value
        val sb = StringBuilder()
        var used = 0
        var i = 0
        while (i < value.length) {
            val codePoint = value.codePointAt(i)
            val charCount = Character.charCount(codePoint)
            val chunk = value.substring(i, i + charCount)
            val chunkBytes = chunk.toByteArray(Charsets.UTF_8).size
            if (used + chunkBytes > maxBytes) break
            sb.append(chunk)
            used += chunkBytes
            i += charCount
        }
        return sb.toString()
    }

    fun inferAudioFormat(filePath: String, mimeType: String?): String {
        val ext = filePath.substringAfterLast('.', "").uppercase()
        if (ext in setOf("MP3", "FLAC", "WAV", "M4A", "AAC", "OGG", "OPUS", "ALAC", "AIFF", "APE", "WMA", "DSF", "DFF")) {
            return ext
        }
        val mime = mimeType?.lowercase().orEmpty()
        return when {
            "flac" in mime -> "FLAC"
            "wav" in mime || "x-wav" in mime -> "WAV"
            "ogg" in mime || "vorbis" in mime -> "OGG"
            "opus" in mime -> "OPUS"
            "mp4" in mime || "m4a" in mime -> "M4A"
            "aac" in mime -> "AAC"
            "mpeg" in mime || "mp3" in mime -> "MP3"
            else -> ext.ifBlank { "MP3" }
        }
    }

    fun deleteAudio(
        context: Context,
        songId: String,
        filePath: String,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): StorageDeleteResult {
        val resolver = context.contentResolver
        val songUri = buildAudioUri(songId)

        if (filePath.startsWith("http://", ignoreCase = true) || filePath.startsWith("https://", ignoreCase = true)) {
            return StorageDeleteResult.Deleted
        }

        if (sdkInt >= Build.VERSION_CODES.Q) {
            if (songUri == null) {
                // Non-MediaStore path (e.g., app-private or stale record).
                val file = File(filePath)
                return if (!file.exists() || file.delete()) {
                    StorageDeleteResult.Deleted
                } else {
                    StorageDeleteResult.Failed("Unable to delete non-MediaStore file")
                }
            }
            return try {
                val deletedRows = resolver.delete(songUri, null, null)
                if (deletedRows > 0) {
                    StorageDeleteResult.Deleted
                } else if (!File(filePath).exists()) {
                    StorageDeleteResult.NotFound
                } else if (sdkInt >= Build.VERSION_CODES.R) {
                    buildDeleteConsent(resolver, songUri)
                } else {
                    StorageDeleteResult.Failed("File could not be deleted from MediaStore")
                }
            } catch (e: SecurityException) {
                when {
                    sdkInt >= Build.VERSION_CODES.R -> buildDeleteConsent(resolver, songUri)
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException -> {
                        extractRecoverableConsent(e)?.let { StorageDeleteResult.NeedsConsent(it) }
                            ?: StorageDeleteResult.Failed(e.message ?: "Permission denied")
                    }
                    else -> StorageDeleteResult.Failed(e.message ?: "Permission denied")
                }
            } catch (e: Exception) {
                Log.e(TAG, "MediaStore delete failed for $songId: ${e.message}")
                StorageDeleteResult.Failed(e.message ?: "Delete failed")
            }
        }

        // API 24–28: direct file deletion first, then sync MediaStore row.
        val file = File(filePath)
        val existed = file.exists()
        val fileDeleted = existed && runCatching { file.delete() }.getOrDefault(false)
        var mediaStoreDeleted = false
        if (songUri != null) {
            mediaStoreDeleted = runCatching { resolver.delete(songUri, null, null) > 0 }.getOrDefault(false)
        }
        return when {
            fileDeleted || mediaStoreDeleted -> StorageDeleteResult.Deleted
            !existed -> StorageDeleteResult.NotFound
            else -> StorageDeleteResult.Failed("Could not delete audio file from storage")
        }
    }

    fun renameAudio(
        context: Context,
        songId: String,
        oldPath: String,
        sanitizedName: String,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): StorageRenameResult {
        if (sanitizedName.isBlank()) {
            return StorageRenameResult.Failed("Filename cannot be empty")
        }
        if (
            sanitizedName.contains('/') ||
            sanitizedName.contains('\\') ||
            sanitizedName.contains('\u0000') ||
            sanitizedName == "." ||
            sanitizedName == ".."
        ) {
            return StorageRenameResult.Failed("Invalid filename")
        }
        val oldFile = File(oldPath)
        val parentDir = oldFile.parentFile ?: return StorageRenameResult.Failed("Parent directory not found")
        val targetFile = File(parentDir, sanitizedName)
        val isSamePath = targetFile.absolutePath == oldFile.absolutePath
        val isCaseOnlyRename = !isSamePath && oldFile.name.equals(targetFile.name, ignoreCase = true)
        if (targetFile.exists() && !isSamePath && !isCaseOnlyRename) {
            return StorageRenameResult.Failed("A file with this name already exists")
        }
        if (isSamePath) {
            return StorageRenameResult.Renamed(oldFile.absolutePath, oldFile.name)
        }

        val resolver = context.contentResolver
        val songUri = buildAudioUri(songId)

        if (sdkInt >= Build.VERSION_CODES.Q) {
            if (songUri == null) {
                return StorageRenameResult.Failed("Cannot safely rename non-MediaStore file under scoped storage")
            }
            return try {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, sanitizedName)
                }
                val updatedRows = resolver.update(songUri, values, null, null)
                if (updatedRows > 0) {
                    val resolvedPath = queryActualPath(resolver, songUri) ?: targetFile.absolutePath
                    StorageRenameResult.Renamed(resolvedPath, sanitizedName)
                } else if (sdkInt >= Build.VERSION_CODES.R) {
                    buildWriteConsent(resolver, songUri)
                } else {
                    StorageRenameResult.Failed("MediaStore rejected rename request")
                }
            } catch (e: SecurityException) {
                when {
                    sdkInt >= Build.VERSION_CODES.R -> buildWriteConsent(resolver, songUri)
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException -> {
                        extractRecoverableConsent(e)?.let { StorageRenameResult.NeedsConsent(it) }
                            ?: StorageRenameResult.Failed(e.message ?: "Permission denied")
                    }
                    else -> StorageRenameResult.Failed(e.message ?: "Permission denied")
                }
            } catch (e: Exception) {
                Log.e(TAG, "MediaStore rename failed for $songId: ${e.message}")
                StorageRenameResult.Failed(e.message ?: "Rename failed")
            }
        }

        // API 24–28: direct atomic File.renameTo(), verifying result before returning success.
        if (!oldFile.exists()) {
            return StorageRenameResult.Failed("Physical file does not exist")
        }
        return if (oldFile.renameTo(targetFile) && targetFile.exists()) {
            if (songUri != null) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, sanitizedName)
                        @Suppress("DEPRECATION")
                        put(MediaStore.Audio.Media.DATA, targetFile.absolutePath)
                    }
                    resolver.update(songUri, values, null, null)
                }
            }
            StorageRenameResult.Renamed(targetFile.absolutePath, targetFile.name)
        } else {
            StorageRenameResult.Failed("Failed to rename file on storage")
        }
    }

    private fun extractRecoverableConsent(e: SecurityException): IntentSender? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
            e.userAction.actionIntent.intentSender
        } else {
            null
        }
    }

    private fun buildDeleteConsent(resolver: ContentResolver, songUri: Uri): StorageDeleteResult {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val pending = MediaStore.createDeleteRequest(resolver, listOf(songUri))
                StorageDeleteResult.NeedsConsent(pending.intentSender)
            }.getOrElse { e ->
                StorageDeleteResult.Failed(e.message ?: "Could not request delete permission")
            }
        } else {
            StorageDeleteResult.Failed("Permission required to delete this file")
        }
    }

    private fun buildWriteConsent(resolver: ContentResolver, songUri: Uri): StorageRenameResult {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val pending = MediaStore.createWriteRequest(resolver, listOf(songUri))
                StorageRenameResult.NeedsConsent(pending.intentSender)
            }.getOrElse { e ->
                StorageRenameResult.Failed(e.message ?: "Could not request write permission")
            }
        } else {
            StorageRenameResult.Failed("Permission required to rename this file")
        }
    }

    @Suppress("DEPRECATION")
    private fun queryActualPath(resolver: ContentResolver, uri: Uri): String? {
        return runCatching {
            resolver.query(uri, arrayOf(MediaStore.Audio.Media.DATA), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                    if (col >= 0 && !cursor.isNull(col)) cursor.getString(col) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}
