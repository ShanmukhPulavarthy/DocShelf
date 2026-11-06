package com.docshelf.app.domain

import android.net.Uri

data class Document(
    val id: Long,
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    /** Epoch millis. */
    val modifiedMillis: Long,
    /** MIME type to use when opening (never generic/blank). */
    val mimeType: String,
    val extension: String,
    val type: DocType,
    /** Absolute file path, e.g. /storage/emulated/0/Download/a.pdf (may be null). */
    val path: String?,
) {
    /** Short label for the type chip, e.g. "PDF", "DOCX". */
    val label: String get() = extension.uppercase().ifEmpty { type.name.uppercase() }

    /** Name without the extension, e.g. "Report" for "Report.pdf". */
    val baseName: String get() = if (extension.isEmpty()) name else name.removeSuffix(".$extension")

    /** Folder shown in File info, e.g. "/storage/emulated/0/Download". */
    val folder: String? get() = path?.substringBeforeLast('/', "")?.ifEmpty { null }
}
