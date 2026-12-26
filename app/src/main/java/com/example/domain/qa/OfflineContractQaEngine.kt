package com.example.domain.qa

import com.example.domain.model.ContractType
import com.example.domain.model.UserRole

data class ContractQaAnswer(
    val question: String,
    val answerText: String,
    val supportingQuotes: List<String>,
    val engineUsedLabel: String,
    val fallbackNotice: String? = null,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

/**
 * Pure-Kotlin offline Q&A matcher over contract text.
 * Used both in strict Offline Only mode and as the guaranteed zero-dead-end fallback
 * whenever cloud or BYOK endpoints are unreachable.
 */
object OfflineContractQaEngine {

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "that", "this", "from", "what", "when", "where", "how",
        "can", "does", "will", "are", "is", "my", "our", "your", "have", "has", "about", "there",
        "into", "after", "before", "under", "would", "could", "should", "they", "them", "been"
    )

    private val SYNONYMS: Map<String, List<String>> = mapOf(
        "break" to listOf("terminate", "termination", "cancel", "early", "exit", "buyout"),
        "quit" to listOf("terminate", "resign", "notice", "leave", "cancel"),
        "cancel" to listOf("cancellation", "terminate", "termination", "notice", "opt-out", "refund"),
        "renew" to listOf("renewal", "auto-renew", "automatic", "extend", "evergreen"),
        "deposit" to listOf("security", "refund", "return", "forfeit", "withhold"),
        "pet" to listOf("animal", "dog", "cat", "pet"),
        "sublet" to listOf("sublease", "assign", "assignment", "transfer"),
        "own" to listOf("ownership", "intellectual", "property", "copyright", "work made for hire", "assign"),
        "ip" to listOf("intellectual", "property", "copyright", "invention", "patent", "work made for hire"),
        "side" to listOf("moonlight", "outside", "prior", "non-compete", "competing", "invention"),
        "fee" to listOf("charge", "cost", "penalty", "fine", "administrative", "late", "payment"),
        "late" to listOf("overdue", "interest", "penalty", "grace", "default"),
        "pay" to listOf("payment", "invoice", "net", "salary", "compensation", "refund"),
        "repair" to listOf("maintenance", "damage", "fix", "wear", "tear", "tenant"),
        "sue" to listOf("arbitration", "class action", "court", "jury", "dispute", "venue", "jurisdiction"),
        "data" to listOf("privacy", "share", "sell", "third-party", "information", "personal")
    )

    fun starterQuestionsFor(type: ContractType, role: UserRole): List<String> = when (type) {
        ContractType.LEASE -> listOf(
            "Can I break this lease early and what does it cost?",
            "How do I get my security deposit back?",
            "Are pets or subletting allowed?",
            "Who pays for repairs and maintenance?"
        )
        ContractType.GYM -> listOf(
            "How do I cancel without getting auto-charged?",
            "What early cancellation fees or notice window apply?",
            "Can the gym increase my monthly fee?"
        )
        ContractType.FREELANCE -> listOf(
            "Who owns the work and any pre-existing tools?",
            "When do I get paid and what if payment is late?",
            "How are revisions or scope changes handled?"
        )
        ContractType.EMPLOYMENT -> listOf(
            "Do they claim ownership of my side projects?",
            "Is there a non-compete or clawback clause?",
            "How much notice is needed to resign?"
        )
        else -> when (role) {
            UserRole.TENANT -> listOf(
                "What happens if I move out early?",
                "What fees or penalties could surprise me?",
                "How much notice is required before renewal?"
            )
            UserRole.FREELANCER -> listOf(
                "When do invoices get paid?",
                "Who owns the intellectual property?",
                "Is my liability capped?"
            )
            else -> listOf(
                "How do I cancel before auto-renewal?",
                "What hidden fees or penalties are listed?",
                "Can the other party change terms unilaterally?"
            )
        }
    }

    fun answerQuestion(
        contractText: String,
        question: String,
        fallbackNotice: String? = null
    ): ContractQaAnswer {
        val cleanQuestion = question.trim()
        val keywords = expandKeywords(cleanQuestion)
        val segments = splitIntoSegments(contractText)

        if (segments.isEmpty() || keywords.isEmpty()) {
            return ContractQaAnswer(
                question = cleanQuestion,
                answerText = "No matching passage was found locally in this contract. Try rephrasing with key words like \"cancel\", \"fee\", \"deposit\", \"renewal\", or \"notice\".",
                supportingQuotes = emptyList(),
                engineUsedLabel = "Tier 4 · Offline Clause Search",
                fallbackNotice = fallbackNotice
            )
        }

        val scored = segments.map { segment ->
            val lower = segment.lowercase()
            var score = 0
            keywords.forEach { (term, weight) ->
                if (lower.contains(term)) {
                    score += weight
                }
            }
            // Small boost if the segment mentions concrete numbers/days/money
            if (Regex("""\$\s?[\d,]+|\b\d+\s*(?:days?|months?|percent|%)\b""", RegexOption.IGNORE_CASE).containsMatchIn(segment)) {
                score += 1
            }
            segment to score
        }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }

        if (scored.isEmpty()) {
            return ContractQaAnswer(
                question = cleanQuestion,
                answerText = "I didn't find an exact clause mentioning \"${cleanQuestion.take(60)}\" in the local text. That could mean the contract is silent on this topic — consider confirming it in writing before signing.",
                supportingQuotes = emptyList(),
                engineUsedLabel = "Tier 4 · Offline Clause Search",
                fallbackNotice = fallbackNotice
            )
        }

        val topMatches = scored.take(3).map { it.first.take(320).trim() }
        val leadSummary = buildString {
            append("Found ${scored.size} relevant passage${if (scored.size == 1) "" else "s"} in the document. ")
            append("Most relevant excerpt: \"${topMatches.first().take(220)}${if (topMatches.first().length > 220) "..." else ""}\"")
            if (topMatches.size > 1) {
                append("\n\nReview the cited quotes below before deciding — this is an offline keyword match, not legal advice.")
            } else {
                append("\n\nThis is an offline keyword match, not legal advice.")
            }
        }

        return ContractQaAnswer(
            question = cleanQuestion,
            answerText = leadSummary,
            supportingQuotes = topMatches,
            engineUsedLabel = "Tier 4 · Offline Clause Search",
            fallbackNotice = fallbackNotice
        )
    }

    private fun expandKeywords(question: String): Map<String, Int> {
        val result = mutableMapOf<String, Int>()
        val rawTokens = question.lowercase()
            .replace(Regex("[^a-z0-9\\s-]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 && it !in STOP_WORDS }

        rawTokens.forEach { token ->
            result[token] = (result[token] ?: 0) + 4
            // Match synonym keys either exactly or by prefix stem
            SYNONYMS.forEach { (key, syns) ->
                if (token == key || token.startsWith(key)) {
                    syns.forEach { syn ->
                        result[syn] = maxOf(result[syn] ?: 0, 2)
                    }
                }
            }
        }
        return result
    }

    private fun splitIntoSegments(text: String): List<String> {
        // Prefer paragraph/sentence chunks that are big enough to be meaningful quotes
        val rawBlocks = text.split(Regex("""\n{2,}|---\s*Page\s+\d+\s*---"""))
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.length >= 18 }

        val out = mutableListOf<String>()
        rawBlocks.forEach { block ->
            if (block.length <= 360) {
                out.add(block)
            } else {
                block.split(Regex("""(?<=[.!?])\s+"""))
                    .map { it.trim() }
                    .filter { it.length >= 18 }
                    .forEach { out.add(it) }
            }
        }
        return out
    }
}
