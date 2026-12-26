package com.example.data.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.SavedContract
import com.example.domain.model.AiPrivacySettings
import com.example.domain.model.ClauseFinding
import com.example.domain.model.ExecutionMode
import com.example.domain.privacy.LocalPiiRedactor
import com.example.domain.redline.ClauseRedlineEngine
import com.example.domain.redline.ClauseRedlineSuggestion
import org.json.JSONObject

data class RedlineRefineResult(
    val suggestion: ClauseRedlineSuggestion,
    val engineLabel: String,
    val notice: String? = null
)

/**
 * Refines an offline redline suggestion using Tier 1 (Gemini) or Tier 2 (BYOK) while
 * strictly honoring the PII Scrubber and Golden Privacy Rule (never ascending from Offline -> Cloud).
 */
class ClauseRedlineAiService(
    private val context: Context,
    private val managedCloudAnalyzer: FirebaseManagedAiAnalyzer,
    private val byokAnalyzer: ByokRestAiAnalyzer
) {

    suspend fun refineSuggestion(
        contract: SavedContract,
        finding: ClauseFinding,
        baseline: ClauseRedlineSuggestion,
        settings: AiPrivacySettings
    ): RedlineRefineResult {
        if (settings.executionMode == ExecutionMode.RULES_ONLY) {
            return RedlineRefineResult(
                suggestion = baseline,
                engineLabel = "Tier 4 · Offline Rules",
                notice = "Offline Only mode active — using local redline template."
            )
        }

        val preparedExcerpt = if (settings.redactPiiBeforeCloud) {
            LocalPiiRedactor.redact(baseline.originalExcerpt).redactedText
        } else {
            baseline.originalExcerpt
        }
        val preparedTitle = if (settings.redactPiiBeforeCloud) {
            LocalPiiRedactor.redact(contract.title).redactedText
        } else {
            contract.title
        }

        val online = isNetworkAvailable() ||
            (settings.executionMode == ExecutionMode.BYOK_CUSTOM && settings.byokConfig.isLocalLanEndpoint)
        if (!online) {
            return RedlineRefineResult(
                suggestion = baseline,
                engineLabel = "Tier 4 · Offline Fallback",
                notice = "You appear offline — keeping the instant local rewrite."
            )
        }

        if (settings.executionMode == ExecutionMode.BYOK_CUSTOM) {
            val res = byokAnalyzer.refineClauseRewrite(
                config = settings.byokConfig,
                contractTitle = preparedTitle,
                userRole = contract.userRole.displayName,
                language = settings.outputLanguage,
                findingTitle = finding.title,
                preparedExcerpt = preparedExcerpt,
                baselineRewrite = baseline.fairRewrite
            )
            return res.fold(
                onSuccess = { raw ->
                    parseRefinedJson(
                        raw = raw,
                        baseline = baseline,
                        engineLabel = "Tier 2 · BYOK (${settings.byokConfig.modelId})"
                    )
                },
                onFailure = { err ->
                    RedlineRefineResult(
                        suggestion = baseline,
                        engineLabel = "Tier 4 · Offline Fallback",
                        notice = "${err.message ?: "BYOK refine failed"} — kept local rewrite."
                    )
                }
            )
        }

        val cloudRes = managedCloudAnalyzer.refineClauseRewrite(
            contractTitle = preparedTitle,
            userRole = contract.userRole.displayName,
            language = settings.outputLanguage,
            findingTitle = finding.title,
            preparedExcerpt = preparedExcerpt,
            baselineRewrite = baseline.fairRewrite
        )
        return cloudRes.fold(
            onSuccess = { out ->
                parseRefinedJson(
                    raw = out.rawJson,
                    baseline = baseline,
                    engineLabel = out.modelUsedLabel
                )
            },
            onFailure = { err ->
                RedlineRefineResult(
                    suggestion = baseline,
                    engineLabel = "Tier 4 · Offline Fallback",
                    notice = "${err.message ?: "Cloud AI unavailable"} — kept local rewrite."
                )
            }
        )
    }

    private fun parseRefinedJson(
        raw: String,
        baseline: ClauseRedlineSuggestion,
        engineLabel: String
    ): RedlineRefineResult {
        val trimmed = raw.trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) {
            val candidate = trimmed.substring(start, end + 1)
            runCatching {
                val obj = JSONObject(candidate)
                val rewrite = obj.optString("fairRewrite", "").trim()
                val rationale = obj.optString("rationale", "").trim()
                if (rewrite.isNotBlank()) {
                    return RedlineRefineResult(
                        suggestion = baseline.copy(
                            fairRewrite = rewrite,
                            rationale = rationale.ifBlank { baseline.rationale }
                        ),
                        engineLabel = engineLabel
                    )
                }
            }
        }
        return if (trimmed.length >= 20) {
            RedlineRefineResult(
                suggestion = baseline.copy(fairRewrite = trimmed.take(1500)),
                engineLabel = engineLabel
            )
        } else {
            RedlineRefineResult(
                suggestion = baseline,
                engineLabel = "Tier 4 · Offline Fallback",
                notice = "AI output was brief — kept local rewrite."
            )
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
