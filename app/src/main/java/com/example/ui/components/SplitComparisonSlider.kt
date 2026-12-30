package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Real interactive Before/After split comparison slider displaying actual
 * PdfRenderer bitmaps of the original and compressed document pages.
 */
@Composable
fun SplitComparisonSlider(
    originalBitmap: Bitmap,
    compressedBitmap: Bitmap?,
    originalLabel: String,
    compressedLabel: String,
    hintText: String,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    var splitFraction by remember(compressedBitmap) { mutableFloatStateOf(0.5f) }
    val aspect = (originalBitmap.width.toFloat() / originalBitmap.height.toFloat().coerceAtLeast(1f))
        .coerceIn(0.62f, 1.4f)

    Column(modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clipToBounds()
                .testTag("split_comparison_slider")
                .pointerInput(compressedBitmap) {
                    if (compressedBitmap == null) return@pointerInput
                    detectTapGestures { offset ->
                        val next = (offset.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                        splitFraction = next
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
                .pointerInput(compressedBitmap) {
                    if (compressedBitmap == null) return@pointerInput
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val next = (change.position.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                        splitFraction = next
                    }
                }
        ) {
            val widthPx = constraints.maxWidth.toFloat()
            val dividerX = (widthPx * splitFraction).roundToInt()

            // Base layer: Compressed (right side) or Original if not yet compressed
            Image(
                bitmap = (compressedBitmap ?: originalBitmap).asImageBitmap(),
                contentDescription = if (compressedBitmap != null) compressedLabel else originalLabel,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )

            if (compressedBitmap != null) {
                // Clipped overlay layer: Original (left side)
                val leftClip = GenericShape { size, _ ->
                    lineTo(size.width * splitFraction, 0f)
                    lineTo(size.width * splitFraction, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                Image(
                    bitmap = originalBitmap.asImageBitmap(),
                    contentDescription = originalLabel,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(leftClip)
                )

                // Crisp divider line & tactile drag handle
                Box(
                    modifier = Modifier
                        .offset { IntOffset(dividerX - 2, 0) }
                        .width(2.5.dp)
                        .fillMaxHeight()
                        .background(Color.White)
                )
                Surface(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset { IntOffset(dividerX - 48, 0) }
                        .size(36.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    tonalElevation = 4.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = hintText,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Corner labels
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = originalLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = compressedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            } else {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    color = Color.Black.copy(alpha = 0.62f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = originalLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (compressedBitmap != null) {
            Text(
                text = hintText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 6.dp)
            )
        }
    }
}
