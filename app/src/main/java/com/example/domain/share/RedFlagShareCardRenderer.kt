package com.example.domain.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.model.ClauseFinding
import com.example.domain.model.ContractType
import com.example.domain.model.FindingSeverity
import com.example.domain.privacy.LocalPiiRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class RenderedShareCard(
    val bitmap: Bitmap,
    val fileUri: Uri,
    val caption: String
)

/**
 * Renders an anonymized, editorial 1080x1350 (4:5 portrait) PNG red-flag card
 * ready to post to Reddit, Threads, X, WhatsApp, or save/share via Android Share Sheet.
 */
object RedFlagShareCardRenderer {

    private const val WIDTH = 1080
    private const val HEIGHT = 1350
    private const val PADDING = 72f

    suspend fun renderToCache(
        context: Context,
        contractType: ContractType,
        finding: ClauseFinding
    ): RenderedShareCard = withContext(Dispatchers.Default) {
        val displaySerif = runCatching {
            ResourcesCompat.getFont(context, R.font.fraunces)
        }.getOrNull() ?: Typeface.create(Typeface.SERIF, Typeface.BOLD)

        val bodySans = runCatching {
            ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)
        }.getOrNull() ?: Typeface.SANS_SERIF

        val monoFont = runCatching {
            ResourcesCompat.getFont(context, R.font.jetbrains_mono)
        }.getOrNull() ?: Typeface.MONOSPACE

        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Colors matching FinePrint editorial Legal Navy & Parchment palette
        val navyDark = Color.parseColor("#0F2134")
        val navyDeep = Color.parseColor("#183450")
        val parchment = Color.parseColor("#FAF7F2")
        val linen = Color.parseColor("#EEE9DF")
        val ink = Color.parseColor("#161C24")
        val slate = Color.parseColor("#535D6B")
        val outline = Color.parseColor("#D5CFC3")

        val severityAccent = when (finding.severity) {
            FindingSeverity.RED_FLAG -> Color.parseColor("#C62828")
            FindingSeverity.WATCH_OUT -> Color.parseColor("#B5600B")
            FindingSeverity.MISSING_CLAUSE -> Color.parseColor("#0F6B5E")
            FindingSeverity.INFO_SAFE -> Color.parseColor("#132B43")
        }
        val severitySoftBg = when (finding.severity) {
            FindingSeverity.RED_FLAG -> Color.parseColor("#FDE6E6")
            FindingSeverity.WATCH_OUT -> Color.parseColor("#FFE6C9")
            FindingSeverity.MISSING_CLAUSE -> Color.parseColor("#CFF3EC")
            FindingSeverity.INFO_SAFE -> Color.parseColor("#D6E4F5")
        }

