package com.example.domain.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "DocumentTextExtractor"
private const val MAX_PDF_PAGES = 20

data class ExtractionOutcome(
    val extractedText: String,
    val pageCount: Int,
    val methodLabel: String,
    val lowConfidenceWarning: String? = null
)

/**
 * Real on-device document text extractor:
 * - PDFs: Renders each page via Android PdfRenderer and runs on-device ML Kit OCR.
 * - Multi-page Photos / Camera Batches: Runs on-device ML Kit OCR sequentially across pages.
 * - Plain text files: Reads UTF-8 text directly.
 */
class DocumentTextExtractor(private val context: Context) {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun extractFromUri(uri: Uri): ExtractionOutcome = withContext(Dispatchers.IO) {
        val mimeType = context.contentResolver.getType(uri).orEmpty().lowercase()
        val pathHint = uri.toString().lowercase()
        when {
            mimeType == "application/pdf" || pathHint.endsWith(".pdf") -> extractFromPdf(uri)
            mimeType.startsWith("text/") || pathHint.endsWith(".txt") -> extractFromPlainText(uri)
            else -> extractFromImage(uri)
        }
    }

    suspend fun extractFromMultipleImages(
        uris: List<Uri>,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): ExtractionOutcome = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) throw IllegalStateException("No pages queued to scan.")
        val builder = StringBuilder()
        var lowTextPages = 0
        uris.forEachIndexed { index, uri ->
            onPageProgress(index + 1, uris.size)
            val bitmap = decodeScaledBitmap(uri, maxDim = 2048)
            if (bitmap != null) {
                try {
                    val rotation = readExifRotationDegrees(uri)
                    val pageText = recognizeBitmap(bitmap, rotation).trim()
                    if (pageText.length < 40) lowTextPages++
                    if (builder.isNotEmpty()) builder.append("\n\n")
                    builder.append("--- Page ${index + 1} ---\n").append(pageText)
                } finally {
                    bitmap.recycle()
                }
            }
        }
        val combined = builder.toString().trim()
        val warning = when {
            combined.length < 60 -> "Very little text detected across scanned pages. Try brighter, flatter photos or edit text below."
            lowTextPages > 0 -> "$lowTextPages page(s) had sparse text. Review the extracted text before scanning."
            else -> null
        }
        ExtractionOutcome(
            extractedText = combined,
            pageCount = uris.size,
            methodLabel = "Multi-Page Batch · ML Kit OCR",
            lowConfidenceWarning = warning
        )
    }

    private suspend fun extractFromPlainText(uri: Uri): ExtractionOutcome {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalStateException("Unable to read text file.")
        return ExtractionOutcome(
            extractedText = text.trim(),
            pageCount = 1,
            methodLabel = "Direct Text Import"
        )
    }

    private suspend fun extractFromPdf(uri: Uri): ExtractionOutcome {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("Unable to open PDF file.")
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val totalPages = renderer.pageCount
                if (totalPages == 0) {
                    throw IllegalStateException("This PDF has no readable pages.")
                }
                val pagesToProcess = totalPages.coerceAtMost(MAX_PDF_PAGES)
                val builder = StringBuilder()

                for (index in 0 until pagesToProcess) {
                    renderer.openPage(index).use { page ->
                        val scale = 2.0f
                        val width = (page.width * scale).toInt().coerceIn(600, 2000)
                        val height = (page.height * scale).toInt().coerceIn(800, 2600)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        try {
                            Canvas(bitmap).drawColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            val pageText = recognizeBitmap(bitmap)
                            if (pageText.isNotBlank()) {
                                if (builder.isNotEmpty()) builder.append("\n\n")
                                builder.append("--- Page ${index + 1} ---\n").append(pageText.trim())
                            }
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }

                val finalText = builder.toString().trim()
                val warning = buildString {
                    if (totalPages > MAX_PDF_PAGES) {
                        append("Scanned first $MAX_PDF_PAGES of $totalPages pages on-device. ")
                    }
                    if (finalText.length < 80) {
                        append("Very little text detected — check scan lighting or paste clauses manually.")
                    }
                }.trim().ifEmpty { null }

                return ExtractionOutcome(
                    extractedText = finalText,
                    pageCount = pagesToProcess,
                    methodLabel = "On-Device PDF Render + ML Kit OCR",
                    lowConfidenceWarning = warning
                )
            }
        }
    }

    private suspend fun extractFromImage(uri: Uri): ExtractionOutcome {
        val bitmap = decodeScaledBitmap(uri, maxDim = 2048)
            ?: throw IllegalStateException("Could not decode image from device.")
        try {
            val rotation = readExifRotationDegrees(uri)
            val text = recognizeBitmap(bitmap, rotation).trim()
            val warning = if (text.length < 60) {
                "Low text density detected. Try retaking the photo flat with bright lighting or edit the extracted text below."
            } else {
                null
            }
            return ExtractionOutcome(
                extractedText = text,
                pageCount = 1,
                methodLabel = "On-Device ML Kit OCR",
                lowConfidenceWarning = warning
            )
        } finally {
            bitmap.recycle()
        }
    }

    private fun decodeScaledBitmap(uri: Uri, maxDim: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        }
        val origMax = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        if (origMax > maxDim) {
            while ((origMax / sampleSize) > maxDim) {
                sampleSize *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        }
    }

    private fun readExifRotationDegrees(uri: Uri): Int = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    }.getOrDefault(0)

    private suspend fun recognizeBitmap(bitmap: Bitmap, rotationDegrees: Int = 0): String =
        suspendCancellableCoroutine { cont ->
            val inputImage = InputImage.fromBitmap(bitmap, rotationDegrees)
            recognizer.process(inputImage)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result.text)
                }
                .addOnFailureListener { error ->
                    Log.e(TAG, "ML Kit OCR failed", error)
                    if (cont.isActive) cont.resumeWithException(error)
                }
        }
}
