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

sealed interface EstimateEditorUiState {
    data object Loading : EstimateEditorUiState
    data class Error(val message: String) : EstimateEditorUiState
    data class Loaded(val estimate: Estimate, val isSending: Boolean = false) : EstimateEditorUiState
}

@HiltViewModel
class EstimateEditorViewModel @Inject constructor(
    private val shopRepository: ShopRepository,
    private val leroyStateCache: LeroyStateCache,
) : ViewModel() {

    private val _uiState = MutableStateFlow<EstimateEditorUiState>(EstimateEditorUiState.Loading)
    val uiState: StateFlow<EstimateEditorUiState> = _uiState.asStateFlow()

    private var currentEstimateId: Int? = null
    private val laborLines = mutableListOf<LaborLine>()
    private val partLines = mutableListOf<PartLine>()
    private var taxRate: Double = 0.0
    private var shopSupplyFeeCents: Int = 0
    private var discountCents: Int = 0
    private var notes: String? = null
    private var customerPhone: String? = null
    private var customerEmail: String? = null
    private var customerName: String? = null

    fun loadEstimate(estimateId: Int) {
        _uiState.value = EstimateEditorUiState.Loading
        viewModelScope.launch {
            shopRepository.getEstimate(estimateId)
                .onSuccess { estimate ->
                    syncFromEstimate(estimate)
                    _uiState.value = EstimateEditorUiState.Loaded(estimate)
                }
                .onFailure { err ->
                    _uiState.value = EstimateEditorUiState.Error(err.message ?: "Failed to load estimate")
                }
        }
    }

    /**
     * Creates a new estimate, pre-filling labor / parts / notes / customer info
     * from Leroy's diagnosis when possible. Pulls two sources:
     *  - `RepairOrderDetail.aiConclusion` (server-stored) for summary + customer text
     *  - `LeroyStateCache` (in-memory workspace) for structured `likelyCauses` and
     *    `recommendedNextChecks`
     * Falls back to an empty draft if Leroy data isn't available.
     */
    fun createEstimate(repairOrderId: Int) {
        _uiState.value = EstimateEditorUiState.Loading
        viewModelScope.launch {
            val detail = shopRepository.getRepairOrder(repairOrderId).getOrNull()
            val prefill = buildLeroyPrefill(detail)

            shopRepository.createEstimate(repairOrderId, prefill)
                .onSuccess { estimate ->
                    syncFromEstimate(estimate)
                    _uiState.value = EstimateEditorUiState.Loaded(estimate)
                }
                .onFailure { err ->
                    _uiState.value = EstimateEditorUiState.Error(err.message ?: "Failed to create estimate")
                }
        }
    }

    /**
     * Build a minimal CreateEstimateRequest. We deliberately do NOT construct
     * labor or part lines client-side anymore: the server's Python Leroy
     * `generate_repair_quote` produces a real, priced `RepairQuote` (with
     * vendor search URLs per part) and ftd-shop-service's POST estimates
     * route auto-prefills from it whenever the request body has empty
     * laborLines / partLines arrays.
     *
     * The previous client-side fallback used `analysis.likelyCauses` as part
     * lines at $0 each — that was the bug producing rows like
     * "Recent overheat — $0.00" in the Estimate UI.  Letting the server own
     * the quote means the tech sees real parts + real prices the first time.
     *
     * We still pass through customer info + a notes summary so those fields
     * are populated even when a quote isn't available.
     */
    private fun buildLeroyPrefill(detail: RepairOrderDetail?): CreateEstimateRequest {
        if (detail == null) return CreateEstimateRequest()

        val ai = detail.aiConclusion
        val sessionId = detail.repairOrder.sessionId ?: detail.sessions.firstOrNull()?.id
        val analysis = sessionId?.let { leroyStateCache.restore(it)?.analysis }

        val notes = buildString {
            if (ai != null && ai.summary.isNotBlank()) {
                appendLine("Leroy diagnosis: ${ai.summary}")
            } else if (analysis != null && analysis.currentAssessment.summary.isNotBlank()) {
                appendLine("Leroy assessment: ${analysis.currentAssessment.summary}")
            }
            val customerText = ai?.customerSummary ?: analysis?.customerSummary
            if (!customerText.isNullOrBlank()) {
                appendLine()
                appendLine("Customer-facing: $customerText")
            }
            val consequence = ai?.consequenceIfIgnored ?: analysis?.consequenceIfIgnored
            if (!consequence.isNullOrBlank()) {
                appendLine()
                appendLine("If ignored: $consequence")
            }
            if (ai?.safetyRisk == true && !ai.safetyNotes.isNullOrBlank()) {
                appendLine()
                appendLine("SAFETY: ${ai.safetyNotes}")
            }
        }.trim().ifBlank { null }

        val customer = detail.customer
        return CreateEstimateRequest(
            laborLines = emptyList(),
            partLines = emptyList(),
            taxRate = 0.0,
            shopSupplyFeeCents = 0,
            discountCents = 0,
            notes = notes,
            customerPhone = customer?.phone,
            customerEmail = customer?.email,
            customerName = customer?.displayName,
        )
    }

    fun addLaborLine(description: String, hours: Double, rateCents: Int, procedureCode: String? = null) {
        laborLines.add(LaborLine(description = description, hours = hours, rateCents = rateCents, procedureCode = procedureCode))
        patchAndRefresh()
    }

    fun addPartLine(description: String, partNumber: String? = null, quantity: Int, unitPriceCents: Int, partType: String? = null) {
        partLines.add(PartLine(description = description, partNumber = partNumber, quantity = quantity, unitPriceCents = unitPriceCents, partType = partType))
        patchAndRefresh()
    }

    fun removeLaborLine(index: Int) {
        if (index in laborLines.indices) {
            laborLines.removeAt(index)
            patchAndRefresh()
        }
    }

    fun removePartLine(index: Int) {
        if (index in partLines.indices) {
            partLines.removeAt(index)
            patchAndRefresh()
        }
    }

    fun updateTaxRate(rate: Double) {
        taxRate = rate
        emitLocalEstimate()
    }

    fun updateShopSupplyFee(cents: Int) {
        shopSupplyFeeCents = cents
        emitLocalEstimate()
    }

    fun updateDiscount(cents: Int) {
        discountCents = cents
        emitLocalEstimate()
    }

    fun updateNotes(value: String) {
        notes = value.ifBlank { null }
        emitLocalEstimate()
    }

    fun updateCustomerInfo(phone: String? = null, email: String? = null, name: String? = null) {
        phone?.let { customerPhone = it.ifBlank { null } }
        email?.let { customerEmail = it.ifBlank { null } }
        name?.let { customerName = it.ifBlank { null } }
        emitLocalEstimate()
    }

    fun saveEstimate() {
        val id = currentEstimateId ?: return
        viewModelScope.launch {
            shopRepository.updateEstimate(id, buildUpdateRequest())
                .onSuccess { estimate ->
                    syncFromEstimate(estimate)
                    _uiState.value = EstimateEditorUiState.Loaded(estimate)
                }
                .onFailure { err ->
                    _uiState.value = EstimateEditorUiState.Error(err.message ?: "Failed to save estimate")
                }
        }
    }

    fun sendEstimate() {
        val id = currentEstimateId ?: return
        val current = (_uiState.value as? EstimateEditorUiState.Loaded) ?: return
        _uiState.value = current.copy(isSending = true)
        viewModelScope.launch {
            shopRepository.updateEstimate(id, buildUpdateRequest())
                .onSuccess {
                    shopRepository.sendEstimate(id)
                        .onSuccess { refresh() }
                        .onFailure { err ->
                            _uiState.value = EstimateEditorUiState.Error(err.message ?: "Failed to send estimate")
                        }
                }
                .onFailure { err ->
                    _uiState.value = EstimateEditorUiState.Error(err.message ?: "Failed to save before sending")
                }
        }
    }

    fun refresh() {
        currentEstimateId?.let { loadEstimate(it) }
    }

    private fun syncFromEstimate(estimate: Estimate) {
        currentEstimateId = estimate.id
        laborLines.clear()
        laborLines.addAll(estimate.laborLines)
        partLines.clear()
        partLines.addAll(estimate.partLines)
        taxRate = estimate.taxRate
        shopSupplyFeeCents = estimate.shopSupplyFeeCents
        discountCents = estimate.discountCents
        notes = estimate.notes
        customerPhone = estimate.customerPhone
        customerEmail = estimate.customerEmail
        customerName = estimate.customerName
    }

    private fun buildUpdateRequest() = UpdateEstimateRequest(
        laborLines = laborLines.toList(),
        partLines = partLines.toList(),
        taxRate = taxRate,
        shopSupplyFeeCents = shopSupplyFeeCents,
        discountCents = discountCents,
        notes = notes,
        customerPhone = customerPhone,
        customerEmail = customerEmail,
        customerName = customerName,
    )

    private fun patchAndRefresh() {
        val id = currentEstimateId ?: return
        viewModelScope.launch {
            shopRepository.updateEstimate(id, buildUpdateRequest())
                .onSuccess { estimate ->
                    syncFromEstimate(estimate)
                    _uiState.value = EstimateEditorUiState.Loaded(estimate)
                }
                .onFailure { err ->
                    _uiState.value = EstimateEditorUiState.Error(err.message ?: "Failed to update estimate")
                }
        }
    }

    private fun emitLocalEstimate() {
        val current = (_uiState.value as? EstimateEditorUiState.Loaded) ?: return
        val laborTotal = laborLines.sumOf { (it.hours * it.rateCents).toInt() }
        val partsTotal = partLines.sumOf { it.quantity * it.unitPriceCents }
        val subtotal = laborTotal + partsTotal + shopSupplyFeeCents - discountCents
        val tax = (partsTotal * taxRate).toInt()
        val total = subtotal + tax
        _uiState.value = current.copy(
            estimate = current.estimate.copy(
                laborLines = laborLines.toList(),
                partLines = partLines.toList(),
                taxRate = taxRate,
                shopSupplyFeeCents = shopSupplyFeeCents,
                discountCents = discountCents,
                notes = notes,
                customerPhone = customerPhone,
                customerEmail = customerEmail,
                customerName = customerName,
                subtotalCents = subtotal,
                taxCents = tax,
                totalCents = total,
            ),
        )
    }
}
