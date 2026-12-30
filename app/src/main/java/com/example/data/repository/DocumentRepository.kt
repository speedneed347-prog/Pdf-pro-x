package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.local.DocumentCategory
import com.example.data.local.DocumentDao
import com.example.data.local.DocumentEntity
import com.example.domain.pdf.PdfAnalyzer
import com.example.domain.pdf.PdfToolsService
import com.example.util.FormatUtils
import com.example.util.TempFileCleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class DocumentRepository(
    private val context: Context,
    private val documentDao: DocumentDao,
    private val analyzer: PdfAnalyzer,
    private val toolsService: PdfToolsService,
    private val tempCleaner: TempFileCleaner
) {
    val allDocuments: Flow<List<DocumentEntity>> = documentDao.observeAll()
    val recentDocuments: Flow<List<DocumentEntity>> = documentDao.observeRecent(10)

    suspend fun getById(id: Long): DocumentEntity? = documentDao.getById(id)

    suspend fun getByIds(ids: List<Long>): List<DocumentEntity> = documentDao.getByIds(ids)

    suspend fun importPdfFromUri(
        uri: Uri,
        category: DocumentCategory = DocumentCategory.IMPORTED
    ): DocumentEntity = withContext(Dispatchers.IO) {
        val rawName = resolveDisplayName(uri) ?: "Imported_${System.currentTimeMillis()}.pdf"
        val safeName = FormatUtils.sanitizePdfName(rawName, "Imported")
        val targetFile = uniqueDocFile(safeName)

        context.contentResolver.openInputStream(uri)?.use { input ->
            targetFile.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Could not open selected PDF.")

        registerManagedFile(
            file = targetFile,
            displayName = safeName,
            category = category,
            originalSizeBytes = targetFile.length()
        )
    }

    suspend fun registerManagedFile(
        file: File,
        displayName: String,
        category: DocumentCategory,
        originalSizeBytes: Long = file.length()
    ): DocumentEntity = withContext(Dispatchers.IO) {
        val safeName = FormatUtils.sanitizePdfName(displayName)
        val finalFile = if (file.parentFile?.absolutePath == tempCleaner.documentsDir().absolutePath) {
            file
        } else {
            val dest = uniqueDocFile(safeName)
            file.copyTo(dest, overwrite = true)
            dest
        }

        val analysis = runCatching { analyzer.analyze(finalFile) }.getOrNull()
        val thumbFile = File(tempCleaner.thumbnailsDir(), "thumb_${finalFile.nameWithoutExtension}_${System.currentTimeMillis()}.jpg")
        val thumbSaved = if (analysis?.isEncrypted == false) {
            toolsService.saveThumbnail(finalFile, thumbFile, 320)
        } else false

        val entity = DocumentEntity(
            displayName = safeName,
            filePath = finalFile.absolutePath,
            category = category.name,
            sizeBytes = finalFile.length(),
            originalSizeBytes = originalSizeBytes.coerceAtLeast(finalFile.length()),
            pageCount = analysis?.pageCount ?: 1,
            isFavorite = false,
            isEncrypted = analysis?.isEncrypted ?: false,
            thumbnailPath = if (thumbSaved) thumbFile.absolutePath else null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            sha256 = analysis?.sha256.orEmpty()
        )
        val id = documentDao.insert(entity)
        entity.copy(id = id)
    }

    suspend fun toggleFavorite(doc: DocumentEntity) {
        documentDao.setFavorite(doc.id, !doc.isFavorite)
    }

    suspend fun renameDocument(doc: DocumentEntity, newName: String) {
        val safeName = FormatUtils.sanitizePdfName(newName, doc.displayName.removeSuffix(".pdf"))
        documentDao.rename(doc.id, safeName)
    }

    suspend fun deleteDocument(doc: DocumentEntity) = withContext(Dispatchers.IO) {
        runCatching { File(doc.filePath).delete() }
        doc.thumbnailPath?.let { path -> runCatching { File(path).delete() } }
        documentDao.deleteById(doc.id)
    }

    suspend fun deleteDocuments(docs: List<DocumentEntity>) = withContext(Dispatchers.IO) {
        docs.forEach { doc ->
            runCatching { File(doc.filePath).delete() }
            doc.thumbnailPath?.let { path -> runCatching { File(path).delete() } }
        }
        documentDao.deleteByIds(docs.map { it.id })
    }

    fun uniqueDocFile(displayName: String): File {
        val base = FormatUtils.sanitizePdfName(displayName).removeSuffix(".pdf")
        val dir = tempCleaner.documentsDir()
        var candidate = File(dir, "$base.pdf")
        var idx = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$idx.pdf")
            idx++
        }
        return candidate
    }

    fun exportTempPdf(source: File, displayName: String): File {
        val safeName = FormatUtils.sanitizePdfName(displayName)
        val dest = File(tempCleaner.exportsCacheDir(), safeName)
        source.copyTo(dest, overwrite = true)
        return dest
    }

    fun contentUriFor(file: File): Uri {
        val authority = "${context.packageName}.fileprovider"
        return FileProvider.getUriForFile(context, authority, file)
    }

    fun createShareIntent(file: File, displayName: String): Intent {
        val exported = exportTempPdf(file, displayName)
        val uri = contentUriFor(exported)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, displayName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun saveToSafUri(sourceFile: File, targetUri: Uri): Boolean {
        return runCatching {
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            } != null
        }.getOrDefault(false)
    }

    fun resolveDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
    }
}
