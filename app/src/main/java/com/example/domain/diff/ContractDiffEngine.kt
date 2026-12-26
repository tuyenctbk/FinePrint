package com.example.domain.diff

import com.example.data.local.SavedContract
import com.example.domain.model.ClauseFinding
import com.example.domain.model.FindingSeverity
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class FindingDiffStatus(val label: String) {
    RESOLVED("Resolved / Removed"),
    NEW_RISK("New in Draft B"),
    SEVERITY_CHANGED("Severity Changed"),
    UNCHANGED("Still Present")
}

data class FindingDiffItem(
    val status: FindingDiffStatus,
    val title: String,
    val category: String,
    val baselineFinding: ClauseFinding?,
    val revisedFinding: ClauseFinding?
)

enum class LineDiffKind {
    UNCHANGED,
    ADDED,
    REMOVED
}

data class TextDiffLine(
    val kind: LineDiffKind,
    val text: String,
    val baselineLineNo: Int?,
    val revisedLineNo: Int?
)

data class ContractComparisonResult(
    val baseline: SavedContract,
    val revised: SavedContract,
    val redFlagDelta: Int,
    val watchOutDelta: Int,
    val missingDelta: Int,
    val totalRiskScoreBaseline: Int,
    val totalRiskScoreRevised: Int,
    val findingDiffs: List<FindingDiffItem>,
    val lineDiffs: List<TextDiffLine>,
    val addedLinesCount: Int,
    val removedLinesCount: Int
) {
    val resolvedCount: Int get() = findingDiffs.count { it.status == FindingDiffStatus.RESOLVED }
    val newRiskCount: Int get() = findingDiffs.count { it.status == FindingDiffStatus.NEW_RISK }
    val changedCount: Int get() = findingDiffs.count { it.status == FindingDiffStatus.SEVERITY_CHANGED }
    val unchangedCount: Int get() = findingDiffs.count { it.status == FindingDiffStatus.UNCHANGED }
    val scoreDelta: Int get() = totalRiskScoreRevised - totalRiskScoreBaseline
}

/**
 * Pure Kotlin deterministic diff engine comparing two contract drafts offline.
 * Surfaces resolved/removed traps, newly introduced risks, severity shifts,
 * and a clean line-by-line clause text diff (Added / Removed / Unchanged).
 */
object ContractDiffEngine {

    private const val MAX_LCS_LINES = 260

    fun compare(baseline: SavedContract, revised: SavedContract): ContractComparisonResult {
        val baseFindings = baseline.report.findings
        val revFindings = revised.report.findings

        val matchedRevisedIndices = mutableSetOf<Int>()
        val diffItems = mutableListOf<FindingDiffItem>()

        for (bf in baseFindings) {
            val matchIdx = revFindings.indices
                .filterNot { it in matchedRevisedIndices }
                .maxByOrNull { idx -> findingSimilarity(bf, revFindings[idx]) }

            val bestScore = matchIdx?.let { findingSimilarity(bf, revFindings[it]) } ?: 0.0
            if (matchIdx != null && bestScore >= 0.45) {
                val rf = revFindings[matchIdx]
                matchedRevisedIndices.add(matchIdx)
                val status = if (bf.severity != rf.severity) {
                    FindingDiffStatus.SEVERITY_CHANGED
                } else {
                    FindingDiffStatus.UNCHANGED
                }
                diffItems.add(
                    FindingDiffItem(
                        status = status,
                        title = rf.title,
                        category = rf.category,
                        baselineFinding = bf,
                        revisedFinding = rf
                    )
                )
            } else {
                diffItems.add(
                    FindingDiffItem(
                        status = FindingDiffStatus.RESOLVED,
                        title = bf.title,
                        category = bf.category,
                        baselineFinding = bf,
                        revisedFinding = null
                    )
                )
            }
        }

        revFindings.forEachIndexed { idx, rf ->
            if (idx !in matchedRevisedIndices) {
                diffItems.add(
                    FindingDiffItem(
                        status = FindingDiffStatus.NEW_RISK,
                        title = rf.title,
                        category = rf.category,
                        baselineFinding = null,
                        revisedFinding = rf
                    )
                )
            }
        }

        // Order: New Risks first, Severity Changed second, Resolved third, Unchanged last
        val order = mapOf(
            FindingDiffStatus.NEW_RISK to 0,
            FindingDiffStatus.SEVERITY_CHANGED to 1,
            FindingDiffStatus.RESOLVED to 2,
            FindingDiffStatus.UNCHANGED to 3
        )
        val sortedDiffs = diffItems.sortedWith(
            compareBy<FindingDiffItem> { order[it.status] ?: 9 }
                .thenByDescending { max(it.revisedFinding?.severity?.weight ?: 0, it.baselineFinding?.severity?.weight ?: 0) }
        )

        val lineDiffs = computeLineDiff(baseline.rawText, revised.rawText)
        val addedCount = lineDiffs.count { it.kind == LineDiffKind.ADDED }
        val removedCount = lineDiffs.count { it.kind == LineDiffKind.REMOVED }

        val baseScore = baseFindings.sumOf { it.severity.weight }
        val revScore = revFindings.sumOf { it.severity.weight }

        return ContractComparisonResult(
            baseline = baseline,
            revised = revised,
            redFlagDelta = revised.report.redFlagCount - baseline.report.redFlagCount,
            watchOutDelta = revised.report.watchOutCount - baseline.report.watchOutCount,
            missingDelta = revised.report.missingCount - baseline.report.missingCount,
            totalRiskScoreBaseline = baseScore,
            totalRiskScoreRevised = revScore,
            findingDiffs = sortedDiffs,
            lineDiffs = lineDiffs,
            addedLinesCount = addedCount,
            removedLinesCount = removedCount
        )
    }

