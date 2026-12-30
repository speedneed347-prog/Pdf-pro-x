package com.example.domain.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.domain.model.ColorMode
import com.example.domain.model.CompressionConfig
import com.example.domain.model.CompressionOutcome
import com.example.domain.model.CompressionResult
import com.example.domain.model.PdfOperationError
import com.example.util.FormatUtils
import com.example.util.TempFileCleaner
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Real, non-destructive iterative PDF compression engine.
 * Preserves searchable text and vector graphics whenever possible.
 * Falls back to incremental image-stream recompression (never rasterizing text PDFs blindly).
 * Always reports honest achieved file sizes and never fakes target hits.
 */
class PdfCompressor(
    private val analyzer: PdfAnalyzer,
    private val tempCleaner: TempFileCleaner
) {
    private data class PassSpec(
        val maxDpi: Int,
        val jpegQuality: Int,
        val colorMode: ColorMode,
        val losslessOnly: Boolean = false
    )

    suspend fun compress(
        inputFile: File,
        outputFile: File,
        config: CompressionConfig,
        onProgress: (passNumber: Int, totalEstimatedPasses: Int, statusText: String) -> Unit = { _, _, _ -> }
    ): CompressionResult = withContext(Dispatchers.IO) {
        if (!tempCleaner.hasSufficientStorage(inputFile.length() * 2)) {
            throw PdfOperationError.LowStorage()
        }

        val analysis = analyzer.analyze(inputFile)
        if (analysis.isEncrypted) {
            throw PdfOperationError.PasswordProtected()
        }

        val originalSize = inputFile.length()
        val targetBytes = config.targetSizeBytes?.takeIf { it > 0L }

        if (targetBytes != null && originalSize <= targetBytes) {
            inputFile.copyTo(outputFile, overwrite = true)
            return@withContext CompressionResult(
                outputPath = outputFile.absolutePath,
                originalSizeBytes = originalSize,
                compressedSizeBytes = originalSize,
                targetSizeBytes = targetBytes,
                passesExecuted = 0,
                finalDpi = config.maxDpi,
                finalJpegQuality = config.jpegQuality,
                textPreserved = analysis.hasSearchableText,
                deduplicatedImages = 0,
                outcome = CompressionOutcome.ALREADY_SMALLER_THAN_TARGET,
                explanation = "File (${FormatUtils.formatBytes(originalSize)}) is already within your target of ${FormatUtils.formatBytes(targetBytes)}."
            )
        }

        val workDir = tempCleaner.workCacheDir()
        var bestFile: File? = null
        var bestSize = originalSize
        var bestDpi = config.maxDpi
        var bestQuality = config.jpegQuality
        var totalDeduped = 0
        var passesExecuted = 0

        val passPlan = buildPassPlan(config, targetBytes != null)

        try {
            for ((idx, spec) in passPlan.withIndex()) {
                currentCoroutineContext().ensureActive()
                passesExecuted = idx + 1
                val label = if (spec.losslessOnly) {
                    "Optimizing streams & metadata"
                } else {
                    "Pass $passesExecuted: ${spec.maxDpi} DPI · Q${spec.jpegQuality}"
                }
                onProgress(passesExecuted, passPlan.size, label)

                val candidate = File(workDir, "pass_${System.nanoTime()}_$passesExecuted.pdf")
                val deduped = runSinglePass(
                    inputFile = inputFile,
                    outputFile = candidate,
                    spec = spec,
                    stripMetadata = config.stripMetadata,
                    optimizeStreams = config.optimizeStreams
                )
                totalDeduped = max(totalDeduped, deduped)

                val candidateSize = if (candidate.exists()) candidate.length() else Long.MAX_VALUE
                if (candidateSize in 1 until bestSize) {
                    bestFile?.delete()
                    bestFile = candidate
                    bestSize = candidateSize
                    bestDpi = spec.maxDpi
                    bestQuality = spec.jpegQuality
                } else {
                    candidate.delete()
                }

                // Stop early as soon as target size is honestly met
                if (targetBytes != null && bestSize <= targetBytes) {
                    break
                }
                // Without target size, run lossless pass + requested single preset pass only
                if (targetBytes == null && !spec.losslessOnly) {
                    break
                }
            }

            // Last-resort raster fallback ONLY for scanned image PDFs that still missed a strict target
            if (targetBytes != null &&
                bestSize > targetBytes &&
                !analysis.hasSearchableText &&
                analysis.pageCount > 0 &&
                bestSize > 20 * 1024
            ) {
                currentCoroutineContext().ensureActive()
                val rasterDpis = listOf(100, 80, 62, 52)
                for (dpi in rasterDpis) {
                    passesExecuted++
                    val quality = (dpi * 0.42f).roundToInt().coerceIn(24, 52)
                    onProgress(passesExecuted, passPlan.size + rasterDpis.size, "Compact scan pass: $dpi DPI · Q$quality")
                    val candidate = File(workDir, "raster_${System.nanoTime()}.pdf")
                    val ok = rasterizeImagePdf(
                        inputFile = inputFile,
                        outputFile = candidate,
                        targetDpi = dpi,
                        jpegQuality = quality,
                        colorMode = if (dpi <= 62) ColorMode.GRAYSCALE else config.colorMode
                    )
                    if (ok && candidate.length() in 1 until bestSize) {
                        bestFile?.delete()
                        bestFile = candidate
                        bestSize = candidate.length()
                        bestDpi = dpi
                        bestQuality = quality
                    } else {
                        candidate.delete()
                    }
                    if (bestSize <= targetBytes) break
                }
            }

            val finalFile = bestFile
            val outcome: CompressionOutcome
            val explanation: String

            if (finalFile == null || bestSize >= originalSize) {
                inputFile.copyTo(outputFile, overwrite = true)
                outcome = CompressionOutcome.NO_GAIN
                explanation = "This PDF is already tightly optimized at ${FormatUtils.formatBytes(originalSize)}. Original file kept intact."
            } else {
                finalFile.copyTo(outputFile, overwrite = true)
                val pct = FormatUtils.percentSaved(originalSize, bestSize)
                outcome = when {
                    targetBytes != null && bestSize <= targetBytes -> CompressionOutcome.TARGET_ACHIEVED
                    targetBytes != null && bestSize > targetBytes -> CompressionOutcome.MINIMUM_READABLE_REACHED
                    else -> CompressionOutcome.COMPLETED
                }
                explanation = when (outcome) {
                    CompressionOutcome.TARGET_ACHIEVED ->
                        "Target achieved: ${FormatUtils.formatBytes(bestSize)} (-$pct%)." +
                            if (analysis.hasSearchableText) " Searchable text preserved." else ""
                    CompressionOutcome.MINIMUM_READABLE_REACHED ->
                        "Minimum readable size reached: ${FormatUtils.formatBytes(bestSize)} (-$pct%). Target ${FormatUtils.formatBytes(targetBytes!!)} cannot be met without making pages unreadable."
                    else ->
                        "Compressed from ${FormatUtils.formatBytes(originalSize)} to ${FormatUtils.formatBytes(bestSize)} (-$pct%)." +
                            if (analysis.hasSearchableText) " Text & vectors preserved." else ""
                }
            }

            CompressionResult(
                outputPath = outputFile.absolutePath,
                originalSizeBytes = originalSize,
                compressedSizeBytes = outputFile.length(),
                targetSizeBytes = targetBytes,
                passesExecuted = passesExecuted,
                finalDpi = bestDpi,
                finalJpegQuality = bestQuality,
                textPreserved = analysis.hasSearchableText,
                deduplicatedImages = totalDeduped,
                outcome = outcome,
                explanation = explanation
            )
        } finally {
            bestFile?.delete()
        }
    }

    private fun buildPassPlan(config: CompressionConfig, hasTarget: Boolean): List<PassSpec> {
        val list = mutableListOf<PassSpec>()
        // Always try lossless stream/metadata/dedup optimization first
        list.add(PassSpec(config.maxDpi, config.jpegQuality, config.colorMode, losslessOnly = true))

        if (!hasTarget) {
            list.add(PassSpec(config.maxDpi, config.jpegQuality, config.colorMode))
            return list
        }

        // Progressive steps respecting readability floor (55 DPI, Q25)
        val steps = listOf(
            PassSpec(minOf(config.maxDpi, 200), minOf(config.jpegQuality, 78), config.colorMode),
            PassSpec(minOf(config.maxDpi, 150), minOf(config.jpegQuality, 66), config.colorMode),
            PassSpec(120, 56, config.colorMode),
            PassSpec(96, 46, config.colorMode),
            PassSpec(78, 38, if (config.colorMode == ColorMode.COLOR) ColorMode.GRAYSCALE else config.colorMode),
            PassSpec(64, 30, ColorMode.GRAYSCALE),
            PassSpec(55, 25, ColorMode.GRAYSCALE)
        )
        list.addAll(steps.distinctBy { Triple(it.maxDpi, it.jpegQuality, it.colorMode) })
        return list
    }

    private fun runSinglePass(
        inputFile: File,
        outputFile: File,
        spec: PassSpec,
        stripMetadata: Boolean,
        optimizeStreams: Boolean
    ): Int {
        var dedupedCount = 0
        val document = try {
            PDDocument.load(inputFile)
        } catch (_: InvalidPasswordException) {
            throw PdfOperationError.PasswordProtected()
        } catch (t: Throwable) {
            throw PdfOperationError.CorruptedPdf(t.localizedMessage ?: "Load failed")
        }

        document.use { doc ->
            if (stripMetadata) {
                doc.documentInformation = PDDocumentInformation()
                doc.documentCatalog.metadata = null
            }

            // Image deduplication cache keyed by SHA-256 of raw encoded image bytes
            val dedupCache = HashMap<String, PDImageXObject>()
            val imageReplacementCache = HashMap<String, PDImageXObject>()

            for (page in doc.pages) {
                val resources = page.resources ?: continue
                val xObjectNames = resources.xObjectNames.toList()
                val mediaBox = page.mediaBox ?: PDRectangle.A4
                val pageWidthIn = (mediaBox.width / 72f).coerceAtLeast(1f)
                val pageHeightIn = (mediaBox.height / 72f).coerceAtLeast(1f)

                for (name in xObjectNames) {
                    val xObj = runCatching { resources.getXObject(name) }.getOrNull() ?: continue
                    if (xObj !is PDImageXObject) continue

                    val streamKey = runCatching {
                        val stream = xObj.cosObject.createInputStream()
                        val bytes = stream.use { it.readBytes() }
                        if (bytes.isNotEmpty()) sha256Short(bytes) else null
                    }.getOrNull()

                    if (streamKey != null) {
                        val existing = imageReplacementCache[streamKey]
                        if (existing != null) {
                            resources.put(name, existing)
                            dedupedCount++
                            continue
                        }
                        if (spec.losslessOnly) {
                            val seen = dedupCache[streamKey]
                            if (seen != null) {
                                resources.put(name, seen)
                                dedupedCount++
                            } else {
                                dedupCache[streamKey] = xObj
                            }
                            continue
                        }
                    }

                    if (spec.losslessOnly) continue

                    // Recompress image XObject proportionally to requested DPI without touching text streams
                    val bitmap = runCatching { xObj.image }.getOrNull() ?: continue
                    try {
                        val maxTargetW = (pageWidthIn * spec.maxDpi).roundToInt().coerceIn(64, bitmap.width)
                        val maxTargetH = (pageHeightIn * spec.maxDpi).roundToInt().coerceIn(64, bitmap.height)

                        val shouldResize = bitmap.width > maxTargetW || bitmap.height > maxTargetH
                        val scaled = if (shouldResize) {
                            val scale = minOf(
                                maxTargetW.toFloat() / bitmap.width.toFloat(),
                                maxTargetH.toFloat() / bitmap.height.toFloat()
                            ).coerceAtMost(1f)
                            val newW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
                            val newH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
                            Bitmap.createScaledBitmap(bitmap, newW, newH, true)
                        } else {
                            bitmap
                        }

                        val colorAdjusted = applyColorMode(scaled, spec.colorMode)
                        val qualityFloat = (spec.jpegQuality / 100f).coerceIn(0.20f, 0.95f)
                        val newXObj = JPEGFactory.createFromImage(doc, colorAdjusted, qualityFloat)

                        val oldLen = runCatching { xObj.cosObject.length }.getOrDefault(Long.MAX_VALUE)
                        val newLen = runCatching { newXObj.cosObject.length }.getOrDefault(Long.MAX_VALUE)

                        if (newLen < oldLen || spec.colorMode != ColorMode.COLOR) {
                            resources.put(name, newXObj)
                            if (streamKey != null) imageReplacementCache[streamKey] = newXObj
                        } else if (streamKey != null) {
                            imageReplacementCache[streamKey] = xObj
                        }

                        if (colorAdjusted !== scaled && colorAdjusted !== bitmap) colorAdjusted.recycle()
                        if (scaled !== bitmap) scaled.recycle()
                    } catch (_: Throwable) {
                        // Skip problematic embedded images (e.g., masked stencil images) safely
                    } finally {
                        if (!bitmap.isRecycled) bitmap.recycle()
                    }
                }
            }

            if (optimizeStreams) {
                doc.documentCatalog.cosObject.removeItem(COSName.PIECE_INFO)
                doc.documentCatalog.cosObject.removeItem(COSName.getPDFName("SpiderInfo"))
                doc.documentCatalog.cosObject.removeItem(COSName.OCPROPERTIES)
            }

            doc.save(outputFile)
        }
        return dedupedCount
    }

    private fun rasterizeImagePdf(
        inputFile: File,
        outputFile: File,
        targetDpi: Int,
        jpegQuality: Int,
        colorMode: ColorMode
    ): Boolean {
        return runCatching {
            ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    PDDocument().use { outDoc ->
                        for (i in 0 until renderer.pageCount) {
                            renderer.openPage(i).use { page ->
                                val widthPt = page.width.toFloat()
                                val heightPt = page.height.toFloat()
                                val scale = (targetDpi / 72f).coerceIn(0.4f, 2.0f)
                                val bmpW = (widthPt * scale).roundToInt().coerceIn(200, 1800)
                                val bmpH = (heightPt * scale).roundToInt().coerceIn(200, 2400)
                                val raw = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                                raw.eraseColor(android.graphics.Color.WHITE)
                                page.render(raw, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                val adjusted = applyColorMode(raw, colorMode)
                                val jpegBytes = ByteArrayOutputStream().use { bos ->
                                    adjusted.compress(Bitmap.CompressFormat.JPEG, jpegQuality, bos)
                                    bos.toByteArray()
                                }
                                if (adjusted !== raw) adjusted.recycle()
                                raw.recycle()

                                val pdPage = PDPage(PDRectangle(widthPt, heightPt))
                                outDoc.addPage(pdPage)
                                val img = com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory.createFromByteArray(outDoc, jpegBytes)
                                PDPageContentStream(outDoc, pdPage).use { cs ->
                                    cs.drawImage(img, 0f, 0f, widthPt, heightPt)
                                }
                            }
                        }
                        outDoc.save(outputFile)
                    }
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun applyColorMode(src: Bitmap, mode: ColorMode): Bitmap {
        return when (mode) {
            ColorMode.COLOR -> src
            ColorMode.GRAYSCALE -> {
                val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val paint = Paint().apply {
                    colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
                }
                canvas.drawBitmap(src, 0f, 0f, paint)
                out
            }
            ColorMode.BLACK_AND_WHITE -> {
                val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val matrix = ColorMatrix().apply { setSaturation(0f) }
                val contrast = 2.6f
                val offset = -180f
                val bwMatrix = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, offset,
                        0f, contrast, 0f, 0f, offset,
                        0f, 0f, contrast, 0f, offset,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                matrix.postConcat(bwMatrix)
                val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
                canvas.drawBitmap(src, 0f, 0f, paint)
                out
            }
        }
    }

    private fun sha256Short(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(bytes).joinToString("") { "%02x".format(it) }.take(20)
    }
}
