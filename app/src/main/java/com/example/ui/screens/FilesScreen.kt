package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.BatchJobEntity
import com.example.data.local.DocumentEntity
import com.example.ui.components.BatchJobCard
import com.example.ui.components.DocumentListRow
import com.example.ui.components.EmptyStatePanel
import com.example.ui.viewmodel.FileFilter
import com.example.ui.viewmodel.FileSort
import com.example.ui.viewmodel.FilesUiState

@Composable
fun FilesScreen(
    documents: List<DocumentEntity>,
    batchJobs: List<BatchJobEntity>,
    state: FilesUiState,
    onQueryChange: (String) -> Unit,
    onFilterChange: (FileFilter) -> Unit,
    onSortChange: (FileSort) -> Unit,
    onImportPdfClick: () -> Unit,
    onDocumentClick: (DocumentEntity) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onBatchCompress: () -> Unit,
    onBatchMerge: () -> Unit,
    onBatchDelete: () -> Unit,
    onDocumentCompress: (DocumentEntity) -> Unit,
    onDocumentShare: (DocumentEntity) -> Unit,
    onDocumentToggleFavorite: (DocumentEntity) -> Unit,
    onDocumentRename: (DocumentEntity) -> Unit,
    onDocumentDelete: (DocumentEntity) -> Unit,
    onPauseJob: (BatchJobEntity) -> Unit,
    onResumeJob: (BatchJobEntity) -> Unit,
    onCancelJob: (BatchJobEntity) -> Unit,
    onRetryJob: (BatchJobEntity) -> Unit,
    onClearFinishedJobs: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            // Search & Sort row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    placeholder = { Text(stringResource(R.string.files_search_hint)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("files_search_input")
                )

                Spacer(modifier = Modifier.width(6.dp))

                Box {
                    IconButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier.testTag("files_sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Sort,
                            contentDescription = "Sort documents"
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.sort_date)) },
                            onClick = {
                                sortMenuExpanded = false
                                onSortChange(FileSort.DATE)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.sort_name)) },
                            onClick = {
                                sortMenuExpanded = false
                                onSortChange(FileSort.NAME)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.sort_size)) },
                            onClick = {
                                sortMenuExpanded = false
                                onSortChange(FileSort.SIZE)
                            }
                        )
                    }
                }
            }

            // Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.filter == FileFilter.ALL,
                    onClick = { onFilterChange(FileFilter.ALL) },
                    label = { Text(stringResource(R.string.filter_all)) }
                )
                FilterChip(
                    selected = state.filter == FileFilter.SCANNED,
                    onClick = { onFilterChange(FileFilter.SCANNED) },
                    label = { Text(stringResource(R.string.filter_scanned)) }
                )
                FilterChip(
                    selected = state.filter == FileFilter.COMPRESSED,
                    onClick = { onFilterChange(FileFilter.COMPRESSED) },
                    label = { Text(stringResource(R.string.filter_compressed)) }
                )
                FilterChip(
                    selected = state.filter == FileFilter.CONVERTED,
                    onClick = { onFilterChange(FileFilter.CONVERTED) },
                    label = { Text(stringResource(R.string.filter_converted)) }
                )
                FilterChip(
                    selected = state.filter == FileFilter.FAVORITES,
                    onClick = { onFilterChange(FileFilter.FAVORITES) },
                    label = { Text(stringResource(R.string.filter_favorites)) }
                )
            }

            // Contextual Batch Selection Bar
            AnimatedVisibility(visible = state.isSelectionMode) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onClearSelection) {
                            Icon(Icons.Outlined.Close, contentDescription = "Cancel selection")
                        }
                        Text(
                            text = stringResource(R.string.batch_selected_count, state.selectedIds.size),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onBatchCompress,
                            modifier = Modifier.testTag("batch_compress_btn")
                        ) {
                            Icon(Icons.Outlined.Compress, contentDescription = stringResource(R.string.batch_compress_selected))
                        }
                        IconButton(
                            onClick = onBatchMerge,
                            modifier = Modifier.testTag("batch_merge_btn")
                        ) {
                            Icon(Icons.Outlined.MergeType, contentDescription = stringResource(R.string.batch_merge_selected))
                        }
                        IconButton(
                            onClick = onBatchDelete,
                            modifier = Modifier.testTag("batch_delete_btn")
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.batch_delete_selected),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (batchJobs.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.batch_queue_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = onClearFinishedJobs) {
                                Text("Clear finished")
                            }
                        }
                    }
                    items(batchJobs.take(4), key = { "job_${it.id}" }) { job ->
                        BatchJobCard(
                            job = job,
                            onPause = { onPauseJob(job) },
                            onResume = { onResumeJob(job) },
                            onCancel = { onCancelJob(job) },
                            onRetry = { onRetryJob(job) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(6.dp)) }
                }

                if (documents.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Description,
                            title = if (state.query.isNotBlank() || state.filter != FileFilter.ALL) {
                                stringResource(R.string.files_empty_filtered)
                            } else {
                                stringResource(R.string.home_empty_title)
                            },
                            subtitle = stringResource(R.string.home_empty_subtitle),
                            actionLabel = stringResource(R.string.action_open_pdf),
                            onAction = onImportPdfClick
                        )
                    }
                } else {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${documents.size} documents",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!state.isSelectionMode && documents.size >= 2) {
                                TextButton(onClick = { onToggleSelect(documents.first().id) }) {
                                    Text(stringResource(R.string.batch_select_mode))
                                }
                            }
                        }
                    }
                    items(documents, key = { it.id }) { doc ->
                        DocumentListRow(
                            document = doc,
                            isSelected = doc.id in state.selectedIds,
                            isSelectionMode = state.isSelectionMode,
                            onClick = {
                                if (state.isSelectionMode) onToggleSelect(doc.id)
                                else onDocumentClick(doc)
                            },
                            onCompress = { onDocumentCompress(doc) },
                            onShare = { onDocumentShare(doc) },
                            onToggleFavorite = { onDocumentToggleFavorite(doc) },
                            onRename = { onDocumentRename(doc) },
                            onDelete = { onDocumentDelete(doc) }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(80.dp)) }
            }
        }
    }
}
