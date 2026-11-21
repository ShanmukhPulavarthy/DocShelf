package com.docshelf.app.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.docshelf.app.R

/** Launcher icon styles. Each is an <activity-alias> in the manifest; exactly one is enabled. */
enum class AppIcon(
    val alias: String,
    val label: String,
    @param:ColorRes val background: Int,
    @param:DrawableRes val foreground: Int,
) {
    Theme(".IconTheme", "Theme", R.color.icon_bg_transparent, R.mipmap.ic_launcher_foreground),
    White(".IconWhite", "White", R.color.icon_bg_white, R.mipmap.ic_launcher_foreground),
    Purple(".IconPurple", "Purple", R.color.icon_bg_purple, R.mipmap.ic_launcher_foreground_light),
    Dark(".IconDark", "Dark", R.color.icon_bg_dark, R.mipmap.ic_launcher_foreground_light),

    /** Wallpaper colours (Android 12+ only). */
    Material(".IconMaterial", "Material You", R.color.icon_bg_material, R.drawable.ic_launcher_foreground_material),
    ;

    companion object {
        /** Styles this phone can show. */
        val available: List<AppIcon>
            get() = entries.filter { it != Material || android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S }
    }
}

/**
 * Switches the home-screen icon by enabling one launcher alias and disabling the others.
 * The state lives in the system (PackageManager), so there is nothing else to save.
 */
class AppIconManager(context: Context) {
    private val appContext = context.applicationContext
    private val pm = appContext.packageManager

    private fun component(icon: AppIcon) = ComponentName(appContext, appContext.packageName + icon.alias)

    val current: AppIcon
        get() = AppIcon.entries.firstOrNull { icon ->
            when (pm.getComponentEnabledSetting(component(icon))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                // "Default" = what the manifest says: only Theme is enabled there.
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon == AppIcon.Theme
                else -> false
            }
        } ?: AppIcon.Theme

    /** The home-screen icon as it looks right now (current style), for the About card. */
    fun currentDrawable(): android.graphics.drawable.Drawable? =
        runCatching { pm.getActivityIcon(component(current)) }.getOrNull()

    fun set(icon: AppIcon) {
        if (icon == current) return
        // Enable the new one first, so the app always has a launcher entry.
        pm.setComponentEnabledSetting(component(icon), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        AppIcon.entries.filter { it != icon }.forEach {
            pm.setComponentEnabledSetting(component(it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }
}
