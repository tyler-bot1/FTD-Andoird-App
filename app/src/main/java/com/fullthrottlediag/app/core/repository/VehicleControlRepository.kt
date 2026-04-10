package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.core.vehicle.VehicleCommandResult
import com.fullthrottlediag.app.core.vehicle.VehicleRawCommand

/**
 * Workshop / extension API for raw ELM transport sequences.
 * OEM-specific routines should be loaded via authorized backend config, not hardcoded here.
 */
interface VehicleControlRepository {
    suspend fun enqueueRawCommand(command: VehicleRawCommand): Result<VehicleCommandResult>
}
