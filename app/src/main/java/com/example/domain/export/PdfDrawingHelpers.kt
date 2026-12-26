package com.example.domain.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.privacy.LocalPiiRedactor

internal class PdfColorPalette {
    val navy = Color.parseColor("#132B43")
    val parchment = Color.parseColor("#FAF7F2")
    val ink = Color.parseColor("#161C24")
    val slate = Color.parseColor("#535D6B")
    val outline = Color.parseColor("#D5CFC3")
    val red = Color.parseColor("#C62828")
    val redSoft = Color.parseColor("#FDE6E6")
    val amber = Color.parseColor("#B5600B")
    val amberSoft = Color.parseColor("#FFE6C9")
    val teal = Color.parseColor("#0F6B5E")
    val tealSoft = Color.parseColor("#CFF3EC")
    val blueSoft = Color.parseColor("#E3EDF8")
    val white = Color.WHITE
}

internal class PdfTypography(context: Context, palette: PdfColorPalette) {
    val displaySerif: Typeface = runCatching {
        ResourcesCompat.getFont(context, R.font.fraunces)
    }.getOrNull() ?: Typeface.create(Typeface.SERIF, Typeface.BOLD)

    val bodySans: Typeface = runCatching {
        ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)
    }.getOrNull() ?: Typeface.SANS_SERIF

    val monoFont: Typeface = runCatching {
        ResourcesCompat.getFont(context, R.font.jetbrains_mono)
    }.getOrNull() ?: Typeface.MONOSPACE

    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.ink
        textSize = 18f
        typeface = Typeface.create(displaySerif, Typeface.BOLD)
    }

    val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.slate
        textSize = 9f
        typeface = bodySans
    }

    val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.ink
        textSize = 9.5f
        typeface = bodySans
    }

    val sectionLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.slate
        textSize = 7.5f
        typeface = Typeface.create(bodySans, Typeface.BOLD)
    }

    val sectionHeadingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.navy
        textSize = 13f
        typeface = Typeface.create(displaySerif, Typeface.BOLD)
    }

    val findingTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.ink
        textSize = 10.5f
        typeface = Typeface.create(bodySans, Typeface.BOLD)
    }

    val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2A3340")
        textSize = 8f
        typeface = monoFont
    }

    val notePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.navy
        textSize = 8.5f
        typeface = Typeface.create(bodySans, Typeface.ITALIC)
    }

    val rewritePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.teal
        textSize = 8.5f
        typeface = bodySans
    }
}

internal class PdfCanvasPaginator(
    private val pdf: PdfDocument,
    private val contractTitle: String,
    private val redactPii: Boolean,
    private val palette: PdfColorPalette,
    private val type: PdfTypography
) {
    companion object {
        const val PAGE_WIDTH = 612
        const val PAGE_HEIGHT = 792
        const val MARGIN_X = 40f
        const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2)
        const val HEADER_BAR_HEIGHT = 68f
        const val FOOTER_RESERVED = 44f
        const val MAX_Y = PAGE_HEIGHT - FOOTER_RESERVED
    }

    var pageNumber: Int = 0
        private set
    private lateinit var currentPage: PdfDocument.Page
    lateinit var canvas: Canvas
        private set
    var y: Float = 0f

    fun startNewPage(isFirstPage: Boolean) {
        if (pageNumber > 0) {
            drawFooter(canvas, pageNumber)
            pdf.finishPage(currentPage)
        }
        pageNumber += 1
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        currentPage = pdf.startPage(pageInfo)
        canvas = currentPage.canvas
        canvas.drawColor(palette.white)

        if (isFirstPage) {
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.navy }
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), HEADER_BAR_HEIGHT, headerPaint)

            val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.white
                textSize = 20f
                typeface = Typeface.create(type.displaySerif, Typeface.BOLD)
            }
            canvas.drawText("FinePrint", MARGIN_X, 34f, brandPaint)

            val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD6E2")
                textSize = 9.5f
                typeface = type.bodySans
            }
            canvas.drawText("Contract Audit & Risk Report", MARGIN_X, 50f, subtitlePaint)

            val tagText = if (redactPii) "PII-REDACTED COPY" else "FULL AUDIT COPY"
            val tagPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F5EBD6")
                textSize = 8f
                typeface = Typeface.create(type.monoFont, Typeface.BOLD)
            }
            val tw = tagPaint.measureText(tagText)
            canvas.drawText(tagText, PAGE_WIDTH - MARGIN_X - tw, 40f, tagPaint)

            y = HEADER_BAR_HEIGHT + 22f
        } else {
            val smallBrand = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.navy
                textSize = 9f
                typeface = Typeface.create(type.bodySans, Typeface.BOLD)
            }
            canvas.drawText("FinePrint Audit Report · ${contractTitle.take(48)}", MARGIN_X, 28f, smallBrand)
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.outline
                strokeWidth = 0.75f
            }
            canvas.drawLine(MARGIN_X, 36f, PAGE_WIDTH - MARGIN_X, 36f, linePaint)
            y = 52f
        }
    }

    fun ensureSpace(neededHeight: Float) {
        if (y + neededHeight > MAX_Y) {
            startNewPage(isFirstPage = false)
        }
    }

    fun finishDocument() {
        if (pageNumber > 0) {
            drawFooter(canvas, pageNumber)
            pdf.finishPage(currentPage)
        }
    }

    fun buildLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(40))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.08f)
            .setIncludePad(false)
            .build()
    }

    fun drawPill(
        text: String,
        x: Float,
        topY: Float,
        bgColor: Int,
        fgColor: Int,
        textSize: Float = 7.5f
    ): Float {
        val pillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgColor
            this.textSize = textSize
            typeface = Typeface.create(type.bodySans, Typeface.BOLD)
        }
        val padX = 7f
        val h = textSize + 8f
        val w = pillPaint.measureText(text) + (padX * 2)
        val rect = RectF(x, topY, x + w, topY + h)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        canvas.drawRoundRect(rect, 5f, 5f, bgPaint)
        canvas.drawText(text, x + padX, topY + h - 4.5f, pillPaint)
        return w
    }

    fun maybeRedact(input: String): String {
        return if (redactPii && input.isNotBlank()) {
            LocalPiiRedactor.redact(input).redactedText
        } else {
            input
        }
    }

    private fun drawFooter(c: Canvas, num: Int) {
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.outline
            strokeWidth = 0.75f
        }
        c.drawLine(MARGIN_X, PAGE_HEIGHT - 32f, PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 32f, linePaint)

        val footPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.slate
            textSize = 7.5f
            typeface = type.bodySans
        }
        c.drawText(
            "Informational summary only — not legal advice. Generated locally by FinePrint.",
            MARGIN_X,
            PAGE_HEIGHT - 19f,
            footPaint
        )
        val pageText = "Page $num"
        val tw = footPaint.measureText(pageText)
        c.drawText(pageText, PAGE_WIDTH - MARGIN_X - tw, PAGE_HEIGHT - 19f, footPaint)
    }
}
