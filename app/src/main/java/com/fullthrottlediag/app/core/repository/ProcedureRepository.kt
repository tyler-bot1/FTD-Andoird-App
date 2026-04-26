package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.api.GenericOkResponse
import com.fullthrottlediag.app.core.model.ProcedureCrowdsourceRequest
import com.fullthrottlediag.app.core.model.ProcedureDetail
import com.fullthrottlediag.app.core.model.ProcedureRunPatchRequest
import com.fullthrottlediag.app.core.model.ProcedureRunStartRequest
import com.fullthrottlediag.app.core.model.ProcedureRunStartResponse
import com.fullthrottlediag.app.core.model.ProceduresFeatureFlag
import com.fullthrottlediag.app.core.model.ProceduresList
import com.fullthrottlediag.app.core.util.FtdResult
import com.fullthrottlediag.app.core.util.safeCall
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for the OBDLink MX+ Service Procedures API.
 * Owns all `/api/procedures` calls — Phase 1 procedures library, runs,
 * and crowdsource submission. Returns [FtdResult] like every other repo.
 *
 * No local Room cache yet — the procedure list is small (~25 in Phase 1)
 * and is always fetched fresh on the procedures list screen. If the catalog
 * grows past ~200 entries, add a Room mirror behind the same API.
 */
@Singleton
class ProcedureRepository @Inject constructor(
    private val api: FtdApiService,
) {
    suspend fun list(
        vin: String? = null,
        system: String? = null,
        make: String? = null,
        model: String? = null,
        year: Int? = null,
    ): FtdResult<ProceduresList> = safeCall("listProcedures") {
        api.listProcedures(vin = vin, system = system, make = make, model = model, year = year)
    }

    suspend fun get(idOrSlug: String): FtdResult<ProcedureDetail> =
        safeCall("getProcedure") { api.getProcedure(idOrSlug) }

    suspend fun startRun(req: ProcedureRunStartRequest): FtdResult<ProcedureRunStartResponse> =
        safeCall("startProcedureRun") { api.startProcedureRun(req) }

    suspend fun patchRun(runId: Int, req: ProcedureRunPatchRequest): FtdResult<GenericOkResponse> =
        safeCall("patchProcedureRun") { api.patchProcedureRun(runId, req) }

    suspend fun crowdsource(req: ProcedureCrowdsourceRequest): FtdResult<GenericOkResponse> =
        safeCall("submitProcedureCrowdsource") { api.submitProcedureCrowdsource(req) }

    /**
     * Read the master Service-Procedures kill-switch from the backend. The
     * call is unauthenticated; on any failure we default to `enabled = false`
     * so the feature stays hidden — never crash the menu over a transient
     * lookup error.
     */
    suspend fun getFeatureFlag(): ProceduresFeatureFlag =
        when (val r = safeCall("getProceduresFeatureFlag") { api.getProceduresFeatureFlag() }) {
            is FtdResult.Success -> r.data
            else -> ProceduresFeatureFlag(enabled = false)
        }
}
