package com.fullthrottlediag.app.core.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fullthrottlediag.app.core.bt.discovery.TransportKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.obdDeviceStore: DataStore<Preferences> by preferencesDataStore(name = "obd_device")

@Singleton
class ObdDevicePreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private object Keys {
        val LAST_ADDRESS = stringPreferencesKey("last_obd_address")
        val LAST_TRANSPORT = stringPreferencesKey("last_obd_transport")
        val LAST_NAME = stringPreferencesKey("last_obd_name")
    }

    val lastDevice: Flow<SavedObdDevice?> = context.obdDeviceStore.data.map { p ->
        val addr = p[Keys.LAST_ADDRESS] ?: return@map null
        val t = p[Keys.LAST_TRANSPORT]?.let { runCatching { TransportKind.valueOf(it) }.getOrNull() }
            ?: TransportKind.AUTO
        val name = p[Keys.LAST_NAME]
        SavedObdDevice(address = addr, transport = t, displayName = name)
    }

    suspend fun saveLastDevice(address: String, transport: TransportKind, displayName: String?) {
        context.obdDeviceStore.edit { p ->
            p[Keys.LAST_ADDRESS] = address
            p[Keys.LAST_TRANSPORT] = transport.name
            if (displayName != null) p[Keys.LAST_NAME] = displayName
        }
    }

    suspend fun clear() {
        context.obdDeviceStore.edit { it.clear() }
    }
}

data class SavedObdDevice(
    val address: String,
    val transport: TransportKind,
    val displayName: String?,
)
