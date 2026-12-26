package com.example.domain.rules

import com.example.domain.model.ClauseFinding
import com.example.domain.model.ContractReport
import com.example.domain.model.ContractType
import com.example.domain.model.CustomRedFlagRule
import com.example.domain.model.ExtractedEntity
import com.example.domain.model.FindingSeverity
import com.example.domain.model.FindingSource
import com.example.domain.model.OverallRiskLevel
import com.example.domain.model.RiskSensitivity
import com.example.domain.model.UserRole
import java.util.UUID

/**
 * Tier 4 Deterministic Legal Heuristics & Entity Extractor (42+ rules + missing-clause checks).
 * Runs 100% offline in <150ms, provides instant feedback before cloud AI completes,
 * powers strict air-gapped zero-AI mode, and is immune to indirect prompt injection.
 */
object DeterministicRulesEngine {

    private val rules: List<ClauseRule> get() = BuiltInClauseRules.rules

    val ruleCount: Int get() = rules.size

    fun detectContractType(text: String): ContractType {
        val lower = text.lowercase()
        return when {
            listOf("landlord", "tenant", "premises", "security deposit", "monthly rent").count { it in lower } >= 2 -> ContractType.LEASE
            listOf("gym", "fitness", "membership", "club", "freeze fee", "personal training").count { it in lower } >= 2 -> ContractType.GYM
            listOf("contractor", "freelance", "deliverables", "statement of work", "work made for hire", "invoice").count { it in lower } >= 2 -> ContractType.FREELANCE
            listOf("employer", "employee", "salary", "at-will", "probationary", "severance").count { it in lower } >= 2 -> ContractType.EMPLOYMENT
            listOf("confidential information", "non-disclosure", "receiving party", "disclosing party").count { it in lower } >= 2 -> ContractType.NDA
            listOf("apr", "borrower", "lender", "principal", "promissory").count { it in lower } >= 2 -> ContractType.LOAN
            listOf("terms of service", "software as a service", "subscription", "uptime").count { it in lower } >= 2 -> ContractType.SAAS_TOS
            else -> ContractType.OTHER
        }
    }

