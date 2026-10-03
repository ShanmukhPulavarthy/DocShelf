package com.docshelf.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.docshelf.app.domain.AppSettings
import com.docshelf.app.domain.SortField
import com.docshelf.app.domain.SortOption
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

    suspend fun setThemeMode(mode: ThemeMode) = store.edit { it[THEME] = mode.name }

    suspend fun setSort(sort: SortOption) = store.edit {
        it[SORT_FIELD] = sort.field.name
        it[SORT_ASCENDING] = sort.ascending
    }

    suspend fun setHapticsEnabled(enabled: Boolean) = store.edit { it[HAPTICS] = enabled }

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
            hapticsEnabled = this[HAPTICS] ?: defaults.hapticsEnabled,
        )
    }

    private inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? =
        name?.let { n -> enumValues<T>().firstOrNull { it.name == n } }

    private companion object {
        val THEME = stringPreferencesKey("theme_mode")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_ASCENDING = booleanPreferencesKey("sort_ascending")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
    }
}
