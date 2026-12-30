package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.BatchJobEntity
import com.example.data.local.DocumentCategory
import com.example.data.local.DocumentEntity
import com.example.data.preferences.UserPreferences
import com.example.domain.model.CompressionPreset
import com.example.domain.model.IncomingIntentPayload
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FileFilter { ALL, SCANNED, COMPRESSED, CONVERTED, FAVORITES }
enum class FileSort { DATE, NAME, SIZE }

data class StorageStats(
    val libraryUsedBytes: Long = 0L,
    val tempCacheBytes: Long = 0L,
    val freeSpaceBytes: Long = 0L,
    val totalSavedBytes: Long = 0L,
    val fileCount: Int = 0
)

data class FilesUiState(
    val query: String = "",
    val filter: FileFilter = FileFilter.ALL,
    val sort: FileSort = FileSort.DATE,
    val selectedIds: Set<Long> = emptySet(),
    val isSelectionMode: Boolean = false
)

class MainViewModel(private val container: AppContainer) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = container.preferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val allDocuments: StateFlow<List<DocumentEntity>> = container.documentRepository.allDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBatchJobs: StateFlow<List<BatchJobEntity>> = container.batchWorkScheduler.allJobs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeBatchJobs: StateFlow<List<BatchJobEntity>> = container.batchWorkScheduler.activeJobs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _filesState = MutableStateFlow(FilesUiState())
    val filesState: StateFlow<FilesUiState> = _filesState.asStateFlow()

    private val _storageStats = MutableStateFlow(StorageStats())
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _pendingIntent = MutableStateFlow<IncomingIntentPayload?>(null)
    val pendingIntent: StateFlow<IncomingIntentPayload?> = _pendingIntent.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    val filteredDocuments: StateFlow<List<DocumentEntity>> = combine(
        allDocuments,
        _filesState
    ) { docs, state ->
        val filtered = docs.filter { doc ->
            val matchesQuery = state.query.isBlank() ||
                doc.displayName.contains(state.query, ignoreCase = true)
            val matchesFilter = when (state.filter) {
                FileFilter.ALL -> true
                FileFilter.SCANNED -> doc.categoryEnum == DocumentCategory.SCANNED
                FileFilter.COMPRESSED -> doc.categoryEnum == DocumentCategory.COMPRESSED
                FileFilter.CONVERTED -> doc.categoryEnum == DocumentCategory.CONVERTED
                FileFilter.FAVORITES -> doc.isFavorite
            }
            matchesQuery && matchesFilter
        }
        when (state.sort) {
            FileSort.DATE -> filtered.sortedByDescending { it.updatedAt }
            FileSort.NAME -> filtered.sortedBy { it.displayName.lowercase() }
            FileSort.SIZE -> filtered.sortedByDescending { it.sizeBytes }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            allDocuments.collect { refreshStorageStats(it) }
        }
    }

    fun refreshStorageStats(docs: List<DocumentEntity> = allDocuments.value) {
        viewModelScope.launch {
            val stats = withContext(Dispatchers.IO) {
                StorageStats(
                    libraryUsedBytes = container.tempFileCleaner.librarySizeBytes(),
                    tempCacheBytes = container.tempFileCleaner.tempCacheSizeBytes(),
                    freeSpaceBytes = container.tempFileCleaner.availableStorageBytes(),
                    totalSavedBytes = docs.sumOf { it.bytesSaved },
                    fileCount = docs.size
                )
            }
            _storageStats.value = stats
        }
    }

    fun setPendingIntent(payload: IncomingIntentPayload?) {
        _pendingIntent.value = payload
    }

    fun consumePendingIntent() {
        _pendingIntent.value = null
    }

    fun updateSearchQuery(query: String) {
        _filesState.update { it.copy(query = query) }
    }

    fun setFileFilter(filter: FileFilter) {
        _filesState.update { it.copy(filter = filter) }
    }

    fun setFileSort(sort: FileSort) {
        _filesState.update { it.copy(sort = sort) }
    }

    fun toggleSelection(docId: Long) {
        _filesState.update { state ->
            val next = if (docId in state.selectedIds) state.selectedIds - docId else state.selectedIds + docId
            state.copy(selectedIds = next, isSelectionMode = next.isNotEmpty())
        }
    }

    fun clearSelection() {
        _filesState.update { it.copy(selectedIds = emptySet(), isSelectionMode = false) }
    }

    fun toggleFavorite(doc: DocumentEntity) {
        viewModelScope.launch { container.documentRepository.toggleFavorite(doc) }
    }

    fun renameDocument(doc: DocumentEntity, newName: String) {
        viewModelScope.launch {
            container.documentRepository.renameDocument(doc, newName)
            _toastMessage.value = "Renamed document"
        }
    }

    fun deleteDocument(doc: DocumentEntity) {
        viewModelScope.launch {
            container.documentRepository.deleteDocument(doc)
            _toastMessage.value = "Deleted ${doc.displayName}"
        }
    }

    fun deleteSelectedDocuments() {
        val ids = _filesState.value.selectedIds
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val targets = allDocuments.value.filter { it.id in ids }
            container.documentRepository.deleteDocuments(targets)
            clearSelection()
            _toastMessage.value = "Deleted ${targets.size} files"
        }
    }

    fun enqueueBatchCompress(preset: CompressionPreset = CompressionPreset.BALANCED, targetBytes: Long = 0L) {
        val ids = _filesState.value.selectedIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            container.batchWorkScheduler.enqueueCompressBatch(ids, preset, targetBytes)
            clearSelection()
            _toastMessage.value = "Queued ${ids.size} PDFs for compression"
        }
    }

    fun enqueueBatchMerge() {
        val ids = _filesState.value.selectedIds.toList()
        if (ids.size < 2) {
            _toastMessage.value = "Select at least 2 PDFs to merge"
            return
        }
        viewModelScope.launch {
            container.batchWorkScheduler.enqueueMergeBatch(ids)
            clearSelection()
            _toastMessage.value = "Queued merge job"
        }
    }

    fun pauseJob(job: BatchJobEntity) {
        viewModelScope.launch { container.batchWorkScheduler.pauseJob(job) }
    }

    fun resumeJob(job: BatchJobEntity) {
        viewModelScope.launch { container.batchWorkScheduler.resumeJob(job) }
    }

    fun cancelJob(job: BatchJobEntity) {
        viewModelScope.launch { container.batchWorkScheduler.cancelJob(job) }
    }

    fun retryJob(job: BatchJobEntity) {
        viewModelScope.launch { container.batchWorkScheduler.retryJob(job) }
    }

    fun clearFinishedJobs() {
        viewModelScope.launch { container.batchWorkScheduler.clearFinished() }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { container.preferencesRepository.setThemeMode(mode) }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch { container.preferencesRepository.setLanguage(code) }
    }

    fun cleanTempFiles(onResult: (Long) -> Unit) {
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                container.tempFileCleaner.cleanAllTempFiles()
            }
            refreshStorageStats()
            onResult(freed)
        }
    }

    fun importPdf(uri: android.net.Uri, onImported: (DocumentEntity) -> Unit = {}) {
        viewModelScope.launch {
            runCatching { container.documentRepository.importPdfFromUri(uri) }
                .onSuccess { doc ->
                    _toastMessage.value = "Imported ${doc.displayName}"
                    onImported(doc)
                }
                .onFailure { e ->
                    _toastMessage.value = e.localizedMessage ?: "Failed to import PDF"
                }
        }
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(container) as T
        }
    }
}
