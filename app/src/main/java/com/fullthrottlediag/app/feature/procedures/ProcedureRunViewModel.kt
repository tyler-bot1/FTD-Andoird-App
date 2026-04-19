package com.fullthrottlediag.app.feature.procedures

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.bt.MockObdConfig
import com.fullthrottlediag.app.core.bt.Stn1170Adapter
import com.fullthrottlediag.app.core.model.ProcedureRunPatchRequest
import com.fullthrottlediag.app.core.model.ProcedureRunStartRequest
import com.fullthrottlediag.app.core.model.ProcedureStepLogEntry
import com.fullthrottlediag.app.core.model.ServiceProcedureFull
import com.fullthrottlediag.app.core.repository.ProcedureRepository
import com.fullthrottlediag.app.core.telemetry.ProcedureTelemetry
import com.fullthrottlediag.app.core.uds.ProcedureProgress
import com.fullthrottlediag.app.core.uds.UdsProcedureEngine
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.Instant
import javax.inject.Inject

/**
 * Drives a single procedure execution.
 *
 * Flow:
 *  1. Load the procedure via [ProcedureRepository.get] so we have a
 *     full [ServiceProcedureFull] (including the UDS step plan and
 *     mockResponses needed by [MockUdsResponder]).
 *  2. POST `/api/procedures/runs` to get a backend run id we can attach
 *     telemetry to.
 *  3. Stream [UdsProcedureEngine.execute] events into the UI.
 *  4. On terminal event, PATCH the run with the final status + per-step log.
 *
 * Real-adapter execution is gated by [BuildConfig.PROCEDURES_REAL_EXECUTION]
 * (defaults to false in Phase 1). When false and not in mock mode we surface
 * an explicit "real execution disabled" state instead of silently no-oping.
 */
