package com.example.domain.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.domain.model.ExtractedEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Zero-permission RFC 5545 (.ics) calendar reminder generator and FileProvider exporter.
 */
object IcsCalendarExporter {

    private const val DAY_MS = 86_400_000L

    fun parseTargetDateEpochMs(
        valueText: String,
        contextSnippet: String,
        anchorEpochMs: Long = System.currentTimeMillis()
    ): Long {
        val combined = "$valueText $contextSnippet"

        // 1. ISO date: YYYY-MM-DD
        Regex("""\b(20\d{2})-(\d{1,2})-(\d{1,2})\b""").find(combined)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (y != null && mo != null && d != null && mo in 1..12 && d in 1..31) {
                return calendarMidnightMs(y, mo - 1, d)
            }
        }

        // 2. Numeric date: MM/DD/YYYY or M/D/YYYY
        Regex("""\b(\d{1,2})/(\d{1,2})/(20\d{2})\b""").find(combined)?.let { m ->
            val mo = m.groupValues[1].toIntOrNull()
            val d = m.groupValues[2].toIntOrNull()
            val y = m.groupValues[3].toIntOrNull()
            if (y != null && mo != null && d != null && mo in 1..12 && d in 1..31) {
                return calendarMidnightMs(y, mo - 1, d)
            }
        }

        // 3. Named month date: e.g., Jan 15, 2027 or January 15 2027
        val monthMap = mapOf(
            "jan" to 0, "january" to 0,
            "feb" to 1, "february" to 1,
            "mar" to 2, "march" to 2,
            "apr" to 3, "april" to 3,
            "may" to 4,
            "jun" to 5, "june" to 5,
            "jul" to 6, "july" to 6,
            "aug" to 7, "august" to 7,
            "sep" to 8, "sept" to 8, "september" to 8,
            "oct" to 9, "october" to 9,
            "nov" to 10, "november" to 10,
            "dec" to 11, "december" to 11
        )
        Regex("""\b([A-Za-z]{3,9})\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(20\d{2})\b""")
            .find(combined)?.let { m ->
                val mo = monthMap[m.groupValues[1].lowercase(Locale.US)]
                val d = m.groupValues[2].toIntOrNull()
                val y = m.groupValues[3].toIntOrNull()
                if (mo != null && d != null && y != null && d in 1..31) {
                    return calendarMidnightMs(y, mo, d)
                }
            }

        // 4. Relative day count: e.g., "30 days", "60-day", "14 business days"
        Regex("""\b(\d{1,3})[\s-]+(?:business\s+)?days?\b""", RegexOption.IGNORE_CASE)
            .find(valueText)
            ?.groupValues?.getOrNull(1)
            ?.toIntOrNull()
            ?.takeIf { it in 1..365 }
            ?.let { days ->
                return anchorEpochMs + (days * DAY_MS)
            }

        // 5. Relative month count: e.g., "12 months", "6-month"
        Regex("""\b(\d{1,2})[\s-]+months?\b""", RegexOption.IGNORE_CASE)
            .find(valueText)
            ?.groupValues?.getOrNull(1)
            ?.toIntOrNull()
            ?.takeIf { it in 1..36 }
            ?.let { months ->
                return anchorEpochMs + (months * 30L * DAY_MS)
            }

