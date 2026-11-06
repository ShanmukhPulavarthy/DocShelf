package com.docshelf.app.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.docshelf.app.domain.Document
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Result of a change to a real file on the phone. */
sealed interface FileActionResult {
    data object Done : FileActionResult

    /** Android wants the user to confirm in a system dialog (launch this, then retry nothing). */
    data class NeedsConsent(val intentSender: IntentSender) : FileActionResult

    data class Failed(val message: String) : FileActionResult
}

/**
 * Rename and delete for real files (system-wide: every app sees the change).
 *
 * - Android 11+: needs "All files access". Deleting moves the file to the system trash
 *   (MediaStore IS_TRASHED), where Android keeps it for 30 days and it can be restored.
 * - Android 8–10: needs WRITE_EXTERNAL_STORAGE. There is no system trash, so deleting is
 *   permanent (the UI says so before asking).
 */
class FileActions(context: Context) {
    private val appContext = context.applicationContext
    private val resolver: ContentResolver = appContext.contentResolver

    /** True when deleted files go to the recoverable system trash. */
    val hasTrash: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /** Problem with [newBaseName] (shown under the text field), or null when it is fine. */
    fun validateName(document: Document, newBaseName: String): String? {
        val trimmed = newBaseName.trim()
        return when {
            trimmed.isEmpty() -> "Enter a name"
            trimmed.any { it in INVALID_CHARS } -> "Names can't contain / \\ : * ? \" < > |"
            trimmed.startsWith(".") -> "Names can't start with a dot"
            trimmed.length > 200 -> "That name is too long"
            else -> null
        }
    }

    suspend fun rename(document: Document, newBaseName: String): FileActionResult = withContext(Dispatchers.IO) {
        val base = newBaseName.trim()
        validateName(document, base)?.let { return@withContext FileActionResult.Failed(it) }
        val newName = if (document.extension.isEmpty()) base else "$base.${document.extension}"
        if (newName == document.name) return@withContext FileActionResult.Done

        val oldFile = document.path?.let(::File)
        val newFile = oldFile?.parentFile?.let { File(it, newName) }
        if (newFile != null && newFile.exists() && !newFile.path.equals(oldFile.path, ignoreCase = true)) {
            return@withContext FileActionResult.Failed("A file named “$newName” already exists here")
        }

        // Android 11+: MediaStore renames the file on disk and keeps the same entry.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, newName) }
            val updated = runCatching { resolver.update(document.uri, values, null, null) }.getOrDefault(0)
            if (updated > 0 && (newFile == null || newFile.exists())) return@withContext FileActionResult.Done
        }

        // Fallback (and Android 8–10): rename on disk, then tell MediaStore.
        if (oldFile == null || newFile == null || !oldFile.exists()) {
            return@withContext FileActionResult.Failed("Couldn't find ${document.name}")
        }
        if (!oldFile.renameTo(newFile)) {
            return@withContext FileActionResult.Failed("Couldn't rename ${document.name}")
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, newName)
            @Suppress("DEPRECATION")
            put(MediaStore.MediaColumns.DATA, newFile.path)
        }
        val updated = runCatching { resolver.update(document.uri, values, null, null) }.getOrDefault(0)
        if (updated == 0) scan(oldFile.path, newFile.path)
        FileActionResult.Done
    }

    /** Android 11+: system trash (30 days). Android 8–10: permanent delete. */
    suspend fun delete(document: Document): FileActionResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setTrashed(document.uri, true) else deleteLegacy(document)
    }

    /**
     * Several files at once (multi-select). Android 11+: trash each directly; any the phone won't
     * let us trash directly are collected into ONE system confirmation.
     */
    suspend fun deleteMany(documents: List<Document>): FileActionResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            val failed = documents.map { deleteLegacy(it) }.filterIsInstance<FileActionResult.Failed>()
            return@withContext if (failed.isEmpty()) FileActionResult.Done else failed.first()
        }
        setTrashedMany(documents.map { it.uri }, true)
    }

    suspend fun restoreMany(documents: List<Document>): FileActionResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            setTrashedMany(documents.map { it.uri }, false)
        } else {
            FileActionResult.Failed("Android 10 and older have no trash")
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun setTrashedMany(uris: List<Uri>, trashed: Boolean): FileActionResult {
        val needConsent = uris.filter { trySetTrashed(it, trashed) == 0 }
        if (needConsent.isEmpty()) return FileActionResult.Done
        return try {
            FileActionResult.NeedsConsent(MediaStore.createTrashRequest(resolver, needConsent, trashed).intentSender)
        } catch (_: Exception) {
            FileActionResult.Failed(if (trashed) "Couldn't move some files to the trash" else "Couldn't restore some files")
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun trySetTrashed(uri: Uri, trashed: Boolean): Int {
        val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, if (trashed) 1 else 0) }
        val extras = Bundle().apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE) }
        return try {
            resolver.update(uri, values, extras)
        } catch (_: SecurityException) {
            0
        } catch (_: IllegalArgumentException) {
            0
        }
    }

    /** Takes a file back out of the system trash (Undo). Android 11+ only. */
    suspend fun restore(document: Document): FileActionResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            setTrashed(document.uri, false)
        } else {
            FileActionResult.Failed("Android 10 and older have no trash")
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun setTrashed(uri: Uri, trashed: Boolean): FileActionResult {
        if (trySetTrashed(uri, trashed) > 0) return FileActionResult.Done
        // Not allowed directly on this phone: let Android ask the user.
        return try {
            FileActionResult.NeedsConsent(MediaStore.createTrashRequest(resolver, listOf(uri), trashed).intentSender)
        } catch (e: Exception) {
            FileActionResult.Failed(if (trashed) "Couldn't move the file to the trash" else "Couldn't restore the file")
        }
    }

    private suspend fun deleteLegacy(document: Document): FileActionResult {
        val deleted = runCatching { resolver.delete(document.uri, null, null) }.getOrDefault(0)
        val file = document.path?.let(::File)
        if (file != null && file.exists() && !file.delete()) {
            return FileActionResult.Failed("Couldn't delete ${document.name}")
        }
        if (deleted == 0 && file != null) scan(file.path)
        return FileActionResult.Done
    }

    private suspend fun scan(vararg paths: String) = suspendCancellableCoroutine { cont ->
        var remaining = paths.size
        MediaScannerConnection.scanFile(appContext, paths, null) { _, _ ->
            remaining--
            if (remaining == 0 && cont.isActive) cont.resume(Unit)
        }
    }

    private companion object {
        val INVALID_CHARS = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
    }
}
