package com.example.ui

import android.net.Uri
import android.util.Log
import com.example.data.local.SavedContract
import com.example.di.AppContainer
import com.example.domain.engagement.AppEventType
import com.example.domain.model.AiPrivacySettings
import com.example.domain.model.AnalysisStage
import com.example.domain.model.ContractReport
import com.example.domain.model.ContractType
import com.example.domain.model.CustomRedFlagRule
import com.example.domain.model.ExecutionMode
import com.example.domain.model.RedactionResult
import com.example.domain.model.RiskSensitivity
import com.example.domain.model.ScanRequest
import com.example.domain.model.UserRole
import com.example.domain.privacy.LocalPiiRedactor
import com.example.domain.rules.PromptEscapeHatchBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val SCAN_TAG = "ScanPipelineDelegate"

internal class ScanPipelineDelegate(
    private val container: AppContainer,
    private val scope: CoroutineScope,
    private val settingsProvider: () -> AiPrivacySettings,
    private val customRulesProvider: () -> List<CustomRedFlagRule>,
    private val postMessage: (String) -> Unit
) {
    private val _scanDraft = MutableStateFlow(ScanDraftState())
    val scanDraft: StateFlow<ScanDraftState> = _scanDraft.asStateFlow()

    private val _scanRunState = MutableStateFlow<ScanRunState>(ScanRunState.Idle)
    val scanRunState: StateFlow<ScanRunState> = _scanRunState.asStateFlow()

    private val _preFlightGate = MutableStateFlow<PreFlightGate>(PreFlightGate.None)
    val preFlightGate: StateFlow<PreFlightGate> = _preFlightGate.asStateFlow()

    private var activeScanJob: Job? = null

    fun resetScanDraft(useDefaults: Boolean = true) {
        activeScanJob?.cancel()
        val currentSettings = settingsProvider()
        _scanRunState.value = ScanRunState.Idle
        _preFlightGate.value = PreFlightGate.None
        _scanDraft.value = ScanDraftState(
            userRole = if (useDefaults) currentSettings.defaultRole else UserRole.MEMBER_BUYER,
            sensitivity = if (useDefaults) currentSettings.defaultSensitivity else RiskSensitivity.BALANCED
        )
    }

    fun loadContractForRescan(contract: SavedContract) {
        activeScanJob?.cancel()
        _scanRunState.value = ScanRunState.Idle
        _preFlightGate.value = PreFlightGate.None
        val redaction = LocalPiiRedactor.redact(contract.rawText)
        _scanDraft.value = ScanDraftState(
            existingContractId = contract.id,
            title = contract.title,
            rawText = contract.rawText,
            contractType = contract.contractType,
            userRole = contract.userRole,
            sensitivity = settingsProvider().defaultSensitivity,
            redactionPreview = redaction
        )
    }

    fun updateDraftTitle(title: String) {
        _scanDraft.update { it.copy(title = title) }
    }

    fun updateDraftText(text: String) {
        val redaction = LocalPiiRedactor.redact(text)
        _scanDraft.update {
            it.copy(
                rawText = text,
                redactionPreview = redaction,
                extractionError = null
            )
        }
    }

    fun updateDraftType(type: ContractType) {
        _scanDraft.update { it.copy(contractType = type) }
    }

    fun updateDraftRole(role: UserRole) {
        _scanDraft.update { it.copy(userRole = role) }
    }

    fun updateDraftSensitivity(sensitivity: RiskSensitivity) {
        _scanDraft.update { it.copy(sensitivity = sensitivity) }
    }

    fun updateDraftExecutionMode(mode: ExecutionMode) {
        _scanDraft.update { it.copy(executionModeOverride = mode) }
    }

    fun updateDraftRedactPii(enabled: Boolean) {
        _scanDraft.update { it.copy(redactPiiOverride = enabled) }
    }

    fun importFromUri(
        uri: Uri,
        suggestedTitle: String? = null,
        appendToExistingDraft: Boolean = false
    ) {
        scope.launch {
            _scanDraft.update {
                it.copy(
                    isExtractingDocument = true,
                    extractionError = null,
                    extractionWarning = null
                )
            }
            try {
                val outcome = container.documentTextExtractor.extractFromUri(uri)
                val didAppend = appendToExistingDraft &&
                    _scanDraft.value.rawText.isNotBlank() &&
                    outcome.extractedText.isNotBlank()
                _scanDraft.update { current ->
                    val nextText = mergeScanDraftText(
                        existingText = current.rawText,
                        incomingText = outcome.extractedText,
                        append = appendToExistingDraft
                    )
                    val redaction = LocalPiiRedactor.redact(nextText)
                    current.copy(
                        title = current.title.ifBlank {
                            suggestedTitle?.substringBeforeLast('.') ?: "Scanned Contract"
                        },
                        rawText = nextText,
                        redactionPreview = redaction,
                        isExtractingDocument = false,
                        extractionMethodLabel = "${outcome.methodLabel} (${outcome.pageCount} page${if (outcome.pageCount == 1) "" else "s"})",
                        extractionWarning = outcome.lowConfidenceWarning,
                        extractionError = if (outcome.extractedText.isBlank()) {
                            "No readable text was detected in this file. Try a clearer photo or paste the text directly."
                        } else null
                    )
                }
                if (didAppend) {
                    postMessage("Appended ${outcome.pageCount} page${if (outcome.pageCount == 1) "" else "s"} to current draft.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(SCAN_TAG, "Document extraction failed", e)
                container.engagementStore.recordEvent(
                    type = AppEventType.SCAN_FAILED_OR_FALLBACK,
                    source = "ocr_extract",
                    metadata = mapOf("reason" to (e.javaClass.simpleName))
                )
                _scanDraft.update {
                    it.copy(
                        isExtractingDocument = false,
                        extractionError = e.localizedMessage ?: "Failed to read document."
                    )
                }
            }
        }
    }

    fun addQueuedPage(uri: Uri) {
        _scanDraft.update { current ->
            current.copy(
                queuedPageUris = current.queuedPageUris + uri,
                extractionError = null
            )
        }
    }

    fun addQueuedPages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _scanDraft.update { current ->
            current.copy(
                queuedPageUris = current.queuedPageUris + uris,
                extractionError = null
            )
        }
    }

    fun removeQueuedPage(uri: Uri) {
        _scanDraft.update { current ->
            current.copy(queuedPageUris = current.queuedPageUris.filterNot { it == uri })
        }
    }

    fun clearQueuedPages() {
        _scanDraft.update { current -> current.copy(queuedPageUris = emptyList()) }
    }

    fun extractQueuedPages(appendToExistingDraft: Boolean = false) {
        val pages = _scanDraft.value.queuedPageUris
        if (pages.isEmpty()) return
        scope.launch {
            _scanDraft.update {
                it.copy(
                    isExtractingDocument = true,
                    extractionProgressLabel = "Preparing ${pages.size} page(s)...",
                    extractionError = null,
                    extractionWarning = null
                )
            }
            try {
                val outcome = container.documentTextExtractor.extractFromMultipleImages(
                    uris = pages,
                    onPageProgress = { current, total ->
                        _scanDraft.update {
                            it.copy(extractionProgressLabel = "Reading page $current of $total on-device...")
                        }
                    }
                )
                val didAppend = appendToExistingDraft &&
                    _scanDraft.value.rawText.isNotBlank() &&
                    outcome.extractedText.isNotBlank()
                _scanDraft.update { current ->
                    val nextText = mergeScanDraftText(
                        existingText = current.rawText,
                        incomingText = outcome.extractedText,
                        append = appendToExistingDraft
                    )
                    val redaction = LocalPiiRedactor.redact(nextText)
                    current.copy(
                        title = current.title.ifBlank { "Multi-Page Scan (${pages.size}p)" },
                        rawText = nextText,
                        redactionPreview = redaction,
                        queuedPageUris = if (outcome.extractedText.isNotBlank()) emptyList() else current.queuedPageUris,
                        isExtractingDocument = false,
                        extractionProgressLabel = null,
                        extractionMethodLabel = "${outcome.methodLabel} (${outcome.pageCount} page${if (outcome.pageCount == 1) "" else "s"})",
                        extractionWarning = outcome.lowConfidenceWarning,
                        extractionError = if (outcome.extractedText.isBlank()) {
                            "No readable text detected across your photos. Try flatter, brighter captures."
                        } else null
                    )
                }
                if (didAppend) {
                    postMessage("Appended ${outcome.pageCount} scanned page(s) to current draft.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(SCAN_TAG, "Multi-page OCR failed", e)
                _scanDraft.update {
                    it.copy(
                        isExtractingDocument = false,
                        extractionProgressLabel = null,
                        extractionError = e.localizedMessage ?: "Failed to read queued pages."
                    )
                }
            }
        }
    }

    fun importSharedPlainText(text: String) {
        val redaction = LocalPiiRedactor.redact(text)
        val currentSettings = settingsProvider()
        _scanRunState.value = ScanRunState.Idle
        _scanDraft.value = ScanDraftState(
            title = "Shared Contract Text",
            rawText = text,
            userRole = currentSettings.defaultRole,
            sensitivity = currentSettings.defaultSensitivity,
            extractionMethodLabel = "Received via Share Sheet",
            redactionPreview = redaction
        )
    }

    fun initiateScan(forceMode: ExecutionMode? = null, bypassPreFlight: Boolean = false) {
        val draft = _scanDraft.value
        val currentSettings = settingsProvider()
        if (draft.rawText.trim().length < 20) {
            postMessage("Please import a PDF/photo or paste at least a couple sentences of contract text.")
            return
        }

        val effectiveMode = forceMode ?: draft.executionModeOverride ?: currentSettings.executionMode
        val effectiveRedact = draft.redactPiiOverride ?: currentSettings.redactPiiBeforeCloud
        val sendsToRemoteCloud = when (effectiveMode) {
            ExecutionMode.RULES_ONLY -> false
            ExecutionMode.BYOK_CUSTOM -> !currentSettings.byokConfig.isLocalLanEndpoint
            ExecutionMode.AUTO_SMART_HYBRID, ExecutionMode.MANAGED_CLOUD -> true
        }

        val providerLabel = when (effectiveMode) {
            ExecutionMode.BYOK_CUSTOM -> currentSettings.byokConfig.preset.displayName
            else -> "Google Gemini (Firebase AI Logic)"
        }

        if (!bypassPreFlight && sendsToRemoteCloud) {
            if (!currentSettings.cloudConsentGranted) {
                _preFlightGate.value = PreFlightGate.CloudConsentRequired(
                    providerLabel = providerLabel,
                    redactedCount = if (effectiveRedact) draft.redactionPreview.items.size else 0
                )
                return
            }
            if (currentSettings.inspectBeforeCloudSend) {
                _preFlightGate.value = PreFlightGate.InspectPayloadRequired(
                    redactionResult = draft.redactionPreview,
                    providerLabel = providerLabel
                )
                return
            }
        }

        _preFlightGate.value = PreFlightGate.None
        executeScanPipeline(effectiveMode, effectiveRedact)
    }

    fun approveCloudConsentAndProceed() {
        scope.launch {
            container.settingsDataStore.updateSettings { it.copy(cloudConsentGranted = true) }
            val draft = _scanDraft.value
            val currentSettings = settingsProvider()
            if (currentSettings.inspectBeforeCloudSend) {
                val effectiveMode = draft.executionModeOverride ?: currentSettings.executionMode
                val providerLabel = if (effectiveMode == ExecutionMode.BYOK_CUSTOM) {
                    currentSettings.byokConfig.preset.displayName
                } else "Google Gemini (Firebase AI Logic)"
                _preFlightGate.value = PreFlightGate.InspectPayloadRequired(draft.redactionPreview, providerLabel)
            } else {
                initiateScan(bypassPreFlight = true)
            }
        }
    }

    fun dismissPreFlightGate() {
        _preFlightGate.value = PreFlightGate.None
    }

    fun runOfflineInsteadOfCloud() {
        _preFlightGate.value = PreFlightGate.None
        executeScanPipeline(ExecutionMode.RULES_ONLY, redactPii = true)
    }

    fun acceptOfflineFallbackReport(report: ContractReport, notice: String) {
        scope.launch {
            val savedId = persistDraftResult(
                report.copy(
                    engineUsedLabel = "Tier 4 · Offline Rules (Fallback)",
                    fallbackNotice = notice
                )
            )
            _scanRunState.value = ScanRunState.Completed(savedId)
        }
    }

    fun consumeCompletedScan() {
        _scanRunState.value = ScanRunState.Idle
    }

    private fun executeScanPipeline(mode: ExecutionMode, redactPii: Boolean) {
        val draft = _scanDraft.value
        val currentSettings = settingsProvider()
        val watchlist = currentSettings.customWatchlist
            .split(",", "\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val request = ScanRequest(
            title = draft.title.trim().ifBlank { "Untitled Contract" },
            rawText = draft.rawText.trim(),
            contractType = draft.contractType,
            userRole = draft.userRole,
            sensitivity = draft.sensitivity,
            outputLanguage = currentSettings.outputLanguage,
            customWatchlist = watchlist,
            redactPiiForCloud = redactPii,
            executionMode = mode,
            fallbackPolicy = currentSettings.fallbackPolicy,
            byokConfig = currentSettings.byokConfig,
            customRules = customRulesProvider()
        )

        activeScanJob?.cancel()
        activeScanJob = scope.launch {
            container.engagementStore.recordEvent(
                type = AppEventType.SCAN_STARTED,
                source = "scan_pipeline",
                metadata = mapOf(
                    "mode" to mode.name.lowercase(),
                    "role" to draft.userRole.name.lowercase()
                )
            )
            try {
                container.orchestrator.analyze(request).collect { stage ->
                    when (stage) {
                        is AnalysisStage.HeuristicReady,
                        is AnalysisStage.StreamingProgress -> {
                            _scanRunState.value = ScanRunState.Running(stage)
                        }
                        is AnalysisStage.FallbackDecisionRequired -> {
                            container.engagementStore.recordEvent(
                                type = AppEventType.SCAN_FAILED_OR_FALLBACK,
                                source = "scan_pipeline",
                                metadata = mapOf("reason" to stage.failure.javaClass.simpleName)
                            )
                            _scanRunState.value = ScanRunState.NeedsFallbackDecision(stage)
                        }
                        is AnalysisStage.Completed -> {
                            val savedId = persistDraftResult(stage.report)
                            container.engagementStore.recordEvent(
                                type = AppEventType.SCAN_COMPLETED,
                                source = "scan_pipeline",
                                metadata = mapOf(
                                    "engine" to stage.report.engineUsedLabel,
                                    "risk" to stage.report.overallRiskLevel.name.lowercase(),
                                    "findings" to stage.report.findings.size.toString()
                                )
                            )
                            _scanRunState.value = ScanRunState.Completed(savedId)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(SCAN_TAG, "Unexpected orchestrator failure", e)
                container.engagementStore.recordEvent(
                    type = AppEventType.SCAN_FAILED_OR_FALLBACK,
                    source = "scan_pipeline",
                    metadata = mapOf("reason" to e.javaClass.simpleName)
                )
                postMessage(e.localizedMessage ?: "Scan interrupted.")
                _scanRunState.value = ScanRunState.Idle
            }
        }
    }

    private suspend fun persistDraftResult(report: ContractReport): String {
        val draft = _scanDraft.value
        val existingId = draft.existingContractId
        val existing = existingId?.let { container.vaultRepository.getContract(it) }
        val id = existingId ?: "doc_${UUID.randomUUID().toString().take(12)}"
        val now = System.currentTimeMillis()
        val finalReport = if (existing != null) {
            report.copy(lifecycleStatus = existing.report.lifecycleStatus)
        } else {
            report
        }
        container.vaultRepository.saveContract(
            SavedContract(
                id = id,
                title = draft.title.trim().ifBlank { "${report.detectedType.displayName} Scan" },
                rawText = draft.rawText.trim(),
                contractType = finalReport.detectedType,
                userRole = draft.userRole,
                report = finalReport,
                isSampleDemo = false,
                createdAtEpochMs = existing?.createdAtEpochMs ?: now,
                updatedAtEpochMs = now,
                isPinned = existing?.isPinned ?: false
            )
        )
        return id
    }

    fun buildExternalPromptForDraft(): String {
        val draft = _scanDraft.value
        val currentSettings = settingsProvider()
        val text = if (draft.redactPiiOverride ?: currentSettings.redactPiiBeforeCloud) {
            draft.redactionPreview.redactedText.ifBlank { draft.rawText }
        } else {
            draft.rawText
        }
        return PromptEscapeHatchBuilder.buildExternalAuditPrompt(
            redactedText = text,
            contractType = draft.contractType,
            userRole = draft.userRole,
            sensitivity = draft.sensitivity,
            outputLanguage = currentSettings.outputLanguage,
            customWatchlist = currentSettings.customWatchlist.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        )
    }
}
