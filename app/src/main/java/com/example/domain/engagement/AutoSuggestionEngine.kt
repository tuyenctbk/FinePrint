package com.example.domain.engagement

data class SuggestionPolicyConfig(
    val minHoursBetweenAnyPopups: Long = 7L * 24L,
    val maxPopupsPer7Days: Int = 1,
    val maxPopupsPer30Days: Int = 2,
    val frictionCooldownHours: Long = 24L,
    val rateMinDaysSinceFirstSeen: Long = 3L,
    val rateMinDistinctActiveDays: Int = 3,
    val rateMinSuccessfulScans: Int = 3,
    val rateMinHighValueActions: Int = 2,
    val rateDeferSnoozeDays: Long = 30L,
    val rateMaxLifetimeShows: Int = 2,
    val shareMinDaysSinceFirstSeen: Long = 5L,
    val shareMinDistinctActiveDays: Int = 5,
    val shareMinSuccessfulScans: Int = 5,
    val shareMinHighValueActions: Int = 3,
    val shareDeferSnoozeDays: Long = 45L,
    val shareMaxLifetimeShows: Int = 2,
    val updateMinSessions: Int = 2,
    val updateDeferSnoozeDays: Long = 14L,
    val updateMaxShowsPerVersion: Int = 2
)

/**
 * Conservative, anti-spam suggestion engine that minimizes auto-popup frequency.
 *
 * Hard guarantees:
 * 1. Never fires on cold app launch ([SuggestionTriggerMoment.APP_START]).
 * 2. Never fires more than once per foreground session.
 * 3. Enforces a 7-day global cooldown across all suggestion types (Update / Rate / Share),
 *    at most 1 auto-popup per rolling 7 days and 2 per rolling 30 days.
 * 4. Suppresses Rate & Share for 24h after any scan error or fallback friction.
 * 5. Requires earned user trust (active days + completed scans + high-value completions)
 *    before asking to Rate or Share, and stops permanently after 2 defers or opt-out.
 */
object AutoSuggestionEngine {

    private const val HOUR_MS = 3_600_000L
    private const val DAY_MS = 24L * HOUR_MS

    fun evaluate(
        metrics: AppEngagementMetrics,
        moment: SuggestionTriggerMoment,
        currentVersionCode: Int,
        nowEpochMs: Long,
        sessionPopupAlreadyShown: Boolean,
        hasActiveBlockingUi: Boolean = false,
        config: SuggestionPolicyConfig = SuggestionPolicyConfig()
    ): SuggestionDecision {
        // 1. Never show at app launch / cold start
        if (moment == SuggestionTriggerMoment.APP_START) {
            return SuggestionDecision.Suppressed(
                moment = moment,
                reason = "Blocked at app start to avoid interrupting launch."
            )
        }

        // 2. Never interrupt active dialogs, onboarding, locks, or running scans
        if (hasActiveBlockingUi) {
            return SuggestionDecision.Suppressed(
                moment = moment,
                reason = "Blocked while another dialog, scan, or lock is active."
            )
        }

        // 3. Strict 1 auto-popup per session limit
        if (sessionPopupAlreadyShown) {
            return SuggestionDecision.Suppressed(
                moment = moment,
                reason = "Session cap reached (max 1 auto-suggestion per session)."
            )
        }

        // 4. Global cross-prompt cooldown (default 7 days)
        if (metrics.lastAutoPopupShownEpochMs > 0L) {
            val elapsedMs = nowEpochMs - metrics.lastAutoPopupShownEpochMs
            val requiredMs = config.minHoursBetweenAnyPopups * HOUR_MS
            if (elapsedMs < requiredMs) {
                val hoursLeft = ((requiredMs - elapsedMs) / HOUR_MS).coerceAtLeast(1L)
                return SuggestionDecision.Suppressed(
                    moment = moment,
                    reason = "Global cooldown active (${hoursLeft}h remaining before any auto-popup)."
                )
            }
        }

        // 5. Rolling 7-day and 30-day frequency caps
        val countLast7d = metrics.recentPopupTimestampsEpochMs.count { nowEpochMs - it < 7L * DAY_MS }
        if (countLast7d >= config.maxPopupsPer7Days) {
            return SuggestionDecision.Suppressed(
                moment = moment,
                reason = "Weekly cap reached ($countLast7d/${config.maxPopupsPer7Days} in 7 days)."
            )
        }
        val countLast30d = metrics.recentPopupTimestampsEpochMs.count { nowEpochMs - it < 30L * DAY_MS }
        if (countLast30d >= config.maxPopupsPer30Days) {
            return SuggestionDecision.Suppressed(
                moment = moment,
                reason = "Monthly cap reached ($countLast30d/${config.maxPopupsPer30Days} in 30 days)."
            )
        }

        // 6. Score eligible candidates and pick the single highest-value timely prompt
        val candidates = mutableListOf<SuggestionDecision.Show>()
        val rejections = mutableListOf<String>()

        evaluateUpdateCandidate(metrics, moment, currentVersionCode, nowEpochMs, config)
            .onSuccessCandidate { candidates += it }
            .onRejected { rejections += "Update: $it" }

        evaluateRateCandidate(metrics, moment, nowEpochMs, config)
            .onSuccessCandidate { candidates += it }
            .onRejected { rejections += "Rate: $it" }

        evaluateShareCandidate(metrics, moment, nowEpochMs, config)
            .onSuccessCandidate { candidates += it }
            .onRejected { rejections += "Share: $it" }

        val best = candidates.maxByOrNull { it.priorityScore }
        return best ?: SuggestionDecision.Suppressed(
            moment = moment,
            reason = rejections.joinToString(" | ").ifBlank { "No eligible suggestion for this moment." }
        )
    }

