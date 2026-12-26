package com.example.domain.rules

import com.example.domain.model.ClauseFinding
import com.example.domain.model.ContractType
import com.example.domain.model.EntityKind
import com.example.domain.model.ExtractedEntity
import com.example.domain.model.FindingSeverity
import com.example.domain.model.FindingSource
import com.example.domain.model.UserRole

internal object ContractEntityAndMissingExtractor {

    fun detectMissingProtections(
        text: String,
        type: ContractType,
        role: UserRole
    ): List<ClauseFinding> {
        val lower = text.lowercase()
        val missing = mutableListOf<ClauseFinding>()

        when (type) {
            ContractType.LEASE -> {
                if (!lower.contains("return") || !lower.contains("deposit")) {
                    missing.add(
                        missingFinding(
                            "missing_deposit_return",
                            "No Clear Security Deposit Return Timeline",
                            "The lease does not specify how many days after move-out your deposit must be returned.",
                            "Without an explicit timeline and itemized statement rule, recovering your deposit can drag on for months.",
                            "Could we add a line stating the security deposit will be returned within 21–30 days of move-out with an itemized statement for any deductions?"
                        )
                    )
                }
                if (!lower.contains("24 hour") && !lower.contains("24-hour") && !lower.contains("advance notice")) {
                    missing.add(
                        missingFinding(
                            "missing_entry_notice",
                            "No Advance Notice Rule for Landlord Entry",
                            "No specific advance notice window (such as 24 hours) appears for landlord visits.",
                            "Explicit notice windows protect your privacy in non-emergency situations.",
                            "Could we add standard 24-hour advance written notice for non-emergency landlord entry?"
                        )
                    )
                }
            }
            ContractType.FREELANCE -> {
                if (role == UserRole.FREELANCER && !lower.contains("late fee") && !lower.contains("interest")) {
                    missing.add(
                        missingFinding(
                            "missing_late_fee",
                            "No Late-Payment Protection for Contractor",
                            "There is no late-payment interest or work-pause right if the client pays overdue invoices late.",
                            "Without a late-payment clause, you have little leverage when invoices slip past their due date.",
                            "Could we add a standard 1.5% monthly late fee on overdue invoices and the right to pause work if an invoice is more than 15 days past due?"
                        )
                    )
                }
                if (role == UserRole.FREELANCER && !lower.contains("kill fee") && !lower.contains("work completed")) {
                    missing.add(
                        missingFinding(
                            "missing_kill_fee",
                            "No Kill Fee / Payment for Completed Work",
                            "The agreement doesn't guarantee payment for work already completed if the client cancels mid-project.",
                            "If the client cancels halfway through, you should be paid for completed milestones and reserved time.",
                            "Let's add a clause confirming that if the project is canceled early, all completed milestones and hours worked to date are payable."
                        )
                    )
                }
            }
            ContractType.GYM -> {
                if (!lower.contains("freeze") && !lower.contains("medical") && !lower.contains("relocat")) {
                    missing.add(
                        missingFinding(
                            "missing_gym_hardship",
                            "No Medical or Relocation Freeze/Exit Clause",
                            "No clause lets you freeze or cancel if you are injured, ill, or move far away.",
                            "Without a hardship exception, you remain billed even if you physically cannot use the gym.",
                            "Can you confirm in writing how medical freezes and relocations over 25 miles are handled?"
                        )
                    )
                }
            }
            ContractType.EMPLOYMENT -> {
                if (!lower.contains("severance")) {
                    missing.add(
                        missingFinding(
                            "missing_severance",
                            "No Severance or Notice-Pay Terms Specified",
                            "The offer does not mention any severance or pay-in-lieu if terminated without cause.",
                            "Clarifying expectations upfront prevents unpleasant surprises during layoffs or restructuring.",
                            "Could you share the standard notice or severance policy if a role ends without cause?"
                        )
                    )
                }
                if (!lower.contains("prior inventions") && !lower.contains("exhibit")) {
                    missing.add(
                        missingFinding(
                            "missing_prior_ip_schedule",
                            "No Prior Inventions / Side-Project Schedule",
                            "Missing an attached exhibit where you can list pre-existing apps, repos, or projects you already own.",
                            "Without listing prior work before day one, ownership lines can blur later.",
                            "Could I attach a short Prior Inventions list before signing so my existing personal projects remain clearly carved out?"
                        )
                    )
                }
            }
            ContractType.NDA -> {
                if (!lower.contains("publicly available") && !lower.contains("independently developed")) {
                    missing.add(
                        missingFinding(
                            "missing_nda_carveouts",
                            "Missing Standard NDA Carve-Outs",
                            "Does not clearly exclude publicly available information or things you independently knew beforehand.",
                            "Without standard exclusions, you could be blamed for disclosing common industry knowledge.",
                            "Let's add standard exclusions for information that becomes public or was already known or independently developed."
                        )
                    )
                }
            }
            ContractType.LOAN -> {
                if (!lower.contains("grace period")) {
                    missing.add(
                        missingFinding(
                            "missing_loan_grace_period",
                            "No Explicit Payment Grace Period Listed",
                            "No grace period appears between the due date and late-fee/default triggers.",
                            "A weekend or bank holiday delay could immediately count as a late payment.",
                            "Could you confirm whether there is a 5–10 day grace period before late fees or credit reporting occur?"
                        )
                    )
                }
            }
            else -> Unit
        }
        return missing
    }

