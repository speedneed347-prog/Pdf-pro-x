package com.example.worker

import android.content.Context
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.local.BatchJobDao
import com.example.data.local.BatchJobEntity
import com.example.data.local.BatchJobStatus
import com.example.data.local.BatchJobType
import com.example.domain.model.CompressionPreset
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class BatchWorkScheduler(
    private val context: Context,
    private val batchJobDao: BatchJobDao
) {
    private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }

    val allJobs: Flow<List<BatchJobEntity>> = batchJobDao.observeAll()
    val activeJobs: Flow<List<BatchJobEntity>> = batchJobDao.observeActive()

    suspend fun enqueueCompressBatch(
        docIds: List<Long>,
        preset: CompressionPreset = CompressionPreset.BALANCED,
        targetSizeBytes: Long = 0L
    ): Long {
        val job = BatchJobEntity(
            title = "Compress ${docIds.size} PDFs",
            jobType = BatchJobType.COMPRESS.name,
            status = BatchJobStatus.QUEUED.name,
            totalCount = docIds.size,
            completedCount = 0,
            documentIdsCsv = docIds.joinToString(","),
            targetSizeBytes = targetSizeBytes,
            presetName = preset.name
        )
        val id = batchJobDao.insert(job)
        dispatchWorker(id)
        return id
    }

    suspend fun enqueueMergeBatch(docIds: List<Long>): Long {
        val job = BatchJobEntity(
            title = "Merge ${docIds.size} PDFs",
            jobType = BatchJobType.MERGE.name,
            status = BatchJobStatus.QUEUED.name,
            totalCount = docIds.size,
            completedCount = 0,
            documentIdsCsv = docIds.joinToString(",")
        )
        val id = batchJobDao.insert(job)
        dispatchWorker(id)
        return id
    }

    suspend fun pauseJob(job: BatchJobEntity) {
        batchJobDao.update(
            job.copy(status = BatchJobStatus.PAUSED.name, updatedAt = System.currentTimeMillis())
        )
        job.workRequestId?.let { id ->
            runCatching { workManager.cancelWorkById(UUID.fromString(id)) }
        }
    }

    suspend fun resumeJob(job: BatchJobEntity) {
        batchJobDao.update(
            job.copy(
                status = BatchJobStatus.QUEUED.name,
                errorMessage = null,
                updatedAt = System.currentTimeMillis()
            )
        )
        dispatchWorker(job.id)
    }

    suspend fun cancelJob(job: BatchJobEntity) {
        batchJobDao.update(
            job.copy(status = BatchJobStatus.CANCELLED.name, updatedAt = System.currentTimeMillis())
        )
        job.workRequestId?.let { id ->
            runCatching { workManager.cancelWorkById(UUID.fromString(id)) }
        }
    }

    suspend fun retryJob(job: BatchJobEntity) {
        batchJobDao.update(
            job.copy(
                status = BatchJobStatus.QUEUED.name,
                completedCount = 0,
                errorMessage = null,
                updatedAt = System.currentTimeMillis()
            )
        )
        dispatchWorker(job.id)
    }

    suspend fun clearFinished() {
        batchJobDao.clearFinished()
    }

    private suspend fun dispatchWorker(jobId: Long) {
        val req = OneTimeWorkRequestBuilder<BatchPdfWorker>()
            .setInputData(Data.Builder().putLong(BatchPdfWorker.KEY_JOB_ID, jobId).build())
            .build()
        val job = batchJobDao.getById(jobId)
        if (job != null) {
            batchJobDao.update(job.copy(workRequestId = req.id.toString()))
        }
        workManager.enqueue(req)
    }
}
