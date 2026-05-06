package com.fullthrottlediag.app.feature.leroy

fun canUseConnectedVehicleDataForLeroy(
    sessionVin: String?,
    connectedVin: String?,
    sessionStatus: String?,
    isHistoricalReview: Boolean,
): Boolean {
    val activeSession = sessionStatus != "complete" && !isHistoricalReview
    return when {
        sessionVin == null -> activeSession
        connectedVin == null -> activeSession
        else -> sessionVin == connectedVin
    }
}

fun isUserSurfaceableQuestionPrompt(prompt: String?): Boolean =
    !prompt.isNullOrBlank()

fun resolveLeroyCustomerConcern(
    pendingConcern: String?,
    sessionConcern: String?,
): String? =
    pendingConcern?.trim()?.takeIf { it.isNotBlank() }
        ?: sessionConcern?.trim()?.takeIf { it.isNotBlank() }

fun shouldPreservePendingQuestionForDuplicate(
    incomingPrompt: String?,
    lastSurfacedQuestionPrompt: String?,
    currentPendingQuestionPrompt: String?,
): Boolean {
    val incoming = incomingPrompt?.trim().orEmpty()
    return incoming.isNotBlank() &&
        incoming == lastSurfacedQuestionPrompt?.trim() &&
        incoming == currentPendingQuestionPrompt?.trim()
}
