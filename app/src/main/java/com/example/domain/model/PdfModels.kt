package com.example.domain.model

import android.net.Uri

enum class CompressionPreset(
    val labelResName: String,
    val defaultDpi: Int,
    val defaultJpegQuality: Int,
    val defaultColorMode: ColorMode,
    val stripMetadata: Boolean,
    val optimizeStreams: Boolean
) {
    EXTREME("preset_extreme", 72, 35, ColorMode.GRAYSCALE, true, true),
    HIGH("preset_high", 110, 52, ColorMode.COLOR, true, true),
    BALANCED("preset_balanced", 150, 68, ColorMode.COLOR, true, true),
    QUALITY("preset_quality", 220, 82, ColorMode.COLOR, false, true),
    CUSTOM("preset_custom", 150, 68, ColorMode.COLOR, true, true)
}

enum class ColorMode {
    COLOR,
    GRAYSCALE,
    BLACK_AND_WHITE
}

enum class PdfContentType {
    TEXT_AND_VECTOR,
    SCANNED_IMAGE,
    MIXED,
    EMPTY
}

data class PdfMetadataInfo(
    val title: String = "",
    val author: String = "",
    val subject: String = "",
    val keywords: String = "",
    val creator: String = "",
    val producer: String = ""
)

data class PdfAnalysis(
    val fileSizeBytes: Long,
    val pageCount: Int,
    val imageCount: Int,
    val estimatedImageBytes: Long,
    val fontCount: Int,
    val hasSearchableText: Boolean,
    val isEncrypted: Boolean,
    val contentType: PdfContentType,
    val metadata: PdfMetadataInfo,
    val sha256: String,
    val samplePageWidthPt: Float = 595f,
    val samplePageHeightPt: Float = 842f
)

data class CompressionConfig(
    val preset: CompressionPreset = CompressionPreset.BALANCED,
    val targetSizeBytes: Long? = null,
    val maxDpi: Int = 150,
    val jpegQuality: Int = 68,
    val colorMode: ColorMode = ColorMode.COLOR,
    val stripMetadata: Boolean = true,
    val optimizeStreams: Boolean = true
)

enum class CompressionOutcome {
    TARGET_ACHIEVED,
    ALREADY_SMALLER_THAN_TARGET,
    MINIMUM_READABLE_REACHED,
    COMPLETED,
    NO_GAIN
}

data class CompressionResult(
    val outputPath: String,
    val originalSizeBytes: Long,
    val compressedSizeBytes: Long,
    val targetSizeBytes: Long?,
    val passesExecuted: Int,
    val finalDpi: Int,
    val finalJpegQuality: Int,
    val textPreserved: Boolean,
    val deduplicatedImages: Int,
    val outcome: CompressionOutcome,
    val explanation: String
)

enum class PageSizePreset(val widthPt: Float, val heightPt: Float, val label: String) {
    A4(595.28f, 841.89f, "A4"),
    LETTER(612f, 792f, "Letter"),
    FIT_IMAGE(0f, 0f, "Fit Image")
}

enum class PageOrientation {
    AUTO,
    PORTRAIT,
    LANDSCAPE
}

enum class ScanFilter(val labelResName: String) {
    ORIGINAL("scanner_filter_original"),
    MAGIC_COLOR("scanner_filter_magic"),
    GRAYSCALE("scanner_filter_gray"),
    BLACK_AND_WHITE("scanner_filter_bw")
}

data class NormalizedCorner(val x: Float, val y: Float)

data class ScanQuad(
    val topLeft: NormalizedCorner = NormalizedCorner(0.06f, 0.06f),
    val topRight: NormalizedCorner = NormalizedCorner(0.94f, 0.06f),
    val bottomRight: NormalizedCorner = NormalizedCorner(0.94f, 0.94f),
    val bottomLeft: NormalizedCorner = NormalizedCorner(0.06f, 0.94f)
)

data class ScannedPageItem(
    val id: String,
    val rawImagePath: String,
    val processedImagePath: String,
    val filter: ScanFilter = ScanFilter.MAGIC_COLOR,
    val rotationDegrees: Int = 0,
    val cropQuad: ScanQuad = ScanQuad()
)

data class IncomingIntentPayload(
    val pdfUri: Uri? = null,
    val imageUris: List<Uri> = emptyList(),
    val isPickerMode: Boolean = false
)

sealed class PdfOperationError(message: String) : Exception(message) {
    class PasswordProtected : PdfOperationError("This PDF is password protected. Unlock it first in Tools.")
    class CorruptedPdf(detail: String = "") : PdfOperationError(
        if (detail.isBlank()) "Unable to read this PDF. The file may be corrupted."
        else "Unable to read this PDF: $detail"
    )
    class LowStorage : PdfOperationError("Not enough free storage space to process this document safely.")
    class WrongPassword : PdfOperationError("Incorrect password. Please try again.")
}
