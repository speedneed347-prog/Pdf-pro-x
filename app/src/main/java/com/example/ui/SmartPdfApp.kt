package com.example.ui

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppContainer
import com.example.R
import com.example.data.local.DocumentEntity
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.RenameDocumentDialog
import com.example.ui.navigation.PdfToolType
import com.example.ui.navigation.Routes
import com.example.ui.screens.CompressorScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageToPdfScreen
import com.example.ui.screens.PdfToolDetailScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StorageAnalyzerScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.UploadAssistantScreen
import com.example.ui.viewmodel.CompressorViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.ScannerViewModel
import com.example.ui.viewmodel.ToolsViewModel
import com.example.util.FormatUtils
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartPdfApp(
    container: AppContainer,
    mainViewModel: MainViewModel,
    onReturnPickerResult: (android.net.Uri) -> Unit,
    onFinishPicker: () -> Unit
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()

    val compressorVm: CompressorViewModel = viewModel(factory = CompressorViewModel.Factory(container))
    val scannerVm: ScannerViewModel = viewModel(factory = ScannerViewModel.Factory(container))
    val toolsVm: ToolsViewModel = viewModel(factory = ToolsViewModel.Factory(container))

    val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()
    val allDocs by mainViewModel.allDocuments.collectAsStateWithLifecycle()
    val filteredDocs by mainViewModel.filteredDocuments.collectAsStateWithLifecycle()
    val filesState by mainViewModel.filesState.collectAsStateWithLifecycle()
    val batchJobs by mainViewModel.allBatchJobs.collectAsStateWithLifecycle()
    val activeBatchJobs by mainViewModel.activeBatchJobs.collectAsStateWithLifecycle()
    val storageStats by mainViewModel.storageStats.collectAsStateWithLifecycle()
    val pendingIntent by mainViewModel.pendingIntent.collectAsStateWithLifecycle()
    val toastMessage by mainViewModel.toastMessage.collectAsStateWithLifecycle()

    val compressorState by compressorVm.state.collectAsStateWithLifecycle()
    val scannerState by scannerVm.state.collectAsStateWithLifecycle()
    val toolsState by toolsVm.state.collectAsStateWithLifecycle()

    var docToRename by remember { mutableStateOf<DocumentEntity?>(null) }
    var docToDelete by remember { mutableStateOf<DocumentEntity?>(null) }
    var docToExport by remember { mutableStateOf<DocumentEntity?>(null) }
    var pickerModeActive by remember { mutableStateOf(false) }
    var sharedImages by remember { mutableStateOf<List<android.net.Uri>>(emptyList()) }

    val importPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { mainViewModel.importPdf(it) }
    }

    val saveToDeviceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { targetUri ->
        val doc = docToExport
        if (targetUri != null && doc != null) {
            val ok = container.documentRepository.saveToSafUri(File(doc.filePath), targetUri)
            docToExport = null
            uiScope.launch {
                snackbarHostState.showSnackbar(
                    if (ok) "Saved ${doc.displayName} to device."
                    else "Could not save file."
                )
            }
        }
    }

    fun shareDocument(doc: DocumentEntity) {
        runCatching {
            val shareIntent = container.documentRepository.createShareIntent(File(doc.filePath), doc.displayName)
            context.startActivity(Intent.createChooser(shareIntent, doc.displayName))
        }
    }

    // Route incoming Sharesheet / VIEW / GET_CONTENT intents cleanly
    LaunchedEffect(pendingIntent) {
        val payload = pendingIntent ?: return@LaunchedEffect
        pickerModeActive = payload.isPickerMode
        when {
            payload.pdfUri != null && payload.isPickerMode -> {
                compressorVm.importAndLoadUri(payload.pdfUri)
                navController.navigate(Routes.UPLOAD_ASSISTANT)
            }
            payload.pdfUri != null -> {
                compressorVm.importAndLoadUri(payload.pdfUri)
                navController.navigate(Routes.COMPRESS)
            }
            payload.imageUris.isNotEmpty() -> {
                sharedImages = payload.imageUris
                navController.navigate(Routes.IMAGE_TO_PDF)
            }
            payload.isPickerMode -> {
                navController.navigate(Routes.UPLOAD_ASSISTANT)
            }
        }
        mainViewModel.consumePendingIntent()
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        mainViewModel.consumeToast()
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Routes.HOME
    val topLevelRoutes = remember { setOf(Routes.HOME, Routes.FILES, Routes.TOOLS) }
    val showChrome = currentRoute in topLevelRoutes

    val navItems = listOf(
        Triple(Routes.HOME, stringResource(R.string.nav_home), Icons.Filled.Home to Icons.Outlined.Home),
        Triple(Routes.FILES, stringResource(R.string.nav_files), Icons.Filled.Folder to Icons.Outlined.Folder),
        Triple(Routes.TOOLS, stringResource(R.string.nav_tools), Icons.Filled.Build to Icons.Outlined.Build)
    )

    docToRename?.let { doc ->
        RenameDocumentDialog(
            initialName = doc.displayName,
            onDismiss = { docToRename = null },
            onConfirm = { newName ->
                mainViewModel.renameDocument(doc, newName)
                docToRename = null
            }
        )
    }

    docToDelete?.let { doc ->
        DeleteConfirmDialog(
            title = stringResource(R.string.action_delete),
            message = "Delete ${doc.displayName} permanently from your library?",
            onDismiss = { docToDelete = null },
            onConfirm = {
                mainViewModel.deleteDocument(doc)
                docToDelete = null
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (showChrome && useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Spacer(Modifier.weight(1f))
                    navItems.forEach { (route, label, icons) ->
                        val selected = currentRoute == route
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                if (currentRoute != route) {
                                    navController.navigate(route) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(if (selected) icons.first else icons.second, label) },
                            label = { Text(label) }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    if (showChrome) {
                        TopAppBar(
                            title = {
                                Text(
                                    text = when (currentRoute) {
                                        Routes.FILES -> stringResource(R.string.files_title)
                                        Routes.TOOLS -> stringResource(R.string.tools_title)
                                        else -> stringResource(R.string.app_name)
                                    },
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                            },
                            actions = {
                                if (currentRoute != Routes.FILES) {
                                    IconButton(
                                        onClick = {
                                            navController.navigate(Routes.FILES) {
                                                popUpTo(Routes.HOME) { saveState = true }
                                                launchSingleTop = true
                                            }
                                        },
                                        modifier = Modifier.testTag("top_search_btn")
                                    ) {
                                        Icon(Icons.Outlined.Search, stringResource(R.string.action_search))
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        mainViewModel.refreshStorageStats()
                                        navController.navigate(Routes.STORAGE_ANALYZER)
                                    },
                                    modifier = Modifier.testTag("top_storage_btn")
                                ) {
                                    Icon(Icons.Outlined.Storage, stringResource(R.string.action_storage))
                                }
                                IconButton(
                                    onClick = { navController.navigate(Routes.SETTINGS) },
                                    modifier = Modifier.testTag("top_settings_btn")
                                ) {
                                    Icon(Icons.Outlined.Settings, stringResource(R.string.action_settings))
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    }
                },
                bottomBar = {
                    if (showChrome && !useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            tonalElevation = 2.dp
                        ) {
                            navItems.forEach { (route, label, icons) ->
                                val selected = currentRoute == route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        if (currentRoute != route) {
                                            navController.navigate(route) {
                                                popUpTo(Routes.HOME) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    },
                                    icon = { Icon(if (selected) icons.first else icons.second, label) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("nav_tab_$route")
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (currentRoute == Routes.HOME) {
                        ExtendedFloatingActionButton(
                            onClick = { navController.navigate(Routes.SCANNER) },
                            icon = { Icon(Icons.Outlined.DocumentScanner, null) },
                            text = { Text(stringResource(R.string.action_scan)) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("home_scan_fab")
                        )
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.HOME
                    ) {
                        composable(Routes.HOME) {
                            HomeScreen(
                                recentDocuments = allDocs,
                                activeBatchJobs = activeBatchJobs,
                                storageStats = storageStats,
                                onScanClick = { navController.navigate(Routes.SCANNER) },
                                onCompressClick = { navController.navigate(Routes.COMPRESS) },
                                onImageToPdfClick = {
                                    sharedImages = emptyList()
                                    toolsVm.clearFeedback()
                                    navController.navigate(Routes.IMAGE_TO_PDF)
                                },
                                onUploadAssistantClick = {
                                    pickerModeActive = false
                                    navController.navigate(Routes.UPLOAD_ASSISTANT)
                                },
                                onViewAllFiles = {
                                    navController.navigate(Routes.FILES) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                    }
                                },
                                onStorageClick = {
                                    mainViewModel.refreshStorageStats()
                                    navController.navigate(Routes.STORAGE_ANALYZER)
                                },
                                onImportPdfClick = { importPdfLauncher.launch(arrayOf("application/pdf")) },
                                onDocumentClick = { doc ->
                                    compressorVm.loadDocument(doc)
                                    navController.navigate(Routes.COMPRESS)
                                },
                                onDocumentCompress = { doc ->
                                    compressorVm.loadDocument(doc)
                                    navController.navigate(Routes.COMPRESS)
                                },
                                onDocumentShare = ::shareDocument,
                                onDocumentToggleFavorite = mainViewModel::toggleFavorite,
                                onDocumentRename = { docToRename = it },
                                onDocumentDelete = { docToDelete = it },
                                onPauseJob = mainViewModel::pauseJob,
                                onResumeJob = mainViewModel::resumeJob,
                                onCancelJob = mainViewModel::cancelJob,
                                onRetryJob = mainViewModel::retryJob
                            )
                        }

                        composable(Routes.FILES) {
                            FilesScreen(
                                documents = filteredDocs,
                                batchJobs = batchJobs,
                                state = filesState,
                                onQueryChange = mainViewModel::updateSearchQuery,
                                onFilterChange = mainViewModel::setFileFilter,
                                onSortChange = mainViewModel::setFileSort,
                                onImportPdfClick = { importPdfLauncher.launch(arrayOf("application/pdf")) },
                                onDocumentClick = { doc ->
                                    compressorVm.loadDocument(doc)
                                    navController.navigate(Routes.COMPRESS)
                                },
                                onToggleSelect = mainViewModel::toggleSelection,
                                onClearSelection = mainViewModel::clearSelection,
                                onBatchCompress = { mainViewModel.enqueueBatchCompress() },
                                onBatchMerge = { mainViewModel.enqueueBatchMerge() },
                                onBatchDelete = mainViewModel::deleteSelectedDocuments,
                                onDocumentCompress = { doc ->
                                    compressorVm.loadDocument(doc)
                                    navController.navigate(Routes.COMPRESS)
                                },
                                onDocumentShare = ::shareDocument,
                                onDocumentToggleFavorite = mainViewModel::toggleFavorite,
                                onDocumentRename = { docToRename = it },
                                onDocumentDelete = { docToDelete = it },
                                onPauseJob = mainViewModel::pauseJob,
                                onResumeJob = mainViewModel::resumeJob,
                                onCancelJob = mainViewModel::cancelJob,
                                onRetryJob = mainViewModel::retryJob,
                                onClearFinishedJobs = mainViewModel::clearFinishedJobs
                            )
                        }

                        composable(Routes.TOOLS) {
                            ToolsScreen(
                                onOpenScanner = { navController.navigate(Routes.SCANNER) },
                                onOpenCompressor = { navController.navigate(Routes.COMPRESS) },
                                onOpenUploadAssistant = {
                                    pickerModeActive = false
                                    navController.navigate(Routes.UPLOAD_ASSISTANT)
                                },
                                onOpenImageToPdf = {
                                    sharedImages = emptyList()
                                    toolsVm.clearFeedback()
                                    navController.navigate(Routes.IMAGE_TO_PDF)
                                },
                                onOpenTool = { type ->
                                    toolsVm.clearFeedback()
                                    navController.navigate(Routes.pdfToolRoute(type.name))
                                }
                            )
                        }

                        composable(Routes.COMPRESS) {
                            CompressorScreen(
                                state = compressorState,
                                onBack = { navController.popBackStack() },
                                onPickPdfUri = compressorVm::importAndLoadUri,
                                onSelectPreset = compressorVm::selectPreset,
                                onSelectTargetKb = compressorVm::selectTargetKb,
                                onCustomTargetKb = compressorVm::updateCustomTargetKb,
                                onDpiChange = compressorVm::updateDpi,
                                onQualityChange = compressorVm::updateJpegQuality,
                                onColorModeChange = compressorVm::updateColorMode,
                                onStripMetadataChange = compressorVm::updateStripMetadata,
                                onOptimizeStreamsChange = compressorVm::updateOptimizeStreams,
                                onStartCompression = { compressorVm.runCompression() },
                                onShareDoc = ::shareDocument,
                                onSaveDocToDevice = { doc ->
                                    docToExport = doc
                                    saveToDeviceLauncher.launch(doc.displayName)
                                }
                            )
                        }

                        composable(
                            route = Routes.COMPRESS_WITH_DOC,
                            arguments = listOf(navArgument("docId") { type = NavType.LongType })
                        ) { entry ->
                            val docId = entry.arguments?.getLong("docId") ?: 0L
                            LaunchedEffect(docId) { compressorVm.loadDocumentById(docId) }
                            CompressorScreen(
                                state = compressorState,
                                onBack = { navController.popBackStack() },
                                onPickPdfUri = compressorVm::importAndLoadUri,
                                onSelectPreset = compressorVm::selectPreset,
                                onSelectTargetKb = compressorVm::selectTargetKb,
                                onCustomTargetKb = compressorVm::updateCustomTargetKb,
                                onDpiChange = compressorVm::updateDpi,
                                onQualityChange = compressorVm::updateJpegQuality,
                                onColorModeChange = compressorVm::updateColorMode,
                                onStripMetadataChange = compressorVm::updateStripMetadata,
                                onOptimizeStreamsChange = compressorVm::updateOptimizeStreams,
                                onStartCompression = { compressorVm.runCompression() },
                                onShareDoc = ::shareDocument,
                                onSaveDocToDevice = { doc ->
                                    docToExport = doc
                                    saveToDeviceLauncher.launch(doc.displayName)
                                }
                            )
                        }

                        composable(Routes.SCANNER) {
                            ScannerScreen(
                                state = scannerState,
                                onBack = { navController.popBackStack() },
                                onToggleTorch = scannerVm::toggleTorch,
                                onToggleAutoCapture = scannerVm::toggleAutoCapture,
                                onCapturedFile = scannerVm::addCapturedFile,
                                onAddGalleryUris = scannerVm::addGalleryUris,
                                onEnterReview = scannerVm::enterReviewMode,
                                onReturnToCamera = scannerVm::returnToCamera,
                                onSelectPage = scannerVm::selectPage,
                                onApplyFilter = scannerVm::applyFilterToActive,
                                onRotatePage = scannerVm::rotateActivePage,
                                onApplyQuad = scannerVm::updateQuadForActive,
                                onMovePage = scannerVm::movePage,
                                onDeletePage = scannerVm::deleteActivePage,
                                onSavePdf = scannerVm::saveScanAsPdf,
                                onImportScannedPdfUri = scannerVm::importScannedPdfUri,
                                onSavedComplete = { saved ->
                                    compressorVm.loadDocument(saved)
                                    navController.navigate(Routes.COMPRESS) {
                                        popUpTo(Routes.SCANNER) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(Routes.UPLOAD_ASSISTANT) {
                            UploadAssistantScreen(
                                state = compressorState,
                                isPickerMode = pickerModeActive,
                                onBack = {
                                    if (pickerModeActive) onFinishPicker()
                                    else navController.popBackStack()
                                },
                                onPickPdfUri = compressorVm::importAndLoadUri,
                                onTargetKbSelected = { kb -> compressorVm.selectTargetKb(kb) },
                                onOneTapCompress = { compressorVm.runCompression() },
                                onReturnToPicker = { outDoc ->
                                    val exported = container.documentRepository.exportTempPdf(File(outDoc.filePath), outDoc.displayName)
                                    val uri = container.documentRepository.contentUriFor(exported)
                                    onReturnPickerResult(uri)
                                },
                                onShareDoc = ::shareDocument
                            )
                        }

                        composable(Routes.IMAGE_TO_PDF) {
                            ImageToPdfScreen(
                                initialUris = sharedImages,
                                state = toolsState,
                                onBack = { navController.popBackStack() },
                                onConvert = toolsVm::convertImagesToPdf,
                                onShareDoc = ::shareDocument
                            )
                        }

                        composable(
                            route = Routes.PDF_TOOL,
                            arguments = listOf(navArgument("toolType") { type = NavType.StringType })
                        ) { entry ->
                            val rawType = entry.arguments?.getString("toolType").orEmpty()
                            val toolType = runCatching { PdfToolType.valueOf(rawType) }
                                .getOrDefault(PdfToolType.MERGE)
                            PdfToolDetailScreen(
                                toolType = toolType,
                                documents = allDocs,
                                state = toolsState,
                                onBack = { navController.popBackStack() },
                                onImportPdfClick = { importPdfLauncher.launch(arrayOf("application/pdf")) },
                                onMerge = toolsVm::mergeDocuments,
                                onSplit = toolsVm::splitDocument,
                                onRotate = toolsVm::rotateDocument,
                                onReorder = toolsVm::reorderDocument,
                                onPdfToImages = toolsVm::convertPdfToImages,
                                onProtect = toolsVm::protectDocument,
                                onUnlock = toolsVm::unlockDocument,
                                onAnalyze = toolsVm::analyzeDocument,
                                onSaveMetadata = toolsVm::saveMetadata,
                                onExtractText = toolsVm::extractTextOrOcr,
                                onShareDoc = ::shareDocument
                            )
                        }

                        composable(Routes.STORAGE_ANALYZER) {
                            StorageAnalyzerScreen(
                                stats = storageStats,
                                onBack = { navController.popBackStack() },
                                onCleanTemp = {
                                    mainViewModel.cleanTempFiles { freed ->
                                        uiScope.launch {
                                            snackbarHostState.showSnackbar(
                                                "Cleared ${FormatUtils.formatBytes(freed)} of temporary files."
                                            )
                                        }
                                    }
                                }
                            )
                        }

                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                preferences = preferences,
                                onBack = { navController.popBackStack() },
                                onThemeChange = mainViewModel::setThemeMode,
                                onLanguageChange = mainViewModel::setLanguage,
                                onCleanTemp = {
                                    mainViewModel.cleanTempFiles { freed ->
                                        uiScope.launch {
                                            snackbarHostState.showSnackbar(
                                                "Cleared ${FormatUtils.formatBytes(freed)} of temporary files."
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
