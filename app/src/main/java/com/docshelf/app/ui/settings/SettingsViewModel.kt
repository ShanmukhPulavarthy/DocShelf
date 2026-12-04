package com.docshelf.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.docshelf.app.DocShelfApp
import com.docshelf.app.data.SettingsRepository
import com.docshelf.app.domain.AppSettings
import com.docshelf.app.domain.DocTab
import com.docshelf.app.domain.DocType
import com.docshelf.app.domain.ShakeAction
import com.docshelf.app.domain.SwipeAction
import com.docshelf.app.domain.SwipeAreas
import com.docshelf.app.domain.ThemeMode
import com.docshelf.app.haptics.HapticsManager
import com.docshelf.app.haptics.HapticsSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.docshelf.app.data.AppIcon
import com.docshelf.app.data.AppIconManager
import kotlinx.coroutines.launch

class SettingsViewModel(
    val settings: StateFlow<AppSettings>,
    private val repository: SettingsRepository,
    private val haptics: HapticsManager,
    private val icons: AppIconManager,
) : ViewModel() {

    private val _appIcon = MutableStateFlow(icons.current)
    val appIcon: StateFlow<AppIcon> = _appIcon.asStateFlow()

    fun setAppIcon(icon: AppIcon) {
        haptics.themeSelect()
        if (icon == _appIcon.value) return
        _appIcon.value = icon
        icons.set(icon)
    }

    val hapticsSupported: Boolean get() = haptics.isSupported
    val hapticsSource: HapticsSource get() = haptics.source

    fun selectTheme(mode: ThemeMode) {
        haptics.themeSelect()
        if (mode == settings.value.themeMode) return
        viewModelScope.launch {
            // Let the click finish before the theme switch reconfigures the window
            // (on some phones the configuration change cut the vibration short).
            delay(THEME_SWITCH_DELAY_MS)
            repository.setThemeMode(mode)
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        if (enabled) {
            // Give an immediate sample of the feel when switching haptics on.
            haptics.enabled = true
            haptics.confirm()
        } else {
            // A last light tick so turning it off is felt too.
            haptics.menuAction()
        }
        viewModelScope.launch { repository.setHapticsEnabled(enabled) }
    }

    fun onBack() = haptics.menuAction()

    fun setApkSwipe(right: SwipeAction, left: SwipeAction) {
        haptics.themeSelect()
        viewModelScope.launch { repository.setApkSwipeActions(right, left) }
    }

    fun setSwipeAreas(areas: SwipeAreas) {
        viewModelScope.launch { repository.setSwipeAreas(areas) }
    }

    fun onSliderStep() = haptics.lightTap()

    fun onToggle() = haptics.menuAction()

    fun setSearchOnStart(on: Boolean) {
        haptics.menuAction()
        viewModelScope.launch { repository.setSearchOnStart(on) }
    }

    fun setCompatibleHaptics(on: Boolean) {
        viewModelScope.launch {
            haptics.compatible = on // before saving, so Settings re-reads the new source
            repository.setCompatibleHaptics(on)
            haptics.menuAction() // felt right away with the new mode
        }
    }

    fun setWhatsNewPopup(on: Boolean) {
        haptics.menuAction()
        viewModelScope.launch { repository.setWhatsNewPopup(on) }
    }

    fun setUniversalSort(on: Boolean) {
        haptics.menuAction()
        viewModelScope.launch { repository.setUniversalSort(on) }
    }

    fun setFloatingSort(on: Boolean) {
        haptics.menuAction()
        viewModelScope.launch { repository.setFloatingSort(on) }
    }

    fun setShowAllTypes(on: Boolean) {
        haptics.menuAction()
        viewModelScope.launch { repository.setShowAllTypes(on) }
    }

    fun setRandomFont(on: Boolean) {
        haptics.menuAction()
        viewModelScope.launch { repository.setRandomFont(on) }
    }

    fun setPdfThumbnails(on: Boolean) {
        haptics.menuAction()
        viewModelScope.launch { repository.setPdfThumbnails(on) }
    }

    fun setDragSelect(mode: com.docshelf.app.domain.DragSelect) {
        haptics.menuAction()
        viewModelScope.launch { repository.setDragSelect(mode) }
    }

    fun setColorSource(source: com.docshelf.app.domain.ColorSource) {
        haptics.menuAction()
        viewModelScope.launch { repository.setColorSource(source) }
    }

    fun setShakeAction(action: ShakeAction) {
        haptics.themeSelect()
        viewModelScope.launch { repository.setShakeAction(action) }
    }

    fun setDefaultTab(tab: DocTab) {
        haptics.themeSelect()
        viewModelScope.launch { repository.setDefaultTab(tab) }
    }

    fun setAllDocsTypes(types: Set<DocType>) {
        haptics.confirm()
        viewModelScope.launch { repository.setAllDocsTypes(types) }
    }

    fun onMenuOpen() = haptics.menuAction()

    fun setSwipe(right: SwipeAction, left: SwipeAction) {
        haptics.themeSelect()
        viewModelScope.launch { repository.setSwipeActions(right, left) }
    }

    /** One tap on the name in About. */
    fun onSignatureTap() = haptics.lightTap()

    /** The 8th tap: swap the name font, play the "ta-da" haptic. */
    fun onSignatureUnlocked() {
        haptics.celebrate()
        viewModelScope.launch {
            repository.setAltSignature(!settings.value.altSignature)
            repository.setEggFound()
        }
    }

    companion object {
        private const val THEME_SWITCH_DELAY_MS = 80L

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DocShelfApp
                SettingsViewModel(app.settings, app.settingsRepository, app.haptics, AppIconManager(app))
            }
        }
    }
}
