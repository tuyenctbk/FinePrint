package com.example.domain.viewer

import com.example.domain.model.RedactionResult

data class DocumentPageSlice(
    val pageLabel: String,
    val text: String
)

data class DocumentSearchMatch(
    val pageIndex: Int,
    val startIndex: Int,
    val endIndex: Int
)

private val PAGE_MARKER_REGEX = Regex("""---\s*Page\s+(\d+)\s*---""", RegexOption.IGNORE_CASE)

object DocumentViewerUtils {

    fun splitIntoPages(rawText: String): List<DocumentPageSlice> {
        val matches = PAGE_MARKER_REGEX.findAll(rawText).toList()
        if (matches.isEmpty()) {
            return listOf(DocumentPageSlice(pageLabel = "PAGE 1", text = rawText.trim()))
        }
        val pages = mutableListOf<DocumentPageSlice>()
        val preamble = rawText.substring(0, matches.first().range.first).trim()
        if (preamble.isNotBlank()) {
            pages.add(DocumentPageSlice(pageLabel = "HEADER", text = preamble))
        }
        matches.forEachIndexed { index, match ->
            val start = match.range.last + 1
            val end = if (index + 1 < matches.size) matches[index + 1].range.first else rawText.length
            val body = rawText.substring(start, end).trim()
            val pageNum = match.groupValues.getOrNull(1) ?: "${index + 1}"
            if (body.isNotBlank()) {
                pages.add(DocumentPageSlice(pageLabel = "PAGE $pageNum", text = body))
            }
        }
        return pages.ifEmpty { listOf(DocumentPageSlice(pageLabel = "PAGE 1", text = rawText.trim())) }
    }

    fun findQuoteRange(pageText: String, quote: String): IntRange? {
        val trimmed = quote.trim()
        if (trimmed.length < 8) return null
        val lowerPage = pageText.lowercase()
        val exactIdx = lowerPage.indexOf(trimmed.lowercase())
        if (exactIdx >= 0) {
            return exactIdx until (exactIdx + trimmed.length).coerceAtMost(pageText.length)
        }
        if (trimmed.length > 35) {
            val prefix = trimmed.take(35).lowercase()
            val prefixIdx = lowerPage.indexOf(prefix)
            if (prefixIdx >= 0) {
                return prefixIdx until (prefixIdx + trimmed.length).coerceAtMost(pageText.length)
            }
        }
        return null
    }

    fun findSearchMatches(
        pages: List<DocumentPageSlice>,
        query: String
    ): List<DocumentSearchMatch> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        val lowerQuery = clean.lowercase()
        val results = mutableListOf<DocumentSearchMatch>()
        pages.forEachIndexed { pageIdx, slice ->
            val lowerPage = slice.text.lowercase()
            var searchFrom = 0
            while (searchFrom < lowerPage.length) {
                val found = lowerPage.indexOf(lowerQuery, startIndex = searchFrom)
                if (found < 0) break
                results.add(
                    DocumentSearchMatch(
                        pageIndex = pageIdx,
                        startIndex = found,
                        endIndex = (found + clean.length).coerceAtMost(slice.text.length)
                    )
                )
                searchFrom = found + clean.length.coerceAtLeast(1)
            }
        }
        return results
    }

    fun buildRedactedSafeExportText(
        title: String,
        redactionResult: RedactionResult
    ): String = buildString {
        appendLine("====================================================")
        appendLine("FINEPRINT · PII-REDACTED SAFE CONTRACT COPY")
        appendLine("Document: $title")
        appendLine("Personal details masked locally: ${redactionResult.items.size}")
        appendLine("====================================================")
        appendLine()
        appendLine(redactionResult.redactedText.trim())
        appendLine()
        appendLine("----------------------------------------------------")
        appendLine("Exported locally by FinePrint. Informational only, not legal advice.")
    }
}
