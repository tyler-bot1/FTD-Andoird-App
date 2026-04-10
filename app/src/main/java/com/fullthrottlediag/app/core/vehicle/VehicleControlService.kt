package com.fullthrottlediag.app.core.vehicle

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Policy façade for future rate limits, feature flags, and audited command classes.
 * Delegates execution to [BcmCommandManager].
 */
@Singleton
class VehicleControlService @Inject constructor(
    private val bcmCommandManager: BcmCommandManager,
) {

    suspend fun submitRawCommand(command: VehicleRawCommand): Result<VehicleCommandResult> =
        bcmCommandManager.enqueue(command)
}
