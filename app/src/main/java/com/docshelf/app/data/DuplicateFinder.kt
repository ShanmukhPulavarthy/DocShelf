package com.docshelf.app.data

import android.content.Context
import com.docshelf.app.domain.Document
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/** A set of files that look like copies of each other; newest first. */
data class DuplicateGroup(val kind: Kind, val documents: List<Document>) {
    enum class Kind {
        /** Same size and same content: real duplicates. */
        Exact,

        /** Names like "Report (1).pdf" / "Copy of Report.pdf" next to "Report.pdf", content differs. */
        SimilarName,
    }
}

/**
 * Finds duplicate documents. Runs only when the Document cleaner is opened, never at app start.
 * 1. Group by size (free: MediaStore already knows it). Files with a unique size can't be copies.
 * 2. Only for same-size files: read the content and compare a SHA-256 fingerprint (whole file up
 *    to 64 MB; for bigger files the first and last 4 MB plus the size).
 * 3. Separately, names that only differ by "(1)", "- Copy", "Copy of" … are listed as likely copies.
 */
class DuplicateFinder(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    suspend fun find(documents: List<Document>, onProgress: (done: Int, total: Int) -> Unit): List<DuplicateGroup> =
        withContext(Dispatchers.IO) {
            val candidates = documents.groupBy { it.sizeBytes }.values.filter { it.size > 1 }
            val total = candidates.sumOf { it.size }
            var done = 0
            onProgress(0, total)
            val exact = ArrayList<DuplicateGroup>()
            for (sameSize in candidates) {
                val byHash = HashMap<String, MutableList<Document>>()
                for (doc in sameSize) {
                    coroutineContext.ensureActive()
                    fingerprint(doc)?.let { byHash.getOrPut(it) { ArrayList() }.add(doc) }
                    onProgress(++done, total)
                }
                byHash.values.filter { it.size > 1 }.forEach { group ->
                    exact += DuplicateGroup(DuplicateGroup.Kind.Exact, group.sortedByDescending { it.modifiedMillis })
                }
            }
            val inExact = exact.flatMap { g -> g.documents.map { it.id } }.toSet()
            val similar = documents
                .groupBy { normalizedName(it) to it.extension }
                .values
                .filter { group -> group.size > 1 && !group.all { it.id in inExact } }
                .map { DuplicateGroup(DuplicateGroup.Kind.SimilarName, it.sortedByDescending { d -> d.modifiedMillis }) }
            exact.sortedByDescending { g -> g.documents.first().sizeBytes * (g.documents.size - 1) } + similar
        }

    private fun fingerprint(doc: Document): String? = runCatching {
        resolver.openInputStream(doc.uri)?.use { input ->
            val md = MessageDigest.getInstance("SHA-256")
            if (doc.sizeBytes <= FULL_HASH_LIMIT) {
                input.feed(md, Long.MAX_VALUE)
            } else {
                input.feed(md, PART)
                input.skipFully(doc.sizeBytes - 2 * PART)
                input.feed(md, PART)
                md.update(doc.sizeBytes.toString().toByteArray())
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }
    }.getOrNull()

    private fun InputStream.feed(md: MessageDigest, limit: Long) {
        val buffer = ByteArray(64 * 1024)
        var left = limit
        while (left > 0) {
            val n = read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
            if (n <= 0) break
            md.update(buffer, 0, n)
            left -= n
        }
    }

    private fun InputStream.skipFully(count: Long) {
        var left = count
        while (left > 0) {
            val n = skip(left)
            if (n <= 0) break
            left -= n
        }
    }

    companion object {
        private const val FULL_HASH_LIMIT = 64L * 1024 * 1024
        private const val PART = 4L * 1024 * 1024
        private val COPY_PATTERNS = listOf(
            Regex("""^copy of\s+"""),
            Regex("""\s*[(\[]\d{1,3}[)\]]$"""),
            Regex("""[\s_-]+copy(\s*\(?\d{1,3}\)?)?$"""),
        )

        /** "Copy of Report (2)" → "report". */
        fun normalizedName(doc: Document): String {
            var name = doc.baseName.trim().lowercase()
            repeat(2) { COPY_PATTERNS.forEach { p -> name = name.replace(p, "").trim() } }
            return name
        }
    }
}
