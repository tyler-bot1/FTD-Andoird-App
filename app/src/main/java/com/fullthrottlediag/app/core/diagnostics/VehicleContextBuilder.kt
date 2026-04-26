package com.fullthrottlediag.app.core.diagnostics

import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.model.PastRepair
import com.fullthrottlediag.app.core.model.VehicleContext
import com.fullthrottlediag.app.core.repository.DiagnosticRepository

object VehicleContextBuilder {

    fun fromSession(session: DiagnosticSession): VehicleContext =
        VehicleContext(
            make = session.vehicleMake,
            model = session.vehicleModel,
            year = session.vehicleYear,
            vin = session.vehicleVin,
        )

    fun pastRepairs(
        repo: DiagnosticRepository,
        vin: String?,
        excludeSessionId: Int,
    ): List<PastRepair> {
        if (vin.isNullOrBlank()) return emptyList()
        return runCatching {
            repo.getPastRepairsByVin(vin, excludeSessionId).map { s ->
                PastRepair(
                    sessionTitle = s.title,
                    repairActions = s.repairActions,
                    resolved = s.repairResolved ?: false,
                    notes = s.repairNotes,
                )
            }
        }.getOrDefault(emptyList())
    }
}
