package com.example.ui.navigation

object Routes {
    const val HOME = "home"
    const val FILES = "files"
    const val TOOLS = "tools"
    const val COMPRESS = "compress"
    const val COMPRESS_WITH_DOC = "compress/{docId}"
    const val SCANNER = "scanner"
    const val UPLOAD_ASSISTANT = "upload_assistant"
    const val IMAGE_TO_PDF = "image_to_pdf"
    const val PDF_TOOL = "pdf_tool/{toolType}"
    const val STORAGE_ANALYZER = "storage_analyzer"
    const val SETTINGS = "settings"

    fun compressRoute(docId: Long? = null): String =
        if (docId != null && docId > 0L) "compress/$docId" else COMPRESS

    fun pdfToolRoute(toolType: String): String = "pdf_tool/$toolType"
}

enum class PdfToolType(val title: String) {
    MERGE("Merge PDFs"),
    SPLIT("Split PDF"),
    ROTATE("Rotate Pages"),
    REORDER("Reorder / Delete"),
    PDF_TO_IMAGES("PDF to Images"),
    PROTECT("Password Protect"),
    UNLOCK("Remove Password"),
    METADATA("Metadata & Analyzer"),
    OCR("Text Extract & OCR")
}
