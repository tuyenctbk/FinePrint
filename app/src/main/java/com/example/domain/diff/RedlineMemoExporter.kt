package com.example.domain.diff

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.domain.privacy.LocalPiiRedactor
import com.example.domain.readiness.SignReadinessEvaluator
import java.io.File
import java.util.Locale

data class RedlineMemoOptions(
    val redactPii: Boolean = true,
    val includeClauseChanges: Boolean = true,
    val includeTextDiffs: Boolean = true,
    val maxDiffLines: Int = 80
)

/**
 * Formats and exports a clean, shareable Redline Comparison Memo from two contract drafts.
 */
object RedlineMemoExporter {

    fun buildMemo(
        comparison: ContractComparisonResult,
        options: RedlineMemoOptions = RedlineMemoOptions()
    ): String {
        fun clean(text: String): String =
            if (options.redactPii && text.isNotBlank()) LocalPiiRedactor.redact(text).redactedText else text

        val baselineReadiness = SignReadinessEvaluator.evaluate(comparison.baseline.report)
        val revisedReadiness = SignReadinessEvaluator.evaluate(comparison.revised.report)
        val scoreChangeText = when {
            comparison.scoreDelta < 0 -> "${comparison.scoreDelta} risk pts (Safer)"
            comparison.scoreDelta > 0 -> "+${comparison.scoreDelta} risk pts (Higher risk)"
            else -> "0 risk pts (Unchanged)"
        }

        return buildString {
            appendLine("REDLINE COMPARISON MEMO")
            appendLine("=".repeat(32))
            appendLine(
                "Draft A (Baseline): ${clean(comparison.baseline.title)} " +
                    "(${comparison.baseline.contractType.displayName}) · " +
                    "Risk: ${comparison.baseline.report.overallRiskLevel.label} · " +
                    "Readiness: ${baselineReadiness.score}/100"
            )
            appendLine(
                "Draft B (Revised):  ${clean(comparison.revised.title)} " +
                    "(${comparison.revised.contractType.displayName}) · " +
                    "Risk: ${comparison.revised.report.overallRiskLevel.label} · " +
                    "Readiness: ${revisedReadiness.score}/100"
            )
            appendLine(
                "Risk Delta: $scoreChangeText · " +
                    "Resolved: ${comparison.resolvedCount} · " +
                    "New Risks: ${comparison.newRiskCount} · " +
                    "Line Changes: +${comparison.addedLinesCount}/-${comparison.removedLinesCount}"
            )

            if (options.includeClauseChanges) {
                val resolved = comparison.findingDiffs.filter { it.status == FindingDiffStatus.RESOLVED }
                val attention = comparison.findingDiffs.filter {
                    it.status == FindingDiffStatus.NEW_RISK || it.status == FindingDiffStatus.SEVERITY_CHANGED
                }

                appendLine()
                appendLine("CLAUSE RISK SUMMARY")
                appendLine("-".repeat(24))
                if (resolved.isNotEmpty()) {
                    appendLine("Resolved / Removed in Draft B (${resolved.size}):")
                    resolved.forEach { item ->
                        val sev = item.baselineFinding?.severity?.label ?: "Clause"
                        appendLine("  [RESOLVED] ${item.title} ($sev)")
                    }
                } else {
                    appendLine("Resolved / Removed in Draft B: None")
                }

                if (attention.isNotEmpty()) {
                    appendLine()
                    appendLine("New or Shifted Risks (${attention.size}):")
                    attention.forEach { item ->
                        val statusTag = when (item.status) {
                            FindingDiffStatus.NEW_RISK -> "NEW RISK"
                            FindingDiffStatus.SEVERITY_CHANGED -> {
                                val from = item.baselineFinding?.severity?.label ?: "?"
                                val to = item.revisedFinding?.severity?.label ?: "?"
                                "SHIFTED $from -> $to"
                            }
                            else -> item.status.label
                        }
                        appendLine("  [$statusTag] ${item.title}")
                        val detail = item.revisedFinding?.suggestedPushback?.takeIf { it.isNotBlank() }
                            ?: item.revisedFinding?.plainEnglishExplanation.orEmpty()
                        if (detail.isNotBlank()) {
                            appendLine("    Note: ${clean(detail)}")
                        }
                    }
                }
            }

            if (options.includeTextDiffs) {
                val changedLines = comparison.lineDiffs.filter { it.kind != LineDiffKind.UNCHANGED }
                appendLine()
                appendLine("LINE-BY-LINE WORDING DIFF (${changedLines.size} changed line${if (changedLines.size == 1) "" else "s"})")
                appendLine("-".repeat(24))
                if (changedLines.isEmpty()) {
                    appendLine("No wording differences detected between Draft A and Draft B.")
                } else {
                    val shown = changedLines.take(options.maxDiffLines)
                    shown.forEach { line ->
                        val prefix = if (line.kind == LineDiffKind.ADDED) "+ " else "- "
                        appendLine("$prefix${clean(line.text)}")
                    }
                    if (changedLines.size > shown.size) {
                        appendLine("... (${changedLines.size - shown.size} additional changed lines omitted)")
                    }
                }
            }

            appendLine()
            append("Generated offline by FinePrint. Informational summary only — not legal advice.")
        }
    }

    fun exportMemoFileToCache(
        context: Context,
        comparison: ContractComparisonResult,
        memoText: String
    ): Uri {
        val safeTitle = comparison.revised.title.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "redline" }
        val fileName = "fineprint_redline_${safeTitle}_${System.currentTimeMillis()}.txt"
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val outFile = File(dir, fileName)
        outFile.writeText(memoText, Charsets.UTF_8)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    }

    fun shareMemoText(context: Context, subject: String, memoText: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, memoText)
        }
        context.startActivity(Intent.createChooser(intent, "Share Redline Memo"))
    }
}
