package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.BatchJobEntity
import com.example.data.local.DocumentEntity
import com.example.ui.components.BatchJobCard
import com.example.ui.components.DocumentListRow
import com.example.ui.components.EmptyStatePanel
import com.example.ui.theme.SmartPdfTheme
import com.example.ui.viewmodel.StorageStats
import com.example.util.FormatUtils

@Composable
fun HomeScreen(
    recentDocuments: List<DocumentEntity>,
    activeBatchJobs: List<BatchJobEntity>,
    storageStats: StorageStats,
    onScanClick: () -> Unit,
    onCompressClick: () -> Unit,
    onImageToPdfClick: () -> Unit,
    onUploadAssistantClick: () -> Unit,
    onViewAllFiles: () -> Unit,
    onStorageClick: () -> Unit,
    onImportPdfClick: () -> Unit,
    onDocumentClick: (DocumentEntity) -> Unit,
    onDocumentCompress: (DocumentEntity) -> Unit,
    onDocumentShare: (DocumentEntity) -> Unit,
    onDocumentToggleFavorite: (DocumentEntity) -> Unit,
    onDocumentRename: (DocumentEntity) -> Unit,
    onDocumentDelete: (DocumentEntity) -> Unit,
    onPauseJob: (BatchJobEntity) -> Unit,
    onResumeJob: (BatchJobEntity) -> Unit,
    onCancelJob: (BatchJobEntity) -> Unit,
    onRetryJob: (BatchJobEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Clean utility header: Storage pill + 100% offline badge
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onStorageClick)
                            .testTag("home_storage_pill"),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Storage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    R.string.home_storage_pill,
                                    FormatUtils.formatBytes(storageStats.libraryUsedBytes),
                                    storageStats.fileCount
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        color = SmartPdfTheme.semanticColors.successContainer,
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = SmartPdfTheme.semanticColors.onSuccessContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.home_offline_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = SmartPdfTheme.semanticColors.onSuccessContainer,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Space saved readout banner (only when real bytes have been saved)
            if (storageStats.totalSavedBytes > 0L) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = SmartPdfTheme.semanticColors.successContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = stringResource(
                                        R.string.home_total_saved,
                                        FormatUtils.formatBytes(storageStats.totalSavedBytes)
                                    ),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = SmartPdfTheme.semanticColors.onSuccessContainer
                                )
                                Text(
                                    text = "Across your compressed PDF library",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SmartPdfTheme.semanticColors.onSuccessContainer.copy(alpha = 0.85f)
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.Compress,
                                contentDescription = null,
                                tint = SmartPdfTheme.semanticColors.onSuccessContainer,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }

            // Quick Actions 2x2 Grid
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.home_quick_actions),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionCard(
                            title = stringResource(R.string.qa_scan_doc),
                            subtitle = stringResource(R.string.qa_scan_doc_sub),
                            icon = Icons.Outlined.DocumentScanner,
                            iconBg = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            onClick = onScanClick,
                            testTag = "qa_scan_document",
                            modifier = Modifier.weight(1f)
                        )
                        QuickActionCard(
                            title = stringResource(R.string.qa_compress_pdf),
                            subtitle = stringResource(R.string.qa_compress_pdf_sub),
                            icon = Icons.Outlined.Compress,
                            iconBg = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                            onClick = onCompressClick,
                            testTag = "qa_compress_pdf",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionCard(
                            title = stringResource(R.string.qa_image_to_pdf),
                            subtitle = stringResource(R.string.qa_image_to_pdf_sub),
                            icon = Icons.Outlined.Image,
                            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                            onClick = onImageToPdfClick,
                            testTag = "qa_image_to_pdf",
                            modifier = Modifier.weight(1f)
                        )
                        QuickActionCard(
                            title = stringResource(R.string.qa_upload_assistant),
                            subtitle = stringResource(R.string.qa_upload_assistant_sub),
                            icon = Icons.Outlined.CloudUpload,
                            iconBg = SmartPdfTheme.semanticColors.warningContainer,
                            iconTint = SmartPdfTheme.semanticColors.onWarningContainer,
                            onClick = onUploadAssistantClick,
                            testTag = "qa_upload_assistant",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Compact active Batch Queue banner (only visible when jobs are active)
            if (activeBatchJobs.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.home_active_batch),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
                items(activeBatchJobs.take(2), key = { "active_batch_${it.id}" }) { job ->
                    BatchJobCard(
                        job = job,
                        onPause = { onPauseJob(job) },
                        onResume = { onResumeJob(job) },
                        onCancel = { onCancelJob(job) },
                        onRetry = { onRetryJob(job) }
                    )
                }
            }

            // Recent Files header
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.home_recent_files),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                    if (recentDocuments.isNotEmpty()) {
                        TextButton(onClick = onViewAllFiles) {
                            Text(stringResource(R.string.home_view_all))
                        }
                    }
                }
            }

            if (recentDocuments.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Description,
                        title = stringResource(R.string.home_empty_title),
                        subtitle = stringResource(R.string.home_empty_subtitle),
                        actionLabel = stringResource(R.string.action_open_pdf),
                        onAction = onImportPdfClick
                    )
                }
            } else {
                items(recentDocuments.take(8), key = { it.id }) { doc ->
                    DocumentListRow(
                        document = doc,
                        onClick = { onDocumentClick(doc) },
                        onCompress = { onDocumentCompress(doc) },
                        onShare = { onDocumentShare(doc) },
                        onToggleFavorite = { onDocumentToggleFavorite(doc) },
                        onRename = { onDocumentRename(doc) },
                        onDelete = { onDocumentDelete(doc) }
                    )
                }
            }

            // Space for Scan FAB
            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }
}

@Composable
private fun QuickActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                color = iconBg
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