    fun nextGlobalEligibleEpochMs(
        metrics: AppEngagementMetrics,
        config: SuggestionPolicyConfig = SuggestionPolicyConfig()
    ): Long {
        if (metrics.lastAutoPopupShownEpochMs <= 0L) return 0L
        return metrics.lastAutoPopupShownEpochMs + (config.minHoursBetweenAnyPopups * HOUR_MS)
    }

    private fun evaluateUpdateCandidate(
        metrics: AppEngagementMetrics,
        moment: SuggestionTriggerMoment,
        currentVersionCode: Int,
        nowEpochMs: Long,
        config: SuggestionPolicyConfig
    ): CandidateOutcome {
        val targetVersion = metrics.availableUpdateVersionCode
        if (targetVersion <= currentVersionCode) {
            return CandidateOutcome.Rejected("App is up to date")
        }
        if (targetVersion <= metrics.skippedUpdateVersionCode) {
            return CandidateOutcome.Rejected("Version $targetVersion skipped by user")
        }
        if (metrics.sessionCount < config.updateMinSessions) {
            return CandidateOutcome.Rejected("Needs at least ${config.updateMinSessions} sessions")
        }
        val state = metrics.updateState
        if (state.optedOut) {
            return CandidateOutcome.Rejected("Update suggestions opted out")
        }
        val showsForThisVersion = if (metrics.promptedUpdateVersionCode == targetVersion) {
            metrics.promptedUpdateVersionShows
        } else {
            0
        }
        if (showsForThisVersion >= config.updateMaxShowsPerVersion) {
            return CandidateOutcome.Rejected("Already suggested v$targetVersion $showsForThisVersion times")
        }
        if (state.snoozedUntilEpochMs > nowEpochMs) {
            return CandidateOutcome.Rejected("Snoozed")
        }
        // Only surface Update when returning calmly to Vault idle or right after finishing an action
        if (moment != SuggestionTriggerMoment.RETURN_TO_VAULT_IDLE &&
            moment != SuggestionTriggerMoment.POST_PDF_EXPORT &&
            moment != SuggestionTriggerMoment.POST_DRAFT_V2 &&
            moment != SuggestionTriggerMoment.POST_SCAN_COMPLETED
        ) {
            return CandidateOutcome.Rejected("Waiting for calm transition")
        }

        val versionGapBonus = ((targetVersion - currentVersionCode).coerceIn(1, 5)) * 2
        val idleBonus = if (moment == SuggestionTriggerMoment.RETURN_TO_VAULT_IDLE) 5 else 0
        return CandidateOutcome.Eligible(
            SuggestionDecision.Show(
                type = SuggestionType.UPDATE,
                moment = moment,
                priorityScore = 90 + versionGapBonus + idleBonus,
                reason = "Newer version (${metrics.availableUpdateVersionName.ifBlank { targetVersion.toString() }}) available at calm moment"
            )
        )
    }

    private fun evaluateRateCandidate(
        metrics: AppEngagementMetrics,
        moment: SuggestionTriggerMoment,
        nowEpochMs: Long,
        config: SuggestionPolicyConfig
    ): CandidateOutcome {
        val state = metrics.rateState
        if (state.completed) return CandidateOutcome.Rejected("Already rated")
        if (state.optedOut) return CandidateOutcome.Rejected("Opted out")
        if (state.shownCount >= config.rateMaxLifetimeShows || state.deferredCount >= config.rateMaxLifetimeShows) {
            return CandidateOutcome.Rejected("Lifetime ask limit reached")
        }
        if (state.snoozedUntilEpochMs > nowEpochMs) {
            return CandidateOutcome.Rejected("Snoozed until later")
        }
        if (isWithinFrictionCooldown(metrics, nowEpochMs, config)) {
            return CandidateOutcome.Rejected("Paused after recent error/fallback")
        }
        // Rate ONLY triggers at peak positive completion moments — never idle/start
        val momentBonus = when (moment) {
            SuggestionTriggerMoment.POST_PDF_EXPORT -> 14
            SuggestionTriggerMoment.POST_NEGOTIATE_SHARE -> 12
            SuggestionTriggerMoment.POST_DRAFT_V2 -> 10
            SuggestionTriggerMoment.POST_SCAN_COMPLETED -> 4
            else -> return CandidateOutcome.Rejected("Only asks right after positive milestone")
        }

        val daysInstalled = if (metrics.firstSeenEpochMs > 0L) {
            (nowEpochMs - metrics.firstSeenEpochMs) / DAY_MS
        } else 0L
        if (daysInstalled < config.rateMinDaysSinceFirstSeen) {
            return CandidateOutcome.Rejected("Needs ${config.rateMinDaysSinceFirstSeen} days since install (has ${daysInstalled}d)")
        }
        if (metrics.distinctActiveDays < config.rateMinDistinctActiveDays) {
            return CandidateOutcome.Rejected("Needs ${config.rateMinDistinctActiveDays} active days (has ${metrics.distinctActiveDays})")
        }
        if (metrics.successfulScansCount < config.rateMinSuccessfulScans) {
            return CandidateOutcome.Rejected("Needs ${config.rateMinSuccessfulScans} completed scans (has ${metrics.successfulScansCount})")
        }
        if (metrics.highValueActionsCount < config.rateMinHighValueActions) {
            return CandidateOutcome.Rejected("Needs ${config.rateMinHighValueActions} high-value actions")
        }

        val engagementBonus = metrics.highValueActionsCount.coerceAtMost(10)
        return CandidateOutcome.Eligible(
            SuggestionDecision.Show(
                type = SuggestionType.RATE,
                moment = moment,
                priorityScore = 72 + momentBonus + engagementBonus,
                reason = "Earned trust (${metrics.distinctActiveDays}d active, ${metrics.successfulScansCount} scans) after ${moment.label}"
            )
        )
    }

