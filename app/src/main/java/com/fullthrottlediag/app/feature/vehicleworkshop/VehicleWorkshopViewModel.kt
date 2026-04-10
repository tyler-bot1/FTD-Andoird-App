package com.fullthrottlediag.app.feature.vehicleworkshop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.repository.VehicleControlRepository
import com.fullthrottlediag.app.core.vehicle.BcmCommandManager
import com.fullthrottlediag.app.core.vehicle.VehicleRawCommand
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class VehicleWorkshopViewModel @Inject constructor(
    private val vehicleControlRepository: VehicleControlRepository,
    private val bcmCommandManager: BcmCommandManager,
    private val obdBluetoothService: ObdBluetoothService,
) : ViewModel() {

    val bluetoothState = obdBluetoothService.state
    val queueDepth: StateFlow<Int> = bcmCommandManager.queueDepth
    val lastCommandResult = bcmCommandManager.lastResult

    private val _statusLine = MutableStateFlow<String?>(null)
    val statusLine: StateFlow<String?> = _statusLine.asStateFlow()

    /** Safe demo: ELM identification string (no body control). */
    fun sendElmIdentityDemo() {
        viewModelScope.launch {
            _statusLine.value = null
            val cmd = VehicleRawCommand(
                lines = listOf("ATI"),
                timeoutMsPerLine = 3000L,
                validate = { it.isNotEmpty() && it[0].isNotBlank() },
            )
            val r = vehicleControlRepository.enqueueRawCommand(cmd)
            _statusLine.value = r.fold(
                onSuccess = { "OK in ${it.durationMs} ms" },
                onFailure = { it.message ?: "failed" },
            )
        }
    }

    fun clearStatus() {
        _statusLine.value = null
    }
}
