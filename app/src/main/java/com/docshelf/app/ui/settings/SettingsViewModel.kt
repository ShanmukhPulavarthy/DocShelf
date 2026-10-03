package com.docshelf.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.docshelf.app.DocShelfApp
import com.docshelf.app.data.SettingsRepository
import com.docshelf.app.domain.AppSettings
import com.docshelf.app.domain.ThemeMode
import com.docshelf.app.haptics.HapticsManager
import com.docshelf.app.haptics.HapticsSource
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(
    val settings: StateFlow<AppSettings>,
    private val repository: SettingsRepository,
    private val haptics: HapticsManager,
) : ViewModel() {

    val hapticsSupported: Boolean = haptics.isSupported
    val hapticsSource: HapticsSource = haptics.source

    fun selectTheme(mode: ThemeMode) {
        if (mode == settings.value.themeMode) return
        haptics.themeSelect()
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        if (enabled) {
            // Give an immediate sample of the feel when switching haptics on.
            haptics.enabled = true
            haptics.themeSelect()
        }
        viewModelScope.launch { repository.setHapticsEnabled(enabled) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DocShelfApp
                SettingsViewModel(app.settings, app.settingsRepository, app.haptics)
            }
        }
    }
}
