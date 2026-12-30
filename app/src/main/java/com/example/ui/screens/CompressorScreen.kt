package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DocumentEntity
import com.example.domain.model.ColorMode
import com.example.domain.model.CompressionOutcome
import com.example.domain.model.CompressionPreset
import com.example.domain.model.PdfContentType
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SplitComparisonSlider
import com.example.ui.theme.SmartPdfTheme
import com.example.ui.viewmodel.CompressorUiState
import com.example.util.FormatUtils

private val TARGET_PRESETS_KB = listOf(50, 100, 200, 300, 500, 1024, 2048)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressorScreen(
    state: CompressorUiState,
    onBack: () -> Unit,
    onPickPdfUri: (android.net.Uri) -> Unit,
    onSelectPreset: (CompressionPreset) -> Unit,
    onSelectTargetKb: (Int?) -> Unit,
    onCustomTargetKb: (String) -> Unit,
    onDpiChange: (Int) -> Unit,
    onQualityChange: (Int) -> Unit,
    onColorModeChange: (ColorMode) -> Unit,
    onStripMetadataChange: (Boolean) -> Unit,
    onOptimizeStreamsChange: (Boolean) -> Unit,
    onStartCompression: () -> Unit,
    onShareDoc: (DocumentEntity) -> Unit,
    onSaveDocToDevice: (DocumentEntity) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var advancedExpanded by remember { mutableStateOf(false) }

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let(onPickPdfUri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.compress_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("compressor_back_btn")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(
                        onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.testTag("compressor_pick_pdf_btn")
                    ) {
                        Icon(Icons.Outlined.FolderOpen, stringResource(R.string.action_open_pdf))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (state.sourceDoc == null) {
                    Spacer(modifier = Modifier.height(24.dp))
                    EmptyStatePanel(
                        icon = Icons.Outlined.Compress,
                        title = stringResource(R.string.compress_pick_prompt),
                        subtitle = stringResource(R.string.compress_pick_subtitle),
                        actionLabel = stringResource(R.string.action_open_pdf),
                        onAction = { openPdfLauncher.launch(arrayOf("application/pdf")) }
                    )
                    return@Column
                }

                // Selected document & pre-compression analysis summary
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.sourceDoc.displayName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${FormatUtils.formatBytes(state.sourceDoc.sizeBytes)} · ${state.sourceDoc.pageCount} pages",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (state.isAnalyzing) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.compress_analyzing),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        state.analysis?.let { analysis ->
                            Spacer(modifier = Modifier.height(10.dp))
                            val typeLabel = when (analysis.contentType) {
                                PdfContentType.TEXT_AND_VECTOR -> "Text & Vector PDF"
                                PdfContentType.SCANNED_IMAGE -> "Scanned Image PDF"
                                PdfContentType.MIXED -> "Mixed Text & Images"
                                PdfContentType.EMPTY -> "Encrypted / Empty"
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AnalysisChip(typeLabel)
                                AnalysisChip("${analysis.imageCount} images")
                                AnalysisChip("${analysis.fontCount} fonts")
                                if (analysis.hasSearchableText) {
                                    AnalysisChip(stringResource(R.string.compress_text_preserved))
                                }
                            }
                        }
                    }
                }

                // Error banner
                state.error?.let { err ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.WarningAmber, null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                // Real Interactive Before/After Split Comparison Slider
                state.beforePreview?.let { beforeBmp ->
                    SplitComparisonSlider(
                        originalBitmap = beforeBmp,
                        compressedBitmap = state.afterPreview,
                        originalLabel = "${stringResource(R.string.compress_original)} · ${FormatUtils.formatBytes(state.sourceDoc.sizeBytes)}",
                        compressedLabel = state.result?.let {
                            "${stringResource(R.string.compress_compressed)} · ${FormatUtils.formatBytes(it.compressedSizeBytes)}"
                        } ?: stringResource(R.string.compress_compressed),
                        hintText = stringResource(R.string.compress_drag_hint)
                    )
                }

                // Honest Compression Result Status Banner
                state.result?.let { res ->
                    val (bg, fg, icon) = when (res.outcome) {
                        CompressionOutcome.TARGET_ACHIEVED,
                        CompressionOutcome.ALREADY_SMALLER_THAN_TARGET,
                        CompressionOutcome.COMPLETED -> Triple(
                            SmartPdfTheme.semanticColors.successContainer,
                            SmartPdfTheme.semanticColors.onSuccessContainer,
                            Icons.Outlined.CheckCircle
                        )
                        CompressionOutcome.MINIMUM_READABLE_REACHED -> Triple(
                            SmartPdfTheme.semanticColors.warningContainer,
                            SmartPdfTheme.semanticColors.onWarningContainer,
                            Icons.Outlined.WarningAmber
                        )
                        CompressionOutcome.NO_GAIN -> Triple(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.onSurface,
                            Icons.Outlined.Info
                        )
                    }
                    Surface(
                        color = bg,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compression_result_banner")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = res.explanation,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = fg
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Passes: ${res.passesExecuted} · Final: ${res.finalDpi} DPI, Q${res.finalJpegQuality}" +
                                    if (res.deduplicatedImages > 0) " · ${res.deduplicatedImages} duplicate images merged" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = fg.copy(alpha = 0.85f)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.compress_original_kept),
                                style = MaterialTheme.typography.labelSmall,
                                color = fg.copy(alpha = 0.78f)
                            )

                            state.savedOutputDoc?.let { outDoc ->
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { onShareDoc(outDoc) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("compressor_share_btn")
                                    ) {
                                        Icon(Icons.Outlined.Share, null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_share))
                                    }
                                    OutlinedButton(
                                        onClick = { onSaveDocToDevice(outDoc) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("compressor_save_btn")
                                    ) {
                                        Icon(Icons.Outlined.SaveAlt, null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_save_as))
                                    }
                                }
                            }
                        }
                    }
                }

                // Segmented Preset Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.compress_preset),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val presets = listOf(
                        CompressionPreset.EXTREME to stringResource(R.string.preset_extreme),
                        CompressionPreset.HIGH to stringResource(R.string.preset_high),
                        CompressionPreset.BALANCED to stringResource(R.string.preset_balanced),
                        CompressionPreset.QUALITY to stringResource(R.string.preset_quality)
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        presets.forEachIndexed { index, (preset, label) ->
                            SegmentedButton(
                                selected = state.config.preset == preset,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectPreset(preset)
                                },
                                shape = SegmentedButtonDefaults.itemShape(index, presets.size)
                            ) {
                                Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                // Target Size Chips
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.compress_target_size),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.config.targetSizeBytes != null) {
                            Text(
                                text = FormatUtils.formatBytes(state.config.targetSizeBytes),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = state.config.targetSizeBytes == null,
                            onClick = { onSelectTargetKb(null) },
                            label = { Text("Auto") }
                        )
                        TARGET_PRESETS_KB.forEach { kb ->
                            val label = if (kb >= 1024) "${kb / 1024} MB" else "$kb KB"
                            val isSelected = state.config.targetSizeBytes == kb * 1024L
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectTargetKb(kb)
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = state.targetKbText,
                        onValueChange = onCustomTargetKb,
                        label = { Text(stringResource(R.string.compress_custom_kb)) },
                        suffix = { Text("KB") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compressor_custom_kb_input")
                    )
                }

                // Expandable Advanced Controls Accordion
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { advancedExpanded = !advancedExpanded }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.compress_advanced),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Icon(
                                if (advancedExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null
                            )
                        }
                        AnimatedVisibility(visible = advancedExpanded) {
                            Column(
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(stringResource(R.string.compress_dpi), style = MaterialTheme.typography.bodyMedium)
                                        Text("${state.config.maxDpi} DPI", style = MaterialTheme.typography.labelLarge)
                                    }
                                    Slider(
                                        value = state.config.maxDpi.toFloat(),
                                        onValueChange = { onDpiChange(it.toInt()) },
                                        valueRange = 50f..300f
                                    )
                                }
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(stringResource(R.string.compress_quality), style = MaterialTheme.typography.bodyMedium)
                                        Text("${state.config.jpegQuality}%", style = MaterialTheme.typography.labelLarge)
                                    }
                                    Slider(
                                        value = state.config.jpegQuality.toFloat(),
                                        onValueChange = { onQualityChange(it.toInt()) },
                                        valueRange = 20f..95f
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(stringResource(R.string.compress_color_mode), style = MaterialTheme.typography.bodyMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = state.config.colorMode == ColorMode.COLOR,
                                            onClick = { onColorModeChange(ColorMode.COLOR) },
                                            label = { Text(stringResource(R.string.color_color)) }
                                        )
                                        FilterChip(
                                            selected = state.config.colorMode == ColorMode.GRAYSCALE,
                                            onClick = { onColorModeChange(ColorMode.GRAYSCALE) },
                                            label = { Text(stringResource(R.string.color_grayscale)) }
                                        )
                                        FilterChip(
                                            selected = state.config.colorMode == ColorMode.BLACK_AND_WHITE,
                                            onClick = { onColorModeChange(ColorMode.BLACK_AND_WHITE) },
                                            label = { Text(stringResource(R.string.color_bw)) }
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(stringResource(R.string.compress_strip_metadata), style = MaterialTheme.typography.bodyMedium)
                                    Switch(checked = state.config.stripMetadata, onCheckedChange = onStripMetadataChange)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(stringResource(R.string.compress_optimize_fonts), style = MaterialTheme.typography.bodyMedium)
                                    Switch(checked = state.config.optimizeStreams, onCheckedChange = onOptimizeStreamsChange)
                                }
                            }
                        }
                    }
                }

                // Primary Compress Button
                Button(
                    onClick = onStartCompression,
                    enabled = !state.isCompressing && !state.isAnalyzing && state.analysis?.isEncrypted != true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("compressor_start_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (state.isCompressing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(state.progressLabel.ifBlank { "Compressing…" })
                    } else {
                        Icon(Icons.Outlined.Compress, null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.compress_start))
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun AnalysisChip(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