        // Background gradient (Deep Legal Navy frame)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(),
                navyDark, navyDeep, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)

        // Subtle decorative top corner accent arc
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = severityAccent
            alpha = 46
        }
        canvas.drawCircle(WIDTH.toFloat() - 60f, 80f, 220f, orbPaint)

        // Top brand bar
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(displaySerif, Typeface.BOLD)
            textSize = 42f
            color = Color.WHITE
        }
        canvas.drawText("FinePrint", PADDING, 108f, brandPaint)

        val tagPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bodySans
            textSize = 24f
            color = Color.parseColor("#B8C7DA")
        }
        canvas.drawText("ANONYMIZED CLAUSE SPOTTER", PADDING + 205f, 103f, tagPaint)

        // Main Ivory Parchment Card
        val cardRect = RectF(PADDING, 148f, WIDTH - PADDING, HEIGHT - 132f)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = parchment }
        canvas.drawRoundRect(cardRect, 40f, 40f, cardPaint)

        // Top severity ribbon bar clipped cleanly inside card top
        val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = severityAccent }
        canvas.drawRoundRect(
            RectF(cardRect.left, cardRect.top, cardRect.right, cardRect.top + 22f),
            12f, 12f, ribbonPaint
        )

        val innerLeft = cardRect.left + 58f
        val innerWidth = (cardRect.width() - 116f).toInt()
        var cursorY = cardRect.top + 78f

        // Severity & Contract Type pills
        val badgeText = "${finding.severity.label.uppercase()}  ·  ${contractType.displayName.uppercase()}"
        val badgeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(bodySans, Typeface.BOLD)
            textSize = 22f
            color = severityAccent
        }
        val badgeWidth = badgeTextPaint.measureText(badgeText) + 44f
        val badgeRect = RectF(innerLeft, cursorY, (innerLeft + badgeWidth).coerceAtMost(innerLeft + innerWidth), cursorY + 52f)
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = severitySoftBg }
        canvas.drawRoundRect(badgeRect, 14f, 14f, badgeBgPaint)
        canvas.drawText(badgeText, badgeRect.left + 22f, badgeRect.centerY() + 8f, badgeTextPaint)
        cursorY = badgeRect.bottom + 44f

        // Finding Headline
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(displaySerif, Typeface.BOLD)
            textSize = 52f
            color = ink
        }
        cursorY = drawStaticText(canvas, finding.title, titlePaint, innerLeft, cursorY, innerWidth, maxLines = 3, lineSpacing = 1.12f)
        cursorY += 32f

        // Plain English Explanation
        val sectionLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(bodySans, Typeface.BOLD)
            textSize = 22f
            color = slate
            letterSpacing = 0.08f
        }
        canvas.drawText("PLAIN ENGLISH", innerLeft, cursorY + 22f, sectionLabelPaint)
        cursorY += 40f

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bodySans
            textSize = 31f
            color = ink
        }
        cursorY = drawStaticText(
            canvas,
            finding.plainEnglishExplanation,
            bodyPaint,
            innerLeft,
            cursorY,
            innerWidth,
            maxLines = 4,
            lineSpacing = 1.25f
        )
        cursorY += 34f

        // Why It Matters callout
        if (finding.whyItMatters.isNotBlank()) {
            val whyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = bodySans
                textSize = 27f
                color = ink
            }
            val whyLayout = buildLayout(finding.whyItMatters, whyPaint, innerWidth - 48, 3, 1.24f)
            val boxHeight = whyLayout.height + 76f
            val whyRect = RectF(innerLeft, cursorY, innerLeft + innerWidth, cursorY + boxHeight)
            canvas.drawRoundRect(whyRect, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = linen })
            // Accent bar on left
            canvas.drawRoundRect(
                RectF(whyRect.left, whyRect.top, whyRect.left + 10f, whyRect.bottom),
                6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = severityAccent }
            )
            canvas.drawText("WHY IT MATTERS", whyRect.left + 32f, whyRect.top + 40f, sectionLabelPaint)
            canvas.save()
            canvas.translate(whyRect.left + 32f, whyRect.top + 56f)
            whyLayout.draw(canvas)
            canvas.restore()
            cursorY = whyRect.bottom + 34f
        }

        // Redacted Verbatim Quote block (auto-scrubs PII before sharing!)
        if (finding.exactQuote.isNotBlank() && cursorY < cardRect.bottom - 180f) {
            val safeQuote = LocalPiiRedactor.redact(finding.exactQuote).redactedText.take(220)
            val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = monoFont
                textSize = 23f
                color = Color.parseColor("#283546")
            }
            val quoteLayout = buildLayout("\"$safeQuote\"", quotePaint, innerWidth - 48, 4, 1.3f)
            val qBoxH = quoteLayout.height + 68f
            val qRect = RectF(innerLeft, cursorY, innerLeft + innerWidth, (cursorY + qBoxH).coerceAtMost(cardRect.bottom - 52f))
            canvas.drawRoundRect(qRect, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
                color = outline
            }
            canvas.drawRoundRect(qRect, 18f, 18f, strokePaint)
            canvas.drawText("EXCERPT (PII AUTO-REDACTED)", qRect.left + 26f, qRect.top + 36f, TextPaint(sectionLabelPaint).apply { textSize = 18f })
            canvas.save()
            canvas.translate(qRect.left + 26f, qRect.top + 50f)
            quoteLayout.draw(canvas)
            canvas.restore()
        }

        // Footer disclaimer outside parchment card
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bodySans
            textSize = 22f
            color = Color.parseColor("#CFD9E6")
        }
        canvas.drawText("Spotted privately with FinePrint · Informational fine-print reader, not legal advice.", PADDING, HEIGHT - 68f, footerPaint)

        // Write PNG to cacheDir/shared/
        val shareDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(shareDir, "fineprint_redflag_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 96, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

        val caption = "${finding.severity.label} in ${contractType.displayName}: ${finding.title} — ${finding.plainEnglishExplanation} (Spotted with FinePrint)"

        RenderedShareCard(
            bitmap = bitmap,
            fileUri = uri,
            caption = caption
        )
    }

    fun launchShareImageIntent(context: Context, card: RenderedShareCard) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, card.fileUri)
            putExtra(Intent.EXTRA_TEXT, card.caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Red-Flag Card"))
    }

    private fun buildLayout(
        text: String,
        paint: TextPaint,
        width: Int,
        maxLines: Int,
        lineSpacingMult: Float
    ): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(100))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, lineSpacingMult)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
    }

    private fun drawStaticText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        left: Float,
        top: Float,
        width: Int,
        maxLines: Int,
        lineSpacing: Float
    ): Float {
        val layout = buildLayout(text, paint, width, maxLines, lineSpacing)
        canvas.save()
        canvas.translate(left, top)
        layout.draw(canvas)
        canvas.restore()
        return top + layout.height
    }
}
