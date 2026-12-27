package com.example.data.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.ReportJsonSerializer
import com.example.domain.model.AiFailure
import com.example.domain.model.AnalysisStage
import com.example.domain.model.ClauseFinding
import com.example.domain.model.ContractReport
import com.example.domain.model.ExecutionMode
import com.example.domain.model.ExtractedEntity
import com.example.domain.model.FallbackPolicy
import com.example.domain.model.FindingSource
import com.example.domain.model.OverallRiskLevel
import com.example.domain.model.ScanRequest
import com.example.domain.privacy.LocalPiiRedactor
import com.example.domain.rules.ContractChunker
import com.example.domain.rules.DeterministicRulesEngine
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * 4-Tier Pluggable Contract Analysis Orchestrator with section-aware chunking for long PDFs.
 *
 * Golden Privacy Rule:
 * Fallback may flow downward in cloud exposure (Cloud -> Offline Rules),
 * NEVER upward (Offline/Local -> Cloud) without explicit user action.
 */
class ContractAnalysisOrchestrator(
    private val context: Context,
    private val managedCloudAnalyzer: FirebaseManagedAiAnalyzer,
    private val byokAnalyzer: ByokRestAiAnalyzer
) {

    fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun analyze(request: ScanRequest): Flow<AnalysisStage> = flow {
        // Step 1: Run local PII redaction & instant Tier 4 deterministic rules (<150ms, 100% offline)
        val redactionResult = LocalPiiRedactor.redact(request.rawText)
        val preparedTextForAi = if (request.redactPiiForCloud) {
            redactionResult.redactedText
        } else {
            request.rawText
        }

        val instantHeuristicReport = DeterministicRulesEngine.analyze(
            rawText = request.rawText,
            requestedType = request.contractType,
            userRole = request.userRole,
            sensitivity = request.sensitivity,
            customWatchlist = request.customWatchlist,
            redactedCount = if (request.redactPiiForCloud) redactionResult.items.size else 0,
            customRules = request.customRules
        )

        // Step 2: If Strict Offline Rules Engine selected -> complete immediately with zero network traffic
        if (request.executionMode == ExecutionMode.RULES_ONLY) {
            emit(AnalysisStage.Completed(instantHeuristicReport))
            return@flow
        }

        // Step 2b: Gracefully handle builds without Firebase configured
        val wantsManagedFirebase = request.executionMode == ExecutionMode.AUTO_SMART_HYBRID ||
            request.executionMode == ExecutionMode.MANAGED_CLOUD
        val firebaseReady = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
        if (wantsManagedFirebase && !firebaseReady) {
            if (request.executionMode == ExecutionMode.AUTO_SMART_HYBRID) {
                emit(
                    AnalysisStage.Completed(
                        instantHeuristicReport.copy(
                            engineUsedLabel = "Tier 4 · Offline Rules (${DeterministicRulesEngine.ruleCount} Rules)",
                            fallbackNotice = "Completed with 100% on-device offline rules (configure BYOK in AI & Privacy Settings to enable custom cloud AI)."
                        )
                    )
                )
                return@flow
            } else {
                emitFallbackOrAsk(
                    request = request,
                    failure = AiFailure.ServerError(
                        "Gemini Cloud",
                        "Managed cloud AI is not configured in this build. Use Offline Rules or configure BYOK in AI & Privacy Settings."
                    ),
                    instantReport = instantHeuristicReport,
                    attemptedTierLabel = "Managed Cloud · Gemini AI"
                ) { stage -> emit(stage) }
                return@flow
            }
        }

        val activeTierLabel = when (request.executionMode) {
            ExecutionMode.AUTO_SMART_HYBRID -> "Smart Hybrid · Gemini AI"
            ExecutionMode.MANAGED_CLOUD -> "Managed Cloud · Gemini AI"
            ExecutionMode.BYOK_CUSTOM -> "BYOK · ${request.byokConfig.preset.displayName}"
            ExecutionMode.RULES_ONLY -> "Offline Rules Engine"
        }

        val chunks = ContractChunker.buildPriorityChunks(
            text = preparedTextForAi,
            contractType = instantHeuristicReport.detectedType,
            userRole = request.userRole,
            sensitivity = request.sensitivity
        )
        val isChunked = chunks.size > 1

        // Emit instant heuristic findings immediately so the user never stares at an empty spinner
        emit(
            AnalysisStage.HeuristicReady(
                instantReport = instantHeuristicReport,
                activeEngineLabel = activeTierLabel,
                statusMessage = if (isChunked) {
                    "Found ${instantHeuristicReport.redFlagCount} offline red flags. Scanning ${chunks.size} highest-risk sections..."
                } else {
                    "Instant offline scan found ${instantHeuristicReport.redFlagCount} red flags. Running $activeTierLabel..."
                }
            )
        )

        // Step 3: Connectivity check before cloud/network calls (allow local LAN BYOK on Wi-Fi)
        val needsInternet = !(request.executionMode == ExecutionMode.BYOK_CUSTOM && request.byokConfig.isLocalLanEndpoint)
        if (needsInternet && !isNetworkConnected()) {
            val offlineFailure = AiFailure.Offline()
            emitFallbackOrAsk(
                request = request,
                failure = offlineFailure,
                instantReport = instantHeuristicReport,
                attemptedTierLabel = activeTierLabel
            ) { stage -> emit(stage) }
            return@flow
        }

        // Step 4: Execute selected AI Tier (with chunked map-reduce for long documents)
        when (request.executionMode) {
            ExecutionMode.AUTO_SMART_HYBRID,
            ExecutionMode.MANAGED_CLOUD -> {
                val chunkReports = mutableListOf<ContractReport>()
                var totalChars = 0
                var usedFallbackModel = false
                var lastFailure: AiFailure? = null
                var finalModelLabel = "Tier 1 · Gemini Hydrogen (Cloud)"

                for ((position, chunk) in chunks.withIndex()) {
                    emit(
                        AnalysisStage.StreamingProgress(
                            instantReport = instantHeuristicReport,
                            activeEngineLabel = activeTierLabel,
                            statusMessage = if (isChunked) {
                                "Analyzing section ${position + 1} of ${chunks.size}: ${chunk.heading}..."
                            } else {
                                "Streaming structured findings & verifying verbatim quotes..."
                            },
                            receivedChars = totalChars
                        )
                    )

                    val chunkRequest = if (isChunked) {
                        request.copy(title = "${request.title} [Part ${chunk.index}/${chunk.totalChunks}: ${chunk.heading}]")
                    } else request

                    val cloudResult = managedCloudAnalyzer.analyzeContract(
                        request = chunkRequest,
                        preparedContractText = chunk.text,
                        onStreamChunkChars = { chars -> totalChars += chars.coerceAtLeast(0) }
                    )

                    cloudResult.fold(
                        onSuccess = { output ->
                            if (output.usedFallbackModel) usedFallbackModel = true
                            finalModelLabel = output.modelUsedLabel
                            val parsed = ReportJsonSerializer.parseAiOutputToReport(
                                rawAiOutput = output.rawJson,
                                sourceTextForGrounding = preparedTextForAi,
                                baselineHeuristicReport = instantHeuristicReport,
                                source = FindingSource.AI_MANAGED_CLOUD,
                                engineLabel = output.modelUsedLabel
                            )
                            chunkReports.add(parsed)
                        },
                        onFailure = { err ->
                            lastFailure = (err as? AiFailureException)?.failure
                                ?: AiFailure.ServerError("Gemini Cloud", err.localizedMessage ?: "Unknown error")
                        }
                    )
                }

                if (chunkReports.isEmpty()) {
                    val failure = lastFailure ?: AiFailure.ServerError("Gemini Cloud", "No response received.")
                    emitFallbackOrAsk(
                        request = request,
                        failure = failure,
                        instantReport = instantHeuristicReport,
                        attemptedTierLabel = activeTierLabel
                    ) { stage -> emit(stage) }
                } else {
                    val notice = buildString {
                        if (usedFallbackModel) {
                            append("Primary Gemini Hydrogen was busy; completed via Gemini Flash-Lite. ")
                        }
                        if (isChunked) {
                            append("Long-document mode: scanned ${chunkReports.size}/${chunks.size} prioritized sections (${chunks.first().totalChunks} total chunks detected).")
                        }
                        if (lastFailure != null && chunkReports.size < chunks.size) {
                            append(" (${chunks.size - chunkReports.size} section skipped after ${lastFailure.title}.)")
                        }
                    }.trim().ifEmpty { null }

                    val engineLabel = if (isChunked) "$finalModelLabel · Chunked" else finalModelLabel
                    val merged = mergeReports(
                        reports = chunkReports,
                        baseline = instantHeuristicReport,
                        engineLabel = engineLabel,
                        fallbackNotice = notice
                    )
                    emit(AnalysisStage.Completed(merged))
                }
            }

            ExecutionMode.BYOK_CUSTOM -> {
                val chunkReports = mutableListOf<ContractReport>()
                var lastFailure: AiFailure? = null

                for ((position, chunk) in chunks.withIndex()) {
                    emit(
                        AnalysisStage.StreamingProgress(
                            instantReport = instantHeuristicReport,
                            activeEngineLabel = activeTierLabel,
                            statusMessage = if (isChunked) {
                                "Sending section ${position + 1} of ${chunks.size} to ${request.byokConfig.preset.displayName}..."
                            } else {
                                "Waiting for ${request.byokConfig.preset.displayName}..."
                            },
                            receivedChars = 0
                        )
                    )

                    val chunkRequest = if (isChunked) {
                        request.copy(title = "${request.title} [Part ${chunk.index}/${chunk.totalChunks}]")
                    } else request

                    val byokResult = byokAnalyzer.analyzeContract(
                        request = chunkRequest,
                        preparedContractText = chunk.text
                    )
                    byokResult.fold(
                        onSuccess = { rawOutput ->
                            val parsed = ReportJsonSerializer.parseAiOutputToReport(
                                rawAiOutput = rawOutput,
                                sourceTextForGrounding = preparedTextForAi,
                                baselineHeuristicReport = instantHeuristicReport,
                                source = FindingSource.AI_BYOK,
                                engineLabel = "Tier 2 · ${request.byokConfig.preset.displayName} (${request.byokConfig.modelId})"
                            )
                            chunkReports.add(parsed)
                        },
                        onFailure = { err ->
                            lastFailure = (err as? AiFailureException)?.failure
                                ?: AiFailure.ServerError(request.byokConfig.preset.displayName, err.localizedMessage ?: "BYOK error")
                        }
                    )
                }

                if (chunkReports.isEmpty()) {
                    val failure = lastFailure
                        ?: AiFailure.ServerError(request.byokConfig.preset.displayName, "BYOK error")
                    emitFallbackOrAsk(
                        request = request,
                        failure = failure,
                        instantReport = instantHeuristicReport,
                        attemptedTierLabel = activeTierLabel
                    ) { stage -> emit(stage) }
                } else {
                    val engineLabel = buildString {
                        append("Tier 2 · ${request.byokConfig.preset.displayName} (${request.byokConfig.modelId})")
                        if (isChunked) append(" · Chunked")
                    }
                    val notice = if (isChunked) {
                        "Long-document mode: scanned ${chunkReports.size}/${chunks.size} prioritized sections (${chunks.first().totalChunks} total chunks)."
                    } else null
                    emit(
                        AnalysisStage.Completed(
                            mergeReports(chunkReports, instantHeuristicReport, engineLabel, notice)
                        )
                    )
                }
            }

            ExecutionMode.RULES_ONLY -> {
                emit(AnalysisStage.Completed(instantHeuristicReport))
            }
        }
    }

    private fun mergeReports(
        reports: List<ContractReport>,
        baseline: ContractReport,
        engineLabel: String,
        fallbackNotice: String?
    ): ContractReport {
        if (reports.size == 1) {
            return reports.first().copy(
                engineUsedLabel = engineLabel,
                fallbackNotice = fallbackNotice ?: reports.first().fallbackNotice
            )
        }

        val seenKeys = HashSet<String>()
        val combinedFindings = mutableListOf<ClauseFinding>()
        for (finding in reports.flatMap { it.findings } + baseline.findings) {
            val key = "${finding.title.lowercase().take(36)}|${finding.exactQuote.lowercase().take(30)}"
            if (seenKeys.add(key)) {
                combinedFindings.add(finding)
            }
        }
        val sortedFindings = combinedFindings.sortedByDescending { it.severity.weight }

        val seenEntities = HashSet<String>()
        val combinedEntities = mutableListOf<ExtractedEntity>()
        for (entity in reports.flatMap { it.entities } + baseline.entities) {
            val key = "${entity.kind.name}|${entity.value.lowercase()}"
            if (seenEntities.add(key)) {
                combinedEntities.add(entity)
            }
        }

        val redCount = sortedFindings.count { it.severity == com.example.domain.model.FindingSeverity.RED_FLAG }
        val watchCount = sortedFindings.count { it.severity == com.example.domain.model.FindingSeverity.WATCH_OUT }
        val riskLevel = when {
            redCount >= 2 -> OverallRiskLevel.HIGH
            redCount == 1 || watchCount >= 2 -> OverallRiskLevel.MODERATE
            else -> OverallRiskLevel.LOW
        }

        return ContractReport(
            overallRiskLevel = riskLevel,
            detectedType = reports.first().detectedType,
            plainEnglishSummary = reports.first().plainEnglishSummary,
            findings = sortedFindings,
            entities = combinedEntities,
            engineUsedLabel = engineLabel,
            fallbackNotice = fallbackNotice,
            redactedCount = baseline.redactedCount,
            analyzedAtEpochMs = System.currentTimeMillis(),
            aiOutputIsSimplifiedFallback = reports.all { it.aiOutputIsSimplifiedFallback }
        )
    }

    private suspend fun emitFallbackOrAsk(
        request: ScanRequest,
        failure: AiFailure,
        instantReport: ContractReport,
        attemptedTierLabel: String,
        emitStage: suspend (AnalysisStage) -> Unit
    ) {
        when (request.fallbackPolicy) {
            FallbackPolicy.AUTO_DOWNGRADE_PRIVACY_SAFE -> {
                val notice = "${failure.title} ($attemptedTierLabel). Automatically fell back to 100% Offline Rules Engine."
                emitStage(
                    AnalysisStage.Completed(
                        instantReport.copy(
                            engineUsedLabel = "Tier 4 · Offline Rules (${DeterministicRulesEngine.ruleCount} Rules · Auto-Fallback)",
                            fallbackNotice = notice
                        )
                    )
                )
            }
            FallbackPolicy.ASK_USER,
            FallbackPolicy.STRICT_FAIL -> {
                val canTryManagedCloud = request.executionMode == ExecutionMode.BYOK_CUSTOM &&
                    isNetworkConnected()
                val canTryByok = request.executionMode != ExecutionMode.BYOK_CUSTOM &&
                    (request.byokConfig.apiKey.isNotBlank() || !request.byokConfig.preset.requiresApiKey)
                emitStage(
                    AnalysisStage.FallbackDecisionRequired(
                        failure = failure,
                        instantHeuristicReport = instantReport,
                        canTryManagedCloud = canTryManagedCloud,
                        canTryByok = canTryByok,
                        attemptedTierLabel = attemptedTierLabel
                    )
                )
            }
        }
    }
}
