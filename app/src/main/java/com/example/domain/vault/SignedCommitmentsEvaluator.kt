package com.example.domain.vault

import com.example.data.local.DeadlineReminder
import com.example.data.local.SavedContract
import com.example.domain.model.ContractLifecycleStatus
import com.example.domain.model.EntityKind
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

data class SignedCommitmentsSummary(
    val signedCount: Int,
    val monthlyRecurringTotal: Double,
    val annualSurchargeTotal: Double,
    val trackedDeadlinesCount: Int,
    val nextDeadlineHeadline: String
) {
    val formattedMonthlyTotal: String
        get() = formatWholeOrDecimalCurrency(monthlyRecurringTotal) + "/mo"

    val formattedAnnualTotal: String
        get() = formatWholeOrDecimalCurrency(annualSurchargeTotal) + "/yr"
}

object SignedCommitmentsEvaluator {

    private val CURRENCY_NUMBER_REGEX = Regex("""\$\s?(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)""")

    fun evaluate(
        contracts: List<SavedContract>,
        reminders: List<DeadlineReminder>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): SignedCommitmentsSummary {
        val signed = contracts.filter { it.report.lifecycleStatus == ContractLifecycleStatus.SIGNED }
        if (signed.isEmpty()) {
            return SignedCommitmentsSummary(
                signedCount = 0,
                monthlyRecurringTotal = 0.0,
                annualSurchargeTotal = 0.0,
                trackedDeadlinesCount = 0,
                nextDeadlineHeadline = "No active signed contracts"
            )
        }

        var monthlyTotal = 0.0
        var annualTotal = 0.0
        var deadlineEntityCount = 0
        var fallbackDeadlineHint: String? = null

        signed.forEach { contract ->
            contract.report.entities.forEach { entity ->
                when (entity.kind) {
                    EntityKind.MONEY -> {
                        val amount = parseDollarAmount(entity.value) ?: return@forEach
                        val labelLower = entity.label.lowercase()
                        val valueLower = entity.value.lowercase()
                        val contextLower = entity.contextSnippet.lowercase()

                        val isNonRecurring = "deposit" in labelLower ||
                            "exit" in labelLower ||
                            "cancel" in labelLower ||
                            "late" in labelLower ||
                            "cleaning" in labelLower ||
                            "initiation" in contextLower

                        if (isNonRecurring) return@forEach

                        val isAnnual = "/yr" in valueLower ||
                            "/year" in valueLower ||
                            "annual" in labelLower ||
                            "every year" in contextLower

                        val isMonthly = "/mo" in valueLower ||
                            "/month" in valueLower ||
                            "monthly" in labelLower ||
                            "rent" in labelLower ||
                            "dues" in labelLower

                        when {
                            isAnnual -> annualTotal += amount
                            isMonthly -> monthlyTotal += amount
                        }
                    }
                    EntityKind.DEADLINE, EntityKind.NOTICE_WINDOW -> {
                        deadlineEntityCount += 1
                        if (fallbackDeadlineHint == null) {
                            fallbackDeadlineHint = "${entity.value} · ${contract.title}"
                        }
                    }
                    EntityKind.PERCENTAGE -> Unit
                }
            }
        }

        val signedIds = signed.mapTo(HashSet()) { it.id }
        val nextReminder = reminders
            .filter { it.contractId in signedIds && it.triggerAtEpochMs >= nowEpochMs }
            .minByOrNull { it.triggerAtEpochMs }

        val nextHeadline = when {
            nextReminder != null -> {
                val daysLeft = ((nextReminder.triggerAtEpochMs - nowEpochMs) / 86_400_000L).coerceAtLeast(0L)
                val whenText = if (daysLeft == 0L) "Today" else "In ${daysLeft}d"
                "$whenText · ${nextReminder.label} (${nextReminder.contractTitle})"
            }
            fallbackDeadlineHint != null -> fallbackDeadlineHint!!
            else -> "No notice deadlines flagged"
        }

        return SignedCommitmentsSummary(
            signedCount = signed.size,
            monthlyRecurringTotal = monthlyTotal,
            annualSurchargeTotal = annualTotal,
            trackedDeadlinesCount = deadlineEntityCount,
            nextDeadlineHeadline = nextHeadline
        )
    }

    private fun parseDollarAmount(raw: String): Double? {
        val match = CURRENCY_NUMBER_REGEX.find(raw) ?: return null
        return match.groupValues[1].replace(",", "").toDoubleOrNull()
    }
}

private fun formatWholeOrDecimalCurrency(amount: Double): String {
    val nf = NumberFormat.getCurrencyInstance(Locale.US)
    val isWhole = kotlin.math.abs(amount - amount.roundToInt()) < 0.005
    nf.maximumFractionDigits = if (isWhole) 0 else 2
    nf.minimumFractionDigits = if (isWhole) 0 else 2
    return nf.format(amount)
}
