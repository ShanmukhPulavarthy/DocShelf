package com.docshelf.app.widget

import android.content.Context
import com.docshelf.app.DocShelfApp

/** What each widget lists: "recent", "starred" or "folder:<id>". Stored per widget id. */
object WidgetPrefs {
    private fun prefs(context: Context) = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    fun source(context: Context, id: Int): String = prefs(context).getString("w$id", null) ?: "recent"

    fun setSource(context: Context, id: Int, source: String) = prefs(context).edit().putString("w$id", source).apply()

    fun remove(context: Context, id: Int) = prefs(context).edit().remove("w$id").apply()

    fun title(context: Context, source: String): String = when {
        source == "starred" -> "Starred"
        source.startsWith("folder:") -> {
            val id = source.removePrefix("folder:")
            (context.applicationContext as DocShelfApp).shelf.data.value.folders.firstOrNull { it.id == id }?.name ?: "Folder"
        }
        else -> "Recent"
    }
}
