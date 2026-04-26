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

sealed interface InvoiceUiState {
    data object Loading : InvoiceUiState
    data class Error(val message: String) : InvoiceUiState
    data class Loaded(val invoice: Invoice, val isProcessing: Boolean = false) : InvoiceUiState
}

@HiltViewModel
class InvoiceViewModel @Inject constructor(
    private val shopRepository: ShopRepository,
    private val leroyStateCache: LeroyStateCache,
) : ViewModel() {

    private val _uiState = MutableStateFlow<InvoiceUiState>(InvoiceUiState.Loading)
    val uiState: StateFlow<InvoiceUiState> = _uiState.asStateFlow()

    private var currentInvoiceId: Int? = null
    private var currentRepairOrderId: Int? = null

    /**
     * Creates a draft invoice for the RO, pre-filling labor/parts from Leroy's
     * recommendations and notes from the AI conclusion when available.
     */
    fun createInvoice(repairOrderId: Int) {
        currentRepairOrderId = repairOrderId
        _uiState.value = InvoiceUiState.Loading
        viewModelScope.launch {
            val detail = shopRepository.getRepairOrder(repairOrderId).getOrNull()
            val prefill = buildLeroyPrefill(detail)

            shopRepository.createInvoice(repairOrderId, prefill)
                .onSuccess { invoice ->
                    currentInvoiceId = invoice.id
                    _uiState.value = InvoiceUiState.Loaded(invoice)
                }
                .onFailure { err ->
                    _uiState.value = InvoiceUiState.Error(err.message ?: "Failed to create invoice")
                }
        }
    }

    /**
     * Build a minimal CreateInvoiceRequest. As with the Estimate editor, we
     * deliberately do NOT construct labor/part lines client-side — the
     * server's Python Leroy quote is the source of truth and will prefill
     * real parts at real prices (with vendor search URLs) when the request
     * body has empty arrays.  The old fallback that put causes into
     * part_lines at $0 each is what produced rows like "Thermostat stuck
     * closed — $0.00" in the Invoice UI.
     */
    private fun buildLeroyPrefill(detail: RepairOrderDetail?): CreateInvoiceRequest {
        if (detail == null) return CreateInvoiceRequest()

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
                appendLine(customerText)
            }
        }.trim().ifBlank { null }

        return CreateInvoiceRequest(
            laborLines = null,
            partLines = null,
            notes = notes,
        )
    }

    fun loadInvoice(invoiceId: Int) {
        currentInvoiceId = invoiceId
        _uiState.value = InvoiceUiState.Loading
        viewModelScope.launch {
            shopRepository.getInvoice(invoiceId)
                .onSuccess { invoice ->
                    currentRepairOrderId = invoice.repairOrderId
                    _uiState.value = InvoiceUiState.Loaded(invoice)
                }
                .onFailure { err ->
                    _uiState.value = InvoiceUiState.Error(err.message ?: "Failed to load invoice")
                }
        }
    }

    fun finalizeInvoice() {
        val id = currentInvoiceId ?: return
        setProcessing(true)
        viewModelScope.launch {
            shopRepository.finalizeInvoice(id)
                .onSuccess { refresh() }
                .onFailure { err ->
                    setProcessing(false)
                    _uiState.value = InvoiceUiState.Error(err.message ?: "Failed to finalize invoice")
                }
        }
    }

    fun recordPayment(paymentMethod: String, paymentReference: String? = null) {
        val id = currentInvoiceId ?: return
        setProcessing(true)
        viewModelScope.launch {
            shopRepository.payInvoice(id, PayInvoiceRequest(paymentMethod, paymentReference))
                .onSuccess { refresh() }
                .onFailure { err ->
                    setProcessing(false)
                    _uiState.value = InvoiceUiState.Error(err.message ?: "Failed to record payment")
                }
        }
    }

    fun voidInvoice() {
        val id = currentInvoiceId ?: return
        setProcessing(true)
        viewModelScope.launch {
            shopRepository.voidInvoice(id)
                .onSuccess { refresh() }
                .onFailure { err ->
                    setProcessing(false)
                    _uiState.value = InvoiceUiState.Error(err.message ?: "Failed to void invoice")
                }
        }
    }

    fun refresh() {
        currentInvoiceId?.let { loadInvoice(it) }
    }

    private fun setProcessing(processing: Boolean) {
        val current = _uiState.value
        if (current is InvoiceUiState.Loaded) {
            _uiState.value = current.copy(isProcessing = processing)
        }
    }
}
