package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DocumentEntity
import com.example.domain.model.CompressionOutcome
import com.example.ui.theme.SmartPdfTheme
import com.example.ui.viewmodel.CompressorUiState
import com.example.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadAssistantScreen(
    state: CompressorUiState,
    isPickerMode: Boolean,
    onBack: () -> Unit,
    onPickPdfUri: (android.net.Uri) -> Unit,
    onTargetKbSelected: (Int) -> Unit,
    onOneTapCompress: () -> Unit,
    onReturnToPicker: (DocumentEntity) -> Unit,
    onShareDoc: (DocumentEntity) -> Unit
) {
    var isMb by remember { mutableStateOf(false) }
    var rawInput by remember { mutableStateOf("200") }

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onPickPdfUri) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.upload_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                    }
                }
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isPickerMode) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.upload_picker_mode_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Compliance & privacy badge
                Surface(
                    color = SmartPdfTheme.semanticColors.successContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Outlined.Lock,
                            null,
                            tint = SmartPdfTheme.semanticColors.onSuccessContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.upload_compliance_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = SmartPdfTheme.semanticColors.onSuccessContainer
                        )
                    }
                }

                // Step 1: Selected File
                StepCard(title = stringResource(R.string.upload_step_1)) {
                    if (state.sourceDoc == null) {
                        OutlinedButton(
                            onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("upload_pick_pdf_btn")
                        ) {
                            Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_open_pdf))
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Description, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.sourceDoc.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${FormatUtils.formatBytes(state.sourceDoc.sizeBytes)} · ${state.sourceDoc.pageCount} pages",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) }) {
                                Icon(Icons.Outlined.FolderOpen, contentDescription = "Change file")
                            }
                        }
                    }
                }

                // Step 2: Website Size Limit
                StepCard(title = stringResource(R.string.upload_step_2)) {
                    val quickLimits = if (isMb) listOf(1, 2, 5, 10) else listOf(50, 100, 200, 300, 500)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickLimits.forEach { v ->
                            val label = if (isMb) "$v MB" else "$v KB"
                            FilterChip(
                                selected = rawInput == v.toString(),
                                onClick = {
                                    rawInput = v.toString()
                                    onTargetKbSelected(if (isMb) v * 1024 else v)
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = rawInput,
                            onValueChange = { txt ->
                                val d = txt.filter { it.isDigit() }.take(5)
                                rawInput = d
                                val num = d.toIntOrNull()
                                if (num != null && num > 0) {
                                    onTargetKbSelected(if (isMb) num * 1024 else num)
                                }
                            },
                            label = { Text("Limit") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.width(140.dp)) {
                            SegmentedButton(
                                selected = !isMb,
                                onClick = {
                                    isMb = false
                                    rawInput.toIntOrNull()?.let { onTargetKbSelected(it) }
                                },
                                shape = SegmentedButtonDefaults.itemShape(0, 2)
                            ) { Text(stringResource(R.string.upload_limit_unit_kb)) }
                            SegmentedButton(
                                selected = isMb,
                                onClick = {
                                    isMb = true
                                    rawInput.toIntOrNull()?.let { onTargetKbSelected(it * 1024) }
                                },
                                shape = SegmentedButtonDefaults.itemShape(1, 2)
                            ) { Text(stringResource(R.string.upload_limit_unit_mb)) }
                        }
                    }
                }

                // Step 3: One-Tap Optimize
                StepCard(title = stringResource(R.string.upload_step_3)) {
                    Button(
                        onClick = {
                            val num = rawInput.toIntOrNull() ?: 200
                            onTargetKbSelected(if (isMb) num * 1024 else num)
                            onOneTapCompress()
                        },
                        enabled = state.sourceDoc != null && !state.isCompressing && !state.isAnalyzing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("upload_compress_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (state.isCompressing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(state.progressLabel.ifBlank { "Optimizing…" })
                        } else {
                            Icon(Icons.Outlined.Compress, null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Optimize to $rawInput ${if (isMb) "MB" else "KB"}")
                        }
                    }

                    state.error?.let { err ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    state.result?.let { res ->
                        Spacer(modifier = Modifier.height(10.dp))
                        val ok = res.outcome != CompressionOutcome.MINIMUM_READABLE_REACHED
                        Surface(
                            color = if (ok) SmartPdfTheme.semanticColors.successContainer
                            else SmartPdfTheme.semanticColors.warningContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                                    null,
                                    tint = if (ok) SmartPdfTheme.semanticColors.onSuccessContainer
                                    else SmartPdfTheme.semanticColors.onWarningContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    res.explanation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (ok) SmartPdfTheme.semanticColors.onSuccessContainer
                                    else SmartPdfTheme.semanticColors.onWarningContainer
                                )
                            }
                        }
                    }
                }

                // Step 4: Return to Picker or Share
                state.savedOutputDoc?.let { outDoc ->
                    StepCard(title = stringResource(R.string.upload_step_4)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (isPickerMode) {
                                Button(
                                    onClick = { onReturnToPicker(outDoc) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.UploadFile, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.upload_return_picker))
                                }
                            }
                            OutlinedButton(
                                onClick = { onShareDoc(outDoc) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Share, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.upload_share_file))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}
