package com.docshelf.app.data

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import com.docshelf.app.domain.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What an APK file says about itself: app name, version and icon. */
data class ApkInfo(val label: String, val version: String?, val icon: Bitmap?)

/**
 * Reads APK labels and icons lazily (only for cards on screen), off the main thread, and keeps
 * the last 64 in memory. Nothing is read at app start.
 */
class ApkInfoLoader(context: Context) {
    private val pm = context.applicationContext.packageManager
    private val cache = LruCache<String, ApkInfo>(64)
    private val iconPx = (48 * context.resources.displayMetrics.density).toInt()

    suspend fun load(document: Document): ApkInfo? {
        val path = document.path ?: return null
        val key = "$path:${document.modifiedMillis}"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(0))
                } else {
                    pm.getPackageArchiveInfo(path, 0)
                } ?: return@runCatching null
                val app = info.applicationInfo ?: return@runCatching null
                // Needed so the label and icon are read from the APK file itself.
                app.sourceDir = path
                app.publicSourceDir = path
                ApkInfo(
                    label = app.loadLabel(pm).toString(),
                    version = info.versionName,
                    icon = runCatching { app.loadIcon(pm).toBitmap(iconPx, iconPx) }.getOrNull(),
                )
            }.getOrNull()?.also { cache.put(key, it) }
        }
    }
}
