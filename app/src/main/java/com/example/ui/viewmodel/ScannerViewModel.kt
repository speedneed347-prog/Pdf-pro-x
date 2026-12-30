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
import com.example.domain.model.ScanFilter
import com.example.domain.model.ScanQuad
import com.example.domain.model.ScannedPageItem
import com.example.domain.scanner.DocumentImageProcessor
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class ScannerUiState(
    val pages: List<ScannedPageItem> = emptyList(),
    val activePageIndex: Int = 0,
    val isReviewMode: Boolean = false,
    val isProcessing: Boolean = false,
    val isSaving: Boolean = false,
    val autoCaptureEnabled: Boolean = false,
    val torchEnabled: Boolean = false,
    val savedDocument: DocumentEntity? = null,
    val error: String? = null
)

class ScannerViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(ScannerUiState())
    val state: StateFlow<ScannerUiState> = _state.asStateFlow()

    fun toggleTorch() {
        _state.update { it.copy(torchEnabled = !it.torchEnabled) }
    }

    fun toggleAutoCapture() {
        _state.update { it.copy(autoCaptureEnabled = !it.autoCaptureEnabled) }
    }

    fun enterReviewMode() {
        if (_state.value.pages.isNotEmpty()) {
            _state.update { it.copy(isReviewMode = true, activePageIndex = it.pages.lastIndex) }
        }
    }

    fun returnToCamera() {
        _state.update { it.copy(isReviewMode = false) }
    }

    fun selectPage(index: Int) {
        if (index in _state.value.pages.indices) {
            _state.update { it.copy(activePageIndex = index) }
        }
    }

    fun addCapturedFile(rawFile: File, initialQuad: ScanQuad = ScanQuad()) {
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, error = null) }
            val processed = File(container.tempFileCleaner.scansCacheDir(), "proc_${UUID.randomUUID()}.jpg")
            val ok = DocumentImageProcessor.processPage(
                rawFile = rawFile,
                outputFile = processed,
                quad = initialQuad,
                rotationDegrees = 0,
                filter = ScanFilter.MAGIC_COLOR
            )
            if (ok) {
                val item = ScannedPageItem(
                    id = UUID.randomUUID().toString(),
                    rawImagePath = rawFile.absolutePath,
                    processedImagePath = processed.absolutePath,
                    filter = ScanFilter.MAGIC_COLOR,
                    rotationDegrees = 0,
                    cropQuad = initialQuad
                )
                _state.update { s ->
                    val next = s.pages + item
                    s.copy(pages = next, activePageIndex = next.lastIndex, isProcessing = false)
                }
            } else {
                _state.update { it.copy(isProcessing = false, error = "Failed to process captured page.") }
            }
        }
    }

    fun addGalleryUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, error = null) }
            val added = withContext(Dispatchers.IO) {
                val out = mutableListOf<ScannedPageItem>()
                for (uri in uris) {
                    val raw = File(container.tempFileCleaner.scansCacheDir(), "raw_${UUID.randomUUID()}.jpg")
                    runCatching {
                        container.appContext.contentResolver.openInputStream(uri)?.use { input ->
                            raw.outputStream().use { output -> input.copyTo(output) }
                        }
                    }
                    if (!raw.exists() || raw.length() == 0L) continue
                    val proc = File(container.tempFileCleaner.scansCacheDir(), "proc_${UUID.randomUUID()}.jpg")
                    val ok = DocumentImageProcessor.processPage(
                        rawFile = raw,
                        outputFile = proc,
                        quad = ScanQuad(),
                        rotationDegrees = 0,
                        filter = ScanFilter.MAGIC_COLOR
                    )
                    if (ok) {
                        out.add(
                            ScannedPageItem(
                                id = UUID.randomUUID().toString(),
                                rawImagePath = raw.absolutePath,
                                processedImagePath = proc.absolutePath,
                                filter = ScanFilter.MAGIC_COLOR
                            )
                        )
                    }
                }
                out
            }
            _state.update { s ->
                val next = s.pages + added
                s.copy(
                    pages = next,
                    activePageIndex = if (next.isNotEmpty()) next.lastIndex else 0,
                    isReviewMode = next.isNotEmpty(),
                    isProcessing = false
                )
            }
        }
    }

    fun applyFilterToActive(filter: ScanFilter) {
        val idx = _state.value.activePageIndex
        val page = _state.value.pages.getOrNull(idx) ?: return
        reprocessPage(idx, page.copy(filter = filter))
    }

    fun rotateActivePage() {
        val idx = _state.value.activePageIndex
        val page = _state.value.pages.getOrNull(idx) ?: return
        reprocessPage(idx, page.copy(rotationDegrees = (page.rotationDegrees + 90) % 360))
    }

    fun updateQuadForActive(quad: ScanQuad) {
        val idx = _state.value.activePageIndex
        val page = _state.value.pages.getOrNull(idx) ?: return
        reprocessPage(idx, page.copy(cropQuad = quad))
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        _state.update { s ->
            if (fromIndex !in s.pages.indices || toIndex !in s.pages.indices || fromIndex == toIndex) return@update s
            val list = s.pages.toMutableList()
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            s.copy(pages = list, activePageIndex = toIndex)
        }
    }

    fun deleteActivePage() {
        _state.update { s ->
            if (s.pages.isEmpty()) return@update s
            val list = s.pages.toMutableList()
            val removed = list.removeAt(s.activePageIndex.coerceIn(0, list.lastIndex))
            runCatching { File(removed.rawImagePath).delete() }
            runCatching { File(removed.processedImagePath).delete() }
            s.copy(
                pages = list,
                activePageIndex = (s.activePageIndex - 1).coerceAtLeast(0),
                isReviewMode = list.isNotEmpty()
            )
        }
    }

    private fun reprocessPage(index: Int, updated: ScannedPageItem) {
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true) }
            val nextFile = File(container.tempFileCleaner.scansCacheDir(), "proc_${UUID.randomUUID()}.jpg")
            val ok = DocumentImageProcessor.processPage(
                rawFile = File(updated.rawImagePath),
                outputFile = nextFile,
                quad = updated.cropQuad,
                rotationDegrees = updated.rotationDegrees,
                filter = updated.filter
            )
            if (ok) {
                _state.update { s ->
                    val list = s.pages.toMutableList()
                    if (index in list.indices) {
                        val oldPath = list[index].processedImagePath
                        list[index] = updated.copy(processedImagePath = nextFile.absolutePath)
                        if (oldPath != nextFile.absolutePath) {
                            runCatching { File(oldPath).delete() }
                        }
                    }
                    s.copy(pages = list, isProcessing = false)
                }
            } else {
                _state.update { it.copy(isProcessing = false, error = "Could not update page.") }
            }
        }
    }

    fun saveScanAsPdf(fileName: String, onSaved: (DocumentEntity) -> Unit) {
        val pages = _state.value.pages
        if (pages.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            val safeName = FormatUtils.sanitizePdfName(fileName, "Scan_${System.currentTimeMillis() / 1000}")
            val outFile = container.documentRepository.uniqueDocFile(safeName)
            runCatching {
                val files = pages.map { File(it.processedImagePath) }
                container.imageToPdfConverter.convertFilesToPdf(
                    imageFiles = files,
                    outputFile = outFile,
                    pageSize = PageSizePreset.A4,
                    orientation = PageOrientation.AUTO,
                    marginPt = 16f,
                    jpegQuality = 82
                )
                val doc = container.documentRepository.registerManagedFile(
                    file = outFile,
                    displayName = safeName,
                    category = DocumentCategory.SCANNED
                )
                // Clean temporary scan images after PDF creation
                pages.forEach { p ->
                    runCatching { File(p.rawImagePath).delete() }
                    runCatching { File(p.processedImagePath).delete() }
                }
                doc
            }.onSuccess { doc ->
                _state.update { it.copy(isSaving = false, pages = emptyList(), isReviewMode = false, savedDocument = doc) }
                onSaved(doc)
            }.onFailure { e ->
                outFile.delete()
                _state.update { it.copy(isSaving = false, error = e.localizedMessage ?: "Failed to save PDF.") }
            }
        }
    }

    fun importScannedPdfUri(
        pdfUri: Uri,
        onSaved: (DocumentEntity) -> Unit
    ) {
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            runCatching {
                container.documentRepository.importPdfFromUri(pdfUri, DocumentCategory.SCANNED)
            }.onSuccess { doc ->
                _state.update { it.copy(isSaving = false, savedDocument = doc) }
                onSaved(doc)
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        isSaving = false,
                        error = e.localizedMessage ?: "Failed to save scanned PDF."
                    )
                }
            }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScannerViewModel(container) as T
        }
    }
}
