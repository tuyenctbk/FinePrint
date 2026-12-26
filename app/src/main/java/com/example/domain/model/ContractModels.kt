package com.example.domain.model

enum class ContractType(val displayName: String) {
    AUTO_DETECT("Auto-Detect"),
    LEASE("Residential Lease"),
    GYM("Gym / Membership"),
    FREELANCE("Freelance / SOW"),
    EMPLOYMENT("Job Offer / Employment"),
    NDA("NDA / Confidentiality"),
    LOAN("Loan / Financing"),
    SAAS_TOS("SaaS / Terms of Service"),
    OTHER("General Contract")
}

enum class UserRole(val displayName: String, val perspectiveHint: String) {
    TENANT("Tenant / Renter", "Protect the renter from unfair deposits, rent hikes, repair shifting, and lock-ins."),
    FREELANCER("Freelancer / Contractor", "Protect the contractor from unpaid scope creep, full IP buyouts, net-60+ delays, and broad indemnity."),
    MEMBER_BUYER("Customer / Member", "Protect the consumer from auto-renewals, hidden cancellation traps, and unilateral fee hikes."),
    EMPLOYEE("Employee / Candidate", "Protect the employee from harsh non-competes, clawbacks, and broad personal IP claims."),
    CLIENT_LANDLORD("Client / Business", "Protect the business from delivery failure, confidentiality leaks, and uncapped liability.")
}

enum class RiskSensitivity(val displayName: String, val description: String) {
    CRITICAL_ONLY("Critical Traps Only", "Focus strictly on high-cost traps, lock-ins, and severe rights waivers."),
    BALANCED("Balanced", "Highlight major red flags plus noteworthy watch-outs and missing protections."),
    PARANOID("Thorough / Strict", "Surface every subtle ambiguity, fee exposure, and asymmetric clause.")
}

enum class ExecutionMode(val displayName: String, val shortLabel: String, val subtitle: String, val isCloud: Boolean) {
    AUTO_SMART_HYBRID(
        "Smart Hybrid (Recommended)",
        "Smart Hybrid",
        "Instant offline rules + Gemini AI deep audit with automatic privacy-safe fallback",
        true
    ),
    MANAGED_CLOUD(
        "Managed Cloud (Gemini AI)",
        "Gemini Cloud",
        "Firebase AI Logic (Gemini Hydrogen -> Flash-Lite failover). No API key needed.",
        true
    ),
    BYOK_CUSTOM(
        "BYOK / Custom Endpoint",
        "BYOK / Local LAN",
        "Use your own OpenAI, Anthropic, Gemini, OpenRouter, Groq, or local Ollama/LM Studio URL",
        true
    ),
    RULES_ONLY(
        "Strict Offline Rules Engine",
        "Offline Only",
        "100% air-gapped on-device legal heuristics & entity extractor. Zero network traffic.",
        false
    )
}

enum class FallbackPolicy(val displayName: String, val description: String) {
    ASK_USER("Ask Before Falling Back", "Show the exact failure reason and let you choose the fallback tier."),
    AUTO_DOWNGRADE_PRIVACY_SAFE(
        "Auto-Fallback (Privacy-Safe)",
        "Automatically fall back downward (Cloud -> Offline Rules), never upward to cloud."
    ),
    STRICT_FAIL("Strict (No Auto-Fallback)", "Stop and display diagnostics + retry options without switching tiers.")
}

