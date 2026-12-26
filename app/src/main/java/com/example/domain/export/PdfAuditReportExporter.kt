package com.example.domain.export

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.local.SavedContract
import com.example.domain.model.ClauseTriageStatus
import com.example.domain.model.FindingSeverity
import com.example.domain.model.OverallRiskLevel
import com.example.domain.privacy.LocalPiiRedactor
import com.example.domain.readiness.ReadinessVerdict
import com.example.domain.readiness.SignReadinessEvaluator
import com.example.domain.readiness.SignReadinessResult
import com.example.domain.redline.ClauseRedlineEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExportedPdfReport(
    val fileUri: Uri,
    val fileName: String,
    val pageCount: Int
)

data class PdfFindingSection(
    val title: String,
    val severity: FindingSeverity,
    val triageStatus: ClauseTriageStatus,
    val explanation: String,
    val whyItMatters: String?,
    val exactQuote: String?,
    val suggestedPushback: String?,
    val fairRewrite: String?,
    val personalNote: String?
)

data class PdfEntitySection(
    val label: String,
    val kindLabel: String,
    val value: String,
    val contextSnippet: String
)

data class PdfAuditReportContent(
    val title: String,
    val contractTypeLabel: String,
    val userRoleLabel: String,
    val overallRiskLevel: OverallRiskLevel,
    val engineUsedLabel: String,
    val readiness: SignReadinessResult,
    val executiveSummary: String,
    val findings: List<PdfFindingSection>,
    val entities: List<PdfEntitySection>
)

/**
 * Generates a formatted, multi-page US Letter (612 x 792 pt) PDF audit report
 * entirely on-device using Android's native PdfDocument API.
 */
object PdfAuditReportExporter {

    fun buildReportContent(
        contract: SavedContract,
        redactPii: Boolean,
        includeTriageNotes: Boolean,
        includeFairRewrites: Boolean = true
    ): PdfAuditReportContent {
        fun clean(input: String): String =
            if (redactPii && input.isNotBlank()) LocalPiiRedactor.redact(input).redactedText else input

        val readiness = SignReadinessEvaluator.evaluate(contract.report)
        val findings = contract.report.findings.map { finding ->
            val fairRewrite = if (includeFairRewrites && finding.severity != FindingSeverity.INFO_SAFE) {
                clean(ClauseRedlineEngine.generateRedline(finding, contract.userRole).fairRewrite)
            } else {
                null
            }
            PdfFindingSection(
                title = finding.title,
                severity = finding.severity,
                triageStatus = finding.triageStatus,
                explanation = clean(finding.plainEnglishExplanation),
                whyItMatters = finding.whyItMatters.takeIf { it.isNotBlank() }?.let(::clean),
                exactQuote = finding.exactQuote.takeIf { it.isNotBlank() }?.let(::clean),
                suggestedPushback = finding.suggestedPushback.takeIf { it.isNotBlank() }?.let(::clean),
                fairRewrite = fairRewrite,
                personalNote = if (includeTriageNotes && finding.userNote.isNotBlank()) clean(finding.userNote) else null
            )
        }
        val entities = contract.report.entities.map { entity ->
            PdfEntitySection(
                label = entity.label,
                kindLabel = entity.kind.label,
                value = entity.value,
                contextSnippet = clean(entity.contextSnippet)
            )
        }
        return PdfAuditReportContent(
            title = contract.title,
            contractTypeLabel = contract.contractType.displayName,
            userRoleLabel = contract.userRole.displayName,
            overallRiskLevel = contract.report.overallRiskLevel,
            engineUsedLabel = contract.report.engineUsedLabel,
            readiness = readiness,
            executiveSummary = clean(contract.report.plainEnglishSummary),
            findings = findings,
            entities = entities
        )
    }

