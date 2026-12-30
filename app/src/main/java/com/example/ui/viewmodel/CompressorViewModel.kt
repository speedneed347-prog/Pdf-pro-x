package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.DocumentCategory
import com.example.data.local.DocumentEntity
import com.example.domain.model.ColorMode
import com.example.domain.model.CompressionConfig
import com.example.domain.model.CompressionPreset
import com.example.domain.model.CompressionResult
import com.example.domain.model.PdfAnalysis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class CompressorUiState(
    val sourceDoc: DocumentEntity? = null,
    val analysis: PdfAnalysis? = null,
    val config: CompressionConfig = CompressionConfig(),
    val targetKbText: String = "",
    val isAnalyzing: Boolean = false,
    val isCompressing: Boolean = false,
    val progressLabel: String = "",
    val result: CompressionResult? = null,
    val savedOutputDoc: DocumentEntity? = null,
    val beforePreview: Bitmap? = null,
    val afterPreview: Bitmap? = null,
    val error: String? = null
)

class CompressorViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(CompressorUiState())
    val state: StateFlow<CompressorUiState> = _state.asStateFlow()

    fun loadDocumentById(docId: Long) {
        viewModelScope.launch {
            val doc = container.documentRepository.getById(docId) ?: return@launch
            loadDocument(doc)
        }
    }

    fun importAndLoadUri(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(isAnalyzing = true, error = null, result = null) }
            runCatching {
                container.documentRepository.importPdfFromUri(uri, DocumentCategory.IMPORTED)
            }.onSuccess { doc ->
                loadDocument(doc)
            }.onFailure { e ->
                _state.update { it.copy(isAnalyzing = false, error = e.localizedMessage ?: "Failed to load PDF") }
            }
        }
    }

    fun loadDocument(doc: DocumentEntity) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    sourceDoc = doc,
                    isAnalyzing = true,
                    error = null,
                    result = null,
                    savedOutputDoc = null,
                    afterPreview = null
                )
            }
            val file = File(doc.filePath)
            runCatching {
                val analysis = container.pdfAnalyzer.analyze(file)
                val preview = if (!analysis.isEncrypted) {
                    container.pdfToolsService.renderPageBitmap(file, 0, 820)
                } else null
                analysis to preview
            }.onSuccess { (analysis, preview) ->
                _state.update {
                    it.copy(
                        analysis = analysis,
                        beforePreview = preview,
                        isAnalyzing = false,
                        error = if (analysis.isEncrypted) {
                            "This PDF is password protected. Unlock it first in Tools."
                        } else null
                    )
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(isAnalyzing = false, error = e.localizedMessage ?: "Unable to analyze PDF.")
                }
            }
        }
    }

    fun selectPreset(preset: CompressionPreset) {
        _state.update { state ->
            val updated = if (preset == CompressionPreset.CUSTOM) {
                state.config.copy(preset = preset)
            } else {
                state.config.copy(
                    preset = preset,
                    maxDpi = preset.defaultDpi,
                    jpegQuality = preset.defaultJpegQuality,
                    colorMode = preset.defaultColorMode,
                    stripMetadata = preset.stripMetadata,
                    optimizeStreams = preset.optimizeStreams
                )
            }
            state.copy(config = updated)
        }
    }

    fun selectTargetKb(kb: Int?) {
        _state.update { state ->
            state.copy(
                targetKbText = kb?.toString().orEmpty(),
                config = state.config.copy(
                    targetSizeBytes = kb?.takeIf { it > 0 }?.let { it * 1024L }
                )
            )
        }
    }

    fun updateCustomTargetKb(text: String) {
        val digits = text.filter { it.isDigit() }.take(7)
        val kb = digits.toLongOrNull()
        _state.update { state ->
            state.copy(
                targetKbText = digits,
                config = state.config.copy(
                    targetSizeBytes = kb?.takeIf { it > 0L }?.let { it * 1024L }
                )
            )
        }
    }

    fun updateDpi(dpi: Int) {
        _state.update {
            it.copy(
                config = it.config.copy(
                    preset = CompressionPreset.CUSTOM,
                    maxDpi = dpi.coerceIn(50, 300)
                )
            )
        }
    }

    fun updateJpegQuality(quality: Int) {
        _state.update {
            it.copy(
                config = it.config.copy(
                    preset = CompressionPreset.CUSTOM,
                    jpegQuality = quality.coerceIn(20, 95)
                )
            )
        }
    }

    fun updateColorMode(mode: ColorMode) {
        _state.update {
            it.copy(config = it.config.copy(preset = CompressionPreset.CUSTOM, colorMode = mode))
        }
    }

    fun updateStripMetadata(strip: Boolean) {
        _state.update { it.copy(config = it.config.copy(stripMetadata = strip)) }
    }

    fun updateOptimizeStreams(opt: Boolean) {
        _state.update { it.copy(config = it.config.copy(optimizeStreams = opt)) }
    }

    fun runCompression(onComplete: (DocumentEntity?) -> Unit = {}) {
        val srcDoc = _state.value.sourceDoc ?: return
        val srcFile = File(srcDoc.filePath)
        if (!srcFile.exists()) {
            _state.update { it.copy(error = "Source file is missing.") }
            return
        }

        viewModelScope.launch {
            _state.update {
                it.copy(
                    isCompressing = true,
                    progressLabel = "Analyzing PDF structure…",
                    error = null,
                    result = null
                )
            }
            val outName = srcDoc.displayName.removeSuffix(".pdf") + "_compressed.pdf"
            val outFile = container.documentRepository.uniqueDocFile(outName)

            runCatching {
                val res = container.pdfCompressor.compress(
                    inputFile = srcFile,
                    outputFile = outFile,
                    config = _state.value.config
                ) { pass, total, label ->
                    _state.update { it.copy(progressLabel = "$label ($pass/$total)") }
                }
                val savedDoc = container.documentRepository.registerManagedFile(
                    file = outFile,
                    displayName = outName,
                    category = DocumentCategory.COMPRESSED,
                    originalSizeBytes = srcFile.length()
                )
                val afterBmp = container.pdfToolsService.renderPageBitmap(File(savedDoc.filePath), 0, 820)
                Triple(res, savedDoc, afterBmp)
            }.onSuccess { (res, savedDoc, afterBmp) ->
                _state.update {
                    it.copy(
                        isCompressing = false,
                        progressLabel = "",
                        result = res,
                        savedOutputDoc = savedDoc,
                        afterPreview = afterBmp
                    )
                }
                onComplete(savedDoc)
            }.onFailure { e ->
                outFile.delete()
                _state.update {
                    it.copy(
                        isCompressing = false,
                        progressLabel = "",
                        error = e.localizedMessage ?: "Compression failed."
                    )
                }
                onComplete(null)
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CompressorViewModel(container) as T
        }
    }
}
