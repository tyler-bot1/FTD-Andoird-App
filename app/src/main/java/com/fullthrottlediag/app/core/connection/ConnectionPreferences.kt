package com.fullthrottlediag.app.core.connection

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConnectionPreferences @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _preferUsb = MutableStateFlow(prefs.getBoolean(KEY_PREFER_USB, true))
    val preferUsb: StateFlow<Boolean> = _preferUsb.asStateFlow()

    fun setPreferUsb(value: Boolean) {
        prefs.edit { putBoolean(KEY_PREFER_USB, value) }
        _preferUsb.value = value
    }

    companion object {
        private const val PREFS_NAME = "ftd_connection_prefs"
        private const val KEY_PREFER_USB = "prefer_usb"
    }
}
