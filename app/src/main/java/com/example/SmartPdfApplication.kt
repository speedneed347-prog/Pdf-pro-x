package com.example

import android.app.Application
import com.example.worker.BatchPdfWorker
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SmartPdfApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        BatchPdfWorker.ensureChannel(applicationContext)
        container = AppContainer(applicationContext)
        appScope.launch {
            container.tempFileCleaner.cleanStaleTempFiles()
        }
    }
}
