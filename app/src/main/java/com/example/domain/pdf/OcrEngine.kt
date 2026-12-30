package com.example.domain.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

data class TextExtractResult(
    val text: String,
    val source: String, // "Embedded PDF text" or "Offline ML Kit OCR"
    val pagesProcessed: Int
)

class OcrEngine(private val pdfTools: PdfToolsService) {

    suspend fun extractTextOrOcr(
        pdfFile: File,
        forceOcr: Boolean = false,
        onProgress: (page: Int, total: Int) -> Unit = { _, _ -> }
    ): TextExtractResult = withContext(Dispatchers.IO) {
        if (!forceOcr) {
            val embedded = runCatching { pdfTools.extractEmbeddedText(pdfFile) }.getOrDefault("")
            if (embedded.length >= 16) {
                val pages = countPages(pdfFile)
                return@withContext TextExtractResult(
                    text = embedded,
                    source = "Embedded PDF text",
                    pagesProcessed = pages
                )
            }
        }

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val sb = StringBuilder()
        var processed = 0
        try {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount.coerceAtMost(20)
                    for (i in 0 until total) {
                        onProgress(i + 1, total)
                        renderer.openPage(i).use { page ->
                            val scale = 2.0f
                            val w = (page.width * scale).roundToInt().coerceIn(600, 1800)
                            val h = (page.height * scale).roundToInt().coerceIn(600, 2400)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val image = InputImage.fromBitmap(bmp, 0)
                            val pageText = runCatching { recognizeBitmap(recognizer, image) }.getOrDefault("")
                            bmp.recycle()
                            if (pageText.isNotBlank()) {
                                if (total > 1) sb.append("--- Page ${i + 1} ---\n")
                                sb.append(pageText.trim()).append("\n\n")
                            }
                            processed++
                        }
                    }
                }
            }
        } finally {
            recognizer.close()
        }

        TextExtractResult(
            text = sb.toString().trim().ifBlank { "No readable text detected in this PDF." },
            source = "Offline ML Kit OCR",
            pagesProcessed = processed
        )
    }

    private suspend fun recognizeBitmap(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        image: InputImage
    ): String = suspendCancellableCoroutine { cont ->
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                cont.resume(visionText.text)
            }
            .addOnFailureListener { e ->
                cont.resumeWithException(e)
            }
    }

    private fun countPages(file: File): Int {
        return runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            }
        }.getOrDefault(0)
    }
}
