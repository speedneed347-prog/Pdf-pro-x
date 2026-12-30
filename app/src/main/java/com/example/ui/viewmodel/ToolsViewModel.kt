package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.DocumentCategory
import com.example.data.local.DocumentEntity
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSizePreset
import com.example.domain.model.PdfAnalysis
import com.example.domain.pdf.TextExtractResult
import com.example.util.FormatUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class ToolsUiState(
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val error: String? = null,
    val resultDoc: DocumentEntity? = null,
    val analysis: PdfAnalysis? = null,
    val ocrResult: TextExtractResult? = null,
    val exportedImagePaths: List<String> = emptyList()
)

class ToolsViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(ToolsUiState())
    val state: StateFlow<ToolsUiState> = _state.asStateFlow()

    fun clearFeedback() {
        _state.update { ToolsUiState() }
    }

    fun convertImagesToPdf(
        uris: List<Uri>,
        outputName: String,
        pageSize: PageSizePreset,
        orientation: PageOrientation,
        marginPt: Float,
        quality: Int
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null, resultDoc = null, statusMessage = "Building PDF…") }
            val safeName = FormatUtils.sanitizePdfName(outputName, "Images_${System.currentTimeMillis() / 1000}")
            val outFile = container.documentRepository.uniqueDocFile(safeName)
            runCatching {
                val pages = container.imageToPdfConverter.convertUrisToPdf(
                    uris = uris,
                    outputFile = outFile,
                    pageSize = pageSize,
                    orientation = orientation,
                    marginPt = marginPt,
                    jpegQuality = quality
                )
                val doc = container.documentRepository.registerManagedFile(
                    file = outFile,
                    displayName = safeName,
                    category = DocumentCategory.CONVERTED
                )
                doc to pages
            }.onSuccess { (doc, pages) ->
                _state.update {
                    it.copy(
                        isBusy = false,
                        resultDoc = doc,
                        statusMessage = "Created ${doc.displayName} ($pages pages · ${FormatUtils.formatBytes(doc.sizeBytes)})"
                    )
                }
            }.onFailure { e ->
                outFile.delete()
                _state.update { it.copy(isBusy = false, error = e.localizedMessage ?: "Conversion failed.") }
            }
        }
    }

    fun mergeDocuments(docs: List<DocumentEntity>, outputName: String) {
        if (docs.size < 2) {
            _state.update { it.copy(error = "Select at least 2 PDF files to merge.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null, resultDoc = null, statusMessage = "Merging ${docs.size} PDFs…") }
            val safeName = FormatUtils.sanitizePdfName(outputName, "Merged_${System.currentTimeMillis() / 1000}")
            val outFile = container.documentRepository.uniqueDocFile(safeName)
            runCatching {
                container.pdfToolsService.mergePdfs(docs.map { File(it.filePath) }, outFile)
                container.documentRepository.registerManagedFile(outFile, safeName, DocumentCategory.MERGED)
            }.onSuccess { doc ->
                _state.update {
                    it.copy(isBusy = false, resultDoc = doc, statusMessage = "Merged into ${doc.displayName} (${doc.pageCount} pages)")
                }
            }.onFailure { e ->
                outFile.delete()
                _state.update { it.copy(isBusy = false, error = e.localizedMessage ?: "Merge failed.") }
            }
        }
    }

    fun splitDocument(doc: DocumentEntity, rangeText: String, outputName: String) {
        val indices = FormatUtils.parsePageRange(rangeText, doc.pageCount)
        if (indices == null) {
            _state.update { it.copy(error = "Enter a valid page range between 1 and ${doc.pageCount} (e.g. 1-2, 4).") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null, resultDoc = null, statusMessage = "Extracting pages…") }
            val safeName = FormatUtils.sanitizePdfName(outputName, "${doc.displayName.removeSuffix(".pdf")}_split")
            val outFile = container.documentRepository.uniqueDocFile(safeName)
            runCatching {
                container.pdfToolsService.splitPdf(File(doc.filePath), indices, outFile)
                container.documentRepository.registerManagedFile(outFile, safeName, DocumentCategory.SPLIT)
            }.onSuccess { outDoc ->
                _state.update {
                    it.copy(isBusy = false, resultDoc = outDoc, statusMessage = "Extracted ${outDoc.pageCount} pages to ${outDoc.displayName}")
                }
            }.onFailure { e ->
                outFile.delete()
                _state.update { it.copy(isBusy = false, error = e.localizedMessage ?: "Split failed.") }
            }
        }
    }

    fun rotateDocument(doc: DocumentEntity, degrees: Int) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null, resultDoc = null, statusMessage = "Rotating pages…") }
            val safeName = FormatUtils.sanitizePdfName("${doc.displayName.removeSuffix(".pdf")}_rot$degrees")
            val outFile = container.documentRepository.uniqueDocFile(safeName)
            runCatching {
                container.pdfToolsService.rotatePages(File(doc.filePath), degrees, null, outFile)
                container.documentRepository.registerManagedFile(outFile, safeName, doc.categoryEnum)
            }.onSuccess { outDoc ->
                _state.update { it.copy(isBusy = false, resultDoc = outDoc, statusMessage = "Rotated all pages by $degrees°") }
            }.onFailure { e ->
                outFile.delete()
                _state.update { it.copy(isBusy = false, error = e.localizedMessage ?: "Rotation failed.") }
            }
        }
    }

    fun reorderDocument(doc: DocumentEntity, orderedOneBasedPages: List<Int>) {
        if (orderedOneBasedPages.isEmpty()) {
            _state.update { it.copy(error = "Keep at least one page.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null, resultDoc = null, statusMessage = "Rebuilding PDF…") }
            val safeName = FormatUtils.sanitizePdfName("${doc.displayName.removeSuffix(".pdf")}_edited")
            val outFile = container.documentRepository.uniqueDocFile(safeName)
            runCatching {
                container.pdfToolsService.reorderAndDeletePages(
                    File(doc.filePath),
                    orderedOneBasedPages.map { it - 1 },
                    outFile
                )
                container.documentRepository.registerManagedFile(outFile, safeName, doc.categoryEnum)
            }.onSuccess { outDoc ->
                _state.update { it.copy(isBusy = false, resultDoc = outDoc, statusMessage = "Saved ${outDoc.pageCount} pages to ${outDoc.displayName}") }
            }.onFailure { e ->
                outFile.delete()
                _state.update { it.copy(isBusy = false, error = e.localizedMessage ?: "Reorder failed.") }
            }
        }
    }

    fun protectDocument(doc: DocumentEntity, password: String) {
        if (password.length < 3) {
            _state.update { it.copy(error = "Enter a password of at least 3 characters.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null, resultDoc = null, statusMessage = "Encrypting with AES-256…") }
            val safeName = FormatUtils.sanitizePdfName("${doc.displayName.removeSuffix(".pdf")}_locked")
            val outFile = container.documentRepository.uniqueDocFile(safeName)
            runCatching {
                container.pdfToolsService.protectPdf(File(doc.filePath), password, password, outFile)
                container.documentRepository.registerManagedFile(outFile, safeName, DocumentCategory.PROTECTED)
            }.onSuccess { outDoc ->
                _state.update { it.copy(isBusy = false, resultDoc = outDoc, statusMessage = "Encrypted ${outDoc.displayName} with AES-256.") }
            }.onFailure { e ->
                outFile.delete()
                _state.update { it.copy(isBusy = false, error = e.localizedMessage ?: "Encryption failed.") }
            }
        }
    }

    fun unlockDocument(doc: DocumentEntity, password: String) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null, resultDoc = null, statusMessage = "Unlocking PDF…") }
            val safeName = FormatUtils.sanitizePdfName("${doc.displayName.removeSuffix(".pdf")}_unlocked")
            val outFile = container.documentRepository.uniqueDocFile(safeName)
            runCatching {
                container.pdfToolsService.unlockPdf(File(doc.filePath), password, outFile)
                container.documentRepository.registerManagedFile(outFile, safeName, DocumentCategory.IMPORTED)
            }.onSuccess { outDoc ->
                _state.update { it.copy(isBusy = false, resultDoc = outDoc, statusMessage = "Unlocked ${outDoc.displayName}") }
            }.onFailure { e ->
                outFile.delete()
                _state.update { it.copy(isBusy = false, error = e.localizedMessage ?: "Wrong password or unsupported encryption.") }
            }
        }
    }

    fun analyzeDocument(doc: DocumentEntity) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null, analysis = null) }
            runCatching {
                container.pdfAnalyzer.analyze(File(doc.filePath))
            }.onSuccess { analysis ->
                _state.update { it.copy(isBusy = false, analysis = analysis) }
            }.onFailure { e ->
                _state.update { it.copy(isBusy = false, error = e.localizedMessage ?: "Analysis failed.") }
            }
        }
    }

    fun saveMetadata(doc: DocumentEntity, title: String, author: String, subject: String, keywords: String) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null, statusMessage = "Updating metadata…") }
            val safeName = FormatUtils.sanitizePdfName("${doc.displayName.removeSuffix(".pdf")}_meta")
            val outFile = container.documentRepository.uniqueDocFile(safeName)
            runCatching {
                container.pdfToolsService.updateMetadata(File(doc.filePath), title, author, subject, keywords, outFile)
                val outDoc = container.documentRepository.registerManagedFile(outFile, safeName, doc.categoryEnum)
                val analysis = container.pdfAnalyzer.analyze(File(outDoc.filePath))
                outDoc to analysis
            }.onSuccess { (outDoc, analysis) ->
                _state.update {
                    it.copy(
                        isBusy = false,
                        resultDoc = outDoc,
                        analysis = analysis,
                        statusMessage = "Metadata saved to ${outDoc.displayName}"
                    )
                }
            }.onFailure { e ->
                outFile.delete()
                _state.update { it.copy(isBusy = false, error = e.localizedMessage ?: "Failed to update metadata.") }
            }
        }
    }

    fun convertPdfToImages(doc: DocumentEntity, asPng: Boolean, dpi: Int) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null, exportedImagePaths = emptyList(), statusMessage = "Rendering pages…") }
            val outDir = File(container.tempFileCleaner.exportsCacheDir(), "img_${System.currentTimeMillis()}")
            runCatching {
                container.pdfToolsService.pdfToImages(File(doc.filePath), outDir, asPng, dpi)
            }.onSuccess { files ->
                _state.update {
                    it.copy(
                        isBusy = false,
                        exportedImagePaths = files.map { f -> f.absolutePath },
                        statusMessage = "Exported ${files.size} ${if (asPng) "PNG" else "JPEG"} pages to app cache."
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(isBusy = false, error = e.localizedMessage ?: "Export failed.") }
            }
        }
    }

    fun extractTextOrOcr(doc: DocumentEntity, forceOcr: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, error = null, ocrResult = null, statusMessage = "Reading document text…") }
            runCatching {
                container.ocrEngine.extractTextOrOcr(File(doc.filePath), forceOcr) { p, total ->
                    _state.update { it.copy(statusMessage = "Running offline OCR ($p/$total)…") }
                }
            }.onSuccess { res ->
                _state.update {
                    it.copy(isBusy = false, ocrResult = res, statusMessage = "Extracted via ${res.source} (${res.pagesProcessed} pages)")
                }
            }.onFailure { e ->
                _state.update { it.copy(isBusy = false, error = e.localizedMessage ?: "Text extraction failed.") }
            }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ToolsViewModel(container) as T
        }
    }
}
