package com.fullthrottlediag.app.feature.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.api.AddEmailRequest
import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.model.AdminEvent
import com.fullthrottlediag.app.core.model.AdminMetrics
import com.fullthrottlediag.app.core.model.AdminShop
import com.fullthrottlediag.app.core.model.AccessLogEntry
import com.fullthrottlediag.app.core.model.AdminUser
import com.fullthrottlediag.app.core.model.AuditLog
import com.fullthrottlediag.app.core.model.CreateUserRequest
import com.fullthrottlediag.app.core.model.DeviceTelemetryRow
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.model.GoogleAllowlistEntry
import com.fullthrottlediag.app.core.model.RegisteredDevice
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AdminViewModel @Inject constructor(
    private val api: FtdApiService,
) : ViewModel() {

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _metrics = MutableStateFlow<AdminMetrics?>(null)
    val metrics: StateFlow<AdminMetrics?> = _metrics.asStateFlow()

    private val _users = MutableStateFlow<List<AdminUser>>(emptyList())
    val users: StateFlow<List<AdminUser>> = _users.asStateFlow()

    private val _allowlist = MutableStateFlow<List<GoogleAllowlistEntry>>(emptyList())
    val allowlist: StateFlow<List<GoogleAllowlistEntry>> = _allowlist.asStateFlow()

    private val _devices = MutableStateFlow<List<RegisteredDevice>>(emptyList())
    val devices: StateFlow<List<RegisteredDevice>> = _devices.asStateFlow()

    private val _shops = MutableStateFlow<List<AdminShop>>(emptyList())
    val shops: StateFlow<List<AdminShop>> = _shops.asStateFlow()

    private val _telemetry = MutableStateFlow<List<DeviceTelemetryRow>>(emptyList())
    val telemetry: StateFlow<List<DeviceTelemetryRow>> = _telemetry.asStateFlow()

    private val _events = MutableStateFlow<List<AdminEvent>>(emptyList())
    val events: StateFlow<List<AdminEvent>> = _events.asStateFlow()

    private val _auditLogs = MutableStateFlow<List<AuditLog>>(emptyList())
    val auditLogs: StateFlow<List<AuditLog>> = _auditLogs.asStateFlow()

    private val _accessLogs = MutableStateFlow<List<AccessLogEntry>>(emptyList())
    val accessLogs: StateFlow<List<AccessLogEntry>> = _accessLogs.asStateFlow()

    private val _adminSessions = MutableStateFlow<List<DiagnosticSession>>(emptyList())
    val adminSessions: StateFlow<List<DiagnosticSession>> = _adminSessions.asStateFlow()

    private val _adminSessionTotal = MutableStateFlow(0)
    val adminSessionTotal: StateFlow<Int> = _adminSessionTotal.asStateFlow()

    private val _sessionOffset = MutableStateFlow(0)
    val sessionOffset: StateFlow<Int> = _sessionOffset.asStateFlow()

    private val _sessionShopFilter = MutableStateFlow<Int?>(null)
    val sessionShopFilter: StateFlow<Int?> = _sessionShopFilter.asStateFlow()

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    private fun <T> call(block: suspend () -> T, onResult: (T) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                onResult(block())
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
            _isLoading.value = false
        }
    }

    fun loadMetrics() = call({ api.adminMetrics() }) { r ->
        if (r.isSuccessful) _metrics.value = r.body()
        else _error.value = "Failed to load metrics: ${r.code()}"
    }

    fun loadUsers() = call({ api.adminUsers() }) { r ->
        if (r.isSuccessful) _users.value = r.body() ?: emptyList()
        else _error.value = "Failed to load users: ${r.code()}"
    }

    fun createUser(username: String, password: String, displayName: String, role: String) {
        call({ api.createUser(CreateUserRequest(username, password, displayName.ifBlank { null }, role)) }) { r ->
            if (r.isSuccessful) loadUsers()
            else _error.value = "Create user failed: ${r.code()}"
        }
    }

    fun deleteUser(id: Int) {
        call({ api.deleteUser(id) }) { r ->
            if (r.isSuccessful) loadUsers()
            else _error.value = "Delete user failed: ${r.code()}"
        }
    }

    fun loadAllowlist() = call({ api.googleAllowlist() }) { r ->
        if (r.isSuccessful) _allowlist.value = r.body() ?: emptyList()
        else _error.value = "Failed to load allowlist: ${r.code()}"
    }

    fun addToAllowlist(email: String) {
        call({ api.addToAllowlist(AddEmailRequest(email)) }) { r ->
            if (r.isSuccessful) loadAllowlist()
            else _error.value = "Add to allowlist failed: ${r.code()}"
        }
    }

    fun removeFromAllowlist(id: Int) {
        call({ api.removeFromAllowlist(id) }) { r ->
            if (r.isSuccessful) loadAllowlist()
            else _error.value = "Remove from allowlist failed: ${r.code()}"
        }
    }

    fun loadDevices() = call({ api.registeredDevices() }) { r ->
        if (r.isSuccessful) _devices.value = r.body() ?: emptyList()
        else _error.value = "Failed to load devices: ${r.code()}"
    }

    fun revokeDevice(id: Int) {
        call({ api.revokeDevice(id) }) { r ->
            if (r.isSuccessful) loadDevices()
            else _error.value = "Revoke device failed: ${r.code()}"
        }
    }

    fun loadShops() = call({ api.adminShops() }) { r ->
        if (r.isSuccessful) _shops.value = r.body() ?: emptyList()
        else _error.value = "Failed to load shops: ${r.code()}"
    }

    fun loadTelemetry() = call({ api.adminDeviceTelemetry(200) }) { r ->
        if (r.isSuccessful) _telemetry.value = r.body() ?: emptyList()
        else _error.value = "Failed to load telemetry: ${r.code()}"
    }

    fun loadAdminSessions() = call({
        api.adminSessions(
            limit = 50,
            offset = _sessionOffset.value,
            shopId = _sessionShopFilter.value,
        )
    }) { r ->
        if (r.isSuccessful) {
            val p = r.body()
            _adminSessions.value = p?.sessions ?: emptyList()
            _adminSessionTotal.value = p?.total ?: 0
        } else {
            _error.value = "Failed to load sessions: ${r.code()}"
        }
    }

    fun setSessionShopFilter(shopId: Int?) {
        _sessionShopFilter.value = shopId
        _sessionOffset.value = 0
        loadAdminSessions()
    }

    fun adminSessionsPrevPage() {
        _sessionOffset.value = (_sessionOffset.value - 50).coerceAtLeast(0)
        loadAdminSessions()
    }

    fun adminSessionsNextPage() {
        val next = _sessionOffset.value + 50
        if (next < _adminSessionTotal.value) {
            _sessionOffset.value = next
            loadAdminSessions()
        }
    }

    fun loadEvents() = call({ api.adminEvents() }) { r ->
        if (r.isSuccessful) _events.value = r.body() ?: emptyList()
        else _error.value = "Failed to load events: ${r.code()}"
    }

    fun loadAuditLogs() = call({ api.auditLogs() }) { r ->
        if (r.isSuccessful) _auditLogs.value = r.body() ?: emptyList()
        else _error.value = "Failed to load audit logs: ${r.code()}"
    }

    fun loadAccessLogs() = call({ api.adminLogs() }) { r ->
        if (r.isSuccessful) _accessLogs.value = r.body() ?: emptyList()
        else _error.value = "Failed to load access logs: ${r.code()}"
    }

    fun checkHealth() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val r = api.health()
                _status.value = if (r.isSuccessful) "API healthy" else "API returned ${r.code()}"
            } catch (e: Exception) {
                _status.value = "Unreachable: ${e.message}"
            }
            _isLoading.value = false
        }
    }
}
