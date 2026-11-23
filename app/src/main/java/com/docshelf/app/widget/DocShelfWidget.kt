package com.docshelf.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.launch
import android.view.View
import android.widget.RemoteViews
import com.docshelf.app.MainActivity
import com.docshelf.app.R
import com.docshelf.app.data.Shortcuts

/**
 * Home-screen widget: a search pill, a Starred button and a list (Recent, Starred or one folder,
 * chosen when the widget is added; long-press → reconfigure to change it). Plain RemoteViews, so
 * no extra library. Tapping a file opens it through DocShelf.
 */
class DocShelfWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        val app = context.applicationContext as com.docshelf.app.DocShelfApp
        app.appScope.launch {
            try {
                ids.forEach { update(context, manager, it) }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach { WidgetPrefs.remove(context, it) }
    }

    companion object {
        /** Redraws every DocShelf widget and reloads its list (files, stars or folders changed). */
        fun refreshAll(context: Context) {
            val app = context.applicationContext as com.docshelf.app.DocShelfApp
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DocShelfWidget::class.java))
            if (ids.isEmpty()) return
            app.appScope.launch {
                ids.forEach { update(app, manager, it) }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    @Suppress("DEPRECATION")
                    manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
                }
            }
        }

        /** Builds the widget. On Android 12+ the rows are built here and handed over directly
         *  (some launchers, like HyperOS's, never bind the older list service). */
        suspend fun update(context: Context, manager: AppWidgetManager, id: Int) {
            val source = WidgetPrefs.source(context, id)
            val views = RemoteViews(context.packageName, R.layout.widget_docshelf)
            views.setTextViewText(R.id.widget_title, WidgetPrefs.title(context, source))
            views.setOnClickPendingIntent(R.id.widget_search, launch(context, "search", 1))
            views.setOnClickPendingIntent(R.id.widget_starred, launch(context, "starred", 2))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val docs = WidgetData.load(context, id)
                val items = RemoteViews.RemoteCollectionItems.Builder()
                    .setHasStableIds(true)
                    .setViewTypeCount(1)
                    .apply { docs.forEach { addItem(it.id, WidgetData.row(context, it)) } }
                    .build()
                views.setRemoteAdapter(R.id.widget_list, items)
            } else {
                val service = Intent(context, WidgetService::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                // A unique data URI per widget, so each gets its own list factory.
                service.data = Uri.parse(service.toUri(Intent.URI_INTENT_SCHEME))
                @Suppress("DEPRECATION")
                views.setRemoteAdapter(R.id.widget_list, service)
            }
            views.setEmptyView(R.id.widget_list, R.id.widget_empty)
            views.setViewVisibility(R.id.widget_empty, View.VISIBLE)

            // Rows fill in "open:<id>".
            val template = Intent(context, MainActivity::class.java)
                .setAction(Shortcuts.ACTION)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            views.setPendingIntentTemplate(
                R.id.widget_list,
                PendingIntent.getActivity(
                    context, 3, template,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                ),
            )
            manager.updateAppWidget(id, views)
        }

        private fun launch(context: Context, target: String, code: Int): PendingIntent =
            PendingIntent.getActivity(
                context, code,
                Intent(context, MainActivity::class.java)
                    .setAction(Shortcuts.ACTION)
                    .putExtra(Shortcuts.EXTRA_TARGET, target)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}
