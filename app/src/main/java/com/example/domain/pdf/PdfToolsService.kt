package com.example.domain.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.domain.model.PdfOperationError
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

class PdfToolsService {

    suspend fun mergePdfs(inputFiles: List<File>, outputFile: File): Int = withContext(Dispatchers.IO) {
        if (inputFiles.size < 2) {
            throw IllegalArgumentException("Select at least two PDF files to merge.")
        }
        val merger = PDFMergerUtility().apply {
            destinationFileName = outputFile.absolutePath
            inputFiles.forEach { addSource(it) }
        }
        try {
            merger.mergeDocuments(null)
        } catch (_: InvalidPasswordException) {
            throw PdfOperationError.PasswordProtected()
        } catch (t: Throwable) {
            throw PdfOperationError.CorruptedPdf(t.localizedMessage ?: "Merge failed")
        }
        PDDocument.load(outputFile).use { it.numberOfPages }
    }

    suspend fun splitPdf(inputFile: File, pageIndices: List<Int>, outputFile: File): Int = withContext(Dispatchers.IO) {
        loadUnencrypted(inputFile).use { src ->
            PDDocument().use { dst ->
                for (index in pageIndices) {
                    if (index in 0 until src.numberOfPages) {
                        dst.importPage(src.getPage(index))
                    }
                }
                if (dst.numberOfPages == 0) {
                    throw IllegalArgumentException("No valid pages selected.")
                }
                dst.save(outputFile)
                dst.numberOfPages
            }
        }
    }

    suspend fun rotatePages(
        inputFile: File,
        degreesDelta: Int,
        pageIndices: List<Int>?,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        loadUnencrypted(inputFile).use { doc ->
            val targets = pageIndices ?: (0 until doc.numberOfPages).toList()
            for (index in targets) {
                if (index in 0 until doc.numberOfPages) {
                    val page = doc.getPage(index)
                    page.rotation = (page.rotation + degreesDelta + 360) % 360
                }
            }
            doc.save(outputFile)
            doc.numberOfPages
        }
    }

    suspend fun reorderAndDeletePages(
        inputFile: File,
        orderedIndices: List<Int>,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        if (orderedIndices.isEmpty()) {
            throw IllegalArgumentException("At least one page must remain in the PDF.")
        }
        loadUnencrypted(inputFile).use { src ->
            PDDocument().use { dst ->
                for (idx in orderedIndices) {
                    if (idx in 0 until src.numberOfPages) {
                        dst.importPage(src.getPage(idx))
                    }
                }
                dst.save(outputFile)
                dst.numberOfPages
            }
        }
    }

    suspend fun protectPdf(
        inputFile: File,
        userPassword: String,
        ownerPassword: String = userPassword,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        require(userPassword.isNotBlank()) { "Password cannot be empty." }
        loadUnencrypted(inputFile).use { doc ->
            val accessPermission = AccessPermission().apply {
                setCanPrint(true)
                setCanExtractContent(false)
                setCanModify(false)
            }
            val policy = StandardProtectionPolicy(ownerPassword, userPassword, accessPermission).apply {
                encryptionKeyLength = 256
                permissions = accessPermission
            }
            doc.protect(policy)
            doc.save(outputFile)
            doc.numberOfPages
        }
    }

    suspend fun unlockPdf(
        inputFile: File,
        password: String,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        val doc = try {
            PDDocument.load(inputFile, password)
        } catch (_: InvalidPasswordException) {
            throw PdfOperationError.WrongPassword()
        } catch (t: Throwable) {
            throw PdfOperationError.CorruptedPdf(t.localizedMessage ?: "Unlock failed")
        }
        doc.use {
            it.isAllSecurityToBeRemoved = true
            it.save(outputFile)
            it.numberOfPages
        }
    }

    suspend fun updateMetadata(
        inputFile: File,
        title: String,
        author: String,
        subject: String,
        keywords: String,
        outputFile: File
    ) = withContext(Dispatchers.IO) {
        loadUnencrypted(inputFile).use { doc ->
            val info = doc.documentInformation ?: PDDocumentInformation()
            info.title = title.ifBlank { null }
            info.author = author.ifBlank { null }
            info.subject = subject.ifBlank { null }
            info.keywords = keywords.ifBlank { null }
            doc.documentInformation = info
            doc.save(outputFile)
        }
    }

    suspend fun extractEmbeddedText(inputFile: File): String = withContext(Dispatchers.IO) {
        loadUnencrypted(inputFile).use { doc ->
            val stripper = PDFTextStripper()
            stripper.getText(doc).trim()
        }
    }

    suspend fun pdfToImages(
        inputFile: File,
        outputDir: File,
        asPng: Boolean = false,
        dpi: Int = 150
    ): List<File> = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val results = mutableListOf<File>()
        ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val baseName = inputFile.nameWithoutExtension.take(32)
                for (i in 0 until renderer.pageCount) {
                    renderer.openPage(i).use { page ->
                        val scale = (dpi / 72f).coerceIn(0.8f, 3.0f)
                        val w = (page.width * scale).roundToInt().coerceIn(400, 2400)
                        val h = (page.height * scale).roundToInt().coerceIn(400, 3200)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                        val ext = if (asPng) "png" else "jpg"
                        val outFile = File(outputDir, "${baseName}_page_${i + 1}.$ext")
                        FileOutputStream(outFile).use { fos ->
                            if (asPng) {
                                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                            } else {
                                bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                            }
                        }
                        bmp.recycle()
                        results.add(outFile)
                    }
                }
            }
        }
        results
    }

    suspend fun renderPageBitmap(
        pdfFile: File,
        pageIndex: Int = 0,
        maxWidthPx: Int = 720
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return@withContext null
                    val safeIdx = pageIndex.coerceIn(0, renderer.pageCount - 1)
                    renderer.openPage(safeIdx).use { page ->
                        val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                        val w = maxWidthPx.coerceIn(120, 1400)
                        val h = (w * aspect).roundToInt().coerceIn(120, 2000)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        }.getOrNull()
    }

    suspend fun saveThumbnail(pdfFile: File, outFile: File, maxWidthPx: Int = 320): Boolean =
        withContext(Dispatchers.IO) {
            val bmp = renderPageBitmap(pdfFile, 0, maxWidthPx) ?: return@withContext false
            try {
                FileOutputStream(outFile).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                }
                true
            } catch (_: Throwable) {
                false
            } finally {
                bmp.recycle()
            }
        }

    private fun loadUnencrypted(file: File): PDDocument {
        return try {
            PDDocument.load(file)
        } catch (_: InvalidPasswordException) {
            throw PdfOperationError.PasswordProtected()
        } catch (t: Throwable) {
            throw PdfOperationError.CorruptedPdf(t.localizedMessage ?: "Load failed")
        }
    }
}
