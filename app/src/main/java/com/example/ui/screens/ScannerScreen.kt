package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.rememberAsyncImagePainter
import com.example.R
import com.example.data.local.DocumentEntity
import com.example.domain.model.NormalizedCorner
import com.example.domain.model.ScanFilter
import com.example.domain.model.ScanQuad
import com.example.domain.scanner.DocumentImageProcessor
import com.example.ui.components.EmptyStatePanel
import com.example.ui.viewmodel.ScannerUiState
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File
import java.util.concurrent.Executors

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun ScannerScreen(
    state: ScannerUiState,
    onBack: () -> Unit,
    onToggleTorch: () -> Unit,
    onToggleAutoCapture: () -> Unit,
    onCapturedFile: (File, ScanQuad) -> Unit,
    onAddGalleryUris: (List<Uri>) -> Unit,
    onEnterReview: () -> Unit,
    onReturnToCamera: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onApplyFilter: (ScanFilter) -> Unit,
    onRotatePage: () -> Unit,
    onApplyQuad: (ScanQuad) -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onDeletePage: () -> Unit,
    onSavePdf: (String, (DocumentEntity) -> Unit) -> Unit,
    onImportScannedPdfUri: (Uri, (DocumentEntity) -> Unit) -> Unit,
    onSavedComplete: (DocumentEntity) -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var useCameraXFallback by remember { mutableStateOf(false) }
    var gmsLaunchAttempted by remember { mutableStateOf(false) }
    var gmsError by remember { mutableStateOf<String?>(null) }

    val gmsScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val pdfUri = scanResult?.pdf?.uri
            val pageUris = scanResult?.pages?.map { it.imageUri }.orEmpty()
            when {
                pdfUri != null -> onImportScannedPdfUri(pdfUri, onSavedComplete)
                pageUris.isNotEmpty() -> {
                    useCameraXFallback = true
                    onAddGalleryUris(pageUris)
                }
                else -> onBack()
            }
        } else if (result.resultCode == Activity.RESULT_CANCELED) {
            onBack()
        } else {
            gmsError = "Unable to complete document scan."
        }
    }

    fun launchGoogleDocumentScanner() {
        val hostActivity = activity
        if (hostActivity == null) {
            useCameraXFallback = true
            return
        }
        gmsError = null
        val options = GmsDocumentScannerOptions.Builder()
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .setResultFormats(
                GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
                GmsDocumentScannerOptions.RESULT_FORMAT_PDF
            )
            .setGalleryImportAllowed(true)
            .setPageLimit(50)
            .build()

        GmsDocumentScanning.getClient(options)
            .getStartScanIntent(hostActivity)
            .addOnSuccessListener { intentSender ->
                runCatching {
                    val req = IntentSenderRequest.Builder(intentSender).build()
                    gmsScannerLauncher.launch(req)
                }.onFailure { err ->
                    gmsError = err.localizedMessage ?: "Failed to open scanner."
                }
            }
            .addOnFailureListener { err ->
                gmsError = err.localizedMessage ?: "Smart auto-edge scanner is unavailable on this device."
            }
    }

    LaunchedEffect(Unit) {
        if (!useCameraXFallback && !gmsLaunchAttempted && !state.isReviewMode) {
            gmsLaunchAttempted = true
            launchGoogleDocumentScanner()
        }
    }

    if (!useCameraXFallback && !state.isReviewMode) {
        Scaffold(
            topBar = {
                @OptIn(ExperimentalMaterial3Api::class)
                TopAppBar(
                    title = { Text(stringResource(R.string.scanner_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (state.isSaving) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.scanner_save_pdf),
                        style = MaterialTheme.typography.titleSmall
                    )
                } else if (gmsError != null || state.error != null) {
                    EmptyStatePanel(
                        icon = Icons.Outlined.DocumentScanner,
                        title = stringResource(R.string.scanner_google_unavailable),
                        subtitle = gmsError ?: state.error.orEmpty()
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { useCameraXFallback = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scanner_use_camerax_btn")
                    ) {
                        Icon(Icons.Outlined.CameraAlt, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.scanner_use_camerax))
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { launchGoogleDocumentScanner() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scanner_retry_smart_btn")
                    ) {
                        Text(stringResource(R.string.scanner_retry_smart))
                    }
                } else {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.scanner_opening_google),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) onAddGalleryUris(uris)
    }

    if (state.isReviewMode && state.pages.isNotEmpty()) {
        ScanReviewContent(
            state = state,
            onBackToCamera = onReturnToCamera,
            onSelectPage = onSelectPage,
            onApplyFilter = onApplyFilter,
            onRotatePage = onRotatePage,
            onApplyQuad = onApplyQuad,
            onMovePage = onMovePage,
            onDeletePage = onDeletePage,
            onAddFromGallery = {
                galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onSavePdf = { name -> onSavePdf(name, onSavedComplete) }
        )
        return
    }

    if (!hasCameraPermission) {
        Scaffold(
            topBar = {
                @OptIn(ExperimentalMaterial3Api::class)
                TopAppBar(
                    title = { Text(stringResource(R.string.scanner_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                EmptyStatePanel(
                    icon = Icons.Outlined.CameraAlt,
                    title = stringResource(R.string.scanner_permission_title),
                    subtitle = stringResource(R.string.scanner_permission_desc)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.scanner_grant_permission))
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_import_images))
                }
            }
        }
        return
    }

    CameraXViewfinderContent(
        state = state,
        onBack = onBack,
        onToggleTorch = onToggleTorch,
        onToggleAutoCapture = onToggleAutoCapture,
        onCapturedFile = onCapturedFile,
        onOpenGallery = {
            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onEnterReview = onEnterReview
    )
}

@Composable
private fun CameraXViewfinderContent(
    state: ScannerUiState,
    onBack: () -> Unit,
    onToggleTorch: () -> Unit,
    onToggleAutoCapture: () -> Unit,
    onCapturedFile: (File, ScanQuad) -> Unit,
    onOpenGallery: () -> Unit,
    onEnterReview: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current

    var detectedQuad by remember { mutableStateOf(ScanQuad()) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    LaunchedEffect(state.torchEnabled, camera) {
        camera?.cameraControl?.enableTorch(state.torchEnabled)
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    runCatching {
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .build()
                        imageCapture = capture

                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        var lastAnalyzedMs = 0L
                        analysis.setAnalyzer(analysisExecutor) { proxy ->
                            val now = System.currentTimeMillis()
                            if (now - lastAnalyzedMs > 320L) {
                                lastAnalyzedMs = now
                                runCatching {
                                    val bmp = proxy.toBitmap()
                                    val quad = DocumentImageProcessor.detectDocumentQuad(bmp)
                                    bmp.recycle()
                                    detectedQuad = quad
                                }
                            }
                            proxy.close()
                        }

                        cameraProvider.unbindAll()
                        camera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            capture,
                            analysis
                        )
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            }
        )

        // Google Files-style soft translucent blue-to-mint edge detection polygon
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val q = detectedQuad
            val p1 = Offset(q.topLeft.x * w, q.topLeft.y * h)
            val p2 = Offset(q.topRight.x * w, q.topRight.y * h)
            val p3 = Offset(q.bottomRight.x * w, q.bottomRight.y * h)
            val p4 = Offset(q.bottomLeft.x * w, q.bottomLeft.y * h)

            val path = Path().apply {
                moveTo(p1.x, p1.y)
                lineTo(p2.x, p2.y)
                lineTo(p3.x, p3.y)
                lineTo(p4.x, p4.y)
                close()
            }
            val borderBrush = Brush.linearGradient(
                colors = listOf(Color(0xFF6BA6FF), Color(0xFF4285F4), Color(0xFF5CE1A6)),
                start = p1,
                end = p3
            )
            drawPath(path, Color(0x364285F4))
            drawPath(
                path = path,
                brush = borderBrush,
                style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Top controls bar (X close button on left, flash & auto toggle on right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
            ) {
                Icon(Icons.Outlined.Close, stringResource(R.string.action_close), tint = Color.White)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = if (state.autoCaptureEnabled) Color(0xFF1A73E8) else Color.Black.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onToggleAutoCapture)
                ) {
                    Text(
                        text = stringResource(R.string.scanner_auto_capture),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                IconButton(
                    onClick = onToggleTorch,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape)
                ) {
                    Icon(
                        if (state.torchEnabled) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                        contentDescription = "Torch",
                        tint = Color.White
                    )
                }
            }
        }

        // Floating "Scanning..." status pill above shutter bar (matches Google Files)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = Color(0xCC1E1E1E),
                shape = RoundedCornerShape(50),
                modifier = Modifier.padding(bottom = 18.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.scanner_scanning_hint),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            // Bottom dark shutter bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .navigationBarsPadding()
                    .padding(horizontal = 28.dp, vertical = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenGallery,
                    modifier = Modifier
                        .size(54.dp)
                        .background(Color(0xFF004A77), CircleShape)
                        .testTag("scanner_gallery_btn")
                ) {
                    Icon(
                        Icons.Outlined.PhotoLibrary,
                        stringResource(R.string.action_import_images),
                        tint = Color(0xFFC2E7FF)
                    )
                }

                // Double-ring white shutter button
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .border(2.5.dp, Color.White, CircleShape)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable {
                            val cap = imageCapture ?: return@clickable
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val rawFile = File(context.cacheDir, "scans/cap_${System.currentTimeMillis()}.jpg")
                            rawFile.parentFile?.mkdirs()
                            val outputOptions = ImageCapture.OutputFileOptions.Builder(rawFile).build()
                            val snapQuad = detectedQuad
                            cap.takePicture(
                                outputOptions,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        onCapturedFile(rawFile, snapQuad)
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        // Handled gracefully without crashing
                                    }
                                }
                            )
                        }
                        .testTag("scanner_shutter_btn")
                )

                // Page counter / Review button
                Surface(
                    color = if (state.pages.isNotEmpty()) Color(0xFF1A73E8) else Color(0xFF222222),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .clickable(enabled = state.pages.isNotEmpty(), onClick = onEnterReview)
                        .testTag("scanner_review_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (state.pages.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${state.pages.size}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Icon(Icons.Outlined.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        } else {
                            Text(
                                text = "0",
                                color = Color.White.copy(alpha = 0.6f),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
        }

        if (state.isProcessing) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .padding(18.dp)
            ) {
                CircularProgressIndicator(color = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanReviewContent(
    state: ScannerUiState,
    onBackToCamera: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onApplyFilter: (ScanFilter) -> Unit,
    onRotatePage: () -> Unit,
    onApplyQuad: (ScanQuad) -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onDeletePage: () -> Unit,
    onAddFromGallery: () -> Unit,
    onSavePdf: (String) -> Unit
) {
    val activePage = state.pages.getOrNull(state.activePageIndex) ?: return
    var cropMode by remember { mutableStateOf(false) }
    var draftQuad by remember(activePage.id) { mutableStateOf(activePage.cropQuad) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var docName by remember { mutableStateOf("Scan_${System.currentTimeMillis() / 1000}") }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(stringResource(R.string.scanner_save_pdf)) },
            text = {
                OutlinedTextField(
                    value = docName,
                    onValueChange = { docName = it },
                    singleLine = true,
                    suffix = { Text(".pdf") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSaveDialog = false
                        onSavePdf(docName)
                    }
                ) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.scanner_review_title, state.pages.size)) },
                navigationIcon = {
                    IconButton(onClick = onBackToCamera) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(onClick = onBackToCamera) {
                        Icon(Icons.Outlined.AddAPhoto, stringResource(R.string.scanner_retake_add))
                    }
                    IconButton(onClick = onAddFromGallery) {
                        Icon(Icons.Outlined.PhotoLibrary, stringResource(R.string.action_import_images))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Main preview / interactive perspective crop canvas
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                val imgPath = if (cropMode) activePage.rawImagePath else activePage.processedImagePath
                Image(
                    painter = rememberAsyncImagePainter(File(imgPath)),
                    contentDescription = "Scanned page ${state.activePageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )

                if (cropMode) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(activePage.id) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    val nx = (change.position.x / size.width.toFloat()).coerceIn(0.02f, 0.98f)
                                    val ny = (change.position.y / size.height.toFloat()).coerceIn(0.02f, 0.98f)
                                    val corners = listOf(
                                        draftQuad.topLeft,
                                        draftQuad.topRight,
                                        draftQuad.bottomRight,
                                        draftQuad.bottomLeft
                                    )
                                    val closestIdx = corners.indices.minByOrNull { idx ->
                                        val dx = corners[idx].x - nx
                                        val dy = corners[idx].y - ny
                                        dx * dx + dy * dy
                                    } ?: 0
                                    val updated = NormalizedCorner(nx, ny)
                                    draftQuad = when (closestIdx) {
                                        0 -> draftQuad.copy(topLeft = updated)
                                        1 -> draftQuad.copy(topRight = updated)
                                        2 -> draftQuad.copy(bottomRight = updated)
                                        else -> draftQuad.copy(bottomLeft = updated)
                                    }
                                }
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        val p1 = Offset(draftQuad.topLeft.x * w, draftQuad.topLeft.y * h)
                        val p2 = Offset(draftQuad.topRight.x * w, draftQuad.topRight.y * h)
                        val p3 = Offset(draftQuad.bottomRight.x * w, draftQuad.bottomRight.y * h)
                        val p4 = Offset(draftQuad.bottomLeft.x * w, draftQuad.bottomLeft.y * h)
                        val path = Path().apply {
                            moveTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); lineTo(p4.x, p4.y); close()
                        }
                        drawPath(path, Color(0x301A73E8))
                        drawPath(path, Color(0xFF1A73E8), style = Stroke(5f))
                        listOf(p1, p2, p3, p4).forEach { c ->
                            drawCircle(Color.White, 16f, c)
                            drawCircle(Color(0xFF1A73E8), 10f, c)
                        }
                    }
                }

                if (state.isProcessing || state.isSaving) {
                    CircularProgressIndicator()
                }
            }

            if (cropMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.scanner_crop_hint),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        cropMode = false
                        onApplyQuad(draftQuad)
                    }) {
                        Text(stringResource(R.string.scanner_apply_crop))
                    }
                }
            } else {
                // Page thumbnails & quick reorder controls
                if (state.pages.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        state.pages.forEachIndexed { idx, page ->
                            val selected = idx == state.activePageIndex
                            Box(
                                modifier = Modifier
                                    .size(width = 48.dp, height = 62.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectPage(idx) }
                            ) {
                                Image(
                                    painter = rememberAsyncImagePainter(File(page.processedImagePath)),
                                    contentDescription = "Page ${idx + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                // Filter strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activePage.filter == ScanFilter.ORIGINAL,
                        onClick = { onApplyFilter(ScanFilter.ORIGINAL) },
                        label = { Text(stringResource(R.string.scanner_filter_original)) }
                    )
                    FilterChip(
                        selected = activePage.filter == ScanFilter.MAGIC_COLOR,
                        onClick = { onApplyFilter(ScanFilter.MAGIC_COLOR) },
                        label = { Text(stringResource(R.string.scanner_filter_magic)) }
                    )
                    FilterChip(
                        selected = activePage.filter == ScanFilter.GRAYSCALE,
                        onClick = { onApplyFilter(ScanFilter.GRAYSCALE) },
                        label = { Text(stringResource(R.string.scanner_filter_gray)) }
                    )
                    FilterChip(
                        selected = activePage.filter == ScanFilter.BLACK_AND_WHITE,
                        onClick = { onApplyFilter(ScanFilter.BLACK_AND_WHITE) },
                        label = { Text(stringResource(R.string.scanner_filter_bw)) }
                    )
                }

                // Page edit toolbar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { cropMode = true }) {
                        Icon(Icons.Outlined.Crop, contentDescription = "Crop")
                    }
                    IconButton(onClick = onRotatePage) {
                        Icon(Icons.AutoMirrored.Outlined.RotateRight, contentDescription = "Rotate")
                    }
                    IconButton(
                        onClick = { onMovePage(state.activePageIndex, state.activePageIndex - 1) },
                        enabled = state.activePageIndex > 0
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Move left")
                    }
                    IconButton(
                        onClick = { onMovePage(state.activePageIndex, state.activePageIndex + 1) },
                        enabled = state.activePageIndex < state.pages.lastIndex
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Move right")
                    }
                    IconButton(onClick = onDeletePage) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete page", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Button(
                onClick = { showSaveDialog = true },
                enabled = !state.isSaving && !state.isProcessing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("scanner_save_pdf_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Outlined.Check, null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.scanner_save_pdf))
            }
        }
    }
}