enum class ByokProviderPreset(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val requiresApiKey: Boolean,
    val wireFormat: ByokWireFormat
) {
    OPENAI("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini", true, ByokWireFormat.OPENAI_COMPAT),
    ANTHROPIC("Anthropic Claude", "https://api.anthropic.com/v1", "claude-3-5-haiku-latest", true, ByokWireFormat.ANTHROPIC),
    GEMINI_REST("Google Gemini API", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash", true, ByokWireFormat.OPENAI_COMPAT),
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1", "google/gemini-2.5-flash", true, ByokWireFormat.OPENAI_COMPAT),
    GROQ("Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile", true, ByokWireFormat.OPENAI_COMPAT),
    OLLAMA_LOCAL("Local Ollama (Wi-Fi)", "http://192.168.1.100:11434/v1", "qwen2.5:7b", false, ByokWireFormat.OPENAI_COMPAT),
    CUSTOM_COMPAT("Custom OpenAI-Compatible", "http://127.0.0.1:1234/v1", "local-model", false, ByokWireFormat.OPENAI_COMPAT)
}

enum class ByokWireFormat {
    OPENAI_COMPAT,
    ANTHROPIC
}

data class ByokConfig(
    val preset: ByokProviderPreset = ByokProviderPreset.OPENAI,
    val baseUrl: String = ByokProviderPreset.OPENAI.defaultBaseUrl,
    val modelId: String = ByokProviderPreset.OPENAI.defaultModel,
    val apiKey: String = "",
    val temperature: Float = 0.1f,
    val timeoutSeconds: Int = 35
) {
    val isLocalLanEndpoint: Boolean
        get() {
            val lower = baseUrl.lowercase()
            return lower.contains("localhost") ||
                lower.contains("127.0.0.1") ||
                lower.contains("10.0.") ||
                lower.contains("192.168.") ||
                lower.contains("172.16.")
        }
}

enum class AppThemeMode(val displayName: String) {
    SYSTEM("System"),
    LIGHT("Parchment Light"),
    DARK("Midnight Dark")
}

data class CustomRedFlagRule(
    val id: String,
    val title: String,
    val keywordsCsv: String,
    val severity: FindingSeverity = FindingSeverity.RED_FLAG,
    val suggestedPushback: String = "",
    val enabled: Boolean = true
) {
    fun parsedKeywords(): List<String> =
        keywordsCsv.split(",")
            .map { it.trim() }
            .filter { it.length >= 2 }
}

data class CustomPlaybookSnippet(
    val id: String,
    val title: String,
    val contractType: ContractType,
    val clauseText: String,
    val note: String = ""
)

data class AiPrivacySettings(
    val executionMode: ExecutionMode = ExecutionMode.AUTO_SMART_HYBRID,
    val fallbackPolicy: FallbackPolicy = FallbackPolicy.ASK_USER,
    val redactPiiBeforeCloud: Boolean = true,
    val inspectBeforeCloudSend: Boolean = false,
    val cloudConsentGranted: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val blockScreenshotsEnabled: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val onboardingCompleted: Boolean = false,
    val defaultRole: UserRole = UserRole.MEMBER_BUYER,
    val defaultSensitivity: RiskSensitivity = RiskSensitivity.BALANCED,
    val outputLanguage: String = "English",
    val customWatchlist: String = "",
    val byokConfig: ByokConfig = ByokConfig()
)

enum class FindingSeverity(val label: String, val weight: Int) {
    RED_FLAG("Red Flag", 3),
    WATCH_OUT("Watch Out", 2),
    MISSING_CLAUSE("Missing Protection", 2),
    INFO_SAFE("Standard / Info", 1)
}

enum class FindingSource(val badgeLabel: String) {
    DETERMINISTIC_RULE("Rule-Based Match"),
    AI_MANAGED_CLOUD("AI Insight · Gemini"),
    AI_BYOK("AI Insight · BYOK")
}

enum class ClauseTriageStatus(val label: String, val shortLabel: String) {
    OPEN("Open", "Open"),
    NEGOTIATING("Negotiating", "Negotiating"),
    RESOLVED("Resolved", "Resolved"),
    ACCEPTED("Accepted", "Accepted")
}

data class ClauseFinding(
    val id: String,
    val title: String,
    val severity: FindingSeverity,
    val category: String,
    val plainEnglishExplanation: String,
    val whyItMatters: String,
    val exactQuote: String,
    val quoteVerified: Boolean,
    val suggestedPushback: String,
    val source: FindingSource,
    val isFlaggedByUser: Boolean = false,
    val triageStatus: ClauseTriageStatus = ClauseTriageStatus.OPEN,
    val userNote: String = ""
)

enum class EntityKind(val label: String) {
    MONEY("Cost / Fee"),
    DEADLINE("Date / Deadline"),
    NOTICE_WINDOW("Notice Window"),
    PERCENTAGE("Rate / Penalty")
}

data class ExtractedEntity(
    val label: String,
    val value: String,
    val kind: EntityKind,
    val contextSnippet: String,
    val suggestedReminderDaysBefore: Int? = null
)

data class RedactedItem(
    val token: String,
    val category: String,
    val originalPreview: String
)

data class RedactionResult(
    val originalText: String,
    val redactedText: String,
    val items: List<RedactedItem>
)

enum class OverallRiskLevel(val label: String) {
    HIGH("High Caution"),
    MODERATE("Moderate Caution"),
    LOW("Low Caution")
}

enum class ContractLifecycleStatus(val label: String, val shortLabel: String) {
    DRAFT("Draft", "Draft"),
    NEGOTIATING("Negotiating", "Negotiating"),
    SIGNED("Signed", "Signed"),
    ARCHIVED("Archived", "Archived")
}

data class ContractReport(
    val overallRiskLevel: OverallRiskLevel,
    val detectedType: ContractType,
    val plainEnglishSummary: String,
    val findings: List<ClauseFinding>,
    val entities: List<ExtractedEntity>,
    val engineUsedLabel: String,
    val fallbackNotice: String? = null,
    val redactedCount: Int = 0,
    val analyzedAtEpochMs: Long = System.currentTimeMillis(),
    val aiOutputIsSimplifiedFallback: Boolean = false,
    val lifecycleStatus: ContractLifecycleStatus = ContractLifecycleStatus.DRAFT
) {
    val redFlagCount: Int get() = findings.count { it.severity == FindingSeverity.RED_FLAG }
    val watchOutCount: Int get() = findings.count { it.severity == FindingSeverity.WATCH_OUT }
    val missingCount: Int get() = findings.count { it.severity == FindingSeverity.MISSING_CLAUSE }
    val openCount: Int get() = findings.count { it.triageStatus == ClauseTriageStatus.OPEN }
    val negotiatingCount: Int get() = findings.count { it.triageStatus == ClauseTriageStatus.NEGOTIATING }
    val resolvedCount: Int get() = findings.count { it.triageStatus == ClauseTriageStatus.RESOLVED }
    val acceptedCount: Int get() = findings.count { it.triageStatus == ClauseTriageStatus.ACCEPTED }
}

data class ScanRequest(
    val title: String,
    val rawText: String,
    val contractType: ContractType,
    val userRole: UserRole,
    val sensitivity: RiskSensitivity,
    val outputLanguage: String,
    val customWatchlist: List<String>,
    val redactPiiForCloud: Boolean,
    val executionMode: ExecutionMode,
    val fallbackPolicy: FallbackPolicy,
    val byokConfig: ByokConfig,
    val customRules: List<CustomRedFlagRule> = emptyList()
)

sealed interface AiFailure {
    val title: String
    val userMessage: String
    val technicalDetail: String

    data class Offline(
        override val technicalDetail: String = "No active internet connection"
    ) : AiFailure {
        override val title = "You Are Offline"
        override val userMessage = "No internet connection detected. Your offline deterministic audit is ready below."
    }

    data class RateLimited(
        val provider: String,
        override val technicalDetail: String
    ) : AiFailure {
        override val title = "Rate Limit / Quota Reached"
        override val userMessage = "$provider returned HTTP 429 (quota or rate limit reached)."
    }

    data class InvalidApiKey(
        val provider: String,
        override val technicalDetail: String
    ) : AiFailure {
        override val title = "Authentication Failed"
        override val userMessage = "$provider rejected the API key (HTTP 401/403). Check your key in AI & Privacy Settings."
    }

    data class Timeout(
        val provider: String,
        override val technicalDetail: String
    ) : AiFailure {
        override val title = "AI Request Timed Out"
        override val userMessage = "$provider took too long to respond. You can retry, switch engines, or keep the instant offline audit."
    }

    data class EndpointUnreachable(
        val url: String,
        override val technicalDetail: String
    ) : AiFailure {
        override val title = "Custom Endpoint Unreachable"
        override val userMessage = "Could not connect to $url. Verify the server is running and reachable on your network."
    }

    data class ServerError(
        val provider: String,
        override val technicalDetail: String
    ) : AiFailure {
        override val title = "AI Service Error"
        override val userMessage = "$provider encountered an error: $technicalDetail"
    }

    data class MalformedResponse(
        val provider: String,
        override val technicalDetail: String
    ) : AiFailure {
        override val title = "Unexpected Model Output"
        override val userMessage = "$provider returned an unreadable format."
    }
}

sealed interface AnalysisStage {
    data class HeuristicReady(
        val instantReport: ContractReport,
        val activeEngineLabel: String,
        val statusMessage: String
    ) : AnalysisStage

    data class StreamingProgress(
        val instantReport: ContractReport,
        val activeEngineLabel: String,
        val statusMessage: String,
        val receivedChars: Int
    ) : AnalysisStage

    data class Completed(val report: ContractReport) : AnalysisStage

    data class FallbackDecisionRequired(
        val failure: AiFailure,
        val instantHeuristicReport: ContractReport,
        val canTryManagedCloud: Boolean,
        val canTryByok: Boolean,
        val attemptedTierLabel: String
    ) : AnalysisStage
}
