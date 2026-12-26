package com.example.data.local

import com.example.domain.model.ClauseFinding
import com.example.domain.model.ClauseTriageStatus
import com.example.domain.model.ContractLifecycleStatus
import com.example.domain.model.ContractReport
import com.example.domain.model.ContractType
import com.example.domain.model.EntityKind
import com.example.domain.model.ExtractedEntity
import com.example.domain.model.FindingSeverity
import com.example.domain.model.FindingSource
import com.example.domain.model.OverallRiskLevel
import com.example.domain.rules.DeterministicRulesEngine
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object ReportJsonSerializer {

    fun toJson(report: ContractReport): String {
        val root = JSONObject().apply {
            put("overallRiskLevel", report.overallRiskLevel.name)
            put("detectedType", report.detectedType.name)
            put("plainEnglishSummary", report.plainEnglishSummary)
            put("engineUsedLabel", report.engineUsedLabel)
            put("fallbackNotice", report.fallbackNotice ?: "")
            put("redactedCount", report.redactedCount)
            put("analyzedAtEpochMs", report.analyzedAtEpochMs)
            put("aiOutputIsSimplifiedFallback", report.aiOutputIsSimplifiedFallback)
            put("lifecycleStatus", report.lifecycleStatus.name)

            val findingsArr = JSONArray()
            report.findings.forEach { f ->
                findingsArr.put(
                    JSONObject().apply {
                        put("id", f.id)
                        put("title", f.title)
                        put("severity", f.severity.name)
                        put("category", f.category)
                        put("plainEnglishExplanation", f.plainEnglishExplanation)
                        put("whyItMatters", f.whyItMatters)
                        put("exactQuote", f.exactQuote)
                        put("quoteVerified", f.quoteVerified)
                        put("suggestedPushback", f.suggestedPushback)
                        put("source", f.source.name)
                        put("isFlaggedByUser", f.isFlaggedByUser)
                        put("triageStatus", f.triageStatus.name)
                        put("userNote", f.userNote)
                    }
                )
            }
            put("findings", findingsArr)

            val entitiesArr = JSONArray()
            report.entities.forEach { e ->
                entitiesArr.put(
                    JSONObject().apply {
                        put("label", e.label)
                        put("value", e.value)
                        put("kind", e.kind.name)
                        put("contextSnippet", e.contextSnippet)
                        if (e.suggestedReminderDaysBefore != null) {
                            put("suggestedReminderDaysBefore", e.suggestedReminderDaysBefore)
                        }
                    }
                )
            }
            put("entities", entitiesArr)
        }
        return root.toString()
    }

    fun fromJson(jsonString: String): ContractReport {
        val root = JSONObject(jsonString)
        val findingsArr = root.optJSONArray("findings") ?: JSONArray()
        val findings = (0 until findingsArr.length()).map { i ->
            val obj = findingsArr.getJSONObject(i)
            ClauseFinding(
                id = obj.optString("id", UUID.randomUUID().toString()),
                title = obj.optString("title", "Clause Finding"),
                severity = runCatching { FindingSeverity.valueOf(obj.optString("severity")) }
                    .getOrDefault(FindingSeverity.WATCH_OUT),
                category = obj.optString("category", "General"),
                plainEnglishExplanation = obj.optString("plainEnglishExplanation", ""),
                whyItMatters = obj.optString("whyItMatters", ""),
                exactQuote = obj.optString("exactQuote", ""),
                quoteVerified = obj.optBoolean("quoteVerified", false),
                suggestedPushback = obj.optString("suggestedPushback", ""),
                source = runCatching { FindingSource.valueOf(obj.optString("source")) }
                    .getOrDefault(FindingSource.DETERMINISTIC_RULE),
                isFlaggedByUser = obj.optBoolean("isFlaggedByUser", false),
                triageStatus = runCatching { ClauseTriageStatus.valueOf(obj.optString("triageStatus")) }
                    .getOrDefault(ClauseTriageStatus.OPEN),
                userNote = obj.optString("userNote", "")
            )
        }

        val entitiesArr = root.optJSONArray("entities") ?: JSONArray()
        val entities = (0 until entitiesArr.length()).map { i ->
            val obj = entitiesArr.getJSONObject(i)
            ExtractedEntity(
                label = obj.optString("label", "Detail"),
                value = obj.optString("value", ""),
                kind = runCatching { EntityKind.valueOf(obj.optString("kind")) }
                    .getOrDefault(EntityKind.MONEY),
                contextSnippet = obj.optString("contextSnippet", ""),
                suggestedReminderDaysBefore = if (obj.has("suggestedReminderDaysBefore")) {
                    obj.optInt("suggestedReminderDaysBefore")
                } else null
            )
        }

        return ContractReport(
            overallRiskLevel = runCatching { OverallRiskLevel.valueOf(root.optString("overallRiskLevel")) }
                .getOrDefault(OverallRiskLevel.MODERATE),
            detectedType = runCatching { ContractType.valueOf(root.optString("detectedType")) }
                .getOrDefault(ContractType.OTHER),
            plainEnglishSummary = root.optString("plainEnglishSummary", ""),
            findings = findings,
            entities = entities,
            engineUsedLabel = root.optString("engineUsedLabel", "Offline Rules"),
            fallbackNotice = root.optString("fallbackNotice", "").ifBlank { null },
            redactedCount = root.optInt("redactedCount", 0),
            analyzedAtEpochMs = root.optLong("analyzedAtEpochMs", System.currentTimeMillis()),
            aiOutputIsSimplifiedFallback = root.optBoolean("aiOutputIsSimplifiedFallback", false),
            lifecycleStatus = runCatching {
                ContractLifecycleStatus.valueOf(root.optString("lifecycleStatus"))
            }.getOrDefault(ContractLifecycleStatus.DRAFT)
        )
    }

    /**
     * Parses structured AI JSON output directly (for Gemini responseSchema) OR repairs/extracts
     * JSON for custom BYOK models (and degrades gracefully to a readable Simplified View if a
     * local/custom model ignores JSON formatting).
     */
    fun parseAiOutputToReport(
        rawAiOutput: String,
        sourceTextForGrounding: String,
        baselineHeuristicReport: ContractReport,
        source: FindingSource,
        engineLabel: String,
        fallbackNotice: String? = null
    ): ContractReport {
        val parsedJson = tryParseDirectOrExtractJson(rawAiOutput)
        if (parsedJson != null) {
            return buildGroundedReportFromJson(
                json = parsedJson,
                sourceText = sourceTextForGrounding,
                baseline = baselineHeuristicReport,
                source = source,
                engineLabel = engineLabel,
                fallbackNotice = fallbackNotice
            )
        }

        // Graceful degradation: custom BYOK or small local model emitted plain text / Markdown
        val cleanText = rawAiOutput.trim()
        val simplifiedFinding = ClauseFinding(
            id = "ai_simplified_${UUID.randomUUID().toString().take(6)}",
            title = "AI Review Summary (Simplified View)",
            severity = FindingSeverity.WATCH_OUT,
            category = "AI Overview",
            plainEnglishExplanation = cleanText.take(1600),
            whyItMatters = "This custom model returned unstructured text instead of strict JSON. Your deterministic rule matches are preserved below.",
            exactQuote = "",
            quoteVerified = false,
            suggestedPushback = "Review the points above and cross-check with the rule-based findings below.",
            source = source
        )
        return baselineHeuristicReport.copy(
            plainEnglishSummary = cleanText.lines().firstOrNull { it.isNotBlank() }?.take(260)
                ?: baselineHeuristicReport.plainEnglishSummary,
            findings = listOf(simplifiedFinding) + baselineHeuristicReport.findings,
            engineUsedLabel = "$engineLabel (Simplified View)",
            fallbackNotice = fallbackNotice ?: "Custom model returned unstructured text; displaying readable summary alongside offline rules.",
            aiOutputIsSimplifiedFallback = true,
            analyzedAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun tryParseDirectOrExtractJson(raw: String): JSONObject? {
        val trimmed = raw.trim()
        // 1. Direct JSON parse (Gemini responseSchema always produces valid raw JSON)
        runCatching { return JSONObject(trimmed) }

        // 2. Lenient extraction for custom BYOK models that wrap JSON in text or fences
        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            val candidate = trimmed.substring(firstBrace, lastBrace + 1)
            runCatching { return JSONObject(candidate) }
        }
        return null
    }

    private fun buildGroundedReportFromJson(
        json: JSONObject,
        sourceText: String,
        baseline: ContractReport,
        source: FindingSource,
        engineLabel: String,
        fallbackNotice: String?
    ): ContractReport {
        val summary = json.optString("plainEnglishSummary").ifBlank { baseline.plainEnglishSummary }
        val riskLevel = when (json.optString("overallRiskLevel").uppercase()) {
            "HIGH" -> OverallRiskLevel.HIGH
            "LOW" -> OverallRiskLevel.LOW
            else -> OverallRiskLevel.MODERATE
        }
        val detectedType = runCatching {
            ContractType.valueOf(json.optString("detectedContractType").uppercase())
        }.getOrDefault(baseline.detectedType)

        val aiFindings = mutableListOf<ClauseFinding>()
        val findingsArr = json.optJSONArray("findings") ?: JSONArray()
        for (i in 0 until findingsArr.length()) {
            val obj = findingsArr.optJSONObject(i) ?: continue
            val severity = when (obj.optString("severity").uppercase()) {
                "RED_FLAG" -> FindingSeverity.RED_FLAG
                "MISSING_CLAUSE" -> FindingSeverity.MISSING_CLAUSE
                "INFO_SAFE" -> FindingSeverity.INFO_SAFE
                else -> FindingSeverity.WATCH_OUT
            }
            val quote = obj.optString("exactQuote", "").trim()
            val verified = if (severity == FindingSeverity.MISSING_CLAUSE) {
                false
            } else {
                DeterministicRulesEngine.verifyQuoteGrounding(sourceText, quote)
            }
            aiFindings.add(
                ClauseFinding(
                    id = "ai_${i}_${UUID.randomUUID().toString().take(6)}",
                    title = obj.optString("title", "Noteworthy Clause").trim(),
                    severity = severity,
                    category = obj.optString("category", "Contract Risk").trim(),
                    plainEnglishExplanation = obj.optString("plainEnglishExplanation", "").trim(),
                    whyItMatters = obj.optString("whyItMatters", "").trim(),
                    exactQuote = quote,
                    quoteVerified = verified,
                    suggestedPushback = obj.optString("suggestedPushback", "").trim(),
                    source = source
                )
            )
        }

        // Preserve any high-signal deterministic findings (e.g., prompt injection or uncaptured rules)
        // that the AI did not already cover
        val aiTitlesLower = aiFindings.map { "${it.title} ${it.category} ${it.exactQuote}".lowercase() }
        val nonDuplicateRules = baseline.findings.filter { rule ->
            rule.category == "Security Alert" || aiTitlesLower.none { aiText ->
                aiText.contains(rule.category.lowercase()) ||
                    (rule.exactQuote.length > 20 && aiText.contains(rule.exactQuote.take(25).lowercase()))
            }
        }

        val combinedFindings = (aiFindings + nonDuplicateRules).sortedByDescending { it.severity.weight }

        // Merge AI extracted financial/deadline entities with deterministic entities
        val aiEntities = mutableListOf<ExtractedEntity>()
        val entitiesArr = json.optJSONArray("moneyAndDeadlines") ?: JSONArray()
        for (i in 0 until entitiesArr.length()) {
            val obj = entitiesArr.optJSONObject(i) ?: continue
            val kind = when (obj.optString("kind").uppercase()) {
                "DEADLINE" -> EntityKind.DEADLINE
                "NOTICE_WINDOW" -> EntityKind.NOTICE_WINDOW
                "PERCENTAGE" -> EntityKind.PERCENTAGE
                else -> EntityKind.MONEY
            }
            val value = obj.optString("value", "").trim()
            if (value.isNotBlank()) {
                aiEntities.add(
                    ExtractedEntity(
                        label = obj.optString("label", kind.label).trim(),
                        value = value,
                        kind = kind,
                        contextSnippet = obj.optString("contextSnippet", "").trim(),
                        suggestedReminderDaysBefore = obj.optInt("suggestedReminderDaysBefore", -1)
                            .takeIf { it > 0 }
                    )
                )
            }
        }
        val mergedEntities = if (aiEntities.isNotEmpty()) aiEntities else baseline.entities

        return ContractReport(
            overallRiskLevel = riskLevel,
            detectedType = detectedType,
            plainEnglishSummary = summary,
            findings = combinedFindings,
            entities = mergedEntities,
            engineUsedLabel = engineLabel,
            fallbackNotice = fallbackNotice,
            redactedCount = baseline.redactedCount,
            analyzedAtEpochMs = System.currentTimeMillis()
        )
    }
}
