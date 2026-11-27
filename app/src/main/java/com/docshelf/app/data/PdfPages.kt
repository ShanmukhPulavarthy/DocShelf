package com.docshelf.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.util.LruCache
import com.docshelf.app.domain.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Renders PDF pages with Android's built-in PdfRenderer: small thumbnails for cards (kept in a
 * memory cache) and larger pages for the quick preview. Broken or protected PDFs give null.
 */
class PdfPages(context: Context) {
    private val resolver = context.contentResolver
    // PdfRenderer is not thread-safe; render one page at a time.
    private val lock = Mutex()
    private val thumbs = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** First page, about [widthPx] wide; cached per file version. */
    suspend fun thumbnail(document: Document, widthPx: Int): Bitmap? {
        val key = "${document.id}:${document.modifiedMillis}:$widthPx"
        thumbs.get(key)?.let { return it }
        return render(document, 0, widthPx)?.second?.also { thumbs.put(key, it) }
    }

    private val pages = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Number of pages, or 0 if the PDF can't be read. */
    suspend fun pageCount(document: Document): Int = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching {
                resolver.openFileDescriptor(document.uri, "r")?.use { pfd -> PdfRenderer(pfd).use { it.pageCount } } ?: 0
            }.getOrDefault(0)
        }
    }

    /** One page for the preview, cached so scrolling back is instant. */
    suspend fun page(document: Document, index: Int, widthPx: Int): Bitmap? {
        val key = "${document.id}:${document.modifiedMillis}:$index:$widthPx"
        pages.get(key)?.let { return it }
        return render(document, index, widthPx)?.second?.also { pages.put(key, it) }
    }

    /** Page [index] about [widthPx] wide, with the page count; null if it can't be read. */
    suspend fun render(document: Document, index: Int, widthPx: Int): Pair<Int, Bitmap>? = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching {
                resolver.openFileDescriptor(document.uri, "r")?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (renderer.pageCount == 0) return@use null
                        renderer.openPage(index.coerceIn(0, renderer.pageCount - 1)).use { page ->
                            val w = widthPx.coerceIn(64, 2000)
                            val h = (w.toFloat() * page.height / page.width).toInt().coerceIn(1, 4000)
                            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE) // PDFs assume white paper
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            renderer.pageCount to bitmap
                        }
                    }
                }
            }.getOrNull()
        }
    }
}
