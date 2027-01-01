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

    // ---------- v1.1.0：4 种保存目录结构 ----------

    @Test
    fun relativeDir_layouts_categoryUploaderMonthFlat() {
        // 默认按类型：和以前完全一样
        assertEquals("学习群_123456/文档", Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.CATEGORY))
        // 按上传者：清洗非法字符；空名字用「未知上传者」
        assertEquals("学习群_123456/张三", Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.UPLOADER, "张三", 0))
        assertEquals("学习群_123456/上传_者", Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.UPLOADER, "上传/者", 0))
        assertEquals("学习群_123456/未知上传者", Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.UPLOADER, "  ", 0))
        // 按上传年月
        assertEquals("学习群_123456/2023-11", Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.MONTH, "", 1700000000L))
        assertEquals("学习群_123456/未知时间", Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.MONTH, "", 0))
        // 不分目录
        assertEquals("学习群_123456", Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.FLAT))
        // DirLayout key 解析
        assertEquals(DirLayout.UPLOADER, DirLayout.fromKey("uploader"))
        assertEquals(DirLayout.CATEGORY, DirLayout.fromKey("bogus"))
        assertEquals(DirLayout.CATEGORY, DirLayout.fromKey(null))
        assertEquals("按年月", DirLayout.labelOf("month"))
    }

    @Test
    fun monthOf_formatsAndFallback() {
        assertEquals("2023-11", Formats.monthOf(1700000000L))
        assertEquals("未知时间", Formats.monthOf(0))
        assertEquals("未知时间", Formats.monthOf(-5))
    }

    // ---------- v1.1.1：文本类附件写入 MediaStore 的 MIME ----------

    @Test
    fun textMimeOf_csvIsCsv_otherTextIsPlain() {
        assertEquals("text/csv", Formats.textMimeOf("清单_20270102_010203.csv"))
        assertEquals("text/csv", Formats.textMimeOf("SCAN.CSV"))
        assertEquals("text/plain", Formats.textMimeOf("日志_20270102_010203.txt"))
        assertEquals("text/plain", Formats.textMimeOf("README"))
    }

    // ---------- v1.3.0：按扩展名分目录 ----------

    @Test
    fun relativeDir_layoutExt_groupsByLowercaseExtension() {
        assertEquals(
            "学习群_123456/pdf",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.EXT, fileName = "讲义.PDF"),
        )
        assertEquals(
            "学习群_123456/apk",
            Formats.relativeDir("学习群", 123456, FileCategory.APK, DirLayout.EXT, fileName = "app.apk"),
        )
        assertEquals(
            "学习群_123456/无后缀",
            Formats.relativeDir("学习群", 123456, FileCategory.OTHER, DirLayout.EXT, fileName = "README"),
        )
        // 没传文件名按无后缀
        assertEquals(
            "学习群_123456/无后缀",
            Formats.relativeDir("学习群", 123456, FileCategory.OTHER, DirLayout.EXT),
        )
        // 扩展名里带非法字符会被清洗
        assertEquals(
            "学习群_123456/a_b",
            Formats.relativeDir("学习群", 123456, FileCategory.OTHER, DirLayout.EXT, fileName = "x.a/b"),
        )
        assertEquals(DirLayout.EXT, DirLayout.fromKey("ext"))
        assertEquals("按扩展名", DirLayout.labelOf("ext"))
        assertTrue(DirLayout.KEYS.contains("ext"))
    }
}
