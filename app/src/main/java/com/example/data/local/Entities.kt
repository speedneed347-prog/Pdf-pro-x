package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class DocumentCategory {
    SCANNED,
    COMPRESSED,
    CONVERTED,
    IMPORTED,
    MERGED,
    SPLIT,
    PROTECTED
}

enum class BatchJobType {
    COMPRESS,
    CONVERT_IMAGES,
    MERGE,
    RENAME
}

enum class BatchJobStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val filePath: String,
    val category: String = DocumentCategory.IMPORTED.name,
    val sizeBytes: Long,
    val originalSizeBytes: Long = sizeBytes,
    val pageCount: Int = 1,
    val isFavorite: Boolean = false,
    val isEncrypted: Boolean = false,
    val thumbnailPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val sha256: String = ""
) {
    val categoryEnum: DocumentCategory
        get() = runCatching { DocumentCategory.valueOf(category) }.getOrDefault(DocumentCategory.IMPORTED)

    val bytesSaved: Long
        get() = (originalSizeBytes - sizeBytes).coerceAtLeast(0L)
}

@Entity(tableName = "batch_jobs")
data class BatchJobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val jobType: String = BatchJobType.COMPRESS.name,
    val status: String = BatchJobStatus.QUEUED.name,
    val totalCount: Int = 0,
    val completedCount: Int = 0,
    val currentFileName: String = "",
    val documentIdsCsv: String = "",
    val targetSizeBytes: Long = 0L,
    val presetName: String = "BALANCED",
    val errorMessage: String? = null,
    val workRequestId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val statusEnum: BatchJobStatus
        get() = runCatching { BatchJobStatus.valueOf(status) }.getOrDefault(BatchJobStatus.QUEUED)

    val typeEnum: BatchJobType
        get() = runCatching { BatchJobType.valueOf(jobType) }.getOrDefault(BatchJobType.COMPRESS)

    val progressFraction: Float
        get() = if (totalCount <= 0) 0f else (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
}
