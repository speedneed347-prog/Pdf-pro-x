package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DocumentEntity
import com.example.ui.navigation.PdfToolType
import com.example.ui.theme.SmartPdfTheme
import com.example.ui.viewmodel.ToolsUiState
import com.example.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfToolDetailScreen(
    toolType: PdfToolType,
    documents: List<DocumentEntity>,
    state: ToolsUiState,
    onBack: () -> Unit,
    onImportPdfClick: () -> Unit,
    onMerge: (List<DocumentEntity>, String) -> Unit,
    onSplit: (DocumentEntity, String, String) -> Unit,
    onRotate: (DocumentEntity, Int) -> Unit,
    onReorder: (DocumentEntity, List<Int>) -> Unit,
    onPdfToImages: (DocumentEntity, Boolean, Int) -> Unit,
    onProtect: (DocumentEntity, String) -> Unit,
    onUnlock: (DocumentEntity, String) -> Unit,
    onAnalyze: (DocumentEntity) -> Unit,
    onSaveMetadata: (DocumentEntity, String, String, String, String) -> Unit,
    onExtractText: (DocumentEntity, Boolean) -> Unit,
    onShareDoc: (DocumentEntity) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var selectedDoc by remember { mutableStateOf<DocumentEntity?>(documents.firstOrNull()) }
    var multiSelectedIds by remember { mutableStateOf(setOf<Long>()) }
    var rangeText by remember { mutableStateOf("1") }
    var outputName by remember { mutableStateOf("Output_${System.currentTimeMillis() / 1000}") }
    var password by remember { mutableStateOf("") }
    var rotateDegrees by remember { mutableIntStateOf(90) }
    var asPng by remember { mutableStateOf(false) }
    var pageOrder by remember(selectedDoc?.id) {
        mutableStateOf((1..(selectedDoc?.pageCount ?: 1).coerceAtLeast(1)).toList())
    }
    var metaTitle by remember { mutableStateOf("") }
    var metaAuthor by remember { mutableStateOf("") }
    var metaSubject by remember { mutableStateOf("") }
    var metaKeywords by remember { mutableStateOf("") }

    LaunchedEffect(documents) {
        if (selectedDoc == null && documents.isNotEmpty()) selectedDoc = documents.first()
    }
    LaunchedEffect(toolType, selectedDoc?.id) {
        val d = selectedDoc ?: return@LaunchedEffect
        if (toolType == PdfToolType.METADATA && !d.isEncrypted) {
            onAnalyze(d)
        }
    }
    LaunchedEffect(state.analysis) {
        val m = state.analysis?.metadata ?: return@LaunchedEffect
        metaTitle = m.title
        metaAuthor = m.author
        metaSubject = m.subject
        metaKeywords = m.keywords
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(toolType.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (documents.isEmpty()) {
                    OutlinedButton(onClick = onImportPdfClick, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.action_open_pdf))
                    }
                    return@Column
                }

                // File selector (multi for Merge, single for others)
                Text(
                    text = if (toolType == PdfToolType.MERGE) "Select PDFs to merge" else "Select PDF document",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        documents.take(12).forEach { doc ->
                            if (toolType == PdfToolType.MERGE) {
                                val checked = doc.id in multiSelectedIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            multiSelectedIds = if (checked) multiSelectedIds - doc.id
                                            else multiSelectedIds + doc.id
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = {
                                            multiSelectedIds = if (checked) multiSelectedIds - doc.id
                                            else multiSelectedIds + doc.id
                                        }
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(doc.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                        Text("${doc.pageCount} pages · ${FormatUtils.formatBytes(doc.sizeBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            } else {
                                val active = selectedDoc?.id == doc.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { selectedDoc = doc }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = active, onClick = { selectedDoc = doc })
                                    Column(Modifier.weight(1f)) {
                                        Text(doc.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                        Text("${doc.pageCount} pages · ${FormatUtils.formatBytes(doc.sizeBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                // Tool-specific controls
                when (toolType) {
                    PdfToolType.MERGE -> {
                        OutlinedTextField(
                            value = outputName,
                            onValueChange = { outputName = it },
                            label = { Text("Merged file name") },
                            suffix = { Text(".pdf") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val chosen = documents.filter { it.id in multiSelectedIds }
                                onMerge(chosen, outputName)
                            },
                            enabled = multiSelectedIds.size >= 2 && !state.isBusy,
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Text("Merge ${multiSelectedIds.size} PDFs")
                        }
                    }

                    PdfToolType.SPLIT -> {
                        OutlinedTextField(
                            value = rangeText,
                            onValueChange = { rangeText = it },
                            label = { Text("Page range (e.g. 1-3, 5)") },
                            supportingText = { Text("Total pages: ${selectedDoc?.pageCount ?: 0}") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = outputName,
                            onValueChange = { outputName = it },
                            label = { Text("Output file name") },
                            suffix = { Text(".pdf") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { selectedDoc?.let { onSplit(it, rangeText, outputName) } },
                            enabled = selectedDoc != null && !state.isBusy,
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) { Text("Extract Pages") }
                    }

                    PdfToolType.ROTATE -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(90, 180, 270).forEach { deg ->
                                FilterChip(
                                    selected = rotateDegrees == deg,
                                    onClick = { rotateDegrees = deg },
                                    label = { Text("$deg°") }
                                )
                            }
                        }
                        Button(
                            onClick = { selectedDoc?.let { onRotate(it, rotateDegrees) } },
                            enabled = selectedDoc != null && !state.isBusy,
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) { Text("Rotate All Pages $rotateDegrees°") }
                    }

                    PdfToolType.REORDER -> {
                        Text("Reorder or delete pages:", style = MaterialTheme.typography.labelLarge)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            pageOrder.forEachIndexed { idx, originalPageNum ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Outlined.Description, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Page $originalPageNum", modifier = Modifier.weight(1f))
                                        IconButton(
                                            enabled = idx > 0,
                                            onClick = {
                                                val list = pageOrder.toMutableList()
                                                val item = list.removeAt(idx)
                                                list.add(idx - 1, item)
                                                pageOrder = list
                                            }
                                        ) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Move up") }
                                        IconButton(
                                            enabled = idx < pageOrder.lastIndex,
                                            onClick = {
                                                val list = pageOrder.toMutableList()
                                                val item = list.removeAt(idx)
                                                list.add(idx + 1, item)
                                                pageOrder = list
                                            }
                                        ) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Move down") }
                                        IconButton(
                                            enabled = pageOrder.size > 1,
                                            onClick = {
                                                pageOrder = pageOrder.toMutableList().also { it.removeAt(idx) }
                                            }
                                        ) { Icon(Icons.Outlined.Delete, "Delete page", tint = MaterialTheme.colorScheme.error) }
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = { selectedDoc?.let { onReorder(it, pageOrder) } },
                            enabled = selectedDoc != null && !state.isBusy,
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) { Text("Save Reordered PDF") }
                    }

                    PdfToolType.PDF_TO_IMAGES -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !asPng, onClick = { asPng = false }, label = { Text("JPEG") })
                            FilterChip(selected = asPng, onClick = { asPng = true }, label = { Text("PNG") })
                        }
                        Button(
                            onClick = { selectedDoc?.let { onPdfToImages(it, asPng, 150) } },
                            enabled = selectedDoc != null && !state.isBusy,
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) { Text("Export Pages as ${if (asPng) "PNG" else "JPEG"}") }
                    }

                    PdfToolType.PROTECT -> {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Set PDF password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { selectedDoc?.let { onProtect(it, password) } },
                            enabled = selectedDoc != null && password.length >= 3 && !state.isBusy,
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) { Text("Encrypt with AES-256") }
                    }

                    PdfToolType.UNLOCK -> {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Enter authorized password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { selectedDoc?.let { onUnlock(it, password) } },
                            enabled = selectedDoc != null && password.isNotEmpty() && !state.isBusy,
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) { Text("Unlock PDF") }
                    }

                    PdfToolType.METADATA -> {
                        state.analysis?.let { a ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Structure Analysis", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                    Text("Type: ${a.contentType.name}", style = MaterialTheme.typography.bodySmall)
                                    Text("Pages: ${a.pageCount} · Images: ${a.imageCount} · Fonts: ${a.fontCount}", style = MaterialTheme.typography.bodySmall)
                                    Text("Searchable text: ${if (a.hasSearchableText) "Yes" else "No (scanned)"}", style = MaterialTheme.typography.bodySmall)
                                    Text("Size: ${FormatUtils.formatBytes(a.fileSizeBytes)}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        OutlinedTextField(value = metaTitle, onValueChange = { metaTitle = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = metaAuthor, onValueChange = { metaAuthor = it }, label = { Text("Author") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = metaSubject, onValueChange = { metaSubject = it }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = metaKeywords, onValueChange = { metaKeywords = it }, label = { Text("Keywords") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = { selectedDoc?.let { onSaveMetadata(it, metaTitle, metaAuthor, metaSubject, metaKeywords) } },
                            enabled = selectedDoc != null && !state.isBusy,
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) { Text("Save Metadata") }
                    }

                    PdfToolType.OCR -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { selectedDoc?.let { onExtractText(it, false) } },
                                enabled = selectedDoc != null && !state.isBusy,
                                modifier = Modifier.weight(1f)
                            ) { Text("Extract Text") }
                            OutlinedButton(
                                onClick = { selectedDoc?.let { onExtractText(it, true) } },
                                enabled = selectedDoc != null && !state.isBusy,
                                modifier = Modifier.weight(1f)
                            ) { Text("Run Offline OCR") }
                        }

                        state.ocrResult?.let { ocr ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            "${ocr.source} · ${ocr.pagesProcessed} pages",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        IconButton(onClick = { clipboard.setText(AnnotatedString(ocr.text)) }) {
                                            Icon(Icons.Outlined.ContentCopy, "Copy text")
                                        }
                                    }
                                    Text(ocr.text, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                if (state.isBusy) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(state.statusMessage ?: "Processing…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                state.statusMessage?.let { msg ->
                    if (!state.isBusy && state.resultDoc != null) {
                        Surface(
                            color = SmartPdfTheme.semanticColors.successContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.CheckCircle, null, tint = SmartPdfTheme.semanticColors.onSuccessContainer)
                                    Spacer(Modifier.width(8.dp))
                                    Text(msg, color = SmartPdfTheme.semanticColors.onSuccessContainer, style = MaterialTheme.typography.bodyMedium)
                                }
                                state.resultDoc?.let { outDoc ->
                                    Button(onClick = { onShareDoc(outDoc) }) {
                                        Icon(Icons.Outlined.Share, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_share))
                                    }
                                }
                            }
                        }
                    } else if (!state.isBusy && state.exportedImagePaths.isNotEmpty()) {
                        Surface(
                            color = SmartPdfTheme.semanticColors.successContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = msg,
                                color = SmartPdfTheme.semanticColors.onSuccessContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
