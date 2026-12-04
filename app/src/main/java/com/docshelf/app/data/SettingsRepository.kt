package com.docshelf.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.docshelf.app.domain.AppSettings
import com.docshelf.app.domain.DocTab
import com.docshelf.app.domain.DocType
import com.docshelf.app.domain.SortField
import com.docshelf.app.domain.SortOption
import com.docshelf.app.domain.ShakeAction
import com.docshelf.app.domain.SwipeAction
import com.docshelf.app.domain.SwipeAreas
import com.docshelf.app.domain.ThemeMode
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.dataStore

    val settings: Flow<AppSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toSettings() }

    suspend fun current(): AppSettings = settings.first()

    // ---- Backup: every preference by name and type, so old and new versions understand each other ----

    /** All settings as {"name": {"t": type, "v": value}}; per-phone keys are left out. */
    suspend fun exportPrefs(): org.json.JSONObject {
        val out = org.json.JSONObject()
        store.data.first().asMap().forEach { (key, value) ->
            if (key.name in NOT_BACKED_UP) return@forEach
            val entry = when (value) {
                is Boolean -> org.json.JSONObject().put("t", "b").put("v", value)
                is Int -> org.json.JSONObject().put("t", "i").put("v", value)
                is Long -> org.json.JSONObject().put("t", "l").put("v", value)
                is Float -> org.json.JSONObject().put("t", "f").put("v", value.toDouble())
                is Double -> org.json.JSONObject().put("t", "d").put("v", value)
                is String -> org.json.JSONObject().put("t", "s").put("v", value)
                is Set<*> -> org.json.JSONObject().put("t", "ss").put("v", org.json.JSONArray(value.map { it.toString() }))
                else -> null
            }
            if (entry != null) out.put(key.name, entry)
        }
        return out
    }

    /**
     * Writes settings from a backup. Keys this version doesn't know are kept (a newer DocShelf
     * will use them); settings missing from an older backup stay as they are.
     */
    suspend fun importPrefs(json: org.json.JSONObject, clearFirst: Boolean = false) {
        store.edit { prefs ->
            if (clearFirst) prefs.asMap().keys.filter { it.name !in NOT_BACKED_UP }.forEach { prefs.remove(it) }
            // Existing values by name: an entry whose type doesn't match is skipped, otherwise a
            // reading of that key with the right type would crash the app at start.
            val existing = prefs.asMap().mapKeys { it.key.name }
            json.keys().forEach { name ->
                if (name in NOT_BACKED_UP) return@forEach
                val e = json.optJSONObject(name) ?: return@forEach
                val old = existing[name]
                val typeOk = old == null || when (e.optString("t")) {
                    "b" -> old is Boolean
                    "i" -> old is Int
                    "l" -> old is Long
                    "f" -> old is Float
                    "d" -> old is Double
                    "s" -> old is String
                    "ss" -> old is Set<*>
                    else -> false
                }
                if (!typeOk) return@forEach
                runCatching {
                    when (e.optString("t")) {
                        "b" -> prefs[booleanPreferencesKey(name)] = e.getBoolean("v")
                        "i" -> prefs[androidx.datastore.preferences.core.intPreferencesKey(name)] = e.getInt("v")
                        "l" -> prefs[androidx.datastore.preferences.core.longPreferencesKey(name)] = e.getLong("v")
                        "f" -> prefs[androidx.datastore.preferences.core.floatPreferencesKey(name)] = e.getDouble("v").toFloat()
                        "d" -> prefs[androidx.datastore.preferences.core.doublePreferencesKey(name)] = e.getDouble("v")
                        "s" -> prefs[stringPreferencesKey(name)] = e.getString("v")
                        "ss" -> prefs[androidx.datastore.preferences.core.stringSetPreferencesKey(name)] =
                            e.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                    }
                }
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) = store.edit { it[THEME] = mode.name }

    /** Sort for one place (a type tab, Starred or a folder); the others are untouched. */
    suspend fun setSortFor(key: String, sort: SortOption) = store.edit {
        val map = parseSorts(it[SORTS]).toMutableMap()
        map[key] = sort
        it[SORTS] = map.entries.joinToString(";") { (k, v) -> "$k=${v.field.name}:${if (v.ascending) 1 else 0}" }
    }

    private fun parseSorts(raw: String?): Map<String, SortOption> = raw.orEmpty().split(';').mapNotNull { e ->
        val k = e.substringBefore('=', "").ifEmpty { return@mapNotNull null }
        val v = e.substringAfter('=')
        val field = enumOrNull<SortField>(v.substringBefore(':')) ?: return@mapNotNull null
        k to SortOption(field, v.substringAfter(':') == "1")
    }.toMap()

    suspend fun setSort(sort: SortOption) = store.edit {
        it[SORT_FIELD] = sort.field.name
        it[SORT_ASCENDING] = sort.ascending
    }

    suspend fun setHapticsEnabled(enabled: Boolean) = store.edit { it[HAPTICS] = enabled }

    suspend fun setSwipeActions(right: SwipeAction, left: SwipeAction) = store.edit {
        it[SWIPE_RIGHT] = right.name
        it[SWIPE_LEFT] = left.name
    }

    suspend fun setApkSwipeActions(right: SwipeAction, left: SwipeAction) = store.edit {
        it[APK_SWIPE_RIGHT] = right.name
        it[APK_SWIPE_LEFT] = left.name
    }

    suspend fun setSwipeAreas(a: SwipeAreas) = store.edit {
        it[EDGE_SWIPES] = a.edgeOnly
        it[EDGE_WIDTH] = a.edgeWidthDp
        it[TAB_SWIPES] = a.tabSwipes
        it[TAB_DISTANCE] = a.tabDistanceDp
        it[TAB_DIAGONAL] = a.diagonal
    }

    suspend fun setSearchOnStart(on: Boolean) = store.edit { it[SEARCH_ON_START] = on }

    suspend fun setPdfThumbnails(on: Boolean) = store.edit { it[PDF_THUMBNAILS] = on }

    suspend fun setRandomFont(on: Boolean) = store.edit { it[RANDOM_FONT] = on }

    suspend fun setShowAllTypes(on: Boolean) = store.edit { it[SHOW_ALL_TYPES] = on }

    suspend fun setFloatingSort(on: Boolean) = store.edit { it[FLOATING_SORT] = on }

    suspend fun setUniversalSort(on: Boolean) = store.edit { it[UNIVERSAL_SORT] = on }

    suspend fun setEggFound() = store.edit { it[EGG_FOUND] = true }

    suspend fun setCompatibleHaptics(on: Boolean) = store.edit { it[COMPAT_HAPTICS] = on }

    suspend fun setWhatsNewPopup(on: Boolean) = store.edit { it[WHATS_NEW_POPUP] = on }

    suspend fun setLastSeenVersion(code: Int) = store.edit { it[LAST_SEEN_VERSION] = code }

    suspend fun setDragSelect(mode: com.docshelf.app.domain.DragSelect) = store.edit { it[DRAG_SELECT] = mode.name }

    suspend fun setColorSource(source: com.docshelf.app.domain.ColorSource) = store.edit { it[COLOR_SOURCE] = source.name }

    suspend fun setShakeAction(action: ShakeAction) = store.edit { it[SHAKE] = action.name }

    suspend fun setDefaultTab(tab: DocTab) = store.edit { it[DEFAULT_TAB] = tab.name }

    suspend fun setAllDocsTypes(types: Set<DocType>) = store.edit { it[ALL_DOCS_TYPES] = types.joinToString(",") { t -> t.name } }

    suspend fun setAltSignature(alt: Boolean) = store.edit { it[ALT_SIGNATURE] = alt }

    suspend fun setTabOrder(order: List<DocTab>) = store.edit { it[TAB_ORDER] = order.joinToString(",") { t -> t.name } }

    /** Type tabs and pinned folders together; also keeps [setTabOrder]'s order in step. */
    suspend fun setBarOrder(keys: List<String>, types: List<DocTab>) = store.edit {
        it[BAR_ORDER] = keys.joinToString(",")
        it[TAB_ORDER] = types.joinToString(",") { t -> t.name }
    }

    /** Saved order; tabs added in newer versions are appended at the end. */
    private fun parseTabOrder(value: String?): List<DocTab> {
        val saved = value.orEmpty().split(',').mapNotNull { n -> DocTab.entries.firstOrNull { it.name == n } }.distinct()
        return saved + DocTab.entries.filterNot { it in saved }
    }

    private fun Preferences.toSettings(): AppSettings {
        val defaults = AppSettings()
        val field = enumOrNull<SortField>(this[SORT_FIELD])
        return AppSettings(
            themeMode = enumOrNull<ThemeMode>(this[THEME]) ?: defaults.themeMode,
            sort = if (field == null) {
                defaults.sort
            } else {
                SortOption(field, this[SORT_ASCENDING] ?: SortOption.defaultFor(field).ascending)
            },
            sorts = parseSorts(this[SORTS]),
            hapticsEnabled = this[HAPTICS] ?: defaults.hapticsEnabled,
            tabOrder = parseTabOrder(this[TAB_ORDER]),
            barOrder = this[BAR_ORDER]?.split(',')?.filter { it.isNotBlank() }.orEmpty(),
            altSignature = this[ALT_SIGNATURE] ?: false,
            swipeRight = enumOrNull<SwipeAction>(this[SWIPE_RIGHT]) ?: defaults.swipeRight,
            swipeLeft = enumOrNull<SwipeAction>(this[SWIPE_LEFT]) ?: defaults.swipeLeft,
            defaultTab = enumOrNull<DocTab>(this[DEFAULT_TAB]) ?: defaults.defaultTab,
            swipeAreas = SwipeAreas(
                edgeOnly = this[EDGE_SWIPES] ?: defaults.swipeAreas.edgeOnly,
                edgeWidthDp = (this[EDGE_WIDTH] ?: defaults.swipeAreas.edgeWidthDp).coerceIn(12, 56),
                tabSwipes = this[TAB_SWIPES] ?: defaults.swipeAreas.tabSwipes,
                tabDistanceDp = (this[TAB_DISTANCE] ?: defaults.swipeAreas.tabDistanceDp).coerceIn(48, 160),
                diagonal = this[TAB_DIAGONAL] ?: defaults.swipeAreas.diagonal,
            ),
            apkSwipeRight = enumOrNull<SwipeAction>(this[APK_SWIPE_RIGHT]) ?: defaults.apkSwipeRight,
            apkSwipeLeft = enumOrNull<SwipeAction>(this[APK_SWIPE_LEFT]) ?: defaults.apkSwipeLeft,
            shakeAction = enumOrNull<ShakeAction>(this[SHAKE]) ?: defaults.shakeAction,
            colorSource = enumOrNull<com.docshelf.app.domain.ColorSource>(this[COLOR_SOURCE]) ?: defaults.colorSource,
            dragSelect = enumOrNull<com.docshelf.app.domain.DragSelect>(this[DRAG_SELECT]) ?: defaults.dragSelect,
            searchOnStart = this[SEARCH_ON_START] ?: defaults.searchOnStart,
            pdfThumbnails = this[PDF_THUMBNAILS] ?: defaults.pdfThumbnails,
            randomFont = this[RANDOM_FONT] ?: defaults.randomFont,
            showAllTypes = this[SHOW_ALL_TYPES] ?: defaults.showAllTypes,
            floatingSort = this[FLOATING_SORT] ?: defaults.floatingSort,
            universalSort = this[UNIVERSAL_SORT] ?: defaults.universalSort,
            eggFound = this[EGG_FOUND] ?: (this[ALT_SIGNATURE] == true),
            compatibleHaptics = this[COMPAT_HAPTICS] ?: defaults.compatibleHaptics,
            whatsNewPopup = this[WHATS_NEW_POPUP] ?: defaults.whatsNewPopup,
            lastSeenVersion = this[LAST_SEEN_VERSION] ?: defaults.lastSeenVersion,
            allDocsTypes = this[ALL_DOCS_TYPES]?.split(',')?.mapNotNull { enumOrNull<DocType>(it) }?.toSet()
                ?: defaults.allDocsTypes,
        )
    }

    private inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? =
        name?.let { n -> enumValues<T>().firstOrNull { it.name == n } }

    private companion object {
        val THEME = stringPreferencesKey("theme_mode")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORTS = stringPreferencesKey("sorts")
        val SORT_ASCENDING = booleanPreferencesKey("sort_ascending")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val TAB_ORDER = stringPreferencesKey("tab_order")
        /** Per-phone values that a backup must not carry (folder ids, update tracking). */
        val NOT_BACKED_UP = setOf("bar_order", "last_seen_version")
        val BAR_ORDER = stringPreferencesKey("bar_order")
        val ALT_SIGNATURE = booleanPreferencesKey("alt_signature")
        val SWIPE_RIGHT = stringPreferencesKey("swipe_right")
        val SWIPE_LEFT = stringPreferencesKey("swipe_left")
        val DEFAULT_TAB = stringPreferencesKey("default_tab")
        val ALL_DOCS_TYPES = stringPreferencesKey("all_docs_types")
        val EDGE_SWIPES = booleanPreferencesKey("edge_swipes")
        val EDGE_WIDTH = intPreferencesKey("edge_width_dp")
        val TAB_DISTANCE = intPreferencesKey("tab_swipe_distance_dp")
        val TAB_DIAGONAL = booleanPreferencesKey("tab_swipe_diagonal")
        val TAB_SWIPES = booleanPreferencesKey("tab_swipes")
        val APK_SWIPE_RIGHT = stringPreferencesKey("apk_swipe_right")
        val APK_SWIPE_LEFT = stringPreferencesKey("apk_swipe_left")
        val SHAKE = stringPreferencesKey("shake_action")
        val COLOR_SOURCE = stringPreferencesKey("color_source")
        val DRAG_SELECT = stringPreferencesKey("drag_select")
        val SEARCH_ON_START = booleanPreferencesKey("search_on_start")
        val PDF_THUMBNAILS = booleanPreferencesKey("pdf_thumbnails")
        val RANDOM_FONT = booleanPreferencesKey("random_font")
        val SHOW_ALL_TYPES = booleanPreferencesKey("show_all_types")
        val FLOATING_SORT = booleanPreferencesKey("floating_sort")
        val UNIVERSAL_SORT = booleanPreferencesKey("universal_sort")
        val EGG_FOUND = booleanPreferencesKey("egg_found")
        val COMPAT_HAPTICS = booleanPreferencesKey("compatible_haptics")
        val WHATS_NEW_POPUP = booleanPreferencesKey("whats_new_popup")
        val LAST_SEEN_VERSION = androidx.datastore.preferences.core.intPreferencesKey("last_seen_version")
    }
}
