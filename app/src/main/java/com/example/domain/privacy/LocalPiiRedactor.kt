package com.example.domain.privacy

import com.example.domain.model.RedactedItem
import com.example.domain.model.RedactionResult

/**
 * Local, 100% on-device PII scrubber. Masks sensitive identifiers before any bytes
 * leave the device to a cloud LLM or BYOK endpoint, and records a previewable diff.
 */
object LocalPiiRedactor {

    private val ssnRegex = Regex("""\b\d{3}-\d{2}-\d{4}\b""")
    private val emailRegex = Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")
    private val phoneRegex = Regex("""(?<!\d)(?:\+?1[-.\s]?)?(?:\(\d{3}\)|\d{3})[-.\s]\d{3}[-.\s]\d{4}\b""")
    private val cardRegex = Regex("""\b(?:\d{4}[-\s]?){3}\d{4}\b""")
    private val bankAccountRegex = Regex("""(?i)\b(?:account|routing|iban|acct)\s*(?:no\.?|number|#|:)?\s*([A-Z0-9-]{6,22})\b""")
    private val streetAddressRegex = Regex(
        """\b\d{1,5}\s+[A-Z][A-Za-z0-9.'-]+\s+(?:[A-Z][A-Za-z0-9.'-]+\s+)?(?:Street|St\.?|Avenue|Ave\.?|Road|Rd\.?|Boulevard|Blvd\.?|Drive|Dr\.?|Lane|Ln\.?|Court|Ct\.?|Way|Apt\.?\s*[A-Za-z0-9-]+)\b"""
    )
    private val labeledPartyRegex = Regex(
        """(?i)\b(Tenant|Member|Employee|Contractor|Client|Lessee|Applicant|Cardholder)(\s*Name)?\s*:\s*([A-Z][a-z]+(?:\s+[A-Z]\.?)?\s+[A-Z][a-z]+)\b"""
    )

    fun redact(text: String): RedactionResult {
        var working = text
        val items = mutableListOf<RedactedItem>()
        val tokenMap = LinkedHashMap<String, String>()

        fun maskValue(raw: String, category: String, prefix: String): String {
            tokenMap[raw]?.let { return it }
            val index = items.count { it.category == category } + 1
            val token = "[${prefix}_$index]"
            tokenMap[raw] = token
            items.add(
                RedactedItem(
                    token = token,
                    category = category,
                    originalPreview = obfuscatePreview(raw)
                )
            )
            return token
        }

        working = ssnRegex.replace(working) { m -> maskValue(m.value, "SSN / Tax ID", "SSN") }
        working = cardRegex.replace(working) { m -> maskValue(m.value, "Card Number", "CARD") }
        working = emailRegex.replace(working) { m -> maskValue(m.value, "Email Address", "EMAIL") }
        working = phoneRegex.replace(working) { m -> maskValue(m.value, "Phone Number", "PHONE") }
        working = bankAccountRegex.replace(working) { m ->
            val sensitive = m.groupValues[1]
            val token = maskValue(sensitive, "Bank / Account ID", "BANK_ID")
            m.value.replace(sensitive, token)
        }
        working = streetAddressRegex.replace(working) { m ->
            maskValue(m.value, "Street Address", "ADDRESS")
        }
        working = labeledPartyRegex.replace(working) { m ->
            val name = m.groupValues[3]
            val token = maskValue(name, "Personal Name", "PERSON")
            m.value.replace(name, token)
        }

        return RedactionResult(
            originalText = text,
            redactedText = working,
            items = items
        )
    }

    private fun obfuscatePreview(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.length <= 4 -> "••••"
            trimmed.contains("@") -> {
                val parts = trimmed.split("@")
                "${parts[0].take(2)}•••@${parts.getOrElse(1) { "•••" }}"
            }
            else -> "${trimmed.take(3)}••••${trimmed.takeLast(2)}"
        }
    }
}
