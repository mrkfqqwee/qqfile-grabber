package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatsTest {

    @Test
    fun size_formatsBytesAndUnits() {
        assertEquals("0 B", Formats.size(0))
        assertEquals("512 B", Formats.size(512))
        assertEquals("1.00 KB", Formats.size(1024))
        assertEquals("1.50 KB", Formats.size(1536))
        assertEquals("1.00 MB", Formats.size(1024L * 1024))
        assertEquals("1.00 GB", Formats.size(1024L * 1024 * 1024))
        assertEquals("200 MB", Formats.size(200L * 1024 * 1024))
    }

    @Test
    fun pathSegment_replacesIllegalCharsAndFallsBack() {
        assertEquals("学习_资料", Formats.pathSegment("学习/资料", "x"))
        assertEquals("a_b_c", Formats.pathSegment("a:b?c", "x"))
        assertEquals("fallback", Formats.pathSegment("   ", "fallback"))
        assertEquals("fallback", Formats.pathSegment("...", "fallback"))
        assertEquals("fallback", Formats.pathSegment(null, "fallback"))
        val long = "长".repeat(100)
        assertEquals(80, Formats.pathSegment(long, "x").length)
    }

    @Test
    fun fileName_keepsExtensionWhenTruncating() {
        val longName = "a".repeat(150) + ".pdf"
        val cut = Formats.fileName(longName, "f")
        assertTrue(cut.length <= 120)
        assertTrue(cut.endsWith(".pdf"))
        assertEquals("fallback", Formats.fileName("  ", "fallback"))
        assertEquals("正常 文件.pdf", Formats.fileName("正常 文件.pdf", "x"))
    }

    @Test
    fun groupDirName_and_relativeDir() {
        assertEquals("学习群_123456", Formats.groupDirName("学习群", 123456))
        assertEquals("学习_群_123456", Formats.groupDirName("学习/群", 123456))
        assertEquals("群_42", Formats.groupDirName("", 42))
        assertEquals("学习群_123456/文档", Formats.relativeDir("学习群", 123456, FileCategory.DOC))
        assertEquals("学习群_123456/安装包", Formats.relativeDir("学习群", 123456, FileCategory.APK))
    }

    @Test
    fun time_formatsEpochSeconds() {
        assertEquals("-", Formats.time(0))
        val t = Formats.time(1700000000L)
        assertTrue(t.startsWith("2023-11-"))
    }
}
