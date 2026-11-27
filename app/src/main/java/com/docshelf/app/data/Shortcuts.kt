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

    /**
     * Puts a separate icon for a file or folder on the home screen (Android's standard "pin
     * shortcut" request; the launcher asks the user to confirm). No background work at all: the
     * icon just opens DocShelf at [target] ("open:<id>" or "folder:<id>").
     * Returns false when the launcher doesn't support it.
     */
    fun pinToHome(context: Context, target: String, label: String, @DrawableRes icon: Int, background: Int = 0xFFEADDFF.toInt(), tint: Int = 0xFF4F378B.toInt()): Boolean =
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
            ShortcutManagerCompat.requestPinShortcut(context, info, null)
        }.getOrDefault(false)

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
