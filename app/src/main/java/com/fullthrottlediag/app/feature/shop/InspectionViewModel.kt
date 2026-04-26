package com.fullthrottlediag.app.feature.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.*
import com.fullthrottlediag.app.core.repository.ShopRepository
import com.fullthrottlediag.app.core.tracking.LeroyStateCache
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface InspectionUiState {
    data object Loading : InspectionUiState
    data class Error(val message: String) : InspectionUiState
    data class Loaded(
        val detail: InspectionDetail,
        val isSending: Boolean = false,
    ) : InspectionUiState
}

@HiltViewModel
class InspectionViewModel @Inject constructor(
    private val shopRepository: ShopRepository,
    private val leroyStateCache: LeroyStateCache,
) : ViewModel() {

    private val _uiState = MutableStateFlow<InspectionUiState>(InspectionUiState.Loading)
    val uiState: StateFlow<InspectionUiState> = _uiState.asStateFlow()

    private var currentInspectionId: Int? = null

    /**
     * Starts a new inspection for the RO and seeds it with findings pulled from
     * Leroy's analysis (if available). Each likely cause is mapped to one of the
     * standard inspection categories (Brakes, Tires & Wheels, etc.) by keyword
     * matching so the technician sees Leroy's suspected issues already routed
     * into the right section when the inspection opens.
     */
    fun startInspection(repairOrderId: Int, vehicleId: Int? = null, customerId: Int? = null) {
        _uiState.value = InspectionUiState.Loading
        viewModelScope.launch {
            shopRepository.createInspection(
                CreateInspectionRequest(
                    repairOrderId = repairOrderId,
                    vehicleId = vehicleId,
                    customerId = customerId,
                )
            ).onSuccess { inspection ->
                currentInspectionId = inspection.id
                seedFromLeroyAnalysis(repairOrderId)
                loadInspection(inspection.id)
            }.onFailure { err ->
                _uiState.value = InspectionUiState.Error(err.message ?: "Failed to create inspection")
            }
        }
    }

    private suspend fun seedFromLeroyAnalysis(repairOrderId: Int) {
        val inspectionId = currentInspectionId ?: return
        val detail = shopRepository.getRepairOrder(repairOrderId).getOrNull() ?: return

        // Try live cache first for structured causes (best data).
        val sessionId = detail.repairOrder.sessionId ?: detail.sessions.firstOrNull()?.id
        val analysis = sessionId?.let { leroyStateCache.restore(it)?.analysis }

        val seenTitles = mutableSetOf<String>()

        if (analysis != null && analysis.likelyCauses.isNotEmpty()) {
            val severity = mapSeverityFromUrgency(analysis.urgency, analysis.safetyRisk)
            for (cause in analysis.likelyCauses.take(8)) {
                val title = cause.label.trim()
                if (title.isBlank()) continue
                if (!seenTitles.add(title.lowercase())) continue

                shopRepository.addInspectionFinding(
                    inspectionId,
                    CreateInspectionFindingRequest(
                        category = mapToInspectionCategory(title),
                        severity = severity,
                        title = title,
                        description = buildDescription(cause),
                    ),
                )
            }
            return
        }

        // Fallback: use persisted Leroy findings already attached to the RO
        // (these survive app restarts). Each carries its own severity/category.
        val leroyFindings = detail.findings.filter { it.source == FindingSource.AI_LEROY }
        for (finding in leroyFindings.take(8)) {
            val title = finding.title.trim()
            if (title.isBlank()) continue
            if (!seenTitles.add(title.lowercase())) continue

            shopRepository.addInspectionFinding(
                inspectionId,
                CreateInspectionFindingRequest(
                    category = finding.category?.takeIf { it.isNotBlank() } ?: mapToInspectionCategory(title),
                    severity = finding.severity,
                    title = title,
                    description = finding.description,
                ),
            )
        }
    }

    private fun buildDescription(cause: DiagnosticCauseItem): String? {
        val parts = mutableListOf<String>()
        if (cause.explanation.isNotBlank()) parts.add(cause.explanation)
        if (cause.confidence > 0) {
            parts.add("(Leroy confidence: ${(cause.confidence * 100).toInt()}%)")
        }
        return parts.joinToString(" ").ifBlank { null }
    }

    /**
     * Maps a Leroy cause label to one of the standard inspection categories by
     * keyword. Matches against the exact display strings used in
     * `INSPECTION_CATEGORIES` in `InspectionScreen.kt` so seeded findings are
     * filed into the correct section automatically.
     */
    private fun mapToInspectionCategory(label: String): String {
        val s = label.lowercase()
        return when {
            containsAny(s, "brake", "rotor", "caliper", "pad", "abs") -> "Brakes"
            containsAny(s, "tire", "wheel", "alignment", "rim", "tpms", "tread") -> "Tires & Wheels"
            containsAny(s, "coolant", "thermostat", "radiator", "water pump", "engine", "spark plug", "ignition coil", "air filter", "intake", "throttle", "egr", "map", "maf", "turbo", "timing", "oil pressure", "cylinder", "piston", "head gasket", "vacuum") -> "Under Hood"
            containsAny(s, "exhaust", "catalytic", "muffler", "suspension", "axle", "driveshaft", "cv joint", "strut", "shock", "control arm", "tie rod", "ball joint", "subframe") -> "Under Car"
            containsAny(s, "battery", "alternator", "starter", "fuse", "relay", "sensor", "ecu", "pcm", "wiring", "harness", "ground") -> "Electrical"
            containsAny(s, "fluid", "transmission", "power steering", "brake fluid", "differential", "oil leak", "oil change", "coolant leak") -> "Fluids"
            containsAny(s, "light", "headlamp", "wiper", "mirror", "door", "paint", "bumper", "hood", "glass", "windshield") -> "Exterior"
            containsAny(s, "interior", "seat", "hvac", "ac compressor", "heater", "dash", "airbag", "seatbelt", "climate") -> "Interior"
            else -> "Under Hood" // safest default — tech can recategorize
        }
    }

    private fun containsAny(text: String, vararg needles: String): Boolean =
        needles.any { text.contains(it) }

    private fun mapSeverityFromUrgency(urgency: String?, safetyRisk: Boolean): String {
        if (safetyRisk) return FindingSeverity.SAFETY
        return when (urgency?.lowercase()) {
            "immediate", "within_48_hours" -> FindingSeverity.URGENT
            "within_month" -> FindingSeverity.MONITOR
            "informational" -> FindingSeverity.OK
            else -> FindingSeverity.MONITOR
        }
    }

    fun loadInspection(id: Int) {
        currentInspectionId = id
        _uiState.value = InspectionUiState.Loading
        viewModelScope.launch {
            shopRepository.getInspection(id)
                .onSuccess { detail ->
                    _uiState.value = InspectionUiState.Loaded(detail)
                }
                .onFailure { err ->
                    _uiState.value = InspectionUiState.Error(err.message ?: "Failed to load inspection")
                }
        }
    }

    fun addFinding(category: String, severity: String, title: String, description: String?) {
        val id = currentInspectionId ?: return
        viewModelScope.launch {
            shopRepository.addInspectionFinding(
                id,
                CreateInspectionFindingRequest(
                    category = category,
                    severity = severity,
                    title = title,
                    description = description,
                )
            ).onSuccess { refresh() }
                .onFailure { err ->
                    _uiState.value = InspectionUiState.Error(err.message ?: "Failed to add finding")
                }
        }
    }

    fun addMedia(findingId: Int?, mediaType: String, dataBase64: String? = null, filename: String? = null, caption: String?) {
        val id = currentInspectionId ?: return
        viewModelScope.launch {
            shopRepository.addInspectionMedia(
                id,
                CreateInspectionMediaRequest(
                    findingId = findingId,
                    mediaType = mediaType,
                    filename = filename,
                    caption = caption,
                    dataBase64 = dataBase64,
                )
            ).onSuccess { refresh() }
                .onFailure { err ->
                    _uiState.value = InspectionUiState.Error(err.message ?: "Failed to add media")
                }
        }
    }

    fun completeInspection() {
        val id = currentInspectionId ?: return
        viewModelScope.launch {
            shopRepository.updateInspection(id, UpdateInspectionRequest(status = "complete"))
                .onSuccess { refresh() }
                .onFailure { err ->
                    _uiState.value = InspectionUiState.Error(err.message ?: "Failed to complete inspection")
                }
        }
    }

    fun sendToCustomer(
        phone: String? = null,
        email: String? = null,
        customerName: String? = null,
        vehicleDescription: String? = null,
    ) {
        val id = currentInspectionId ?: return
        val current = _uiState.value
        if (current is InspectionUiState.Loaded) {
            _uiState.value = current.copy(isSending = true)
        }
        viewModelScope.launch {
            shopRepository.sendInspection(
                id,
                SendInspectionRequest(
                    phone = phone,
                    email = email,
                    customerName = customerName,
                    vehicleDescription = vehicleDescription,
                )
            ).onSuccess { refresh() }
                .onFailure { err ->
                    _uiState.value = InspectionUiState.Error(err.message ?: "Failed to send inspection")
                }
        }
    }

    fun refresh() {
        currentInspectionId?.let { loadInspection(it) }
    }
}
