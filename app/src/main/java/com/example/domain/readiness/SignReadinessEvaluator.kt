package com.example.domain.readiness

import com.example.domain.model.ClauseTriageStatus
import com.example.domain.model.ContractReport
import com.example.domain.model.FindingSeverity

enum class ReadinessVerdict(
    val shortBadge: String,
    val headline: String
) {
    DO_NOT_SIGN("Hold", "Hold · Negotiate First"),
    CAUTION("Caution", "Sign with Caution"),
    READY_TO_SIGN("Ready", "Ready to Sign")
}

data class SignReadinessResult(
    val score: Int,
    val verdict: ReadinessVerdict,
    val summaryText: String,
    val unresolvedRedFlags: Int,
    val unresolvedWatchOuts: Int,
    val unresolvedMissing: Int
)

object SignReadinessEvaluator {

    fun evaluate(report: ContractReport): SignReadinessResult {
        var score = 100
        var unresolvedRedFlags = 0
        var unresolvedWatchOuts = 0
        var unresolvedMissing = 0

        report.findings.forEach { finding ->
            val isUnresolved = finding.triageStatus == ClauseTriageStatus.OPEN ||
                finding.triageStatus == ClauseTriageStatus.NEGOTIATING
            if (!isUnresolved) return@forEach

            val isNegotiating = finding.triageStatus == ClauseTriageStatus.NEGOTIATING
            when (finding.severity) {
                FindingSeverity.RED_FLAG -> {
                    unresolvedRedFlags += 1
                    score -= if (isNegotiating) 16 else 22
                }
                FindingSeverity.WATCH_OUT -> {
                    unresolvedWatchOuts += 1
                    score -= if (isNegotiating) 6 else 9
                }
                FindingSeverity.MISSING_CLAUSE -> {
                    unresolvedMissing += 1
                    score -= if (isNegotiating) 7 else 10
                }
                FindingSeverity.INFO_SAFE -> Unit
            }
        }

        val clamped = score.coerceIn(0, 100)
        val verdict = when {
            unresolvedRedFlags > 0 || clamped < 55 -> ReadinessVerdict.DO_NOT_SIGN
            (unresolvedWatchOuts + unresolvedMissing) > 0 || clamped < 85 -> ReadinessVerdict.CAUTION
            else -> ReadinessVerdict.READY_TO_SIGN
        }

        val blockers = buildList {
            if (unresolvedRedFlags > 0) {
                add("$unresolvedRedFlags red flag${if (unresolvedRedFlags == 1) "" else "s"}")
            }
            if (unresolvedWatchOuts > 0) {
                add("$unresolvedWatchOuts watch-out${if (unresolvedWatchOuts == 1) "" else "s"}")
            }
            if (unresolvedMissing > 0) {
                add("$unresolvedMissing missing protection${if (unresolvedMissing == 1) "" else "s"}")
            }
        }

        val summary = when (verdict) {
            ReadinessVerdict.DO_NOT_SIGN ->
                "Address ${blockers.joinToString(", ")} via Negotiate or Rewrite before signing."
            ReadinessVerdict.CAUTION ->
                "Major red flags cleared. Review remaining ${blockers.joinToString(", ")} or mark Accepted."
            ReadinessVerdict.READY_TO_SIGN ->
                if (report.findings.isEmpty()) {
                    "No risk traps flagged. Review key dates & amounts before signing."
                } else {
                    "All flagged items are Resolved or Accepted."
                }
        }

        return SignReadinessResult(
            score = clamped,
            verdict = verdict,
            summaryText = summary,
            unresolvedRedFlags = unresolvedRedFlags,
            unresolvedWatchOuts = unresolvedWatchOuts,
            unresolvedMissing = unresolvedMissing
        )
    }
}
