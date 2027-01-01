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

    // ---------- v1.3.2：按大小分档 / 文件名前缀 ----------

    @Test
    fun sizeBucket_boundaries() {
        val mb = 1024L * 1024L
        assertEquals("小于1MB", Formats.sizeBucket(0))
        assertEquals("小于1MB", Formats.sizeBucket(-5))
        assertEquals("小于1MB", Formats.sizeBucket(mb - 1))
        assertEquals("1-10MB", Formats.sizeBucket(mb))
        assertEquals("1-10MB", Formats.sizeBucket(10 * mb - 1))
        assertEquals("10-100MB", Formats.sizeBucket(10 * mb))
        assertEquals("10-100MB", Formats.sizeBucket(100 * mb - 1))
        assertEquals("100MB以上", Formats.sizeBucket(100 * mb))
        assertEquals("100MB以上", Formats.sizeBucket(500 * mb))
    }

    @Test
    fun relativeDir_layoutSize_groupsBySizeBucket() {
        val mb = 1024L * 1024L
        assertEquals(
            "学习群_123456/小于1MB",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.SIZE, fileName = "a.pdf", sizeBytes = 100),
        )
        assertEquals(
            "学习群_123456/1-10MB",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.SIZE, fileName = "a.pdf", sizeBytes = 3 * mb),
        )
        assertEquals(
            "学习群_123456/10-100MB",
            Formats.relativeDir("学习群", 123456, FileCategory.VIDEO, DirLayout.SIZE, sizeBytes = 50 * mb),
        )
        assertEquals(
            "学习群_123456/100MB以上",
            Formats.relativeDir("学习群", 123456, FileCategory.VIDEO, DirLayout.SIZE, sizeBytes = 120 * mb),
        )
        // 不传大小按 0 算
        assertEquals(
            "学习群_123456/小于1MB",
            Formats.relativeDir("学习群", 123456, FileCategory.OTHER, DirLayout.SIZE),
        )
        assertEquals(DirLayout.SIZE, DirLayout.fromKey("size"))
        assertEquals("按大小", DirLayout.labelOf("size"))
        assertTrue(DirLayout.KEYS.contains("size"))
    }

    @Test
    fun prefixedFileName_plainAndPlaceholderAndBlank() {
        assertEquals("2027_讲义.pdf", Formats.prefixedFileName("2027_", "学习群", "讲义.pdf"))
        assertEquals("学习群_讲义.pdf", Formats.prefixedFileName("{群名}_", "学习群", "讲义.pdf"))
        assertEquals("x学习群_讲义.pdf", Formats.prefixedFileName("x{群名}_", "学习群", "讲义.pdf"))
        // 全角花括号也认
        assertEquals("学习群_讲义.pdf", Formats.prefixedFileName("｛群名｝_", "学习群", "讲义.pdf"))
        // 多个占位都替换
        assertEquals("学习群-学习群-", Formats.prefixedFileName("{群名}-{群名}-", "学习群", "a.pdf").substringBefore("a.pdf"))
        // 前后空白去掉
        assertEquals("p_a.pdf", Formats.prefixedFileName("  p_  ", "群", "a.pdf"))
        // 空前缀原样返回
        assertEquals("a.pdf", Formats.prefixedFileName("", "群", "a.pdf"))
        assertEquals("a.pdf", Formats.prefixedFileName("   ", "群", "a.pdf"))
        // 群名为空：{群名} 替成空串，前缀仍拼上
        assertEquals("_a.pdf", Formats.prefixedFileName("{群名}_", "", "a.pdf"))
    }

    // ---------- v1.3.3：重名文件名在 120 字上限内加序号 ----------

    @Test
    fun uniqueFileName_appendsSuffix_andAvoidsCaseInsensitiveDuplicates() {
        val used = HashSet<String>()
        assertEquals("a.pdf", Formats.uniqueFileName("a.pdf", "fb", "群_1/文档", used))
        // 同目录大小写不同也算重名；加序号后基名保留本次大小写、扩展名按小写
        assertEquals("A(2).pdf", Formats.uniqueFileName("A.PDF", "fb", "群_1/文档", used))
        assertEquals("a(3).pdf", Formats.uniqueFileName("a.pdf", "fb", "群_1/文档", used))
        // 不同目录互不影响
        assertEquals("a.pdf", Formats.uniqueFileName("a.pdf", "fb", "群_1/图片", used))
        // fallback 名也走同样查重
        val used2 = HashSet<String>()
        assertEquals("fb", Formats.uniqueFileName("  ", "fb", "d", used2))
        assertEquals("fb(2)", Formats.uniqueFileName("...", "fb", "d", used2))
    }

    @Test
    fun uniqueFileName_longNames_stayWithin120CharsAndKeepExtension() {
        val used = HashSet<String>()
        val long = "a".repeat(118) + ".pdf"
        val first = Formats.uniqueFileName(long, "fb", "群_1/文档", used)
        assertEquals(120, first.length)
        assertTrue(first.endsWith(".pdf"))
        val second = Formats.uniqueFileName(long, "fb", "群_1/文档", used)
        assertEquals(120, second.length)
        assertTrue(second.endsWith("(2).pdf"))
        val third = Formats.uniqueFileName(long, "fb", "群_1/文档", used)
        assertEquals(120, third.length)
        assertTrue(third.endsWith("(3).pdf"))
        // 没扩展名的 120 字长名也不能超长
        val longNoExt = "b".repeat(125)
        val n1 = Formats.uniqueFileName(longNoExt, "fb", "群_1/文档", used)
        assertEquals(120, n1.length)
        val n2 = Formats.uniqueFileName(longNoExt, "fb", "群_1/文档", used)
        assertEquals(120, n2.length)
        assertTrue(n2.endsWith("(2)"))
    }
}
