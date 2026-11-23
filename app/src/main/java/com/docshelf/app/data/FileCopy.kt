package com.docshelf.app.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import com.docshelf.app.domain.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copies [documents] into a folder the user picked with Android's folder picker
 * (ACTION_OPEN_DOCUMENT_TREE). The originals stay where they are. Android adds " (1)" to a name
 * that already exists there. Returns how many were copied.
 */
suspend fun copyToTree(resolver: ContentResolver, tree: Uri, documents: List<Document>): Int = withContext(Dispatchers.IO) {
    val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    documents.count { doc ->
        runCatching {
            val target = DocumentsContract.createDocument(resolver, parent, doc.mimeType, doc.name) ?: return@runCatching false
            val ok = runCatching {
                resolver.openInputStream(doc.uri)!!.use { input ->
                    resolver.openOutputStream(target)!!.use { input.copyTo(it) }
                }
            }.isSuccess
            if (!ok) runCatching { DocumentsContract.deleteDocument(resolver, target) }
            ok
        }.getOrDefault(false)
    }
}
