package com.example.domain.redline

import com.example.domain.model.ClauseFinding
import com.example.domain.model.FindingSeverity
import com.example.domain.model.UserRole

data class RevisionDraftPreview(
    val suggestedTitle: String,
    val revisedText: String,
    val appliedInlineCount: Int,
    val appendedAddendaCount: Int
) {
    val totalAppliedCount: Int get() = appliedInlineCount + appendedAddendaCount
}

object ContractRevisionEngine {

    private val VERSION_SUFFIX_REGEX = Regex("""\s*\(v(\d+)\)\s*$""", RegexOption.IGNORE_CASE)

    fun buildRevisionTitle(originalTitle: String): String {
        val clean = originalTitle.trim().ifBlank { "Contract" }
        val match = VERSION_SUFFIX_REGEX.find(clean)
        return if (match != null) {
            val nextVer = (match.groupValues[1].toIntOrNull() ?: 1) + 1
            clean.substring(0, match.range.first).trimEnd() + " (v$nextVer)"
        } else {
            "$clean (v2)"
        }
    }

    fun buildRevisedDraft(
        originalText: String,
        contractTitle: String,
        userRole: UserRole,
        findingsToApply: List<ClauseFinding>
    ): RevisionDraftPreview {
        var workingText = originalText.trim()
        var inlineCount = 0
        val addenda = mutableListOf<String>()

        findingsToApply.forEach { finding ->
            val suggestion = ClauseRedlineEngine.generateRedline(finding, userRole)
            val quote = finding.exactQuote.trim()
            val canReplaceInline = quote.length >= 12 &&
                finding.severity != FindingSeverity.MISSING_CLAUSE &&
                workingText.contains(quote, ignoreCase = true)

            if (canReplaceInline) {
                val idx = workingText.indexOf(quote, ignoreCase = true)
                if (idx >= 0) {
                    workingText = workingText.substring(0, idx) +
                        suggestion.fairRewrite +
                        workingText.substring(idx + quote.length)
                    inlineCount += 1
                } else {
                    addenda.add("${finding.title}:\n${suggestion.fairRewrite}")
                }
            } else {
                addenda.add("${finding.title}:\n${suggestion.fairRewrite}")
            }
        }

        val finalBody = if (addenda.isEmpty()) {
            workingText
        } else {
            val header = "--- PROPOSED PROTECTIVE ADDENDA ---"
            buildString {
                append(workingText)
                if (!workingText.contains(header)) {
                    appendLine()
                    appendLine()
                    appendLine(header)
                } else {
                    appendLine()
                    appendLine()
                }
                val startIdx = if (workingText.contains(header)) {
                    Regex("""(?m)^\d+\.\s""").findAll(workingText.substringAfter(header)).count() + 1
                } else 1
                addenda.forEachIndexed { idx, block ->
                    appendLine("${startIdx + idx}. $block")
                    if (idx < addenda.lastIndex) appendLine()
                }
            }.trimEnd()
        }

        return RevisionDraftPreview(
            suggestedTitle = buildRevisionTitle(contractTitle),
            revisedText = finalBody,
            appliedInlineCount = inlineCount,
            appendedAddendaCount = addenda.size
        )
    }

    fun buildCleanRevisedExportText(
        title: String,
        revisedBody: String,
        appliedRewritesCount: Int
    ): String = buildString {
        appendLine(title.trim())
        if (appliedRewritesCount > 0) {
            appendLine("[Clean Revised Draft · $appliedRewritesCount Fair Clause Revision(s) Applied]")
        } else {
            appendLine("[Clean Revised Draft]")
        }
        appendLine("=".repeat(52))
        appendLine()
        appendLine(revisedBody.trim())
        appendLine()
        appendLine("-".repeat(52))
        appendLine("Prepared with FinePrint (Informational draft — review before signing).")
    }
}
