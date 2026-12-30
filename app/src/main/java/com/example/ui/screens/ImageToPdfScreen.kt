package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.R
import com.example.data.local.DocumentEntity
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSizePreset
import com.example.ui.theme.SmartPdfTheme
import com.example.ui.viewmodel.ToolsUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageToPdfScreen(
    initialUris: List<Uri> = emptyList(),
    state: ToolsUiState,
    onBack: () -> Unit,
    onConvert: (List<Uri>, String, PageSizePreset, PageOrientation, Float, Int) -> Unit,
    onShareDoc: (DocumentEntity) -> Unit
) {
    var selectedUris by remember(initialUris) { mutableStateOf(initialUris) }
    var fileName by remember { mutableStateOf("Images_${System.currentTimeMillis() / 1000}") }
    var pageSize by remember { mutableStateOf(PageSizePreset.A4) }
    var orientation by remember { mutableStateOf(PageOrientation.AUTO) }
    var marginPt by remember { mutableFloatStateOf(20f) }
    var quality by remember { mutableIntStateOf(80) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris ->
        if (uris.isNotEmpty()) selectedUris = selectedUris + uris
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tool_image_to_pdf)) },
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.AddPhotoAlternate, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (selectedUris.isEmpty()) stringResource(R.string.action_import_images) else "Add more images (${selectedUris.size})")
                }

                if (selectedUris.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        selectedUris.forEachIndexed { idx, uri ->
                            Box(modifier = Modifier.size(width = 76.dp, height = 98.dp)) {
                                Image(
                                    painter = rememberAsyncImagePainter(uri),
                                    contentDescription = "Selected image ${idx + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                IconButton(
                                    onClick = {
                                        selectedUris = selectedUris.toMutableList().also { it.removeAt(idx) }
                                    },
                                    modifier = Modifier.align(Alignment.TopEnd)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = "Remove",
                                            tint = MaterialTheme.colorScheme.surface,
                                            modifier = Modifier.padding(3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Output file name") },
                    suffix = { Text(".pdf") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Page size", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PageSizePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = pageSize == preset,
                            onClick = { pageSize = preset },
                            label = { Text(preset.label) }
                        )
                    }
                }

                if (pageSize != PageSizePreset.FIT_IMAGE) {
                    Text("Orientation", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PageOrientation.entries.forEach { ori ->
                            FilterChip(
                                selected = orientation == ori,
                                onClick = { orientation = ori },
                                label = { Text(ori.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Margins", style = MaterialTheme.typography.bodyMedium)
                            Text("${marginPt.toInt()} pt", style = MaterialTheme.typography.labelLarge)
                        }
                        Slider(value = marginPt, onValueChange = { marginPt = it }, valueRange = 0f..56f)
                    }
                }

                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("JPEG quality", style = MaterialTheme.typography.bodyMedium)
                        Text("$quality%", style = MaterialTheme.typography.labelLarge)
                    }
                    Slider(value = quality.toFloat(), onValueChange = { quality = it.toInt() }, valueRange = 40f..95f)
                }

                Button(
                    onClick = { onConvert(selectedUris, fileName, pageSize, orientation, marginPt, quality) },
                    enabled = selectedUris.isNotEmpty() && !state.isBusy,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (state.isBusy) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(state.statusMessage ?: "Converting…")
                    } else {
                        Icon(Icons.Outlined.PictureAsPdf, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Create PDF")
                    }
                }

                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                state.resultDoc?.let { doc ->
                    Surface(
                        color = SmartPdfTheme.semanticColors.successContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.CheckCircle, null, tint = SmartPdfTheme.semanticColors.onSuccessContainer)
                                Spacer(Modifier.width(8.dp))
                                Text(state.statusMessage ?: doc.displayName, color = SmartPdfTheme.semanticColors.onSuccessContainer)
                            }
                            Button(onClick = { onShareDoc(doc) }) {
                                Icon(Icons.Outlined.Share, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_share))
                            }
                        }
                    }
                }
            }
        }
    }
}
