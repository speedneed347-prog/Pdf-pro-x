package com.example.util

import android.content.Context
import android.os.StatFs
import java.io.File

class TempFileCleaner(private val context: Context) {

    fun documentsDir(): File = File(context.filesDir, "documents").apply { mkdirs() }
    fun thumbnailsDir(): File = File(context.filesDir, "thumbnails").apply { mkdirs() }
    fun exportsCacheDir(): File = File(context.cacheDir, "exports").apply { mkdirs() }
    fun scansCacheDir(): File = File(context.cacheDir, "scans").apply { mkdirs() }
    fun workCacheDir(): File = File(context.cacheDir, "work").apply { mkdirs() }

    fun tempCacheSizeBytes(): Long {
        return folderSize(exportsCacheDir()) +
            folderSize(scansCacheDir()) +
            folderSize(workCacheDir())
    }

    fun librarySizeBytes(): Long {
        return folderSize(documentsDir()) + folderSize(thumbnailsDir())
    }

    fun availableStorageBytes(): Long {
        return runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes
        }.getOrDefault(0L)
    }

    fun hasSufficientStorage(requiredBytes: Long): Boolean {
        val margin = 20L * 1024L * 1024L // Keep at least 20 MB safety headroom
        return availableStorageBytes() > (requiredBytes + margin)
    }

    fun cleanStaleTempFiles(maxAgeMillis: Long = 24L * 60L * 60L * 1000L): Long {
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        var freed = 0L
        listOf(exportsCacheDir(), scansCacheDir(), workCacheDir()).forEach { dir ->
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff) {
                    val len = file.length()
                    if (file.delete()) freed += len
                }
            }
        }
        return freed
    }

    fun cleanAllTempFiles(): Long {
        var freed = 0L
        listOf(exportsCacheDir(), scansCacheDir(), workCacheDir()).forEach { dir ->
            dir.listFiles()?.forEach { file ->
                freed += deleteRecursively(file)
            }
        }
        return freed
    }

    private fun deleteRecursively(file: File): Long {
        if (!file.exists()) return 0L
        var bytes = 0L
        if (file.isDirectory) {
            file.listFiles()?.forEach { child -> bytes += deleteRecursively(child) }
        } else {
            bytes += file.length()
        }
        file.delete()
        return bytes
    }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { if (it.isFile) total += it.length() }
        return total
    }
}
