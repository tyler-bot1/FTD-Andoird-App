package com.fullthrottlediag.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.connection.ConnectionPreferences
import com.fullthrottlediag.app.core.language.Language
import com.fullthrottlediag.app.core.language.LanguagePreferences
import com.fullthrottlediag.app.core.model.User
import com.fullthrottlediag.app.core.repository.AuthRepository
import com.fullthrottlediag.app.core.theme.AppTheme
import com.fullthrottlediag.app.core.theme.ThemePreferences
import com.fullthrottlediag.app.core.units.UnitPreferences
import com.fullthrottlediag.app.core.units.UnitSystem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val authRepo: AuthRepository,
    private val unitPrefs: UnitPreferences,
    private val languagePrefs: LanguagePreferences,
    private val themePrefs: ThemePreferences,
    private val connectionPrefs: ConnectionPreferences,
) : ViewModel() {

    val currentUser: StateFlow<User?> = authRepo.currentUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unitSystem: StateFlow<UnitSystem> = unitPrefs.system

    fun setUnitSystem(system: UnitSystem) = unitPrefs.set(system)

    val language: StateFlow<Language> = languagePrefs.language

    /**
     * Persist the chosen UI language. The actual locale switch takes effect
     * after the caller invokes `Activity.recreate()` — `attachBaseContext()`
     * in [com.fullthrottlediag.app.MainActivity] reads the saved value and
     * applies it to the Configuration.
     */
    fun setLanguage(language: Language) = languagePrefs.set(language)

    val theme: StateFlow<AppTheme> = themePrefs.theme

    fun setTheme(theme: AppTheme) = themePrefs.set(theme)

    val preferUsb: StateFlow<Boolean> = connectionPrefs.preferUsb

    fun setPreferUsb(value: Boolean) = connectionPrefs.setPreferUsb(value)

    fun logout(onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            authRepo.logout()
            onLoggedOut()
        }
    }
}
