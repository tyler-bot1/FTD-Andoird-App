package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.core.vehicle.VehicleCommandResult
import com.fullthrottlediag.app.core.vehicle.VehicleControlService
import com.fullthrottlediag.app.core.vehicle.VehicleRawCommand
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VehicleControlRepositoryImpl @Inject constructor(
    private val vehicleControlService: VehicleControlService,
) : VehicleControlRepository {

    override suspend fun enqueueRawCommand(command: VehicleRawCommand): Result<VehicleCommandResult> =
        vehicleControlService.submitRawCommand(command)
}
