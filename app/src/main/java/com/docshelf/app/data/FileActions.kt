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
            nameTaken(document, trimmed) -> "That name already exists in this folder"
            else -> null
        }
    }

    /** True when another file in the same folder already has this name (case-insensitive, like the storage). */
    private fun nameTaken(document: Document, base: String): Boolean {
        val dir = document.path?.let(::File)?.parentFile ?: return false
        val newName = if (document.extension.isEmpty()) base else "$base.${document.extension}"
        if (newName.equals(document.name, ignoreCase = true)) return false
        return File(dir, newName).exists()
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

    /**
     * Brings files back from the trash (Undo / Recently deleted).
     * 1. Ask MediaStore to untrash. 2. Check it really happened (some phones accept the call but
     * leave the file trashed). 3. If not, rename the hidden ".trashed-…" file back on disk
     * (allowed with All files access) and let the media scanner pick it up.
     * Only files that still can't be restored go to Android's confirmation dialog.
     */
    suspend fun restoreMany(documents: List<Document>): FileActionResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return@withContext FileActionResult.Failed("Android 10 and older have no trash")
        }
        val stillTrashed = documents.filter { doc ->
            trySetTrashed(doc.uri, false)
            if (isTrashed(doc.uri) == false) return@filter false
            !restoreOnDisk(doc)
        }
        if (stillTrashed.isEmpty()) return@withContext FileActionResult.Done
        try {
            FileActionResult.NeedsConsent(
                MediaStore.createTrashRequest(resolver, stillTrashed.map { it.uri }, false).intentSender,
            )
        } catch (_: Exception) {
            FileActionResult.Failed("Couldn't restore ${if (stillTrashed.size == 1) stillTrashed[0].name else "some files"}")
        }
    }

    /** True / false from MediaStore, or null when the item can't be found at all. */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun isTrashed(uri: Uri): Boolean? = runCatching {
        resolver.query(uri, arrayOf(MediaStore.MediaColumns.IS_TRASHED), includeTrashed(), null)?.use { c ->
            if (c.moveToFirst()) c.getInt(0) == 1 else null
        }
    }.getOrNull()

    /** Current path of an item, including trashed ones (".../.trashed-1712345678-Report.pdf"). */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun currentPath(uri: Uri): String? = runCatching {
        @Suppress("DEPRECATION")
        resolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), includeTrashed(), null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun restoreOnDisk(document: Document): Boolean {
        val trashedPath = currentPath(document.uri) ?: return false
        val trashed = File(trashedPath)
        val original = document.path?.takeUnless { it == trashedPath }?.let(::File)
            ?: File(trashed.parentFile, originalName(trashed.name))
        if (!trashed.exists() || original.exists()) return false
        if (!trashed.renameTo(original)) return false
        scan(trashed.path, original.path)
        return true
    }

    /** Deletes trashed files for good (Recently deleted → Delete forever). */
    suspend fun deleteForever(documents: List<Document>): FileActionResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@withContext FileActionResult.Done
        var failed = 0
        for (doc in documents) {
            val path = currentPath(doc.uri)
            val removed = runCatching { resolver.delete(doc.uri, includeTrashed()) }.getOrDefault(0) > 0
            val file = path?.let(::File)
            if (file != null && file.exists() && !file.delete()) failed++
            if (!removed && file != null) scan(file.path)
        }
        if (failed == 0) FileActionResult.Done else FileActionResult.Failed("Couldn't delete $failed ${if (failed == 1) "file" else "files"}")
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun includeTrashed() = Bundle().apply {
        putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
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
    suspend fun restore(document: Document): FileActionResult = restoreMany(listOf(document))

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

    companion object {
        private val TRASHED_PREFIX = Regex("""^\.trashed-\d+-""")

        /** ".trashed-1712345678-Report.pdf" → "Report.pdf". */
        fun originalName(name: String): String = name.replace(TRASHED_PREFIX, "")

        private val INVALID_CHARS = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
    }
}
