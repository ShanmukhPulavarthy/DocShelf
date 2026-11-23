package com.docshelf.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.docshelf.app.DocShelfApp
import com.docshelf.app.R
import com.docshelf.app.data.Shortcuts
import com.docshelf.app.domain.Document
import com.docshelf.app.domain.folderContents
import com.docshelf.app.domain.nameWords
import com.docshelf.app.ui.theme.iconRes
import com.docshelf.app.ui.theme.staticDocColors
import kotlinx.coroutines.runBlocking

/** Feeds the widget's list. Runs on a background thread, so it may load files directly. */
class WidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        Factory(applicationContext, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))

    private class Factory(private val context: Context, private val widgetId: Int) : RemoteViewsFactory {
        private var items: List<Document> = emptyList()

        override fun onCreate() = Unit

        override fun onDataSetChanged() {
            items = runBlocking { WidgetData.load(context, widgetId) }
        }

        override fun onDestroy() = Unit
        override fun getCount() = items.size
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = items.getOrNull(position)?.id ?: position.toLong()
        override fun hasStableIds() = true

        override fun getViewAt(position: Int): RemoteViews {
            val doc = items.getOrNull(position) ?: return RemoteViews(context.packageName, R.layout.widget_item)
            return WidgetData.row(context, doc)
        }
    }
}