    fun analyze(
        rawText: String,
        requestedType: ContractType,
        userRole: UserRole,
        sensitivity: RiskSensitivity,
        customWatchlist: List<String> = emptyList(),
        redactedCount: Int = 0,
        customRules: List<CustomRedFlagRule> = emptyList()
    ): ContractReport {
        val detectedType = if (requestedType == ContractType.AUTO_DETECT) {
            detectContractType(rawText)
        } else {
            requestedType
        }

        val findings = mutableListOf<ClauseFinding>()

        for (rule in rules) {
            if (sensitivity == RiskSensitivity.CRITICAL_ONLY && rule.severity != FindingSeverity.RED_FLAG) {
                continue
            }
            val match = rule.pattern.find(rawText)
            if (match != null) {
                val quote = extractSentenceAround(rawText, match.range.first, match.range.last)
                findings.add(
                    ClauseFinding(
                        id = "${rule.id}_${UUID.randomUUID().toString().take(6)}",
                        title = rule.title,
                        severity = rule.severity,
                        category = rule.category,
                        plainEnglishExplanation = rule.plainEnglish,
                        whyItMatters = rule.whyItMatters,
                        exactQuote = quote,
                        quoteVerified = true,
                        suggestedPushback = rule.pushback,
                        source = FindingSource.DETERMINISTIC_RULE
                    )
                )
            }
        }

        // Custom user watchlist keywords
        for (term in customWatchlist.map { it.trim() }.filter { it.length >= 2 }) {
            val regex = Regex("""(?i)\b${Regex.escape(term)}\b""")
            val match = regex.find(rawText)
            if (match != null) {
                val quote = extractSentenceAround(rawText, match.range.first, match.range.last)
                findings.add(
                    ClauseFinding(
                        id = "watchlist_${term.lowercase().replace(" ", "_")}",
                        title = "Watchlist Match: \"$term\"",
                        severity = FindingSeverity.WATCH_OUT,
                        category = "Custom Watchlist",
                        plainEnglishExplanation = "Your custom watchlist topic \"$term\" appears directly in this agreement.",
                        whyItMatters = "Review the surrounding clause carefully to verify it aligns with your expectations.",
                        exactQuote = quote,
                        quoteVerified = true,
                        suggestedPushback = "Could we review and clarify the terms around \"$term\" before I sign?",
                        source = FindingSource.DETERMINISTIC_RULE
                    )
                )
            } else if (sensitivity != RiskSensitivity.CRITICAL_ONLY) {
                findings.add(
                    ClauseFinding(
                        id = "watchlist_missing_${term.lowercase().replace(" ", "_")}",
                        title = "Watchlist Topic Not Found: \"$term\"",
                        severity = FindingSeverity.MISSING_CLAUSE,
                        category = "Custom Watchlist",
                        plainEnglishExplanation = "This contract does not mention \"$term\".",
                        whyItMatters = "If \"$term\" was promised verbally, it is not enforceable unless added in writing.",
                        exactQuote = "",
                        quoteVerified = false,
                        suggestedPushback = "Before signing, could we add a brief clause confirming our agreement regarding $term?",
                        source = FindingSource.DETERMINISTIC_RULE
                    )
                )
            }
        }

        // User-defined custom offline red-flag rules
        for (customRule in customRules) {
            if (!customRule.enabled) continue
            if (sensitivity == RiskSensitivity.CRITICAL_ONLY && customRule.severity != FindingSeverity.RED_FLAG) {
                continue
            }
            val keywords = customRule.parsedKeywords()
            if (keywords.isEmpty()) continue
            var matchedMatch: MatchResult? = null
            var matchedKeyword = ""
            for (keyword in keywords) {
                val regex = Regex("""(?i)\b${Regex.escape(keyword)}\b""")
                val candidate = regex.find(rawText)
                if (candidate != null) {
                    matchedMatch = candidate
                    matchedKeyword = keyword
                    break
                }
            }
            if (matchedMatch != null) {
                val quote = extractSentenceAround(rawText, matchedMatch.range.first, matchedMatch.range.last)
                val pushbackText = customRule.suggestedPushback.trim().ifBlank {
                    "Could we revise or clarify the language mentioning \"$matchedKeyword\" before signing?"
                }
                findings.add(
                    ClauseFinding(
                        id = "custom_rule_${customRule.id}",
                        title = customRule.title.ifBlank { "Custom Rule: $matchedKeyword" },
                        severity = customRule.severity,
                        category = "Custom Rule",
                        plainEnglishExplanation = "Your custom offline rule matched keyword \"$matchedKeyword\" in this document.",
                        whyItMatters = "Flagged according to your personal negotiation checklist (runs 100% offline).",
                        exactQuote = quote,
                        quoteVerified = true,
                        suggestedPushback = pushbackText,
                        source = FindingSource.DETERMINISTIC_RULE
                    )
                )
            }
        }

        // Missing protection checks by contract type & role
        if (sensitivity != RiskSensitivity.CRITICAL_ONLY) {
            findings.addAll(ContractEntityAndMissingExtractor.detectMissingProtections(rawText, detectedType, userRole))
        }

        val entities = extractEntities(rawText)
        val sortedFindings = findings.sortedByDescending { it.severity.weight }
        val redFlags = sortedFindings.count { it.severity == FindingSeverity.RED_FLAG }
        val watchOuts = sortedFindings.count { it.severity == FindingSeverity.WATCH_OUT }
        val missing = sortedFindings.count { it.severity == FindingSeverity.MISSING_CLAUSE }

        val riskLevel = when {
            redFlags >= 2 -> OverallRiskLevel.HIGH
            redFlags == 1 || watchOuts >= 2 -> OverallRiskLevel.MODERATE
            else -> OverallRiskLevel.LOW
        }

        val summary = buildString {
            append("Offline engine (${rules.size} legal heuristic rules) identified ")
            if (redFlags == 0 && watchOuts == 0 && missing == 0) {
                append("no high-risk rule triggers in this ${detectedType.displayName.lowercase()}. ")
                append("Still review all dollar figures and dates carefully—or run an AI Deep Scan for nuanced wording.")
            } else {
                append("$redFlags red flag${if (redFlags == 1) "" else "s"}, ")
                append("$watchOuts watch-out${if (watchOuts == 1) "" else "s"}, and ")
                append("$missing missing protection${if (missing == 1) "" else "s"} ")
                append("from your perspective as ${userRole.displayName}.")
            }
        }

        return ContractReport(
            overallRiskLevel = riskLevel,
            detectedType = detectedType,
            plainEnglishSummary = summary,
            findings = sortedFindings,
            entities = entities,
            engineUsedLabel = "Tier 4 · Offline Rules (${rules.size} Rules)",
            redactedCount = redactedCount
        )
    }

    fun extractEntities(text: String): List<ExtractedEntity> =
        ContractEntityAndMissingExtractor.extractEntities(text)

    fun extractSentenceAround(text: String, start: Int, end: Int): String {
        val safeStart = start.coerceIn(0, text.length)
        val safeEnd = end.coerceIn(safeStart, text.length)

        var s = safeStart
        while (s > 0 && text[s - 1] != '.' && text[s - 1] != '\n' && safeStart - s < 140) {
            s--
        }
        var e = safeEnd
        while (e < text.length && text[e] != '.' && text[e] != '\n' && e - safeEnd < 180) {
            e++
        }
        if (e < text.length && text[e] == '.') e++
        return text.substring(s, e).trim().replace(Regex("\\s+"), " ")
    }

    fun verifyQuoteGrounding(sourceText: String, quote: String): Boolean {
        val cleanQuote = quote.trim().lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ")
        if (cleanQuote.length < 12) return false
        val cleanSource = sourceText.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ")
        if (cleanSource.contains(cleanQuote)) return true

        val quoteWords = cleanQuote.split(" ").filter { it.length >= 4 }
        if (quoteWords.size < 3) return false
        val matched = quoteWords.count { cleanSource.contains(it) }
        return matched.toFloat() / quoteWords.size.toFloat() >= 0.70f
    }
}
