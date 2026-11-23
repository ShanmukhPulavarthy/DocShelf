package com.docshelf.app.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.RemoteViews
import com.docshelf.app.DocShelfApp
import com.docshelf.app.R
import com.docshelf.app.data.Shortcuts
import com.docshelf.app.domain.Document
import com.docshelf.app.domain.folderContents
import com.docshelf.app.domain.nameWords
import com.docshelf.app.ui.theme.iconRes
import com.docshelf.app.ui.theme.staticDocColors

/** What a widget lists, and how each row looks. Call [load] off the main thread. */
object WidgetData {
    suspend fun load(context: Context, widgetId: Int): List<Document> {
        val app = context.applicationContext as DocShelfApp
        val all = runCatching { app.documentRepository.loadDocuments() }.getOrDefault(emptyList())
        val shelf = app.shelf.data.value
        val source = WidgetPrefs.source(context, widgetId)
        return when {
            source == "starred" -> all.filter { it.id in shelf.starred }.sortedByDescending { it.modifiedMillis }
            source.startsWith("folder:") -> {
                val folder = shelf.folders.firstOrNull { it.id == source.removePrefix("folder:") }
                if (folder == null) {
                    emptyList()
                } else {
                    val sorted = all.sortedByDescending { it.modifiedMillis }
                    folderContents(listOf(folder), sorted, sorted.associate { it.id to nameWords(it.name) }).first()
                }
            }
            // Recent: last opened in DocShelf first, then the newest files.
            else -> {
                val byId = all.associateBy { it.id }
                val opened = shelf.opens.entries.sortedByDescending { it.value.lastMillis }.mapNotNull { byId[it.key] }
                (opened + all.sortedByDescending { it.modifiedMillis }).distinctBy { it.id }
            }
        }.take(20)
    }

    fun row(context: Context, doc: Document): RemoteViews {
        val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val (accent, container) = staticDocColors(doc.type, dark)
        val details = listOf(
            DateUtils.getRelativeTimeSpanString(doc.modifiedMillis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS),
            Formatter.formatShortFileSize(context, doc.sizeBytes),
            doc.label,
        ).joinToString(" · ")
        return RemoteViews(context.packageName, R.layout.widget_item).apply {
            setTextViewText(R.id.widget_name, doc.name)
            setTextViewText(R.id.widget_details, details)
            setImageViewResource(R.id.widget_icon, doc.type.iconRes())
            setInt(R.id.widget_icon, "setColorFilter", accent)
            setInt(R.id.widget_tile, "setColorFilter", container)
            setOnClickFillInIntent(R.id.widget_row, Intent().putExtra(Shortcuts.EXTRA_TARGET, "open:${doc.id}"))
        }
    }
}