    private fun evaluateShareCandidate(
        metrics: AppEngagementMetrics,
        moment: SuggestionTriggerMoment,
        nowEpochMs: Long,
        config: SuggestionPolicyConfig
    ): CandidateOutcome {
        val state = metrics.shareState
        if (state.completed) return CandidateOutcome.Rejected("Already shared")
        if (state.optedOut) return CandidateOutcome.Rejected("Opted out")
        if (state.shownCount >= config.shareMaxLifetimeShows || state.deferredCount >= config.shareMaxLifetimeShows) {
            return CandidateOutcome.Rejected("Lifetime ask limit reached")
        }
        if (state.snoozedUntilEpochMs > nowEpochMs) {
            return CandidateOutcome.Rejected("Snoozed until later")
        }
        if (isWithinFrictionCooldown(metrics, nowEpochMs, config)) {
            return CandidateOutcome.Rejected("Paused after recent error/fallback")
        }
        // Share ONLY triggers right after value delivery moments
        val momentBonus = when (moment) {
            SuggestionTriggerMoment.POST_NEGOTIATE_SHARE -> 14
            SuggestionTriggerMoment.POST_PDF_EXPORT -> 12
            SuggestionTriggerMoment.POST_DRAFT_V2 -> 8
            else -> return CandidateOutcome.Rejected("Only asks after sharing/exporting value")
        }

        val daysInstalled = if (metrics.firstSeenEpochMs > 0L) {
            (nowEpochMs - metrics.firstSeenEpochMs) / DAY_MS
        } else 0L
        if (daysInstalled < config.shareMinDaysSinceFirstSeen) {
            return CandidateOutcome.Rejected("Needs ${config.shareMinDaysSinceFirstSeen} days since install (has ${daysInstalled}d)")
        }
        if (metrics.distinctActiveDays < config.shareMinDistinctActiveDays) {
            return CandidateOutcome.Rejected("Needs ${config.shareMinDistinctActiveDays} active days (has ${metrics.distinctActiveDays})")
        }
        if (metrics.successfulScansCount < config.shareMinSuccessfulScans) {
            return CandidateOutcome.Rejected("Needs ${config.shareMinSuccessfulScans} completed scans (has ${metrics.successfulScansCount})")
        }
        if (metrics.highValueActionsCount < config.shareMinHighValueActions) {
            return CandidateOutcome.Rejected("Needs ${config.shareMinHighValueActions} high-value actions")
        }

        val loyaltyBonus = metrics.successfulScansCount.coerceAtMost(8)
        return CandidateOutcome.Eligible(
            SuggestionDecision.Show(
                type = SuggestionType.SHARE,
                moment = moment,
                priorityScore = 62 + momentBonus + loyaltyBonus,
                reason = "Recurring power user (${metrics.successfulScansCount} scans) right after ${moment.label}"
            )
        )
    }

    private fun isWithinFrictionCooldown(
        metrics: AppEngagementMetrics,
        nowEpochMs: Long,
        config: SuggestionPolicyConfig
    ): Boolean {
        if (metrics.recentFrictionAtEpochMs <= 0L) return false
        return (nowEpochMs - metrics.recentFrictionAtEpochMs) < (config.frictionCooldownHours * HOUR_MS)
    }

    private sealed interface CandidateOutcome {
        data class Eligible(val decision: SuggestionDecision.Show) : CandidateOutcome
        data class Rejected(val reason: String) : CandidateOutcome

        inline fun onSuccessCandidate(block: (SuggestionDecision.Show) -> Unit): CandidateOutcome {
            if (this is Eligible) block(decision)
            return this
        }

        inline fun onRejected(block: (String) -> Unit): CandidateOutcome {
            if (this is Rejected) block(reason)
            return this
        }
    }
}