    private fun missingFinding(
        id: String,
        title: String,
        explanation: String,
        why: String,
        pushback: String
    ) = ClauseFinding(
        id = id,
        title = title,
        severity = FindingSeverity.MISSING_CLAUSE,
        category = "Missing Protection",
        plainEnglishExplanation = explanation,
        whyItMatters = why,
        exactQuote = "",
        quoteVerified = false,
        suggestedPushback = pushback,
        source = FindingSource.DETERMINISTIC_RULE
    )

    fun extractEntities(text: String): List<ExtractedEntity> {
        val result = mutableListOf<ExtractedEntity>()
        val seen = HashSet<String>()

        val moneyRegex = Regex("""\$\s?\d{1,3}(?:,\d{3})*(?:\.\d{2})?(?:\s*/\s*(?:mo|month|yr|year|hr|hour))?""")
        moneyRegex.findAll(text).take(10).forEach { m ->
            val value = m.value.trim()
            if (seen.add("M:$value")) {
                val snippet = DeterministicRulesEngine.extractSentenceAround(text, m.range.first, m.range.last)
                result.add(ExtractedEntity(inferMoneyLabel(snippet), value, EntityKind.MONEY, snippet))
            }
        }

        val noticeRegex = Regex("""(?i)\b(\d{1,3})[\s-]+(?:calendar\s+|business\s+)?days?(?:\s+(?:prior|advance|written\s+notice|notice|before))""")
        noticeRegex.findAll(text).take(6).forEach { m ->
            val value = m.value.trim()
            val days = m.groupValues[1].toIntOrNull()
            if (seen.add("N:${value.lowercase()}")) {
                val snippet = DeterministicRulesEngine.extractSentenceAround(text, m.range.first, m.range.last)
                result.add(
                    ExtractedEntity(
                        label = "Notice / Cancellation Window",
                        value = value,
                        kind = EntityKind.NOTICE_WINDOW,
                        contextSnippet = snippet,
                        suggestedReminderDaysBefore = days
                    )
                )
            }
        }

        val dateRegex = Regex("""(?i)\b(?:(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\s+\d{1,2},?\s+\d{4}|\d{1,2}/\d{1,2}/\d{4})\b""")
        dateRegex.findAll(text).take(6).forEach { m ->
            val value = m.value.trim()
            if (seen.add("D:${value.lowercase()}")) {
                val snippet = DeterministicRulesEngine.extractSentenceAround(text, m.range.first, m.range.last)
                result.add(
                    ExtractedEntity(
                        label = inferDateLabel(snippet),
                        value = value,
                        kind = EntityKind.DEADLINE,
                        contextSnippet = snippet,
                        suggestedReminderDaysBefore = 30
                    )
                )
            }
        }

        val percentRegex = Regex("""\b\d{1,2}(?:\.\d{1,2})?%""")
        percentRegex.findAll(text).take(6).forEach { m ->
            val value = m.value.trim()
            if (seen.add("P:$value")) {
                val snippet = DeterministicRulesEngine.extractSentenceAround(text, m.range.first, m.range.last)
                result.add(ExtractedEntity("Rate / Fee Percentage", value, EntityKind.PERCENTAGE, snippet))
            }
        }

        return result
    }

    private fun inferMoneyLabel(snippet: String): String {
        val lower = snippet.lowercase()
        return when {
            "deposit" in lower -> "Security Deposit"
            "rent" in lower -> "Monthly Rent"
            "termination" in lower || "cancel" in lower || "buyout" in lower -> "Cancellation / Exit Fee"
            "late" in lower -> "Late Payment Fee"
            "annual" in lower || "enhancement" in lower -> "Annual Surcharge"
            "clean" in lower -> "Cleaning Fee"
            "dues" in lower || "membership" in lower -> "Membership Dues"
            else -> "Financial Amount"
        }
    }

    private fun inferDateLabel(snippet: String): String {
        val lower = snippet.lowercase()
        return when {
            "renew" in lower -> "Auto-Renewal Date"
            "end" in lower || "expir" in lower || "terminat" in lower -> "Term Expiration Date"
            "start" in lower || "commence" in lower || "effective" in lower -> "Effective / Start Date"
            "due" in lower -> "Payment Due Date"
            else -> "Key Contract Date"
        }
    }
}