    suspend fun exportToCache(
        context: Context,
        contract: SavedContract,
        redactPii: Boolean,
        includeTriageNotes: Boolean,
        includeFairRewrites: Boolean = true
    ): ExportedPdfReport = withContext(Dispatchers.Default) {
        val content = buildReportContent(
            contract = contract,
            redactPii = redactPii,
            includeTriageNotes = includeTriageNotes,
            includeFairRewrites = includeFairRewrites
        )
        val palette = PdfColorPalette()
        val type = PdfTypography(context, palette)
        val pdf = PdfDocument()
        try {
            val paginator = PdfCanvasPaginator(
                pdf = pdf,
                contractTitle = content.title,
                redactPii = redactPii,
                palette = palette,
                type = type
            )
            val dateFormat = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())
            val formattedDate = dateFormat.format(Date(contract.report.analyzedAtEpochMs))
            val marginX = PdfCanvasPaginator.MARGIN_X
            val contentWidth = PdfCanvasPaginator.CONTENT_WIDTH

            paginator.startNewPage(isFirstPage = true)

            val titleLayout = paginator.buildLayout(content.title, type.titlePaint, contentWidth.toInt())
            paginator.canvas.save(); paginator.canvas.translate(marginX, paginator.y); titleLayout.draw(paginator.canvas); paginator.canvas.restore()
            paginator.y += titleLayout.height + 6f

            paginator.canvas.drawText(
                "${content.contractTypeLabel}  ·  Perspective: ${content.userRoleLabel}  ·  $formattedDate",
                marginX, paginator.y + 9f, type.metaPaint
            )
            paginator.y += 20f

            val (riskBg, riskFg) = when (content.overallRiskLevel) {
                OverallRiskLevel.HIGH -> palette.redSoft to palette.red
                OverallRiskLevel.MODERATE -> palette.amberSoft to palette.amber
                OverallRiskLevel.LOW -> palette.tealSoft to palette.teal
            }
            val badgeW = paginator.drawPill(content.overallRiskLevel.label.uppercase(), marginX, paginator.y, riskBg, riskFg, 8f)
            paginator.drawPill(content.engineUsedLabel, marginX + badgeW + 8f, paginator.y, palette.blueSoft, palette.navy, 7.5f)
            paginator.y += 24f

            drawReadinessCard(paginator, palette, type, content.readiness)
            drawSummaryAndStats(paginator, palette, type, contract, content.executiveSummary)
            drawFindingsSection(paginator, palette, type, content.findings)
            drawEntitiesSection(paginator, palette, type, content.entities)

            paginator.finishDocument()

            val safeTitle = contract.title.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(32)
                .ifBlank { "contract" }
            val fileName = "fineprint_audit_${safeTitle}_${System.currentTimeMillis()}.pdf"
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { stream -> pdf.writeTo(stream) }

            val fileUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            ExportedPdfReport(fileUri = fileUri, fileName = fileName, pageCount = paginator.pageNumber)
        } finally {
            pdf.close()
        }
    }

    private fun drawReadinessCard(
        paginator: PdfCanvasPaginator,
        palette: PdfColorPalette,
        type: PdfTypography,
        readiness: SignReadinessResult
    ) {
        val marginX = PdfCanvasPaginator.MARGIN_X
        val contentWidth = PdfCanvasPaginator.CONTENT_WIDTH
        val (readyBg, readyFg) = when (readiness.verdict) {
            ReadinessVerdict.DO_NOT_SIGN -> palette.redSoft to palette.red
            ReadinessVerdict.CAUTION -> palette.amberSoft to palette.amber
            ReadinessVerdict.READY_TO_SIGN -> palette.tealSoft to palette.teal
        }
        val summaryLayout = paginator.buildLayout(readiness.summaryText, type.bodyPaint, (contentWidth - 104f).toInt())
        val boxH = maxOf(48f, summaryLayout.height + 28f)
        val rect = RectF(marginX, paginator.y, marginX + contentWidth, paginator.y + boxH)
        paginator.canvas.drawRoundRect(rect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = readyBg })
        paginator.canvas.drawRoundRect(
            rect, 8f, 8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = readyFg; style = Paint.Style.STROKE; strokeWidth = 0.8f }
        )
        val scorePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = readyFg; textSize = 18f; typeface = Typeface.create(type.displaySerif, Typeface.BOLD)
        }
        paginator.canvas.drawText("${readiness.score}/100", marginX + 12f, paginator.y + 26f, scorePaint)
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = readyFg; textSize = 7f; typeface = Typeface.create(type.bodySans, Typeface.BOLD)
        }
        paginator.canvas.drawText("READINESS", marginX + 12f, paginator.y + 39f, subPaint)
        val headPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = readyFg; textSize = 10.5f; typeface = Typeface.create(type.bodySans, Typeface.BOLD)
        }
        paginator.canvas.drawText("VERDICT: ${readiness.verdict.headline.uppercase()}", marginX + 90f, paginator.y + 16f, headPaint)
        paginator.canvas.save(); paginator.canvas.translate(marginX + 90f, paginator.y + 22f); summaryLayout.draw(paginator.canvas); paginator.canvas.restore()
        paginator.y += boxH + 12f
    }

    private fun drawSummaryAndStats(
        paginator: PdfCanvasPaginator,
        palette: PdfColorPalette,
        type: PdfTypography,
        contract: SavedContract,
        summaryText: String
    ) {
        val marginX = PdfCanvasPaginator.MARGIN_X
        val contentWidth = PdfCanvasPaginator.CONTENT_WIDTH
        val summaryLayout = paginator.buildLayout(summaryText, type.bodyPaint, (contentWidth - 24f).toInt())
        val boxH = summaryLayout.height + 28f
        val rect = RectF(marginX, paginator.y, marginX + contentWidth, paginator.y + boxH)
        paginator.canvas.drawRoundRect(rect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.parchment })
        paginator.canvas.drawRoundRect(
            rect, 8f, 8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.outline; style = Paint.Style.STROKE; strokeWidth = 0.8f }
        )
        paginator.canvas.drawText("EXECUTIVE SUMMARY", marginX + 12f, paginator.y + 14f, type.sectionLabelPaint)
        paginator.canvas.save(); paginator.canvas.translate(marginX + 12f, paginator.y + 21f); summaryLayout.draw(paginator.canvas); paginator.canvas.restore()
        paginator.y += boxH + 12f

        val stats = listOf(
            Triple("${contract.report.redFlagCount}", "RED FLAGS", palette.redSoft to palette.red),
            Triple("${contract.report.watchOutCount}", "WATCH-OUTS", palette.amberSoft to palette.amber),
            Triple("${contract.report.missingCount}", "MISSING", palette.blueSoft to palette.navy),
            Triple("${contract.report.resolvedCount}", "RESOLVED", palette.tealSoft to palette.teal)
        )
        val gap = 8f
        val statW = (contentWidth - (gap * 3)) / 4f
        val statH = 46f
        stats.forEachIndexed { idx, (value, label, colors) ->
            val sx = marginX + idx * (statW + gap)
            paginator.canvas.drawRoundRect(RectF(sx, paginator.y, sx + statW, paginator.y + statH), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.first })
            val numP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.second; textSize = 18f; typeface = Typeface.create(type.displaySerif, Typeface.BOLD) }
            val lblP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.second; textSize = 6.8f; typeface = Typeface.create(type.bodySans, Typeface.BOLD) }
            paginator.canvas.drawText(value, sx + (statW - numP.measureText(value)) / 2f, paginator.y + 24f, numP)
            paginator.canvas.drawText(label, sx + (statW - lblP.measureText(label)) / 2f, paginator.y + 38f, lblP)
        }
        paginator.y += statH + 10f

        val triage = "Clause Triage: ${contract.report.openCount} Open  ·  ${contract.report.negotiatingCount} Negotiating  ·  ${contract.report.resolvedCount} Resolved  ·  ${contract.report.acceptedCount} Accepted"
        paginator.canvas.drawText(triage, marginX, paginator.y + 9f, type.metaPaint)
        paginator.y += 22f
    }

    private fun drawFindingsSection(
        paginator: PdfCanvasPaginator,
        palette: PdfColorPalette,
        type: PdfTypography,
        findings: List<PdfFindingSection>
    ) {
        val marginX = PdfCanvasPaginator.MARGIN_X
        val contentWidth = PdfCanvasPaginator.CONTENT_WIDTH
        paginator.ensureSpace(44f)
        paginator.canvas.drawText("Clause Findings (${findings.size})", marginX, paginator.y + 12f, type.sectionHeadingPaint)
        paginator.y += 22f

        val innerW = (contentWidth - 24f).toInt()
        findings.forEach { finding ->
            val (sevBg, sevFg) = when (finding.severity) {
                FindingSeverity.RED_FLAG -> palette.redSoft to palette.red
                FindingSeverity.WATCH_OUT -> palette.amberSoft to palette.amber
                FindingSeverity.MISSING_CLAUSE -> palette.blueSoft to palette.navy
                FindingSeverity.INFO_SAFE -> palette.tealSoft to palette.teal
            }
            val (triBg, triFg) = when (finding.triageStatus) {
                ClauseTriageStatus.OPEN -> android.graphics.Color.parseColor("#ECEFF3") to palette.slate
                ClauseTriageStatus.NEGOTIATING -> palette.amberSoft to palette.amber
                ClauseTriageStatus.RESOLVED -> palette.tealSoft to palette.teal
                ClauseTriageStatus.ACCEPTED -> palette.blueSoft to palette.navy
            }

            val titleL = paginator.buildLayout(finding.title, type.findingTitlePaint, innerW)
            val explainL = paginator.buildLayout(finding.explanation, type.bodyPaint, innerW)
            val whyL = finding.whyItMatters?.let { paginator.buildLayout("Why it matters: $it", type.bodyPaint, innerW) }
            val quoteL = finding.exactQuote?.let { paginator.buildLayout("\"$it\"", type.quotePaint, innerW - 14) }
            val pushL = finding.suggestedPushback?.let { paginator.buildLayout("Suggested pushback: $it", type.bodyPaint, innerW) }
            val rewriteL = finding.fairRewrite?.let { paginator.buildLayout("Fair rewrite: \"$it\"", type.rewritePaint, innerW - 14) }
            val noteL = finding.personalNote?.let { paginator.buildLayout("Personal note: $it", type.notePaint, innerW) }

            var cardH = 12f + 18f + titleL.height + 5f + explainL.height + 8f
            if (whyL != null) cardH += whyL.height + 6f
            if (quoteL != null) cardH += quoteL.height + 16f
            if (pushL != null) cardH += pushL.height + 6f
            if (rewriteL != null) cardH += rewriteL.height + 16f
            if (noteL != null) cardH += noteL.height + 6f
            cardH += 6f

            paginator.ensureSpace(cardH)
            val cardRect = RectF(marginX, paginator.y, marginX + contentWidth, paginator.y + cardH)
            paginator.canvas.drawRoundRect(cardRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.white })
            paginator.canvas.drawRoundRect(cardRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.outline; style = Paint.Style.STROKE; strokeWidth = 0.8f })
            paginator.canvas.drawRoundRect(RectF(marginX, paginator.y, marginX + 4f, paginator.y + cardH), 2f, 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sevFg })

            var cy = paginator.y + 10f
            val sevW = paginator.drawPill(finding.severity.label.uppercase(), marginX + 12f, cy, sevBg, sevFg, 7f)
            paginator.drawPill("STATUS: ${finding.triageStatus.label.uppercase()}", marginX + 12f + sevW + 6f, cy, triBg, triFg, 7f)
            cy += 20f

            paginator.canvas.save(); paginator.canvas.translate(marginX + 12f, cy); titleL.draw(paginator.canvas); paginator.canvas.restore()
            cy += titleL.height + 4f
            paginator.canvas.save(); paginator.canvas.translate(marginX + 12f, cy); explainL.draw(paginator.canvas); paginator.canvas.restore()
            cy += explainL.height + 5f

            if (whyL != null) {
                paginator.canvas.save(); paginator.canvas.translate(marginX + 12f, cy); whyL.draw(paginator.canvas); paginator.canvas.restore()
                cy += whyL.height + 5f
            }
            if (quoteL != null) {
                val qRect = RectF(marginX + 12f, cy, marginX + contentWidth - 12f, cy + quoteL.height + 10f)
                paginator.canvas.drawRoundRect(qRect, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.parchment })
                paginator.canvas.save(); paginator.canvas.translate(marginX + 19f, cy + 5f); quoteL.draw(paginator.canvas); paginator.canvas.restore()
                cy += quoteL.height + 15f
            }
            if (pushL != null) {
                paginator.canvas.save(); paginator.canvas.translate(marginX + 12f, cy); pushL.draw(paginator.canvas); paginator.canvas.restore()
                cy += pushL.height + 5f
            }
            if (rewriteL != null) {
                val rRect = RectF(marginX + 12f, cy, marginX + contentWidth - 12f, cy + rewriteL.height + 10f)
                val tint = android.graphics.Color.argb(95, android.graphics.Color.red(palette.tealSoft), android.graphics.Color.green(palette.tealSoft), android.graphics.Color.blue(palette.tealSoft))
                paginator.canvas.drawRoundRect(rRect, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint })
                paginator.canvas.save(); paginator.canvas.translate(marginX + 19f, cy + 5f); rewriteL.draw(paginator.canvas); paginator.canvas.restore()
                cy += rewriteL.height + 15f
            }
            if (noteL != null) {
                paginator.canvas.save(); paginator.canvas.translate(marginX + 12f, cy); noteL.draw(paginator.canvas); paginator.canvas.restore()
            }
            paginator.y += cardH + 10f
        }
    }

    private fun drawEntitiesSection(
        paginator: PdfCanvasPaginator,
        palette: PdfColorPalette,
        type: PdfTypography,
        entities: List<PdfEntitySection>
    ) {
        if (entities.isEmpty()) return
        val marginX = PdfCanvasPaginator.MARGIN_X
        val contentWidth = PdfCanvasPaginator.CONTENT_WIDTH
        paginator.ensureSpace(56f)
        paginator.y += 6f
        paginator.canvas.drawText("Money, Fees & Deadlines (${entities.size})", marginX, paginator.y + 12f, type.sectionHeadingPaint)
        paginator.y += 22f

        entities.forEach { entity ->
            val snippetL = if (entity.contextSnippet.isNotBlank()) paginator.buildLayout(entity.contextSnippet, type.metaPaint, (contentWidth - 120f).toInt()) else null
            val rowH = (snippetL?.height ?: 0) + 26f
            paginator.ensureSpace(rowH)

            paginator.canvas.drawRoundRect(RectF(marginX, paginator.y, marginX + contentWidth, paginator.y + rowH), 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.parchment })
            val lblP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.ink; textSize = 9f; typeface = Typeface.create(type.bodySans, Typeface.BOLD) }
            val valP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.navy; textSize = 10.5f; typeface = Typeface.create(type.bodySans, Typeface.BOLD) }
            paginator.canvas.drawText("${entity.label} (${entity.kindLabel})", marginX + 10f, paginator.y + 14f, lblP)
            paginator.canvas.drawText(entity.value, marginX + contentWidth - 10f - valP.measureText(entity.value), paginator.y + 15f, valP)
            if (snippetL != null) {
                paginator.canvas.save(); paginator.canvas.translate(marginX + 10f, paginator.y + 20f); snippetL.draw(paginator.canvas); paginator.canvas.restore()
            }
            paginator.y += rowH + 6f
        }
    }

    fun launchSharePdfIntent(context: Context, report: ExportedPdfReport, contractTitle: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, report.fileUri)
            putExtra(Intent.EXTRA_SUBJECT, "FinePrint Audit Report: $contractTitle")
            putExtra(
                Intent.EXTRA_TEXT,
                "Attached is the FinePrint contract audit report for \"$contractTitle\" (${report.pageCount} page(s)). Informational summary only — not legal advice."
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export PDF Audit Report"))
    }
}
