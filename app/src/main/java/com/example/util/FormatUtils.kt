package com.example.util

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object FormatUtils {
    private val oneDecimal = DecimalFormat("0.0")
    private val dateFormatter = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    private val timeFormatter = SimpleDateFormat("MMM d · h:mm a", Locale.getDefault())

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> {
                val kb = safe / 1024.0
                if (kb >= 100) "${kb.roundToInt()} KB" else "${oneDecimal.format(kb)} KB"
            }
            safe < 1024L * 1024L * 1024L -> {
                val mb = safe / (1024.0 * 1024.0)
                "${oneDecimal.format(mb)} MB"
            }
            else -> {
                val gb = safe / (1024.0 * 1024.0 * 1024.0)
                "${oneDecimal.format(gb)} GB"
            }
        }
    }

    fun percentSaved(originalBytes: Long, compressedBytes: Long): Int {
        if (originalBytes <= 0L) return 0
        val ratio = ((originalBytes - compressedBytes).toDouble() / originalBytes.toDouble()) * 100.0
        return ratio.roundToInt().coerceIn(-999, 99)
    }

    fun formatDate(timestamp: Long): String = dateFormatter.format(Date(timestamp))

    fun formatDateTime(timestamp: Long): String = timeFormatter.format(Date(timestamp))

    fun sanitizePdfName(raw: String, fallback: String = "Document"): String {
        val cleaned = raw
            .removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .trim('_')
            .take(64)
        val base = cleaned.ifBlank { fallback }
        return "$base.pdf"
    }

    fun parsePageRange(input: String, totalPages: Int): List<Int>? {
        if (totalPages <= 0) return null
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val result = linkedSetOf<Int>()
        for (part in trimmed.split(",")) {
            val token = part.trim()
            if (token.isEmpty()) return null
            if (token.contains("-")) {
                val bounds = token.split("-").map { it.trim() }
                if (bounds.size != 2) return null
                val start = bounds[0].toIntOrNull() ?: return null
                val end = bounds[1].toIntOrNull() ?: return null
                if (start < 1 || end < start || end > totalPages) return null
                for (p in start..end) result.add(p - 1)
            } else {
                val page = token.toIntOrNull() ?: return null
                if (page < 1 || page > totalPages) return null
                result.add(page - 1)
            }
        }
        return if (result.isEmpty()) null else result.toList()
    }
}
