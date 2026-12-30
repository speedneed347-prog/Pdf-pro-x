package com.example.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.R
import com.example.SmartPdfApplication
import com.example.data.local.BatchJobStatus
import com.example.data.local.BatchJobType
import com.example.data.local.DocumentCategory
import com.example.domain.model.CompressionConfig
import com.example.domain.model.CompressionPreset
import java.io.File

class BatchPdfWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getLong(KEY_JOB_ID, -1L)
        if (jobId <= 0L) return Result.failure()

        val container = (applicationContext as SmartPdfApplication).container
        val jobDao = container.database.batchJobDao()
        val job = jobDao.getById(jobId) ?: return Result.failure()

        val ids = job.documentIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() }
        if (ids.isEmpty()) {
            jobDao.update(
                job.copy(
                    status = BatchJobStatus.FAILED.name,
                    errorMessage = "No valid documents in queue.",
                    updatedAt = System.currentTimeMillis()
                )
            )
            return Result.failure()
        }

        val docs = container.documentRepository.getByIds(ids)
        if (docs.isEmpty()) {
            jobDao.update(
                job.copy(
                    status = BatchJobStatus.FAILED.name,
                    errorMessage = "Source documents could not be found.",
                    updatedAt = System.currentTimeMillis()
                )
            )
            return Result.failure()
        }

        runCatching {
            setForeground(createForegroundInfo(jobId.toInt(), job.title, job.completedCount, docs.size))
        }

        jobDao.update(
            job.copy(
                status = BatchJobStatus.RUNNING.name,
                totalCount = docs.size,
                errorMessage = null,
                updatedAt = System.currentTimeMillis()
            )
        )

        return try {
            when (job.typeEnum) {
                BatchJobType.MERGE -> {
                    val existing = jobDao.getById(jobId)
                    if (existing?.statusEnum == BatchJobStatus.PAUSED || existing?.statusEnum == BatchJobStatus.CANCELLED) {
                        return Result.success()
                    }
                    val outFile = container.documentRepository.uniqueDocFile("Merged_${System.currentTimeMillis()}.pdf")
                    val files = docs.map { File(it.filePath) }.filter { it.exists() }
                    container.pdfToolsService.mergePdfs(files, outFile)
                    container.documentRepository.registerManagedFile(
                        file = outFile,
                        displayName = outFile.name,
                        category = DocumentCategory.MERGED
                    )
                    jobDao.update(
                        job.copy(
                            status = BatchJobStatus.COMPLETED.name,
                            completedCount = docs.size,
                            totalCount = docs.size,
                            currentFileName = outFile.name,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }

                BatchJobType.COMPRESS,
                BatchJobType.CONVERT_IMAGES,
                BatchJobType.RENAME -> {
                    val preset = runCatching { CompressionPreset.valueOf(job.presetName) }
                        .getOrDefault(CompressionPreset.BALANCED)
                    val startIndex = job.completedCount.coerceIn(0, docs.size)
                    var done = startIndex
                    for (i in startIndex until docs.size) {
                        if (isStopped) {
                            return Result.success()
                        }
                        val latest = jobDao.getById(jobId) ?: return Result.success()
                        if (latest.statusEnum == BatchJobStatus.PAUSED || latest.statusEnum == BatchJobStatus.CANCELLED) {
                            return Result.success()
                        }
                        val doc = docs[i]
                        jobDao.update(
                            latest.copy(
                                status = BatchJobStatus.RUNNING.name,
                                currentFileName = doc.displayName,
                                completedCount = done,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        runCatching {
                            setForeground(createForegroundInfo(jobId.toInt(), doc.displayName, done, docs.size))
                        }

                        val srcFile = File(doc.filePath)
                        if (srcFile.exists()) {
                            val outName = doc.displayName.removeSuffix(".pdf") + "_compressed.pdf"
                            val outFile = container.documentRepository.uniqueDocFile(outName)
                            val cfg = CompressionConfig(
                                preset = preset,
                                targetSizeBytes = job.targetSizeBytes.takeIf { it > 0L },
                                maxDpi = preset.defaultDpi,
                                jpegQuality = preset.defaultJpegQuality,
                                colorMode = preset.defaultColorMode,
                                stripMetadata = preset.stripMetadata,
                                optimizeStreams = preset.optimizeStreams
                            )
                            container.pdfCompressor.compress(srcFile, outFile, cfg)
                            container.documentRepository.registerManagedFile(
                                file = outFile,
                                displayName = outName,
                                category = DocumentCategory.COMPRESSED,
                                originalSizeBytes = srcFile.length()
                            )
                        }
                        done++
                        val after = jobDao.getById(jobId) ?: return Result.success()
                        jobDao.update(
                            after.copy(
                                completedCount = done,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                    val finalJob = jobDao.getById(jobId)
                    if (finalJob != null && finalJob.statusEnum == BatchJobStatus.RUNNING) {
                        jobDao.update(
                            finalJob.copy(
                                status = BatchJobStatus.COMPLETED.name,
                                completedCount = docs.size,
                                currentFileName = "",
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
            Result.success()
        } catch (t: Throwable) {
            val current = jobDao.getById(jobId)
            if (current != null) {
                jobDao.update(
                    current.copy(
                        status = BatchJobStatus.FAILED.name,
                        errorMessage = t.localizedMessage ?: "Batch processing failed.",
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            Result.failure()
        } finally {
            container.tempFileCleaner.cleanStaleTempFiles(maxAgeMillis = 60L * 60L * 1000L)
        }
    }

    private fun createForegroundInfo(id: Int, label: String, done: Int, total: Int): ForegroundInfo {
        ensureChannel(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Smart PDF Pro")
            .setContentText("$label ($done/$total)")
            .setOngoing(true)
            .setProgress(total.coerceAtLeast(1), done.coerceIn(0, total.coerceAtLeast(1)), false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                1000 + id,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(1000 + id, notification)
        }
    }

    companion object {
        const val KEY_JOB_ID = "batch_job_id"
        const val CHANNEL_ID = "smart_pdf_batch_channel"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(NotificationManager::class.java) ?: return
                if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Batch PDF Processing",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Shows progress for offline PDF compression and merge jobs."
                    }
                    mgr.createNotificationChannel(channel)
                }
            }
        }
    }
}
