package com.docshelf.app.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.provider.MediaStore
import com.docshelf.app.domain.DocType
import com.docshelf.app.domain.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lists supported document files from MediaStore. Changes go through [FileActions]. */
class DocumentRepository(context: Context) {
    private val resolver: ContentResolver = context.applicationContext.contentResolver
    private val collection = MediaStore.Files.getContentUri("external")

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
