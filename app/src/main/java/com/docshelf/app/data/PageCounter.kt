package com.docshelf.app.data

import android.content.Context
import android.graphics.pdf.PdfRenderer
import com.docshelf.app.domain.DocType
import com.docshelf.app.domain.Document
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

enum class PageUnit(val singular: String, val plural: String) {
    Page("page", "pages"),
    Slide("slide", "slides"),
    Sheet("sheet", "sheets"),
}

data class PageInfo(val count: Int, val unit: PageUnit) {
    val label: String get() = "$count ${if (count == 1) unit.singular else unit.plural}"
}

/**
 * Counts pages without opening a viewer:
 * - PDF: Android's built-in PdfRenderer.
 * - DOCX / PPTX / XLSX: the page / slide / sheet count stored inside the file (it's a zip).
 * - ODT / ODS: the OpenDocument meta.xml statistics.
 * Old binary formats (.doc/.ppt/.xls), text and fonts have no count.
 *
 * Results (including "no count") are cached in a small JSON file, keyed by
 * id + modified time + size, so each file is read only once until it changes.
 */
class PageCounter(context: Context) {
    private val resolver = context.applicationContext.contentResolver
    private val cacheFile = File(context.applicationContext.filesDir, "page_counts.json")
    private val mutex = Mutex()
    private var cache: MutableMap<String, String>? = null
    private var dirty = false

    fun canCount(document: Document): Boolean = when (document.type) {
        DocType.Pdf -> true
        DocType.Word -> document.extension in setOf("docx", "odt")
        DocType.PowerPoint -> document.extension == "pptx"
        DocType.Excel -> document.extension in setOf("xlsx", "ods")
        DocType.Text, DocType.Font, DocType.Apk -> false
    }

    /** Cached results only (instant). */
    suspend fun cached(documents: List<Document>): Map<Long, PageInfo> = mutex.withLock {
        val map = loadCache()
        documents.mapNotNull { doc -> map[key(doc)]?.let(::decode)?.let { doc.id to it } }.toMap()
    }

    /** True when [document] still needs reading. */
    suspend fun isCached(document: Document): Boolean = mutex.withLock { key(document) in loadCache() }

    suspend fun count(document: Document): PageInfo? = withContext(Dispatchers.IO) {
        val result = try {
            when {
                document.type == DocType.Pdf -> pdfPages(document)?.let { PageInfo(it, PageUnit.Page) }
                canCount(document) -> zipCount(document)
                else -> null
            }
        } catch (_: Exception) {
            null // encrypted, damaged or unreadable: just show no count
        } catch (_: OutOfMemoryError) {
            null
        }
        mutex.withLock {
            loadCache()[key(document)] = encode(result)
            dirty = true
        }
        result
    }

    /** Writes the cache file if anything changed. */
    suspend fun save() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val map = cache ?: return@withLock
            if (!dirty) return@withLock
            runCatching {
                val tmp = File(cacheFile.path + ".tmp")
                tmp.writeText(JSONObject(map as Map<*, *>).toString())
                tmp.renameTo(cacheFile)
            }
            dirty = false
        }
    }

    private fun pdfPages(document: Document): Int? =
        resolver.openFileDescriptor(document.uri, "r")?.use { pfd ->
            val renderer = PdfRenderer(pfd)
            try {
                renderer.pageCount
            } finally {
                renderer.close()
            }
        }

    private fun zipCount(document: Document): PageInfo? {
        var appXml: String? = null
        var metaXml: String? = null
        var slides = 0
        var sheets = 0
        resolver.openInputStream(document.uri)?.use { input ->
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    when {
                        name == "docProps/app.xml" -> appXml = zip.readSmall()
                        name == "meta.xml" -> metaXml = zip.readSmall()
                        SLIDE.matches(name) -> slides++
                        SHEET.matches(name) -> sheets++
                    }
                }
            }
        }
        return when (document.extension) {
            "docx" -> appXml?.let { PAGES.find(it) }?.groupValues?.get(1)?.toIntOrNull()
                ?.takeIf { it > 0 }?.let { PageInfo(it, PageUnit.Page) }
            "pptx" -> (appXml?.let { SLIDES.find(it) }?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 } ?: slides)
                .takeIf { it > 0 }?.let { PageInfo(it, PageUnit.Slide) }
            "xlsx" -> sheets.takeIf { it > 0 }?.let { PageInfo(it, PageUnit.Sheet) }
            "odt" -> metaXml?.let { ODF_PAGES.find(it) }?.groupValues?.get(1)?.toIntOrNull()
                ?.takeIf { it > 0 }?.let { PageInfo(it, PageUnit.Page) }
            "ods" -> metaXml?.let { ODF_TABLES.find(it) }?.groupValues?.get(1)?.toIntOrNull()
                ?.takeIf { it > 0 }?.let { PageInfo(it, PageUnit.Sheet) }
            else -> null
        }
    }

    /** Reads at most 256 KB of the current zip entry (metadata files are tiny). */
    private fun ZipInputStream.readSmall(): String {
        val buffer = ByteArray(256 * 1024)
        var total = 0
        while (total < buffer.size) {
            val n = read(buffer, total, buffer.size - total)
            if (n <= 0) break
            total += n
        }
        return String(buffer, 0, total, Charsets.UTF_8)
    }

    private fun loadCache(): MutableMap<String, String> {
        cache?.let { return it }
        val map = HashMap<String, String>()
        runCatching {
            if (cacheFile.exists()) {
                val json = JSONObject(cacheFile.readText())
                json.keys().forEach { k -> map[k] = json.getString(k) }
            }
        }
        cache = map
        return map
    }

    private fun key(d: Document) = "${d.id}:${d.modifiedMillis}:${d.sizeBytes}"

    private fun encode(info: PageInfo?) = info?.let { "${it.count}:${it.unit.name}" } ?: "-"

    private fun decode(value: String): PageInfo? {
        if (value == "-") return null
        val count = value.substringBefore(':').toIntOrNull() ?: return null
        val unit = PageUnit.entries.firstOrNull { it.name == value.substringAfter(':') } ?: return null
        return PageInfo(count, unit)
    }

    private companion object {
        val SLIDE = Regex("""ppt/slides/slide\d+\.xml""")
        val SHEET = Regex("""xl/worksheets/sheet\d+\.xml""")
        val PAGES = Regex("""<Pages>(\d+)</Pages>""")
        val SLIDES = Regex("""<Slides>(\d+)</Slides>""")
        val ODF_PAGES = Regex("""meta:page-count="(\d+)"""")
        val ODF_TABLES = Regex("""meta:table-count="(\d+)"""")
    }
}