@HiltViewModel
class ProcedureRunViewModel @Inject constructor(
    private val repo: ProcedureRepository,
    private val adapter: Stn1170Adapter,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val idOrSlug: String =
        savedState.get<String>("idOrSlug") ?: error("ProcedureRun requires idOrSlug")
    private val sessionId: Int? = savedState.get<String>("sessionId")?.toIntOrNull()

    sealed class State {
        data object Loading : State()
        data class Disabled(val reason: String) : State()
        data class Running(
            val procedure: ServiceProcedureFull,
            val totalSteps: Int,
            val currentIndex: Int,
            val log: List<ProcedureStepLogEntry>,
            val runId: Int?,
        ) : State()
        data class Done(
            val procedure: ServiceProcedureFull,
            val success: Boolean,
            val finalNrc: String?,
            val log: List<ProcedureStepLogEntry>,
        ) : State()
        data class Error(val message: String) : State()
    }

    private val _state = MutableStateFlow<State>(State.Loading)
    val state: StateFlow<State> = _state.asStateFlow()

    private var runJob: Job? = null
    private var runId: Int? = null

    init { start() }

    fun start() {
        runJob?.cancel()
        runJob = viewModelScope.launch {
            _state.value = State.Loading

            // 1. Pull the full procedure
            val detail = when (val r = repo.get(idOrSlug)) {
                is FtdResult.Success -> r.data
                is FtdResult.Error -> {
                    _state.value = State.Error(r.message)
                    return@launch
                }
                FtdResult.Loading -> return@launch
            }
            val procedure = detail.procedure

            // 2. Real-execution gate. Mock mode always runs; real mode is
            // hidden behind a build-time flag for Phase 1.
            val realExecAllowed = try {
                // Reflective lookup so this compiles even before the build
                // flag is added to the gradle file. Default = false.
                val field = BuildConfig::class.java.getDeclaredField("PROCEDURES_REAL_EXECUTION")
                field.getBoolean(null)
            } catch (_: Throwable) {
                false
            }
            if (!MockObdConfig.enabled && !realExecAllowed) {
                _state.value = State.Disabled(
                    "Real-adapter execution is disabled in this build. " +
                        "Enable mock mode or rebuild with PROCEDURES_REAL_EXECUTION=true.",
                )
                return@launch
            }

            // 3. Open a backend run so we can stream telemetry.
            val startResp = repo.startRun(
                ProcedureRunStartRequest(
                    procedureId = procedure.id,
                    sessionId = sessionId,
                    status = "running",
                    appVersion = BuildConfig.BUILD_NUMBER,
                    adapterModel = if (MockObdConfig.enabled) "mock" else "stn1170",
                ),
            )
            runId = (startResp as? FtdResult.Success)?.data?.runId
            if (startResp is FtdResult.Error) {
                Timber.tag(TAG).w("Failed to open backend run: ${startResp.message}")
            }

            val mock = MockObdConfig.enabled
            val adapterModel = if (mock) "mock" else "stn1170"
            val appVersion = BuildConfig.BUILD_NUMBER
            val runStartedAtMs = System.currentTimeMillis()

            ProcedureTelemetry.logStart(
                slug = procedure.slug,
                procedureId = procedure.id,
                runId = runId,
                sessionId = sessionId,
                totalSteps = procedure.udsSequence.size,
                adapterModel = adapterModel,
                appVersion = appVersion,
                mock = mock,
            )

            _state.value = State.Running(
                procedure = procedure,
                totalSteps = procedure.udsSequence.size,
                currentIndex = -1,
                log = emptyList(),
                runId = runId,
            )

            // 4. Drive the engine.
            val engine = UdsProcedureEngine(adapter)
            try {
                engine.execute(procedure, detail.seedKeyRecipe).collect { ev ->
                    val current = _state.value as? State.Running ?: return@collect
                    when (ev) {
                        is ProcedureProgress.Started -> Unit
                        is ProcedureProgress.StepStarted -> {
                            _state.value = current.copy(currentIndex = ev.index)
                        }
                        is ProcedureProgress.StepFinished -> {
                            _state.value = current.copy(
                                currentIndex = ev.index,
                                log = current.log + ev.entry,
                            )
                            ProcedureTelemetry.logStep(
                                slug = procedure.slug,
                                procedureId = procedure.id,
                                runId = runId,
                                sessionId = sessionId,
                                adapterModel = adapterModel,
                                appVersion = appVersion,
                                mock = mock,
                                step = ev.step,
                                entry = ev.entry,
                            )
                        }
                        is ProcedureProgress.Finished -> {
                            _state.value = State.Done(
                                procedure = procedure,
                                success = ev.success,
                                finalNrc = ev.finalNrc,
                                log = ev.log,
                            )
                            ProcedureTelemetry.logFinish(
                                slug = procedure.slug,
                                procedureId = procedure.id,
                                runId = runId,
                                sessionId = sessionId,
                                adapterModel = adapterModel,
                                appVersion = appVersion,
                                mock = mock,
                                status = if (ev.success) "success" else "failed",
                                finalNrc = ev.finalNrc,
                                totalDurationMs = System.currentTimeMillis() - runStartedAtMs,
                                stepCount = ev.log.size,
                            )
                            // Best-effort PATCH — fire and forget; UI doesn't block.
                            runId?.let { id ->
                                viewModelScope.launch { patchTerminal(id, ev) }
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                Timber.tag(TAG).e(t, "Procedure engine threw")
                _state.value = State.Error(t.message ?: "Engine crashed unexpectedly")
                ProcedureTelemetry.logFinish(
                    slug = procedure.slug,
                    procedureId = procedure.id,
                    runId = runId,
                    sessionId = sessionId,
                    adapterModel = adapterModel,
                    appVersion = appVersion,
                    mock = mock,
                    status = "failed",
                    finalNrc = "ENGINE_CRASH",
                    totalDurationMs = System.currentTimeMillis() - runStartedAtMs,
                    stepCount = (_state.value as? State.Running)?.log?.size ?: 0,
                )
            }
        }
    }

    fun cancel() {
        runJob?.cancel()
        val current = _state.value
        if (current is State.Running) {
            _state.value = State.Done(
                procedure = current.procedure,
                success = false,
                finalNrc = "CANCELLED",
                log = current.log,
            )
            ProcedureTelemetry.logFinish(
                slug = current.procedure.slug,
                procedureId = current.procedure.id,
                runId = runId,
                sessionId = sessionId,
                adapterModel = if (MockObdConfig.enabled) "mock" else "stn1170",
                appVersion = BuildConfig.BUILD_NUMBER,
                mock = MockObdConfig.enabled,
                status = "cancelled",
                finalNrc = "CANCELLED",
                totalDurationMs = 0L,
                stepCount = current.log.size,
            )
            runId?.let { id ->
                viewModelScope.launch {
                    repo.patchRun(
                        runId = id,
                        req = ProcedureRunPatchRequest(
                            steps = current.log,
                            status = "cancelled",
                            finalNrc = "CANCELLED",
                            endedAt = Instant.now().toString(),
                        ),
                    )
                }
            }
        }
    }

    private suspend fun patchTerminal(id: Int, ev: ProcedureProgress.Finished) {
        repo.patchRun(
            runId = id,
            req = ProcedureRunPatchRequest(
                steps = ev.log,
                status = if (ev.success) "success" else "failed",
                finalNrc = ev.finalNrc,
                endedAt = Instant.now().toString(),
            ),
        )
    }

    override fun onCleared() {
        super.onCleared()
        runJob?.cancel()
    }

    companion object { private const val TAG = "Procedure.RunVM" }
}
