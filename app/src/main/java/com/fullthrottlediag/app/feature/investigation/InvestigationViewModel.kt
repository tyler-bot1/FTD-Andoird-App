package com.fullthrottlediag.app.feature.investigation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import timber.log.Timber
import javax.inject.Inject

data class InvestigationStep(
    val id: String,
    val label: String,
    val status: StepStatus,
    val content: String? = null,
)

enum class StepStatus { RUNNING, COMPLETE, QUESTION, NEEDS_DATA }

sealed class InvestigationState {
    data object Idle : InvestigationState()
    data object Starting : InvestigationState()
    data object Running : InvestigationState()
    data class AwaitingReply(val question: String, val investigationId: Int) : InvestigationState()
    data object Submitting : InvestigationState()
    data class Complete(val conclusion: String) : InvestigationState()
    data class Error(val message: String) : InvestigationState()
}

@HiltViewModel
class InvestigationViewModel @Inject constructor(
    private val diagRepo: DiagnosticRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val sessionId: Int = savedStateHandle["sessionId"] ?: 0
    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow<InvestigationState>(InvestigationState.Idle)
    val state: StateFlow<InvestigationState> = _state.asStateFlow()

    private val _steps = MutableStateFlow<List<InvestigationStep>>(emptyList())
    val steps: StateFlow<List<InvestigationStep>> = _steps.asStateFlow()

    private var investigationId: Int? = null
    private var streamJob: Job? = null

    fun startInvestigation() {
        if (_state.value is InvestigationState.Running || _state.value is InvestigationState.Starting) return
        _state.value = InvestigationState.Starting
        _steps.value = emptyList()
        investigationId = null

        streamJob = viewModelScope.launch {
            try {
                diagRepo.startInvestigation(sessionId).collect { data ->
                    handleEvent(data)
                }
                // Stream ended without explicit done — mark complete if not already
                if (_state.value is InvestigationState.Running) {
                    _state.value = InvestigationState.Complete("")
                }
            } catch (e: Exception) {
                Timber.tag("Investigation").e(e, "Stream failed")
                _state.value = InvestigationState.Error(e.message ?: "Investigation failed")
            }
        }
    }

    fun submitReply(answer: String) {
        val invId = investigationId ?: return
        _state.value = InvestigationState.Submitting

        streamJob = viewModelScope.launch {
            try {
                diagRepo.replyToInvestigation(sessionId, invId, answer).collect { data ->
                    handleEvent(data)
                }
                if (_state.value is InvestigationState.Running || _state.value is InvestigationState.Submitting) {
                    _state.value = InvestigationState.Complete("")
                }
            } catch (e: Exception) {
                Timber.tag("Investigation").e(e, "Reply stream failed")
                _state.value = InvestigationState.Error(e.message ?: "Reply failed")
            }
        }
    }

    private fun handleEvent(data: String) {
        try {
            val obj = json.parseToJsonElement(data).jsonObject
            val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: return

            when (type) {
                "started" -> {
                    investigationId = obj["investigationId"]?.jsonPrimitive?.intOrNull
                    _state.value = InvestigationState.Running
                }
                "resumed" -> {
                    _state.value = InvestigationState.Running
                }
                "step_start" -> {
                    val stepId = obj["stepId"]?.jsonPrimitive?.contentOrNull ?: return
                    val label = obj["label"]?.jsonPrimitive?.contentOrNull ?: "Working…"
                    _steps.value = _steps.value + InvestigationStep(
                        id = stepId,
                        label = label,
                        status = StepStatus.RUNNING,
                    )
                }
                "step_result" -> {
                    val stepId = obj["stepId"]?.jsonPrimitive?.contentOrNull ?: return
                    val content = obj["content"]?.jsonPrimitive?.contentOrNull
                    _steps.value = _steps.value.map { step ->
                        if (step.id == stepId) step.copy(status = StepStatus.COMPLETE, content = content)
                        else step
                    }
                }
                "question" -> {
                    val question = obj["text"]?.jsonPrimitive?.contentOrNull ?: "Please provide more information."
                    val invId = obj["investigationId"]?.jsonPrimitive?.intOrNull ?: investigationId ?: 0
                    investigationId = invId
                    val stepId = obj["stepId"]?.jsonPrimitive?.contentOrNull ?: "q_${_steps.value.size}"
                    _steps.value = _steps.value + InvestigationStep(
                        id = stepId,
                        label = "Question for technician",
                        status = StepStatus.QUESTION,
                        content = question,
                    )
                    _state.value = InvestigationState.AwaitingReply(question, invId)
                }
                "needs_data" -> {
                    val reason = obj["reason"]?.jsonPrimitive?.contentOrNull ?: ""
                    val stepId = obj["stepId"]?.jsonPrimitive?.contentOrNull ?: "nd_${_steps.value.size}"
                    _steps.value = _steps.value + InvestigationStep(
                        id = stepId,
                        label = "More data needed",
                        status = StepStatus.NEEDS_DATA,
                        content = reason,
                    )
                }
                "conclusion" -> {
                    val content = obj["content"]?.jsonPrimitive?.contentOrNull ?: ""
                    _state.value = InvestigationState.Complete(content)
                }
                "done" -> {
                    if (_state.value !is InvestigationState.Complete) {
                        _state.value = InvestigationState.Complete("")
                    }
                }
                "paused" -> {
                    // Already handled by "question"
                }
                "error" -> {
                    val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: "Unknown error"
                    _state.value = InvestigationState.Error(msg)
                }
            }
        } catch (e: Exception) {
            Timber.tag("Investigation").w(e, "Failed to parse event: $data")
        }
    }

    override fun onCleared() {
        streamJob?.cancel()
        super.onCleared()
    }
}
