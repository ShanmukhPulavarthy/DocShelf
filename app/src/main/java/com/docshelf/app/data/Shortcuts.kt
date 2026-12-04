package com.docshelf.app.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.docshelf.app.MainActivity
import com.docshelf.app.R
import com.docshelf.app.domain.Folder
import com.docshelf.app.ui.home.pinIconRes

/**
 * Long-press the app icon: Search, Starred, then up to two pinned folders.
 * Each opens MainActivity with [EXTRA_TARGET]: "search", "starred" or "folder:<id>".
 */
object Shortcuts {
    const val ACTION = "com.docshelf.app.SHORTCUT"
    const val EXTRA_TARGET = "target"

    fun publish(context: Context, pinned: List<Folder>) {
        runCatching {
            val max = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context).coerceAtMost(4)
            val list = buildList {
                add(shortcut(context, "search", "Search", "Search documents", R.drawable.ic_search))
                add(shortcut(context, "starred", "Starred", "Starred documents", R.drawable.ic_star))
                pinned.forEach { f -> add(shortcut(context, "folder:${f.id}", f.name, f.name, pinIconRes(f.pinIcon))) }
            }.take(max)
            ShortcutManagerCompat.setDynamicShortcuts(context, list)
        }
    }

    /** A home-screen shortcut DocShelf made, remembered so it can be added back. */
    data class Pinned(val target: String, val label: String, val iconName: String, val background: Int, val tint: Int)

    /** Dark backgrounds read better on most wallpapers. */
    const val DARK_BG = 0xFF2B2930.toInt()
    const val LIGHT_TINT = 0xFFD0BCFF.toInt()

    private fun store(context: Context) = context.getSharedPreferences("home_shortcuts", Context.MODE_PRIVATE)

    /** Shortcuts made from DocShelf (newest last). */
    fun remembered(context: Context): List<Pinned> = store(context).all.values.mapNotNull { v ->
        (v as? String)?.split('\u0001')?.takeIf { it.size == 5 }?.let {
            Pinned(it[0], it[1], it[2], it[3].toIntOrNull() ?: DARK_BG, it[4].toIntOrNull() ?: LIGHT_TINT)
        }
    }

    fun forget(context: Context, target: String) = store(context).edit().remove(target).apply()

    private fun flags(context: Context) = context.getSharedPreferences("home_shortcuts_state", Context.MODE_PRIVATE)

    /** Set after an icon-style change: Settings keeps showing "Restore shortcuts" until done. */
    fun restorePending(context: Context): Boolean = flags(context).getBoolean("restore", false)

    fun setRestorePending(context: Context, on: Boolean) = flags(context).edit().putBoolean("restore", on).apply()

    internal fun remember(context: Context, p: Pinned) = store(context).edit()
        .putString(p.target, listOf(p.target, p.label, p.iconName, p.background, p.tint).joinToString("\u0001")).apply()

    /**
     * Puts a separate icon for a file or folder on the home screen (Android's standard "pin
     * shortcut" request; the launcher asks the user to confirm). No background work at all: the
     * icon just opens DocShelf at [target] ("open:<id>" or "folder:<id>"). When the launcher
     * confirms, [ShortcutAddedReceiver] shows a short message and remembers it.
     * Returns false when the launcher doesn't support it.
     */
    fun pinToHome(context: Context, target: String, label: String, @DrawableRes icon: Int, background: Int = DARK_BG, tint: Int = LIGHT_TINT): Boolean =
        runCatching {
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
            val info = ShortcutInfoCompat.Builder(context, "pin-$target")
                .setShortLabel(label.take(24))
                .setLongLabel(label.take(40))
                .setIcon(IconCompat.createWithAdaptiveBitmap(adaptive(context, icon, background, tint)))
                .setIntent(
                    Intent(context, MainActivity::class.java)
                        .setAction(ACTION)
                        .putExtra(EXTRA_TARGET, target)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                )
                .build()
            val pinned = Pinned(target, label, context.resources.getResourceEntryName(icon), background, tint)
            val callback = android.app.PendingIntent.getBroadcast(
                context,
                target.hashCode(),
                Intent(context, ShortcutAddedReceiver::class.java)
                    .putExtra("target", pinned.target).putExtra("label", pinned.label).putExtra("icon", pinned.iconName)
                    .putExtra("bg", pinned.background).putExtra("tint", pinned.tint),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            )
            ShortcutManagerCompat.requestPinShortcut(context, info, callback.intentSender)
        }.getOrDefault(false)

    /** Adds a remembered shortcut back (after an app-icon change removed it). */
    fun restore(context: Context, p: Pinned): Boolean {
        val res = context.resources.getIdentifier(p.iconName, "drawable", context.packageName).takeIf { it != 0 } ?: R.drawable.ic_folder
        return pinToHome(context, p.target, p.label, res, p.background, p.tint)
    }

    private fun shortcut(context: Context, target: String, short: String, long: String, @DrawableRes icon: Int): ShortcutInfoCompat =
        ShortcutInfoCompat.Builder(context, target)
            .setShortLabel(short.take(24))
            .setLongLabel(long.take(40))
            .setIcon(IconCompat.createWithAdaptiveBitmap(adaptive(context, icon)))
            .setIntent(
                Intent(context, MainActivity::class.java)
                    .setAction(ACTION)
                    .putExtra(EXTRA_TARGET, target)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
            .build()

    /** The symbol in DocShelf purple on a light lavender adaptive-icon background. */
    private fun adaptive(context: Context, @DrawableRes icon: Int, background: Int = 0xFFEADDFF.toInt(), tint: Int = 0xFF4F378B.toInt()): Bitmap {
        val px = (108 * context.resources.displayMetrics.density).toInt()
        val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(background)
        val d = ContextCompat.getDrawable(context, icon)!!.mutate()
        d.colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
        val s = px * 40 / 108
        val o = (px - s) / 2
        d.setBounds(o, o, o + s, o + s)
        d.draw(canvas)
        return bitmap
    }
}
