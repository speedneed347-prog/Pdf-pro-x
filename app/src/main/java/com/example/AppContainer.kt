package com.example

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.DocumentRepository
import com.example.domain.pdf.ImageToPdfConverter
import com.example.domain.pdf.OcrEngine
import com.example.domain.pdf.PdfAnalyzer
import com.example.domain.pdf.PdfCompressor
import com.example.domain.pdf.PdfToolsService
import com.example.util.TempFileCleaner
import com.example.worker.BatchWorkScheduler

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: AppDatabase = AppDatabase.getInstance(appContext)
    val tempFileCleaner: TempFileCleaner = TempFileCleaner(appContext)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(appContext)

    val pdfAnalyzer: PdfAnalyzer = PdfAnalyzer()
    val pdfToolsService: PdfToolsService = PdfToolsService()
    val pdfCompressor: PdfCompressor = PdfCompressor(pdfAnalyzer, tempFileCleaner)
    val imageToPdfConverter: ImageToPdfConverter = ImageToPdfConverter(appContext)
    val ocrEngine: OcrEngine = OcrEngine(pdfToolsService)

    val documentRepository: DocumentRepository = DocumentRepository(
        context = appContext,
        documentDao = database.documentDao(),
        analyzer = pdfAnalyzer,
        toolsService = pdfToolsService,
        tempCleaner = tempFileCleaner
    )

    val batchWorkScheduler: BatchWorkScheduler = BatchWorkScheduler(
        context = appContext,
        batchJobDao = database.batchJobDao()
    )
}
