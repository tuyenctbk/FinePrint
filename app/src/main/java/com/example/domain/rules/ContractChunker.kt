package com.example.domain.rules

import com.example.domain.model.ContractType
import com.example.domain.model.RiskSensitivity
import com.example.domain.model.UserRole

data class DocumentChunk(
    val index: Int,
    val totalChunks: Int,
    val heading: String,
    val text: String,
    val riskScore: Int
)

/**
 * Section-aware semantic chunker for long contracts.
 * Splits multi-page agreements along page markers or Section/Article boundaries,
 * scores each chunk with the offline Tier 4 heuristic engine, and orders highest-risk
 * sections first so AI scans focus budget on the clauses that matter most.
 */
object ContractChunker {

    const val SINGLE_PASS_LIMIT_CHARS = 7_000
    private const val TARGET_CHUNK_CHARS = 5_800
    private const val OVERLAP_CHARS = 350
    const val MAX_PRIORITY_CHUNKS = 4

    private val boundaryRegex = Regex(
        """(?m)^(?:---\s*Page\s+\d+\s*---|(?:SECTION|ARTICLE|EXHIBIT|SCHEDULE)\s+[IVX\d]+[.:—\-\s].*|\d+\.\s+[A-Z][A-Z\s&/,-]{3,})"""
    )

    fun shouldChunk(text: String): Boolean = text.length > SINGLE_PASS_LIMIT_CHARS

    fun buildPriorityChunks(
        text: String,
        contractType: ContractType,
        userRole: UserRole,
        sensitivity: RiskSensitivity
    ): List<DocumentChunk> {
        val clean = text.trim()
        if (clean.length <= SINGLE_PASS_LIMIT_CHARS) {
            return listOf(
                DocumentChunk(
                    index = 1,
                    totalChunks = 1,
                    heading = "Full Document",
                    text = clean,
                    riskScore = 0
                )
            )
        }

        val sections = splitIntoRawSections(clean)
        val rawChunks = mutableListOf<Pair<String, String>>()
        val buffer = StringBuilder()
        var currentHeading = "Opening Terms"

        for ((heading, body) in sections) {
            if (buffer.isNotEmpty() && buffer.length + body.length > TARGET_CHUNK_CHARS) {
                rawChunks.add(currentHeading to buffer.toString().trim())
                val overlapTail = buffer.toString().takeLast(OVERLAP_CHARS)
                buffer.clear()
                buffer.append(overlapTail).append("\n\n")
                currentHeading = heading
            }
            if (buffer.isEmpty()) currentHeading = heading
            buffer.append(body).append("\n\n")

            // If a single huge section exceeds target size, force-slice safely
            while (buffer.length > TARGET_CHUNK_CHARS + 1_800) {
                val slice = buffer.substring(0, TARGET_CHUNK_CHARS)
                rawChunks.add(currentHeading to slice.trim())
                val tail = slice.takeLast(OVERLAP_CHARS)
                val remainder = buffer.substring(TARGET_CHUNK_CHARS)
                buffer.clear()
                buffer.append(tail).append(remainder)
                currentHeading = "$heading (cont.)"
            }
        }
        if (buffer.isNotBlank()) {
            rawChunks.add(currentHeading to buffer.toString().trim())
        }

        val total = rawChunks.size
        val scored = rawChunks.mapIndexed { idx, (heading, chunkText) ->
            val quickAudit = DeterministicRulesEngine.analyze(
                rawText = chunkText,
                requestedType = contractType,
                userRole = userRole,
                sensitivity = sensitivity
            )
            val score = quickAudit.findings.sumOf { it.severity.weight }
            DocumentChunk(
                index = idx + 1,
                totalChunks = total,
                heading = heading,
                text = chunkText,
                riskScore = score
            )
        }

        // Always include chunk 1 (opening definitions/pricing) plus highest-risk chunks
        val opening = scored.first()
        val highestRisk = scored.drop(1)
            .sortedByDescending { it.riskScore }
            .take((MAX_PRIORITY_CHUNKS - 1).coerceAtLeast(1))

        return (listOf(opening) + highestRisk)
            .distinctBy { it.index }
            .sortedBy { it.index }
    }

    private fun splitIntoRawSections(text: String): List<Pair<String, String>> {
        val matches = boundaryRegex.findAll(text).toList()
        if (matches.size < 2) {
            return listOf("Document Body" to text)
        }
        val sections = mutableListOf<Pair<String, String>>()
        val firstStart = matches.first().range.first
        if (firstStart > 80) {
            sections.add("Preamble" to text.substring(0, firstStart).trim())
        }
        for (i in matches.indices) {
            val start = matches[i].range.first
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else text.length
            val heading = matches[i].value.trim().take(48)
            val body = text.substring(start, end).trim()
            if (body.isNotBlank()) {
                sections.add(heading to body)
            }
        }
        return sections
    }
}
