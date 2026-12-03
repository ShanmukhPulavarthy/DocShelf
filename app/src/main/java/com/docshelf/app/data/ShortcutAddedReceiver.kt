package com.docshelf.app.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/** The launcher confirmed a new home-screen shortcut: say so, and remember it for restoring. */
class ShortcutAddedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val target = intent.getStringExtra("target") ?: return
        val label = intent.getStringExtra("label").orEmpty()
        Shortcuts.remember(
            context,
            Shortcuts.Pinned(
                target, label, intent.getStringExtra("icon").orEmpty(),
                intent.getIntExtra("bg", Shortcuts.DARK_BG), intent.getIntExtra("tint", Shortcuts.LIGHT_TINT),
            ),
        )
        Toast.makeText(context, "“$label” added to your home screen", Toast.LENGTH_SHORT).show()
    }
}
