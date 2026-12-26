package com.example.domain.engagement

enum class AppEventType(val label: String, val isHighValue: Boolean = false, val isFriction: Boolean = false) {
    APP_SESSION_START("Session Started"),
    SCREEN_VIEWED("Screen Viewed"),
    ONBOARDING_COMPLETED("Onboarding Completed"),
    SCAN_STARTED("Scan Started"),
    SCAN_COMPLETED("Scan Completed", isHighValue = true),
    SCAN_FAILED_OR_FALLBACK("Scan Fallback / Error", isFriction = true),
    REDLINE_VIEWED("Redline Viewed", isHighValue = true),
    NEGOTIATION_COPIED_OR_SHARED("Negotiation Shared", isHighValue = true),
    PDF_REPORT_EXPORTED("PDF Exported", isHighValue = true),
    DRAFT_V2_CREATED("Draft v2 Created", isHighValue = true),
    QA_ANSWER_RECEIVED("Q&A Answered"),
    PLAYBOOK_OR_GLOSSARY_USED("Playbook / Glossary Used"),
    BACKUP_EXPORTED("Vault Backup Exported", isHighValue = true),
    UPDATE_AVAILABLE_DETECTED("Update Detected"),
    SUGGESTION_SHOWN("Suggestion Shown"),
    SUGGESTION_ACCEPTED("Suggestion Accepted"),
    SUGGESTION_DEFERRED("Suggestion Deferred"),
    SUGGESTION_OPTED_OUT("Suggestion Opted Out")
}

enum class SuggestionType(val displayName: String) {
    UPDATE("Update App"),
    RATE("Rate FinePrint"),
    SHARE("Share FinePrint")
}

enum class SuggestionTriggerMoment(val label: String) {
    APP_START("App Launch"),
    RETURN_TO_VAULT_IDLE("Vault Idle"),
    POST_SCAN_COMPLETED("Scan Completed"),
    POST_PDF_EXPORT("PDF Report Exported"),
    POST_NEGOTIATE_SHARE("Negotiation Draft Shared"),
    POST_DRAFT_V2("Revised Draft v2 Created")
}

data class AppEventRecord(
    val id: String,
    val type: AppEventType,
    val timestampEpochMs: Long,
    val source: String = "",
    val metadata: Map<String, String> = emptyMap()
)

data class PromptLifecycleState(
    val shownCount: Int = 0,
    val lastShownEpochMs: Long = 0L,
    val deferredCount: Int = 0,
    val snoozedUntilEpochMs: Long = 0L,
    val optedOut: Boolean = false,
    val completed: Boolean = false
)

data class AppEngagementMetrics(
    val firstSeenEpochMs: Long = 0L,
    val lastSessionEpochMs: Long = 0L,
    val sessionCount: Int = 0,
    val distinctActiveDays: Int = 0,
    val lastActiveDayKey: String = "",
    val successfulScansCount: Int = 0,
    val highValueActionsCount: Int = 0,
    val recentFrictionAtEpochMs: Long = 0L,
    val lastAutoPopupShownEpochMs: Long = 0L,
    val recentPopupTimestampsEpochMs: List<Long> = emptyList(),
    val updateState: PromptLifecycleState = PromptLifecycleState(),
    val rateState: PromptLifecycleState = PromptLifecycleState(),
    val shareState: PromptLifecycleState = PromptLifecycleState(),
    val availableUpdateVersionCode: Int = 0,
    val availableUpdateVersionName: String = "",
    val skippedUpdateVersionCode: Int = 0,
    val promptedUpdateVersionCode: Int = 0,
    val promptedUpdateVersionShows: Int = 0
)

sealed interface SuggestionDecision {
    data class Show(
        val type: SuggestionType,
        val moment: SuggestionTriggerMoment,
        val priorityScore: Int,
        val reason: String
    ) : SuggestionDecision

    data class Suppressed(
        val moment: SuggestionTriggerMoment,
        val reason: String
    ) : SuggestionDecision
}
