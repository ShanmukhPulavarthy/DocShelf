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
    val relativePath: String?,
) {
    /** Short label for the type chip, e.g. "PDF", "DOCX". */
    val label: String get() = extension.uppercase().ifEmpty { type.name.uppercase() }
}
