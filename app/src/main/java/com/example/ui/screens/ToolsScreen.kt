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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.Reorder
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.navigation.PdfToolType
import com.example.ui.theme.SmartPdfTheme

@Composable
fun ToolsScreen(
    onOpenScanner: () -> Unit,
    onOpenCompressor: () -> Unit,
    onOpenUploadAssistant: () -> Unit,
    onOpenImageToPdf: () -> Unit,
    onOpenTool: (PdfToolType) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                ToolSectionHeader(stringResource(R.string.tools_section_optimize))
            }
            item {
                ToolRowCard(
                    title = stringResource(R.string.tool_compress),
                    subtitle = stringResource(R.string.tool_compress_desc),
                    icon = Icons.Outlined.Compress,
                    tint = MaterialTheme.colorScheme.primary,
                    bg = MaterialTheme.colorScheme.primaryContainer,
                    onClick = onOpenCompressor,
                    testTag = "tool_compress"
                )
            }
            item {
                ToolRowCard(
                    title = stringResource(R.string.tool_upload_assistant),
                    subtitle = stringResource(R.string.tool_upload_assistant_desc),
                    icon = Icons.Outlined.CloudUpload,
                    tint = SmartPdfTheme.semanticColors.onWarningContainer,
                    bg = SmartPdfTheme.semanticColors.warningContainer,
                    onClick = onOpenUploadAssistant,
                    testTag = "tool_upload_assistant"
                )
            }
            item {
                ToolRowCard(
                    title = stringResource(R.string.qa_scan_doc),
                    subtitle = stringResource(R.string.qa_scan_doc_sub),
                    icon = Icons.Outlined.DocumentScanner,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    bg = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = onOpenScanner,
                    testTag = "tool_scan"
                )
            }
            item {
                ToolRowCard(
                    title = stringResource(R.string.tool_image_to_pdf),
                    subtitle = stringResource(R.string.tool_image_to_pdf_desc),
                    icon = Icons.Outlined.Image,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    bg = MaterialTheme.colorScheme.tertiaryContainer,
                    onClick = onOpenImageToPdf,
                    testTag = "tool_image_to_pdf"
                )
            }
            item {
                ToolRowCard(
                    title = stringResource(R.string.tool_pdf_to_images),
                    subtitle = stringResource(R.string.tool_pdf_to_images_desc),
                    icon = Icons.Outlined.Collections,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    bg = MaterialTheme.colorScheme.tertiaryContainer,
                    onClick = { onOpenTool(PdfToolType.PDF_TO_IMAGES) },
                    testTag = "tool_pdf_to_images"
                )
            }

            item {
                Spacer(modifier = Modifier.height(10.dp))
                ToolSectionHeader(stringResource(R.string.tools_section_organize))
            }
            item {
                ToolRowCard(
                    title = stringResource(R.string.tool_merge),
                    subtitle = stringResource(R.string.tool_merge_desc),
                    icon = Icons.Outlined.MergeType,
                    tint = MaterialTheme.colorScheme.primary,
                    bg = MaterialTheme.colorScheme.primaryContainer,
                    onClick = { onOpenTool(PdfToolType.MERGE) },
                    testTag = "tool_merge"
                )
            }
            item {
                ToolRowCard(
                    title = stringResource(R.string.tool_split),
                    subtitle = stringResource(R.string.tool_split_desc),
                    icon = Icons.Outlined.CallSplit,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    bg = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = { onOpenTool(PdfToolType.SPLIT) },
                    testTag = "tool_split"
                )
            }
            item {
                ToolRowCard(
                    title = stringResource(R.string.tool_rotate),
                    subtitle = stringResource(R.string.tool_rotate_desc),
                    icon = Icons.AutoMirrored.Outlined.RotateRight,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    bg = MaterialTheme.colorScheme.surfaceContainerHigh,
                    onClick = { onOpenTool(PdfToolType.ROTATE) },
                    testTag = "tool_rotate"
                )
            }
            item {
                ToolRowCard(
                    title = stringResource(R.string.tool_reorder),
                    subtitle = stringResource(R.string.tool_reorder_desc),
                    icon = Icons.Outlined.Reorder,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    bg = MaterialTheme.colorScheme.surfaceContainerHigh,
                    onClick = { onOpenTool(PdfToolType.REORDER) },
                    testTag = "tool_reorder"
                )
            }

            item {
                Spacer(modifier = Modifier.height(10.dp))
                ToolSectionHeader(stringResource(R.string.tools_section_security))
            }
            item {
                ToolRowCard(
                    title = stringResource(R.string.tool_protect),
                    subtitle = stringResource(R.string.tool_protect_desc),
                    icon = Icons.Outlined.Lock,
                    tint = SmartPdfTheme.semanticColors.onSuccessContainer,
                    bg = SmartPdfTheme.semanticColors.successContainer,
                    onClick = { onOpenTool(PdfToolType.PROTECT) },
                    testTag = "tool_protect"
                )
            }
            item {
                ToolRowCard(
                    title = stringResource(R.string.tool_unlock),
                    subtitle = stringResource(R.string.tool_unlock_desc),
                    icon = Icons.Outlined.LockOpen,
                    tint = SmartPdfTheme.semanticColors.onWarningContainer,
                    bg = SmartPdfTheme.semanticColors.warningContainer,
                    onClick = { onOpenTool(PdfToolType.UNLOCK) },
                    testTag = "tool_unlock"
                )
            }
            item {
                ToolRowCard(
                    title = stringResource(R.string.tool_metadata),
                    subtitle = stringResource(R.string.tool_metadata_desc),
                    icon = Icons.Outlined.Analytics,
                    tint = MaterialTheme.colorScheme.primary,
                    bg = MaterialTheme.colorScheme.primaryContainer,
                    onClick = { onOpenTool(PdfToolType.METADATA) },
                    testTag = "tool_metadata"
                )
            }
            item {
                ToolRowCard(
                    title = stringResource(R.string.tool_ocr),
                    subtitle = stringResource(R.string.tool_ocr_desc),
                    icon = Icons.Outlined.TextSnippet,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    bg = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = { onOpenTool(PdfToolType.OCR) },
                    testTag = "tool_ocr"
                )
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun ToolSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun ToolRowCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    bg: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(42.dp),
                shape = CircleShape,
                color = bg
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
