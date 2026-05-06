package com.fullthrottlediag.app.core.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * UI color scheme preference. The app is dark-first (the bay is bright, the
 * van interior is dim, and the HUD reads better against navy), but a light
 * mode is offered for techs working in well-lit office desks or for
 * accessibility reasons.
 */
enum class AppTheme { Dark, Light }

/**
 * Persisted singleton holding the tech's preferred [AppTheme]. Mirrors the
 * pattern of [com.fullthrottlediag.app.core.units.UnitPreferences]: a simple
 * SharedPreferences-backed store with a [StateFlow] so Compose surfaces
 * recompose automatically on change.
 */
@Singleton
class ThemePreferences @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(readInitial())
    val theme: StateFlow<AppTheme> = _theme.asStateFlow()

    val current: AppTheme get() = _theme.value

    fun set(theme: AppTheme) {
        prefs.edit { putString(KEY_THEME, theme.name) }
        _theme.value = theme
    }

    private fun readInitial(): AppTheme = runCatching {
        AppTheme.valueOf(prefs.getString(KEY_THEME, null) ?: DEFAULT.name)
    }.getOrDefault(DEFAULT)

    companion object {
        private const val PREFS_NAME = "ftd_theme_prefs"
        private const val KEY_THEME = "app_theme"

        val DEFAULT = AppTheme.Dark
    }
}
