package com.fullthrottlediag.app.core.language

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
 * UI language for the app. Values map to BCP-47 tags consumed by
 * [java.util.Locale.forLanguageTag] and to the resource qualifier folders
 * (`values/`, `values-es/`).
 *
 * Spanish is the launch market's primary second language — many US shop techs
 * are native Spanish speakers, and a large share of customers in border-state
 * shops (TX, CA, AZ, NM, FL) prefer Spanish. We start with EN/ES and add more
 * languages on demand.
 */
enum class Language(val tag: String) {
    English("en"),
    Spanish("es"),
}

/**
 * Persisted singleton holding the tech's preferred [Language]. Mirrors
 * [com.fullthrottlediag.app.core.units.UnitPreferences]: a SharedPreferences-
 * backed [StateFlow] so Compose surfaces recompose automatically on change.
 *
 * The actual locale switch is applied in
 * [com.fullthrottlediag.app.MainActivity.attachBaseContext], which reads the
 * value via [readSavedTag] before Hilt is wired, and in the Settings screen
 * which calls `Activity.recreate()` after [set] to take effect immediately.
 */
@Singleton
class LanguagePreferences @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _language = MutableStateFlow(readInitial())
    val language: StateFlow<Language> = _language.asStateFlow()

    val current: Language get() = _language.value

    fun set(language: Language) {
        prefs.edit { putString(KEY_LANGUAGE, language.name) }
        _language.value = language
    }

    private fun readInitial(): Language = runCatching {
        Language.valueOf(prefs.getString(KEY_LANGUAGE, null) ?: DEFAULT.name)
    }.getOrDefault(DEFAULT)

    companion object {
        private const val PREFS_NAME = "ftd_language_prefs"
        private const val KEY_LANGUAGE = "app_language"

        // English by default — Spanish is opt-in via Settings.
        val DEFAULT = Language.English

        /**
         * Reads the saved language tag using a raw [SharedPreferences] handle
         * so it can be called from `Activity.attachBaseContext()`, which runs
         * before Hilt has injected anything.
         */
        fun readSavedTag(context: Context): String = try {
            val name = context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LANGUAGE, null) ?: DEFAULT.name
            Language.valueOf(name).tag
        } catch (_: Throwable) {
            DEFAULT.tag
        }
    }
}