    private fun findingSimilarity(a: ClauseFinding, b: ClauseFinding): Double {
        val titleScore = tokenJaccard(a.title, b.title)
        val catScore = if (a.category.equals(b.category, ignoreCase = true)) 1.0 else tokenJaccard(a.category, b.category)
        val quoteScore = if (a.exactQuote.length >= 16 && b.exactQuote.length >= 16) {
            tokenJaccard(a.exactQuote, b.exactQuote)
        } else 0.0
        return (titleScore * 0.55) + (catScore * 0.25) + (quoteScore * 0.20)
    }

    private fun tokenJaccard(a: String, b: String): Double {
        val stop = setOf("the", "and", "for", "with", "that", "this", "from", "clause", "risk", "your", "may", "can")
        val tokensA = a.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 && it !in stop }
            .toSet()
        val tokensB = b.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 && it !in stop }
            .toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
        val inter = tokensA.intersect(tokensB).size.toDouble()
        val union = tokensA.union(tokensB).size.toDouble()
        return inter / union
    }

    private fun computeLineDiff(baselineText: String, revisedText: String): List<TextDiffLine> {
        val baseLines = baselineText.lines()
            .map { it.trimEnd() }
            .filter { it.isNotBlank() }
        val revLines = revisedText.lines()
            .map { it.trimEnd() }
            .filter { it.isNotBlank() }

        // Guard against huge documents: trim LCS matrix size while preserving readable diff
        if (baseLines.size <= MAX_LCS_LINES && revLines.size <= MAX_LCS_LINES) {
            return lcsDiff(baseLines, revLines)
        }

        // Fast fallback for very long contracts using normalized line presence
        val revSet = revLines.map { normalize(it) }.toMutableSet()
        val baseSet = baseLines.map { normalize(it) }.toMutableSet()
        val out = mutableListOf<TextDiffLine>()
        baseLines.forEachIndexed { idx, line ->
            val norm = normalize(line)
            if (norm in revSet) {
                out.add(TextDiffLine(LineDiffKind.UNCHANGED, line, idx + 1, null))
            } else {
                out.add(TextDiffLine(LineDiffKind.REMOVED, line, idx + 1, null))
            }
        }
        revLines.forEachIndexed { idx, line ->
            val norm = normalize(line)
            if (norm !in baseSet) {
                out.add(TextDiffLine(LineDiffKind.ADDED, line, null, idx + 1))
            }
        }
        return out
    }

    private fun lcsDiff(a: List<String>, b: List<String>): List<TextDiffLine> {
        val n = a.size
        val m = b.size
        val normA = a.map(::normalize)
        val normB = b.map(::normalize)
        val dp = Array(n + 1) { IntArray(m + 1) }

        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (normA[i] == normB[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    max(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val result = mutableListOf<TextDiffLine>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                normA[i] == normB[j] -> {
                    result.add(TextDiffLine(LineDiffKind.UNCHANGED, b[j], i + 1, j + 1))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    result.add(TextDiffLine(LineDiffKind.REMOVED, a[i], i + 1, null))
                    i++
                }
                else -> {
                    result.add(TextDiffLine(LineDiffKind.ADDED, b[j], null, j + 1))
                    j++
                }
            }
        }
        while (i < n) {
            result.add(TextDiffLine(LineDiffKind.REMOVED, a[i], i + 1, null))
            i++
        }
        while (j < m) {
            result.add(TextDiffLine(LineDiffKind.ADDED, b[j], null, j + 1))
            j++
        }
        return result
    }

    private fun normalize(line: String): String =
        line.lowercase().replace(Regex("\\s+"), " ").trim()
}
