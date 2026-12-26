package com.example.ui

import android.net.Uri
import com.example.domain.model.AnalysisStage
import com.example.domain.model.ContractType
import com.example.domain.model.ExecutionMode
import com.example.domain.model.RedactionResult
import com.example.domain.model.RiskSensitivity
import com.example.domain.model.UserRole

data class ScanDraftState(
    val existingContractId: String? = null,
    val title: String = "",
    val rawText: String = "",
    val contractType: ContractType = ContractType.AUTO_DETECT,
    val userRole: UserRole = UserRole.MEMBER_BUYER,
    val sensitivity: RiskSensitivity = RiskSensitivity.BALANCED,
    val executionModeOverride: ExecutionMode? = null,
    val redactPiiOverride: Boolean? = null,
    val isExtractingDocument: Boolean = false,
    val extractionProgressLabel: String? = null,
    val extractionMethodLabel: String? = null,
    val extractionWarning: String? = null,
    val extractionError: String? = null,
    val queuedPageUris: List<Uri> = emptyList(),
    val redactionPreview: RedactionResult = RedactionResult("", "", emptyList())
)

sealed interface ScanRunState {
    data object Idle : ScanRunState
    data class Running(val stage: AnalysisStage) : ScanRunState
    data class NeedsFallbackDecision(val stage: AnalysisStage.FallbackDecisionRequired) : ScanRunState
    data class Completed(val contractId: String) : ScanRunState
}

sealed interface PreFlightGate {
    data object None : PreFlightGate
    data class CloudConsentRequired(val providerLabel: String, val redactedCount: Int) : PreFlightGate
    data class InspectPayloadRequired(val redactionResult: RedactionResult, val providerLabel: String) : PreFlightGate
}

internal fun mergeScanDraftText(
    existingText: String,
    incomingText: String,
    append: Boolean
): String {
    val cleanIncoming = incomingText.trim()
    if (cleanIncoming.isEmpty()) return existingText
    val cleanExisting = existingText.trimEnd()
    return if (append && cleanExisting.isNotBlank()) {
        "$cleanExisting\n\n--- Appended Page / File ---\n\n$cleanIncoming"
    } else {
        cleanIncoming
    }
}
