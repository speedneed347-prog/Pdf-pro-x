package com.example.domain.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSizePreset
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class ImageToPdfConverter(private val context: Context) {

    suspend fun convertFilesToPdf(
        imageFiles: List<File>,
        outputFile: File,
        pageSize: PageSizePreset = PageSizePreset.A4,
        orientation: PageOrientation = PageOrientation.AUTO,
        marginPt: Float = 24f,
        jpegQuality: Int = 82,
        maxDimensionPx: Int = 2200
    ): Int = withContext(Dispatchers.IO) {
        if (imageFiles.isEmpty()) {
            throw IllegalArgumentException("Select at least one image.")
        }
        PDDocument().use { doc ->
            for (file in imageFiles) {
                val bitmap = decodeOrientedBitmap(file, maxDimensionPx) ?: continue
                try {
                    addBitmapPage(doc, bitmap, pageSize, orientation, marginPt, jpegQuality)
                } finally {
                    bitmap.recycle()
                }
            }
            if (doc.numberOfPages == 0) {
                throw IllegalStateException("Could not decode any selected images.")
            }
            doc.save(outputFile)
            doc.numberOfPages
        }
    }

    suspend fun convertUrisToPdf(
        uris: List<Uri>,
        outputFile: File,
        pageSize: PageSizePreset = PageSizePreset.A4,
        orientation: PageOrientation = PageOrientation.AUTO,
        marginPt: Float = 24f,
        jpegQuality: Int = 82,
        maxDimensionPx: Int = 2200
    ): Int = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            throw IllegalArgumentException("Select at least one image.")
        }
        val tempFiles = mutableListOf<File>()
        try {
            for ((idx, uri) in uris.withIndex()) {
                val tmp = File(context.cacheDir, "img_import_${System.nanoTime()}_$idx.tmp")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                if (tmp.exists() && tmp.length() > 0L) {
                    tempFiles.add(tmp)
                }
            }
            convertFilesToPdf(tempFiles, outputFile, pageSize, orientation, marginPt, jpegQuality, maxDimensionPx)
        } finally {
            tempFiles.forEach { it.delete() }
        }
    }

    private fun addBitmapPage(
        doc: PDDocument,
        bitmap: Bitmap,
        pageSize: PageSizePreset,
        orientation: PageOrientation,
        marginPt: Float,
        jpegQuality: Int
    ) {
        val imgW = bitmap.width.toFloat()
        val imgH = bitmap.height.toFloat()

        val pageRect = when (pageSize) {
            PageSizePreset.FIT_IMAGE -> {
                val ptW = (imgW * 0.75f).coerceIn(200f, 1200f)
                val ptH = (imgH * 0.75f).coerceIn(200f, 1600f)
                PDRectangle(ptW, ptH)
            }
            else -> {
                val isLandscape = when (orientation) {
                    PageOrientation.LANDSCAPE -> true
                    PageOrientation.PORTRAIT -> false
                    PageOrientation.AUTO -> imgW > imgH
                }
                if (isLandscape) PDRectangle(pageSize.heightPt, pageSize.widthPt)
                else PDRectangle(pageSize.widthPt, pageSize.heightPt)
            }
        }

        val page = PDPage(pageRect)
        doc.addPage(page)

        val actualMargin = if (pageSize == PageSizePreset.FIT_IMAGE) 0f else marginPt.coerceIn(0f, 72f)
        val availW = (pageRect.width - actualMargin * 2f).coerceAtLeast(10f)
        val availH = (pageRect.height - actualMargin * 2f).coerceAtLeast(10f)

        val scale = min(availW / imgW, availH / imgH)
        val drawW = imgW * scale
        val drawH = imgH * scale
        val offsetX = actualMargin + (availW - drawW) / 2f
        val offsetY = actualMargin + (availH - drawH) / 2f

        val q = (jpegQuality / 100f).coerceIn(0.30f, 0.95f)
        val pdImage = JPEGFactory.createFromImage(doc, bitmap, q)
        PDPageContentStream(doc, page).use { cs ->
            cs.drawImage(pdImage, offsetX, offsetY, drawW, drawH)
        }
    }

    private fun decodeOrientedBitmap(file: File, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val largest = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (largest / sampleSize > maxDim * 2) {
            sampleSize *= 2
        }

        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null

        val exifRotation = runCatching {
            val exif = ExifInterface(file.absolutePath)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)

        val scaledMax = max(raw.width, raw.height)
        val scale = if (scaledMax > maxDim) maxDim.toFloat() / scaledMax.toFloat() else 1f
        if (exifRotation == 0f && scale == 1f) return raw

        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (exifRotation != 0f) postRotate(exifRotation)
        }
        val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (transformed !== raw) raw.recycle()
        return transformed
    }
}
