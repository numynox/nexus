package io.github.numynox.nexus.noctua.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.numynox.nexus.core.data.AuthState
import io.github.numynox.nexus.core.data.AvailableUpdate
import io.github.numynox.nexus.core.update.AppUpdates
import io.github.numynox.nexus.core.ui.theme.ThemeMode
import io.github.numynox.nexus.noctua.AppContainer
import io.github.numynox.nexus.noctua.data.Density
import io.github.numynox.nexus.noctua.data.NoctuaSettings
import io.github.numynox.nexus.noctua.data.SortOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** State every screen shares: the session, the device's preferences, the update check. */
class AppViewModel(val container: AppContainer) : ViewModel() {

    val auth: StateFlow<AuthState> = container.core.auth.state

    /**
     * The stored preferences, or null until they have been read. The feed
     * waits for them: loading the default section and then the stored one
     * fetches twice, and the second load can land after the reader has
     * scrolled, hiding everything they saw in the meantime.
     */
    val storedSettings: StateFlow<NoctuaSettings?> = container.preferences.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** [storedSettings], with the defaults until they are read — for everything that can draw before. */
    val settings: StateFlow<NoctuaSettings> = storedSettings.map { it ?: NoctuaSettings() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, NoctuaSettings())

    val updates: AppUpdates get() = container.updates
    val update: StateFlow<AvailableUpdate?> = container.updates.available

    /** Bumped when sections change in settings, so the feed reloads. */
    private val _sectionsVersion = MutableStateFlow(0)
    val sectionsVersion: StateFlow<Int> = _sectionsVersion.asStateFlow()

    init {
        container.updates.start()
    }

    fun sectionsChanged() = _sectionsVersion.update { it + 1 }

    fun setThemeMode(value: ThemeMode) = viewModelScope.launch { container.preferences.setThemeMode(value) }
    fun setDynamicColor(value: Boolean) = viewModelScope.launch { container.preferences.setDynamicColor(value) }
    fun setHideSeen(value: Boolean) = viewModelScope.launch { container.preferences.setHideSeen(value) }
    fun setAutoMarkSeen(value: Boolean) = viewModelScope.launch { container.preferences.setAutoMarkSeen(value) }
    fun setRecentDays(value: Int) = viewModelScope.launch { container.preferences.setRecentDays(value) }
    fun setDensity(value: Density) = viewModelScope.launch { container.preferences.setDensity(value) }
    fun setSortOrder(value: SortOrder) = viewModelScope.launch { container.preferences.setSortOrder(value) }
    fun setOpenInApp(value: Boolean) = viewModelScope.launch { container.preferences.setOpenInApp(value) }
    fun selectSection(id: Long?) = viewModelScope.launch { container.preferences.setSelectedSection(id) }

    fun signOut() {
        viewModelScope.launch {
            runCatching { container.core.auth.signOut() }
            container.preferences.clearCachedSections()
        }
    }
}
