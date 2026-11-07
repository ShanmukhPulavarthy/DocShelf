package com.docshelf.app.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import com.docshelf.app.domain.DocType
import com.docshelf.app.domain.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A file in the system trash; Android deletes it for good at [expiresMillis]. */
data class TrashedDocument(val document: Document, val expiresMillis: Long)

/** Lists supported document files from MediaStore. Changes go through [FileActions]. */
class DocumentRepository(context: Context) {
    private val resolver: ContentResolver = context.applicationContext.contentResolver
    private val collection = MediaStore.Files.getContentUri("external")

    /** Supported documents in the system trash (Android 11+), newest deletion first. */
    suspend fun loadTrashed(): List<TrashedDocument> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@withContext emptyList()
        @Suppress("DEPRECATION")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.MediaColumns.DATE_EXPIRES,
        )
        val (selection, args) = selection()
        val query = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
        }
        val result = ArrayList<TrashedDocument>()
        runCatching {
            resolver.query(collection, projection, query, null)?.use { c ->
                while (c.moveToNext()) {
                    val shownName = FileActions.originalName(c.getString(1) ?: continue)
                    val extension = shownName.substringAfterLast('.', "").lowercase()
                    val storedMime = c.getString(4)
                    val type = DocType.classify(storedMime, extension) ?: continue
                    val id = c.getLong(0)
                    val trashedPath = c.getString(5)
                    val doc = Document(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        name = shownName,
                        sizeBytes = c.getLong(2),
                        modifiedMillis = c.getLong(3) * 1000L,
                        mimeType = DocType.mimeForExtension(extension) ?: type.mimeTypes.first(),
                        extension = extension,
                        type = type,
                        // Where it will come back to.
                        path = trashedPath?.substringBeforeLast('/')?.let { "$it/$shownName" },
                    )
                    result += TrashedDocument(doc, c.getLong(6) * 1000L)
                }
            }
        }
        result.sortedByDescending { it.expiresMillis }
    }

    private fun selection(): Pair<String, Array<String>> {
        val mimes = DocType.allMimeTypes.toList()
        val extensions = DocType.allExtensions.toList()
        val selection = buildString {
            append("${MediaStore.Files.FileColumns.SIZE} > 0 AND (")
            append("${MediaStore.Files.FileColumns.MIME_TYPE} IN (${mimes.joinToString { "?" }})")
            extensions.forEach { append(" OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?") }
            append(")")
        }
        return selection to (mimes + extensions.map { "%.$it" }).toTypedArray()
    }

    suspend fun loadDocuments(): List<Document> = withContext(Dispatchers.IO) {
        val projection = buildList {
            add(MediaStore.Files.FileColumns._ID)
            add(MediaStore.Files.FileColumns.DISPLAY_NAME)
            add(MediaStore.Files.FileColumns.SIZE)
            add(MediaStore.Files.FileColumns.DATE_MODIFIED)
            add(MediaStore.Files.FileColumns.MIME_TYPE)
            // Absolute path: hidden-folder check, rename/delete fallbacks and File info.
            @Suppress("DEPRECATION")
            add(MediaStore.Files.FileColumns.DATA)
        }.toTypedArray()

        // Pre-filter in the database: non-empty files whose MIME or extension looks supported.
        // Final classification happens in Kotlin (MIME is often null or generic).
        val mimes = DocType.allMimeTypes.toList()
        val extensions = DocType.allExtensions.toList()
        val selection = buildString {
            append("${MediaStore.Files.FileColumns.SIZE} > 0 AND (")
            append("${MediaStore.Files.FileColumns.MIME_TYPE} IN (${mimes.joinToString { "?" }})")
            extensions.forEach { append(" OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?") }
            append(")")
        }
        val args = (mimes + extensions.map { "%.$it" }).toTypedArray()

        val result = ArrayList<Document>()
        // On Android 11+ MediaStore already excludes trashed and pending items by default.
        resolver.query(collection, projection, selection, args, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
            @Suppress("DEPRECATION")
            val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)

            while (cursor.moveToNext()) {
                cursor.toDocument(idCol, nameCol, sizeCol, dateCol, mimeCol, pathCol)
                    ?.let(result::add)
            }
        }
        result
    }

    private fun Cursor.toDocument(
        idCol: Int,
        nameCol: Int,
        sizeCol: Int,
        dateCol: Int,
        mimeCol: Int,
        pathCol: Int,
    ): Document? {
        val name = getString(nameCol)?.takeIf { it.isNotBlank() } ?: return null
        val size = getLong(sizeCol)
        if (size <= 0L) return null
        // Hidden (".name") and trashed (".trashed-…") files.
        if (name.startsWith(".")) return null

        val path = getString(pathCol)?.takeIf { it.isNotBlank() }
        val folder = path?.substringBeforeLast('/', "")
        if (folder != null && folder.split('/').any { it.startsWith(".") }) return null

        val extension = name.substringAfterLast('.', "").lowercase()
        val storedMime = getString(mimeCol)
        val type = DocType.classify(storedMime, extension) ?: return null
        val mime = storedMime
            ?.takeIf { it.isNotBlank() && it != "application/octet-stream" && DocType.classify(it, "") == type }
            ?: DocType.mimeForExtension(extension)
            ?: type.mimeTypes.first()

        val id = getLong(idCol)
        return Document(
            id = id,
            uri = ContentUris.withAppendedId(collection, id),
            name = name,
            sizeBytes = size,
            modifiedMillis = getLong(dateCol) * 1000L,
            mimeType = mime,
            extension = extension,
            type = type,
            path = path,
        )
    }
}
