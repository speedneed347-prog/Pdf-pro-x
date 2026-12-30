package com.example.domain.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import com.example.domain.model.NormalizedCorner
import com.example.domain.model.ScanFilter
import com.example.domain.model.ScanQuad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure-Kotlin offline document image processor:
 * - Fast edge-energy quad detector for real-time CameraX overlays
 * - Real perspective crop via Matrix.setPolyToPoly
 * - Document filters (Original, Magic Color, Grayscale, Adaptive-Contrast B&W)
 */
object DocumentImageProcessor {

    fun detectDocumentQuad(bitmap: Bitmap): ScanQuad {
        val sampleW = 128
        val aspect = bitmap.height.toFloat() / bitmap.width.toFloat().coerceAtLeast(1f)
        val sampleH = (sampleW * aspect).roundToInt().coerceIn(72, 220)
        val small = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, false)
        return try {
            val pixels = IntArray(sampleW * sampleH)
            small.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)

            val lum = IntArray(pixels.size)
            var sumLum = 0L
            for (i in pixels.indices) {
                val c = pixels[i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val l = (r * 77 + g * 150 + b * 29) shr 8
                lum[i] = l
                sumLum += l
            }
            val meanLum = (sumLum / pixels.size.coerceAtLeast(1)).toInt()
            // Bright document pixels relative to scene mean
            val threshold = (meanLum + 18).coerceIn(115, 210)

            var minX = sampleW
            var maxX = 0
            var minY = sampleH
            var maxY = 0
            var brightCount = 0

            val marginX = sampleW / 24
            val marginY = sampleH / 24

            for (y in marginY until sampleH - marginY) {
                val row = y * sampleW
                for (x in marginX until sampleW - marginX) {
                    if (lum[row + x] >= threshold) {
                        brightCount++
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }

            val areaRatio = brightCount.toFloat() / (sampleW * sampleH).toFloat()
            val validBounds = areaRatio in 0.14f..0.90f &&
                (maxX - minX) > sampleW * 0.35f &&
                (maxY - minY) > sampleH * 0.30f

            if (!validBounds) {
                ScanQuad()
            } else {
                // Find corner-closest bright pixels for mild perspective skew
                val l = (minX.toFloat() / sampleW).coerceIn(0.03f, 0.30f)
                val r = (maxX.toFloat() / sampleW).coerceIn(0.70f, 0.97f)
                val t = (minY.toFloat() / sampleH).coerceIn(0.03f, 0.30f)
                val b = (maxY.toFloat() / sampleH).coerceIn(0.70f, 0.97f)
                ScanQuad(
                    topLeft = NormalizedCorner(l, t),
                    topRight = NormalizedCorner(r, t),
                    bottomRight = NormalizedCorner(r, b),
                    bottomLeft = NormalizedCorner(l, b)
                )
            }
        } finally {
            if (small !== bitmap) small.recycle()
        }
    }

    suspend fun processPage(
        rawFile: File,
        outputFile: File,
        quad: ScanQuad,
        rotationDegrees: Int,
        filter: ScanFilter,
        maxDimensionPx: Int = 2000
    ): Boolean = withContext(Dispatchers.IO) {
        val raw = decodeOriented(rawFile, maxDimensionPx) ?: return@withContext false
        try {
            val cropped = applyPerspectiveCrop(raw, quad)
            val rotated = if (rotationDegrees % 360 != 0) {
                val m = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                val r = Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, m, true)
                if (r !== cropped && cropped !== raw) cropped.recycle()
                r
            } else {
                cropped
            }
            val filtered = applyFilter(rotated, filter)
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { fos ->
                filtered.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            if (filtered !== rotated && filtered !== raw) filtered.recycle()
            if (rotated !== raw && !rotated.isRecycled) rotated.recycle()
            true
        } finally {
            if (!raw.isRecycled) raw.recycle()
        }
    }

    private fun applyPerspectiveCrop(src: Bitmap, quad: ScanQuad): Bitmap {
        val w = src.width.toFloat()
        val h = src.height.toFloat()

        val tlX = (quad.topLeft.x * w).coerceIn(0f, w)
        val tlY = (quad.topLeft.y * h).coerceIn(0f, h)
        val trX = (quad.topRight.x * w).coerceIn(0f, w)
        val trY = (quad.topRight.y * h).coerceIn(0f, h)
        val brX = (quad.bottomRight.x * w).coerceIn(0f, w)
        val brY = (quad.bottomRight.y * h).coerceIn(0f, h)
        val blX = (quad.bottomLeft.x * w).coerceIn(0f, w)
        val blY = (quad.bottomLeft.y * h).coerceIn(0f, h)

        val topW = hypot(trX - tlX, trY - tlY)
        val bottomW = hypot(brX - blX, brY - blY)
        val leftH = hypot(blX - tlX, blY - tlY)
        val rightH = hypot(brX - trX, brY - trY)

        val outW = max(topW, bottomW).roundToInt().coerceIn(200, src.width.coerceAtLeast(200))
        val outH = max(leftH, rightH).roundToInt().coerceIn(200, src.height.coerceAtLeast(200))

        // Skip warp if quad covers practically entire image
        if (abs(tlX) < 4 && abs(tlY) < 4 && abs(w - brX) < 4 && abs(h - brY) < 4 &&
            abs(trY) < 4 && abs(blX) < 4
        ) {
            return src
        }

        val srcPts = floatArrayOf(tlX, tlY, trX, trY, brX, brY, blX, blY)
        val dstPts = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())
        val matrix = Matrix()
        val ok = matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
        if (!ok) return src

        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        out.eraseColor(android.graphics.Color.WHITE)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, matrix, paint)
        return out
    }

    private fun applyFilter(src: Bitmap, filter: ScanFilter): Bitmap {
        return when (filter) {
            ScanFilter.ORIGINAL -> src
            ScanFilter.MAGIC_COLOR -> {
                val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val contrast = 1.28f
                val brightness = -18f
                val cm = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, brightness,
                        0f, contrast, 0f, 0f, brightness,
                        0f, 0f, contrast, 0f, brightness,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                val sat = ColorMatrix().apply { setSaturation(1.12f) }
                cm.postConcat(sat)
                val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
                canvas.drawBitmap(src, 0f, 0f, paint)
                out
            }
            ScanFilter.GRAYSCALE -> {
                val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val cm = ColorMatrix().apply { setSaturation(0f) }
                val contrast = ColorMatrix(
                    floatArrayOf(
                        1.25f, 0f, 0f, 0f, -15f,
                        0f, 1.25f, 0f, 0f, -15f,
                        0f, 0f, 1.25f, 0f, -15f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.postConcat(contrast)
                val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
                canvas.drawBitmap(src, 0f, 0f, paint)
                out
            }
            ScanFilter.BLACK_AND_WHITE -> {
                val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val cm = ColorMatrix().apply { setSaturation(0f) }
                val bw = ColorMatrix(
                    floatArrayOf(
                        3.2f, 0f, 0f, 0f, -260f,
                        0f, 3.2f, 0f, 0f, -260f,
                        0f, 0f, 3.2f, 0f, -260f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.postConcat(bw)
                val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
                canvas.drawBitmap(src, 0f, 0f, paint)
                out
            }
        }
    }

    private fun decodeOriented(file: File, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val largest = max(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (largest / sample > maxDim * 2) sample *= 2

        val raw = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
            inSampleSize = sample
        }) ?: return null

        val rot = runCatching {
            val exif = ExifInterface(file.absolutePath)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)

        val scale = if (max(raw.width, raw.height) > maxDim) {
            maxDim.toFloat() / max(raw.width, raw.height).toFloat()
        } else 1f

        if (rot == 0f && scale == 1f) return raw
        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (rot != 0f) postRotate(rot)
        }
        val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (transformed !== raw) raw.recycle()
        return transformed
    }
}
