package com.example.data.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.SavedContract
import com.example.domain.model.AiPrivacySettings
import com.example.domain.model.ExecutionMode
import com.example.domain.privacy.LocalPiiRedactor
import com.example.domain.qa.ContractQaAnswer
import com.example.domain.qa.OfflineContractQaEngine
import org.json.JSONArray
import org.json.JSONObject

/**
 * Routes in-contract follow-up questions through the exact same 4-tier AI & privacy
 * waterfall as contract scanning, strictly preserving downward-only fallback (Cloud -> Offline).
 */
class ContractQaService(
    private val context: Context,
    private val managedCloudAnalyzer: FirebaseManagedAiAnalyzer,
    private val byokAnalyzer: ByokRestAiAnalyzer
) {

    suspend fun askQuestion(
        contract: SavedContract,
        question: String,
        settings: AiPrivacySettings
    ): ContractQaAnswer {
        val cleanQuestion = question.trim()
        val preparedText = if (settings.redactPiiBeforeCloud) {
            LocalPiiRedactor.redact(contract.rawText).redactedText
        } else {
            contract.rawText
        }

        // Strict offline mode never makes a network call
        if (settings.executionMode == ExecutionMode.RULES_ONLY) {
            return OfflineContractQaEngine.answerQuestion(
                contractText = contract.rawText,
                question = cleanQuestion
            )
        }

        val online = isNetworkAvailable() || (settings.executionMode == ExecutionMode.BYOK_CUSTOM && settings.byokConfig.isLocalLanEndpoint)
        if (!online) {
            return OfflineContractQaEngine.answerQuestion(
                contractText = contract.rawText,
                question = cleanQuestion,
                fallbackNotice = "Offline — answered via local clause search instead of cloud AI."
            )
        }

        // Tier 2 BYOK mode
        if (settings.executionMode == ExecutionMode.BYOK_CUSTOM) {
            val result = byokAnalyzer.answerQuestion(
                config = settings.byokConfig,
                contractTitle = contract.title,
                userRole = contract.userRole.displayName,
                language = settings.outputLanguage,
                preparedContractText = preparedText,
                question = cleanQuestion
            )
            return result.fold(
                onSuccess = { raw ->
                    parseAiQaReply(
                        raw = raw,
                        question = cleanQuestion,
                        engineLabel = "Tier 2 · BYOK (${settings.byokConfig.modelId})"
                    )
                },
                onFailure = { err ->
                    OfflineContractQaEngine.answerQuestion(
                        contractText = contract.rawText,
                        question = cleanQuestion,
                        fallbackNotice = "${err.message ?: "BYOK request failed"} — showing offline clause search."
                    )
                }
            )
        }

        // Tier 1 Managed Cloud (Gemini via Firebase AI Logic)
        val cloudResult = managedCloudAnalyzer.answerQuestion(
            contractTitle = contract.title,
            userRole = contract.userRole.displayName,
            language = settings.outputLanguage,
            preparedContractText = preparedText,
            question = cleanQuestion
        )
        return cloudResult.fold(
            onSuccess = { output ->
                parseAiQaReply(
                    raw = output.rawJson,
                    question = cleanQuestion,
                    engineLabel = output.modelUsedLabel
                )
            },
            onFailure = { err ->
                OfflineContractQaEngine.answerQuestion(
                    contractText = contract.rawText,
                    question = cleanQuestion,
                    fallbackNotice = "${err.message ?: "Cloud AI unavailable"} — answered via offline clause search."
                )
            }
        )
    }

    private fun parseAiQaReply(
        raw: String,
        question: String,
        engineLabel: String
    ): ContractQaAnswer {
        val trimmed = raw.trim()
        val jsonCandidate = run {
            val start = trimmed.indexOf('{')
            val end = trimmed.lastIndexOf('}')
            if (start >= 0 && end > start) trimmed.substring(start, end + 1) else null
        }

        if (jsonCandidate != null) {
            runCatching {
                val obj = JSONObject(jsonCandidate)
                val answer = obj.optString("answer", "").trim()
                val quotesArr = obj.optJSONArray("supportingQuotes") ?: JSONArray()
                val quotes = (0 until quotesArr.length())
                    .mapNotNull { idx -> quotesArr.optString(idx).trim().takeIf { it.isNotBlank() } }
                    .take(3)
                if (answer.isNotBlank()) {
                    return ContractQaAnswer(
                        question = question,
                        answerText = answer,
                        supportingQuotes = quotes,
                        engineUsedLabel = engineLabel
                    )
                }
            }
        }

        // Graceful fallback if custom/local model answered in plain text
        return ContractQaAnswer(
            question = question,
            answerText = trimmed.take(2000),
            supportingQuotes = emptyList(),
            engineUsedLabel = engineLabel
        )
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
