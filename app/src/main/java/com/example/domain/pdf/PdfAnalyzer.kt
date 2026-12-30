package com.example.domain.pdf

import com.example.domain.model.PdfAnalysis
import com.example.domain.model.PdfContentType
import com.example.domain.model.PdfMetadataInfo
import com.example.domain.model.PdfOperationError
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

class PdfAnalyzer {

    suspend fun analyze(file: File, password: String? = null): PdfAnalysis = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() == 0L) {
            throw PdfOperationError.CorruptedPdf("File is empty or missing.")
        }
        val sha256 = computeSha256(file)
        val fileSize = file.length()

        val document: PDDocument = try {
            if (password.isNullOrEmpty()) {
                PDDocument.load(file)
            } else {
                PDDocument.load(file, password)
            }
        } catch (_: InvalidPasswordException) {
            return@withContext PdfAnalysis(
                fileSizeBytes = fileSize,
                pageCount = 0,
                imageCount = 0,
                estimatedImageBytes = 0L,
                fontCount = 0,
                hasSearchableText = false,
                isEncrypted = true,
                contentType = PdfContentType.EMPTY,
                metadata = PdfMetadataInfo(),
                sha256 = sha256
            )
        } catch (t: Throwable) {
            throw PdfOperationError.CorruptedPdf(t.localizedMessage ?: "Unsupported PDF structure")
        }

        document.use { doc ->
            val pageCount = doc.numberOfPages
            val firstPage = if (pageCount > 0) doc.getPage(0) else null
            val widthPt = firstPage?.mediaBox?.width ?: 595f
            val heightPt = firstPage?.mediaBox?.height ?: 842f

            var imageCount = 0
            var estimatedImageBytes = 0L
            val fontNames = mutableSetOf<String>()

            for (page in doc.pages) {
                val resources = page.resources ?: continue
                for (name in resources.fontNames) {
                    fontNames.add(name.name)
                }
                for (xName in resources.xObjectNames) {
                    val xObj = runCatching { resources.getXObject(xName) }.getOrNull()
                    if (xObj is PDImageXObject) {
                        imageCount++
                        val rawLen = runCatching { xObj.cosObject.length }.getOrDefault(0L)
                        estimatedImageBytes += if (rawLen > 0L) rawLen else {
                            (xObj.width.toLong() * xObj.height.toLong() / 3L)
                        }
                    }
                }
            }

            // Sample up to first 5 pages for fast searchable-text detection on mid-range phones
            val hasText = runCatching {
                val stripper = PDFTextStripper().apply {
                    startPage = 1
                    endPage = pageCount.coerceAtMost(5)
                }
                stripper.getText(doc).trim().length >= 12
            }.getOrDefault(false)

            val contentType = when {
                pageCount == 0 -> PdfContentType.EMPTY
                hasText && imageCount == 0 -> PdfContentType.TEXT_AND_VECTOR
                !hasText && imageCount > 0 -> PdfContentType.SCANNED_IMAGE
                else -> PdfContentType.MIXED
            }

            val info = doc.documentInformation
            val metadata = PdfMetadataInfo(
                title = info?.title.orEmpty(),
                author = info?.author.orEmpty(),
                subject = info?.subject.orEmpty(),
                keywords = info?.keywords.orEmpty(),
                creator = info?.creator.orEmpty(),
                producer = info?.producer.orEmpty()
            )

            PdfAnalysis(
                fileSizeBytes = fileSize,
                pageCount = pageCount,
                imageCount = imageCount,
                estimatedImageBytes = estimatedImageBytes,
                fontCount = fontNames.size,
                hasSearchableText = hasText,
                isEncrypted = doc.isEncrypted,
                contentType = contentType,
                metadata = metadata,
                sha256 = sha256,
                samplePageWidthPt = widthPt,
                samplePageHeightPt = heightPt
            )
        }
    }

    fun computeSha256(file: File): String {
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { fis ->
                val buffer = ByteArray(8192)
                var read: Int
                while (fis.read(buffer).also { read = it } != -1) {
                    md.update(buffer, 0, read)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }.take(16)
        }.getOrDefault("")
    }
}