        // Default fallback: 30 days from anchor
        return anchorEpochMs + (30L * DAY_MS)
    }

    fun buildIcsContent(
        contractTitle: String,
        entity: ExtractedEntity,
        eventDateEpochMs: Long = parseTargetDateEpochMs(entity.value, entity.contextSnippet),
        nowEpochMs: Long = System.currentTimeMillis(),
        uid: String = UUID.randomUUID().toString()
    ): String {
        val dateFormat = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val stampFormat = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        val startStr = dateFormat.format(Date(eventDateEpochMs))
        val endStr = dateFormat.format(Date(eventDateEpochMs + DAY_MS))
        val dtStamp = stampFormat.format(Date(nowEpochMs))

        val summary = escapeIcs("FinePrint Deadline: ${entity.label} ($contractTitle)")
        val description = escapeIcs(
            buildString {
                append("Contract: $contractTitle\n")
                append("Clause Term: ${entity.label} — ${entity.value}\n")
                if (entity.contextSnippet.isNotBlank()) {
                    append("\nContext:\n${entity.contextSnippet}\n")
                }
                append("\nReminder exported by FinePrint.")
            }
        )

        return buildString {
            append("BEGIN:VCALENDAR\r\n")
            append("VERSION:2.0\r\n")
            append("PRODID:-//FinePrint//Contract Deadline//EN\r\n")
            append("CALSCALE:GREGORIAN\r\n")
            append("METHOD:PUBLISH\r\n")
            append("BEGIN:VEVENT\r\n")
            append("UID:$uid@fineprint.local\r\n")
            append("DTSTAMP:$dtStamp\r\n")
            append("DTSTART;VALUE=DATE:$startStr\r\n")
            append("DTEND;VALUE=DATE:$endStr\r\n")
            append("SUMMARY:$summary\r\n")
            append("DESCRIPTION:$description\r\n")
            append("BEGIN:VALARM\r\n")
            append("ACTION:DISPLAY\r\n")
            append("DESCRIPTION:$summary\r\n")
            append("TRIGGER:-P3D\r\n")
            append("END:VALARM\r\n")
            append("END:VEVENT\r\n")
            append("END:VCALENDAR\r\n")
        }
    }

    fun exportToCacheAndShare(
        context: Context,
        contractTitle: String,
        entity: ExtractedEntity
    ): Result<String> = runCatching {
        val targetMs = parseTargetDateEpochMs(entity.value, entity.contextSnippet)
        val icsContent = buildIcsContent(
            contractTitle = contractTitle,
            entity = entity,
            eventDateEpochMs = targetMs
        )
        val slug = "${contractTitle}_${entity.label}".lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(32)
            .ifBlank { "deadline" }
        val fileName = "fineprint_${slug}.ics"
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val outFile = File(dir, fileName)
        outFile.writeText(icsContent, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/calendar"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "FinePrint Deadline: ${entity.label} ($contractTitle)")
            putExtra(Intent.EXTRA_TEXT, "Calendar reminder (.ics) for ${entity.label}: ${entity.value}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Export Calendar Reminder (.ics)").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        fileName
    }

    fun buildBatchIcsContent(
        reminders: List<com.example.data.local.DeadlineReminder>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): String {
        val dateFormat = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val stampFormat = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val dtStamp = stampFormat.format(Date(nowEpochMs))

        return buildString {
            append("BEGIN:VCALENDAR\r\n")
            append("VERSION:2.0\r\n")
            append("PRODID:-//FinePrint//Contract Deadlines//EN\r\n")
            append("CALSCALE:GREGORIAN\r\n")
            append("METHOD:PUBLISH\r\n")
            reminders.sortedBy { it.triggerAtEpochMs }.forEach { rem ->
                val startStr = dateFormat.format(Date(rem.triggerAtEpochMs))
                val endStr = dateFormat.format(Date(rem.triggerAtEpochMs + DAY_MS))
                val uid = rem.id.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { UUID.randomUUID().toString() }
                val summary = escapeIcs("FinePrint: ${rem.label} (${rem.contractTitle})")
                val description = escapeIcs(
                    "Contract: ${rem.contractTitle}\nDeadline: ${rem.label} — ${rem.valueText}\nExported by FinePrint."
                )
                append("BEGIN:VEVENT\r\n")
                append("UID:$uid@fineprint.local\r\n")
                append("DTSTAMP:$dtStamp\r\n")
                append("DTSTART;VALUE=DATE:$startStr\r\n")
                append("DTEND;VALUE=DATE:$endStr\r\n")
                append("SUMMARY:$summary\r\n")
                append("DESCRIPTION:$description\r\n")
                append("BEGIN:VALARM\r\n")
                append("ACTION:DISPLAY\r\n")
                append("DESCRIPTION:$summary\r\n")
                append("TRIGGER:-P3D\r\n")
                append("END:VALARM\r\n")
                append("END:VEVENT\r\n")
            }
            append("END:VCALENDAR\r\n")
        }
    }

    fun exportBatchToCacheAndShare(
        context: Context,
        reminders: List<com.example.data.local.DeadlineReminder>
    ): Result<String> = runCatching {
        require(reminders.isNotEmpty()) { "No active deadline alerts to export." }
        val icsContent = buildBatchIcsContent(reminders)
        val fileName = "fineprint_all_deadlines.ics"
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val outFile = File(dir, fileName)
        outFile.writeText(icsContent, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/calendar"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "FinePrint Deadlines (${reminders.size} reminders)")
            putExtra(
                Intent.EXTRA_TEXT,
                "Combined FinePrint calendar (.ics) with ${reminders.size} upcoming contract deadline(s)."
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Export All Deadlines (.ics)").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        fileName
    }

    private fun calendarMidnightMs(year: Int, monthZeroBased: Int, day: Int): Long {
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, monthZeroBased, day, 12, 0, 0)
        }.timeInMillis
    }

    private fun escapeIcs(raw: String): String {
        return raw
            .replace("\\", "\\\\")
            .replace(";", "\\;")
            .replace(",", "\\,")
            .replace("\r\n", "\\n")
            .replace("\n", "\\n")
    }
}
