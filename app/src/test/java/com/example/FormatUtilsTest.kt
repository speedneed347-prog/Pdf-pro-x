package com.example

import com.example.util.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatUtilsTest {

    @Test
    fun formatBytes_handlesUnitsCleanly() {
        assertEquals("512 B", FormatUtils.formatBytes(512L))
        assertEquals("10.0 KB", FormatUtils.formatBytes(10L * 1024L))
        assertEquals("200 KB", FormatUtils.formatBytes(200L * 1024L))
        assertEquals("2.5 MB", FormatUtils.formatBytes((2.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun percentSaved_reportsHonestReduction() {
        assertEquals(50, FormatUtils.percentSaved(1000L, 500L))
        assertEquals(0, FormatUtils.percentSaved(1000L, 1000L))
        assertEquals(0, FormatUtils.percentSaved(0L, 100L))
        assertEquals(-20, FormatUtils.percentSaved(100L, 120L))
    }

    @Test
    fun parsePageRange_validAndInvalidInputs() {
        assertEquals(listOf(0, 1, 2, 4), FormatUtils.parsePageRange("1-3, 5", 6))
        assertEquals(listOf(0, 1), FormatUtils.parsePageRange("1, 2, 2", 4))
        assertNull(FormatUtils.parsePageRange("0-2", 5))
        assertNull(FormatUtils.parsePageRange("3-2", 5))
        assertNull(FormatUtils.parsePageRange("1-10", 5))
        assertNull(FormatUtils.parsePageRange("", 5))
    }

    @Test
    fun sanitizePdfName_stripsUnsafeCharsAndKeepsExtension() {
        assertEquals("My_Report_2026.pdf", FormatUtils.sanitizePdfName("My/Report:2026.pdf"))
        assertEquals("Document.pdf", FormatUtils.sanitizePdfName("   "))
    }
}
