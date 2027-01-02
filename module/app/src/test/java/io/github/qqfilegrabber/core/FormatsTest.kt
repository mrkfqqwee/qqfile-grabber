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
        // v1.4.2：HTML 报告 → text/html
        assertEquals("text/html", Formats.textMimeOf("扫描报告_20270102_010203.html"))
        assertEquals("text/html", Formats.textMimeOf("REPORT.HTM"))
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

    // ---------- v1.3.4：自定义目录模板 / 日期区间 / 日期格式化 ----------

    @Test
    fun relativeDirTemplate_expandsPlaceholdersAndMultiLevel() {
        val t = 1700000000L
        val date = Formats.dateOf(t)
        val rel = Formats.relativeDir(
            "学习群", 123456, FileCategory.DOC, DirLayout.TEMPLATE,
            uploader = "张三", uploadTimeSec = t, fileName = "讲义.PDF", sizeBytes = 5L * 1024 * 1024,
            dirTemplate = "{类型}/{年月}/{日期}/{扩展名}/{上传者}/{大小档}",
        )
        assertEquals("学习群_123456/文档/2023-11/$date/pdf/张三/1-10MB", rel)
        // 全角大括号也认；{群名}/{群号} 可用；空上传者用「未知上传者」；无后缀文件 ext 用「无后缀」
        val rel2 = Formats.relativeDirTemplate(
            "学习群", 123456, FileCategory.OTHER, "", 0L, "README", 0L, "｛群名｝/｛群号｝/{上传者}",
        )
        assertEquals("学习群_123456/学习群/123456/未知上传者", rel2)
        val rel3 = Formats.relativeDirTemplate("群", 1, FileCategory.OTHER, "", 0L, "README", 0L, "{扩展名}/{年月}/{日期}/{大小档}")
        assertEquals("群_1/无后缀/未知时间/未知时间/小于1MB", rel3)
        // 自定义目录的 key 解析与标签
        assertEquals(DirLayout.TEMPLATE, DirLayout.fromKey("template"))
        assertEquals("自定义目录", DirLayout.labelOf("template"))
        assertTrue(DirLayout.KEYS.contains("template"))
        // v1.3.5：key 前后带空格也能认
        assertEquals(DirLayout.TEMPLATE, DirLayout.fromKey(" template "))
    }

    @Test
    fun relativeDirTemplate_placeholderValueIsNotExpandedTwice() {
        // v1.3.5 修复：上传者 / 群名等值里自带 "{群号}" "{日期}" 字样时，
        // 只能原样落进目录名，不能被后面的连续 replace 再展开一次
        val t = 1700000000L
        val rel = Formats.relativeDirTemplate(
            "群{日期}", 123456, FileCategory.DOC, uploader = "{群号}-{日期}", uploadTimeSec = t,
            fileName = "a.pdf", template = "{群名}/{上传者}/{群号}/{日期}",
        )
        // 群目录前缀由 groupDirName 生成（群名里的 {日期} 也原样保留，不会被展开）
        assertEquals("群{日期}_123456/群{日期}/{群号}-{日期}/123456/${Formats.dateOf(t)}", rel)
    }

    @Test
    fun relativeDirTemplate_sanitizesSegmentsAndFallsBackToCategory() {
        // 空模板 / 只有斜杠 / 全是 .. 或非法字符 → 退回按类型
        assertEquals("群_1/文档", Formats.relativeDirTemplate("群", 1, FileCategory.DOC, template = ""))
        assertEquals("群_1/文档", Formats.relativeDirTemplate("群", 1, FileCategory.DOC, template = "   "))
        assertEquals("群_1/文档", Formats.relativeDirTemplate("群", 1, FileCategory.DOC, template = "///"))
        assertEquals("群_1/文档", Formats.relativeDirTemplate("群", 1, FileCategory.DOC, template = "../../.../"))
        // 多级模板清洗非法字符、丢弃 .. 段；反斜杠也当分隔符
        val rel = Formats.relativeDirTemplate(
            "群", 1, FileCategory.DOC, uploader = "上传/者", template = "../资料\\{上传者}/..//a:b",
        )
        assertEquals("群_1/资料/上传_者/a_b", rel)
        // 占位符里的 / 和 .. 不能注入成多级目录
        val safe = Formats.relativeDirTemplate("群", 1, FileCategory.DOC, uploader = "a/../../b", template = "{上传者}")
        assertEquals("群_1/a_.._.._b", safe)
        // 占位符前不能带前导点跳出目录：{分类} 已经固定安全
        assertTrue(safe.startsWith("群_1/"))
    }

    @Test
    fun dateStartSec_dateEndSec_parseStrictAndStayWithinSameDay() {
        val start = Formats.dateStartSec("2026-09-01")
        val end = Formats.dateEndSec("2026-09-01")
        assertTrue(start != null && end != null)
        assertEquals("2026-09-01", Formats.dateOf(start!!))
        assertEquals("2026-09-01", Formats.dateOf(end!!))
        assertTrue(end!! >= start!!)
        // 严格格式：不接受斜杠、缺位、非法月份日期、空串
        assertEquals(null, Formats.dateStartSec("2026/09/01"))
        assertEquals(null, Formats.dateStartSec("2026-9-1"))
        assertEquals(null, Formats.dateStartSec("2026-13-40"))
        assertEquals(null, Formats.dateStartSec("2026-02-30"))
        // v1.3.5：尾部带多余字符 / 带时间的整串都不能算合法日期（服务端不再 take(10) 截断）
        assertEquals(null, Formats.dateStartSec("2026-09-01xyz"))
        assertEquals(null, Formats.dateStartSec("2026-09-01 00:00:00"))
        assertEquals(null, Formats.dateEndSec("2026-09-01xyz"))
        assertEquals(null, Formats.dateStartSec("abc"))
        assertEquals(null, Formats.dateStartSec(""))
        assertEquals(null, Formats.dateStartSec(null))
        assertEquals(null, Formats.dateEndSec("bad"))
        // v1.3.5：归一化 helper 整串校验，合法才保留（去首尾空格），不合法回空串
        assertEquals("2026-09-01", Formats.strictDateOrEmpty(" 2026-09-01 "))
        assertEquals("", Formats.strictDateOrEmpty("2026-09-01xyz"))
        assertEquals("", Formats.strictDateOrEmpty("2026-09-01 00:00:00"))
        assertEquals("", Formats.strictDateOrEmpty(""))
        assertEquals("", Formats.strictDateOrEmpty(null))
        assertEquals("未知时间", Formats.dateOf(0))
        assertEquals("未知时间", Formats.dateOf(-1))
    }

    @Test
    fun fileNameFromTemplate_allPlaceholders_andAutoExt() {
        val t = 1700000000L
        val d = Formats.dateOf(t)
        // 没写 {原名} / {扩展名} 时自动补原扩展名；上传者空 → 未知上传者；序号从 1 起
        assertEquals("${d}_张三_数学 作业.pdf", Formats.fileNameFromTemplate("{日期}_{上传者}_{基名}", "数学 作业.pdf", "学习群", 123456L, "张三", t, 1))
        assertEquals("未知时间_未知上传者_README", Formats.fileNameFromTemplate("{日期}_{上传者}_{基名}", "README", "学习群", 123456L, "", 0L, 1))
        // 显式 {原名} / {扩展名} 不会重复补扩展名
        assertEquals("3_数学 作业.pdf", Formats.fileNameFromTemplate("{序号}_{原名}", "数学 作业.pdf", "学习群", 123456L, "张三", t, 3))
        assertEquals("123456-pdf", Formats.fileNameFromTemplate("{群号}-{扩展名}", "数学 作业.pdf", "学习群", 123456L, "张三", t, 1))
        assertEquals("学习群_数学 作业.pdf", Formats.fileNameFromTemplate("{群名}_{原名}", "数学 作业.pdf", "学习群", 123456L, "张三", t, 1))
        // 全角大括号也认；模板为空 / 只有占位符替换出空白 → 退回原名
        assertEquals("学习群_数学 作业.pdf", Formats.fileNameFromTemplate("｛群名｝_｛原名｝", "数学 作业.pdf", "学习群", 123456L, "张三", t, 1))
        assertEquals("a.pdf", Formats.fileNameFromTemplate("   ", "a.pdf"))
        // 不认识的占位符原样保留
        assertEquals("{未知}_a.pdf", Formats.fileNameFromTemplate("{未知}_{原名}", "a.pdf"))
    }

    @Test
    fun fileNameFromTemplate_placeholderValueIsNotExpandedTwice() {
        val t = 1700000000L
        val out = Formats.fileNameFromTemplate(
            "{上传者}/{群名}/{原名}", "a.pdf", groupName = "{日期}", groupCode = 123456L, uploader = "{群号}", uploadTimeSec = t, index = 1,
        )
        // 上传者/群名里自带的占位符字样原样落进结果，不会被再展开
        assertEquals("{群号}/{日期}/a.pdf", out)
        // 日期缺失用「未知时间」
        assertTrue(Formats.fileNameFromTemplate("{日期}_{基名}", "report.docx", uploadTimeSec = 0L).startsWith("未知时间_report"))
    }

    @Test
    fun fileNameFromTemplate_literalExtensionNotDuplicated() {
        val t = 1700000000L
        // v1.4.1：模板里手写扩展名时不再自动补一遍（之前会变成 数学 作业.pdf.pdf）
        assertEquals("3_数学 作业.pdf", Formats.fileNameFromTemplate("{序号}_{基名}.pdf", "数学 作业.pdf", "学习群", 123456L, "张三", t, 3))
        assertEquals("数学 作业.PDF", Formats.fileNameFromTemplate("{基名}.PDF", "数学 作业.pdf", "学习群", 123456L, "张三", t, 1))
        // 手写后缀和原扩展名不同：仍自动补原扩展名
        assertEquals("数学 作业.final.pdf", Formats.fileNameFromTemplate("{基名}.final", "数学 作业.pdf", "学习群", 123456L, "张三", t, 1))
    }

    @Test
    fun v149_fileNameFromTemplate_categoryMonthAndSizeBucket() {
        val t = 1700000000L
        val month = Formats.monthOf(t)
        // v1.4.9：新增 {分类}/{类型}、{年月}、{大小档} 占位符（全角大括号也认）
        assertEquals("文档_${month}_小于1MB_讲义.pdf", Formats.fileNameFromTemplate(
            "{分类}_{年月}_{大小档}_{原名}", "讲义.pdf", uploadTimeSec = t, category = FileCategory.DOC, sizeBytes = 100L,
        ))
        assertEquals("文档_${month}_10-100MB_讲义.pdf", Formats.fileNameFromTemplate(
            "{类型}_{年月}_{大小档}_{原名}", "讲义.pdf", uploadTimeSec = t, category = FileCategory.DOC, sizeBytes = 20L * 1024 * 1024,
        ))
        assertEquals("其他_未知时间_100MB以上_a.mp4", Formats.fileNameFromTemplate(
            "｛分类｝_｛年月｝_｛大小档｝_｛原名｝", "a.mp4", uploadTimeSec = 0L, sizeBytes = 200L * 1024 * 1024,
        ))
        // 不传分类按「其他」，不传大小按 0（小于1MB）；旧调用位置参数不受影响（index 仍是第 7 个参数）
        assertEquals("文档_${month}_小于1MB_x.pdf", Formats.fileNameFromTemplate(
            "{分类}_{年月}_{大小档}_{原名}", "x.pdf", "", 0L, "", t, 1, FileCategory.DOC, 0L,
        ))
    }

    // ---------- v1.4.2：按上传周归档 ----------

    @Test
    fun relativeDir_layoutWeek_groupsByYearWeek() {
        val thuNoonUtc = 1686830400L // 2023-06-15 12:00:00 UTC（星期四，大多数时区都落在第 24 周）
        assertEquals("2023-W24", Formats.weekOf(thuNoonUtc))
        assertEquals("未知时间", Formats.weekOf(0L))
        assertEquals("未知时间", Formats.weekOf(-1L))
        assertEquals(
            "学习群_123456/2023-W24",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.WEEK, "", thuNoonUtc),
        )
        assertEquals(
            "学习群_123456/未知时间",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.WEEK, "", 0L),
        )
        assertEquals(DirLayout.WEEK, DirLayout.fromKey("week"))
        assertEquals("按上传周", DirLayout.labelOf("week"))
        assertTrue(DirLayout.KEYS.contains("week"))
    }

    // ---------- v1.4.3：跨年周归档 / MediaStore 相对路径修复 ----------

    @Test
    fun weekOf_crossYear_usesWeekYearSoSameWeekStaysTogether() {
        fun localNoon(year: Int, month: Int, day: Int): Long =
            java.util.Calendar.getInstance().apply {
                set(year, month, day, 12, 0, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis / 1000L

        val dec31 = localNoon(2026, java.util.Calendar.DECEMBER, 31)
        val jan1Next = localNoon(2027, java.util.Calendar.JANUARY, 1)
        val jan1Prev = localNoon(2026, java.util.Calendar.JANUARY, 1)
        // 2026-12-31（周四）和 2027-01-01（周五）是同一周，必须落到同一个周目录；
        // 之前用日历年 yyyy + ww 会分别变成 2026-W01 / 2027-W01，还会和 2026-01-01 的 2026-W01 撞目录
        assertEquals("2027-W01", Formats.weekOf(dec31))
        assertEquals(Formats.weekOf(dec31), Formats.weekOf(jan1Next))
        assertEquals("2026-W01", Formats.weekOf(jan1Prev))
        assertEquals(
            "学习群_123456/2027-W01",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.WEEK, "", dec31),
        )
    }

    @Test
    fun mediaStoreRelativePath_alwaysEndsWithSlash_andHandlesNested() {
        assertEquals("Download/QQ群文件抓取器/", Formats.mediaStoreRelativePath(""))
        assertEquals("Download/QQ群文件抓取器/", Formats.mediaStoreRelativePath("/"))
        assertEquals("Download/QQ群文件抓取器/学习群_1/文档/", Formats.mediaStoreRelativePath("学习群_1/文档"))
        assertEquals("Download/QQ群文件抓取器/学习群_1/文档/", Formats.mediaStoreRelativePath("/学习群_1/文档/"))
        assertEquals("Download/QQ群文件抓取器/学习群_1/", Formats.mediaStoreRelativePath("学习群_1/"))
    }

    // ---------- v1.4.9：截断不劈开 emoji 代理对 ----------

    @Test
    fun v149_truncation_neverSplitsEmojiSurrogatePairs() {
        // 79 个 a + emoji（占 2 个 char）：按 80 截断正好切在 emoji 的高位代理上 → 整个 emoji 丢掉，不能留半个
        val seg = Formats.pathSegment("a".repeat(79) + "😀" + "tail", "fb")
        assertEquals(79, seg.length)
        assertTrue(!Character.isHighSurrogate(seg.last()))

        val raw = "b".repeat(115) + "😀" + "c".repeat(10) + ".pdf"
        val file = Formats.fileName(raw, "fb")
        assertTrue(file.length <= 120)
        assertTrue(file.endsWith(".pdf"))
        assertTrue(file.dropLast(4).none { Character.isHighSurrogate(it) })

        val tpl = Formats.relativeDirTemplate(
            groupName = "学习群",
            groupCode = 1L,
            category = FileCategory.DOC,
            template = "x/" + "d".repeat(79) + "😀tail",
        )
        // 模板目录段同样不能出现落单的高位代理
        for (part in tpl.split('/')) {
            if (part.isNotEmpty()) assertTrue(!Character.isHighSurrogate(part.last()))
        }
    }

    // ---------- v1.5.0：按类型+上传者目录 / 新占位符 {星期} {下载次数} {MD5前8} ----------

    @Test
    fun v150_typeUploaderDirLayout_andEnumParsing() {
        assertEquals(
            "学习群_123456/文档/张三",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.TYPE_UPLOADER, "张三", 0),
        )
        assertEquals(
            "学习群_123456/视频/未知上传者",
            Formats.relativeDir("学习群", 123456, FileCategory.VIDEO, DirLayout.TYPE_UPLOADER, "  ", 0),
        )
        // 上传者名字里的非法字符会被清洗
        assertEquals(
            "学习群_123456/安装包/上传_者",
            Formats.relativeDir("学习群", 123456, FileCategory.APK, DirLayout.TYPE_UPLOADER, "上传/者", 0),
        )
        assertEquals(DirLayout.TYPE_UPLOADER, DirLayout.fromKey("type_uploader"))
        assertEquals("按类型+上传者", DirLayout.labelOf("type_uploader"))
        assertTrue(DirLayout.KEYS.contains("type_uploader"))
    }

    @Test
    fun v150_weekdayOf_and_md5Prefix() {
        val thu = java.time.LocalDateTime.of(2027, 1, 7, 12, 0)
            .toEpochSecond(java.time.ZoneOffset.ofHours(8))
        val fri = java.time.LocalDateTime.of(2027, 1, 8, 12, 0)
            .toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals("周四", Formats.weekdayOf(thu))
        assertEquals("周五", Formats.weekdayOf(fri))
        assertEquals("未知时间", Formats.weekdayOf(0L))
        assertEquals("未知时间", Formats.weekdayOf(-5L))
        assertEquals("a1b2c3d4", Formats.md5Prefix("  A1B2C3D4E5F6  "))
        assertEquals("无MD5", Formats.md5Prefix(""))
        assertEquals("无MD5", Formats.md5Prefix("   "))
    }

    @Test
    fun v150_templatePlaceholders_inFileNameAndDirTemplate() {
        val thu = java.time.LocalDateTime.of(2027, 1, 7, 12, 0)
            .toEpochSecond(java.time.ZoneOffset.ofHours(8))
        // 文件名模板：{星期} 北京时间、{下载次数} 负数按 0、{MD5前8} 取前 8 位小写
        assertEquals(
            "周四_7_a1b2c3d4_讲义.pdf",
            Formats.fileNameFromTemplate(
                "{星期}_{下载次数}_{MD5前8}_{原名}", "讲义.pdf",
                uploadTimeSec = thu, downloadTimes = 7, md5 = "A1B2C3D4E5",
            ),
        )
        // 小写 md5 占位也认；空 MD5 = 无MD5；下载次数负数按 0；上传时间未知 = 未知时间
        assertEquals(
            "未知时间_0_无MD5_讲义.pdf",
            Formats.fileNameFromTemplate(
                "{星期}_{下载次数}_{md5前8}_{原名}", "讲义.pdf",
                uploadTimeSec = 0L, downloadTimes = -3, md5 = "  ",
            ),
        )
        // 目录模板同步支持 3 个新占位符
        assertEquals(
            "学习群_123456/周四/7/a1b2c3d4",
            Formats.relativeDirTemplate(
                "学习群", 123456, FileCategory.DOC,
                uploadTimeSec = thu, template = "{星期}/{下载次数}/{MD5前8}", downloadTimes = 7, md5 = "A1B2C3D4E5",
            ),
        )
        // 默认参数：未知时间 / 0 次 / 无MD5
        assertEquals(
            "学习群_123456/未知时间/0/无MD5",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, template = "{星期}/{下载次数}/{MD5前8}"),
        )
        // relativeDir 选自定义目录时把下载次数/MD5 传到模板里
        assertEquals(
            "学习群_123456/周四/7/a1b2c3d4",
            Formats.relativeDir(
                "学习群", 123456, FileCategory.DOC, DirLayout.TEMPLATE,
                uploadTimeSec = thu, dirTemplate = "{星期}/{下载次数}/{MD5前8}",
                downloadTimes = 7, md5 = "A1B2C3D4E5",
            ),
        )
    }

// ---------- v1.6.0：按年月+类型目录结构 ----------

    @Test
    fun v160_monthTypeDirLayout_andEnumParsing() {
        assertEquals(
            "学习群_123456/2023-11/文档",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.MONTH_TYPE, uploadTimeSec = 1700000000L),
        )
        assertEquals(
            "学习群_123456/未知时间/视频",
            Formats.relativeDir("学习群", 123456, FileCategory.VIDEO, DirLayout.MONTH_TYPE, uploadTimeSec = 0L),
        )
        assertEquals(
            "学习群_123456/2023-11/图片",
            Formats.relativeDir("学习群", 123456, FileCategory.IMAGE, DirLayout.MONTH_TYPE, uploadTimeSec = 1700000000L),
        )
        assertEquals(DirLayout.MONTH_TYPE, DirLayout.fromKey("month_type"))
        assertEquals("按年月+类型", DirLayout.labelOf("month_type"))
        assertTrue(DirLayout.KEYS.contains("month_type"))
        assertEquals(DirLayout.CATEGORY, DirLayout.fromKey("month_type_bogus"))
    }


    // ---------- v1.7.0：按上传者+年月目录 ----------

    @Test
    fun v170_uploaderMonthDirLayout_andEnumParsing() {
        // 1700000000 = 2023-11-15 06:13:20 北京时间
        assertEquals(
            "学习群_123456/张三/2023-11",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.UPLOADER_MONTH, "张三", 1700000000L),
        )
        // 空上传者用「未知上传者」、上传时间缺失用「未知时间」；上传者/群名里的非法字符会被清洗
        assertEquals(
            "学习群_123456/未知上传者/未知时间",
            Formats.relativeDir("学习群", 123456, FileCategory.OTHER, DirLayout.UPLOADER_MONTH, "  ", 0L),
        )
        assertEquals(
            "学习_群_123456/上传_者/2023-11",
            Formats.relativeDir("学习/群", 123456, FileCategory.VIDEO, DirLayout.UPLOADER_MONTH, "上传/者", 1700000000L),
        )
        assertEquals(
            "学习群_123456/张三/2027-01",
            Formats.relativeDir("学习群", 123456, FileCategory.IMAGE, DirLayout.UPLOADER_MONTH, "张三", 1798761600L), // 2026-12-31 16:00 UTC = 2027-01-01 00:00 北京
        )
        assertEquals(DirLayout.UPLOADER_MONTH, DirLayout.fromKey("uploader_month"))
        assertEquals("按上传者+年月", DirLayout.labelOf("uploader_month"))
        assertTrue(DirLayout.KEYS.contains("uploader_month"))
        assertEquals(DirLayout.CATEGORY, DirLayout.fromKey("uploader_month_bogus"))
    }

    // ---------- v1.7.1：按上传星期目录 / NFKC 修复扩展名目录与模板 ----------

    @Test
    fun v171_dirLayout_weekday_andNfkcExtAndTemplate() {
        assertTrue(DirLayout.KEYS.contains("weekday"))
        assertEquals(DirLayout.WEEKDAY, DirLayout.fromKey("weekday"))
        assertEquals("按上传星期", DirLayout.labelOf("weekday"))
        assertEquals(33, DirLayout.KEYS.size) // v1.7.5 新增按类型+扩展名
        // 1700000000 = 北京时间 2023-11-15 14:13:20，周三
        assertEquals("周三", Formats.weekdayOf(1700000000L))
        assertEquals(
            "学习群_123456/周三",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.WEEKDAY, "", 1700000000L),
        )
        assertEquals(
            "学习群_123456/未知时间",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.WEEKDAY, "", 0L),
        )
        // NFKC 开启：全角点/全角字母的扩展名也能归到 pdf，不再错归「无后缀」
        assertEquals(
            "学习群_123456/无后缀",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.EXT, fileName = "报告．ＰＤＦ"),
        )
        assertEquals(
            "学习群_123456/pdf",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.EXT, fileName = "报告．ＰＤＦ", nfkc = true),
        )
        assertEquals(
            "学习群_123456/文档/模板目录/pdf",
            Formats.relativeDir(
                "学习群", 123456, FileCategory.DOC, DirLayout.TEMPLATE,
                fileName = "报告．ＰＤＦ", dirTemplate = "{分类}/模板目录/{扩展名}", nfkc = true,
            ),
        )
        assertEquals(
            "学习群_123456/文档/模板目录/无后缀",
            Formats.relativeDir(
                "学习群", 123456, FileCategory.DOC, DirLayout.TEMPLATE,
                fileName = "报告．ＰＤＦ", dirTemplate = "{分类}/模板目录/{扩展名}",
            ),
        )
    }

    // ---------- v1.7.2 修复：保存文件名模板 {基名}/{扩展名} 跟随 NFKC ----------

    @Test
    fun v172_fileNameFromTemplate_nfkcFullwidthDot() {
        val name = "报告．ＰＤＦ"
        // 关闭 NFKC 保持旧行为：全角点认不出扩展名
        assertEquals(name, Formats.fileNameFromTemplate("{基名}", name))
        // 开启 NFKC：{基名}/{扩展名} 按归一化后的名字提取；{原名} 仍保留原始文件名
        assertEquals("报告.pdf", Formats.fileNameFromTemplate("{基名}.{扩展名}", name, nfkc = true))
        assertEquals("报告_pdf_bak", Formats.fileNameFromTemplate("{基名}_{扩展名}_bak", name, nfkc = true))
        assertEquals("报告.pdf", Formats.fileNameFromTemplate("{基名}", name, nfkc = true))
        assertEquals("pdf", Formats.fileNameFromTemplate("{扩展名}", name, nfkc = true))
        assertEquals(name, Formats.fileNameFromTemplate("{原名}", name, nfkc = true))
    }


    // ---------- v1.7.3：目录结构「按扩展名+年月」 / 模板时间占位符 {年}{月}{日}{时} ----------

    @Test
    fun v173_dirLayout_extMonth_withNfkcAndUnknownTime() {
        assertTrue(DirLayout.KEYS.contains("ext_month"))
        assertEquals(33, DirLayout.KEYS.size)
        assertEquals(DirLayout.EXT_MONTH, DirLayout.fromKey("ext_month"))
        assertEquals("按扩展名+年月", DirLayout.labelOf("ext_month"))
        val t = 1700000000L
        assertEquals(
            "学习群_123456/pdf/${Formats.monthOf(t)}",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.EXT_MONTH, uploadTimeSec = t, fileName = "笔记.pdf"),
        )
        assertEquals(
            "学习群_123456/无后缀/${Formats.monthOf(t)}",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.EXT_MONTH, uploadTimeSec = t, fileName = "README"),
        )
        assertEquals(
            "学习群_123456/pdf/未知时间",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.EXT_MONTH, uploadTimeSec = 0L, fileName = "a.pdf"),
        )
        // NFKC 开启时全角点/全角字母也能归到 pdf，关闭时归「无后缀」
        assertEquals(
            "学习群_123456/pdf/${Formats.monthOf(t)}",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.EXT_MONTH, uploadTimeSec = t, fileName = "报告．ＰＤＦ", nfkc = true),
        )
        assertEquals(
            "学习群_123456/无后缀/${Formats.monthOf(t)}",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.EXT_MONTH, uploadTimeSec = t, fileName = "报告．ＰＤＦ"),
        )
    }

    @Test
    fun v173_timePlaceholders_inFileNameAndDirTemplate() {
        // 固定北京时间 2027-01-02 09:05（UTC+8）→ {时}=09；{年}/{月}/{日} 跟随 dateOf（与 {日期} 同一套本地时区口径）
        val t9 = java.time.LocalDateTime.of(2027, 1, 2, 9, 5).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals("09", Formats.hourOf(t9))
        val t18 = java.time.LocalDateTime.of(2027, 1, 2, 18, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals("18", Formats.hourOf(t18))
        val t0 = java.time.LocalDateTime.of(2027, 1, 2, 0, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals("00", Formats.hourOf(t0))
        val d = Formats.dateOf(t9)
        assertEquals(d.take(4), Formats.yearOf(t9))
        assertEquals(d.substring(5, 7), Formats.monthNumOf(t9))
        assertEquals(d.substring(8, 10), Formats.dayOf(t9))
        // 文件名模板：{年}-{月}-{日}_{时}
        assertEquals(
            "${d.take(4)}-${d.substring(5, 7)}-${d.substring(8, 10)}_09_笔记.pdf",
            Formats.fileNameFromTemplate("{年}-{月}-{日}_{时}_{原名}", "笔记.pdf", uploadTimeSec = t9),
        )
        // 目录模板：用 / 分层，占位符值各自成段
        assertEquals(
            "学习群_123456/${d.take(4)}/${d.substring(5, 7)}/${d.substring(8, 10)}/09",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = t9, template = "{年}/{月}/{日}/{时}"),
        )
        // 全角大括号也认
        assertEquals(
            "学习群_123456/${d.take(4)}/09",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = t9, template = "｛年｝/｛时｝"),
        )
        // 上传时间缺失：四个新占位符都返回「未知时间」
        assertEquals("未知时间", Formats.yearOf(0L))
        assertEquals("未知时间", Formats.monthNumOf(0L))
        assertEquals("未知时间", Formats.dayOf(0L))
        assertEquals("未知时间", Formats.hourOf(0L))
        assertEquals("未知时间", Formats.hourOf(-5L))
        assertEquals(
            "未知时间_未知时间_未知时间_未知时间_a.txt",
            Formats.fileNameFromTemplate("{年}_{月}_{日}_{时}_{原名}", "a.txt", uploadTimeSec = 0L),
        )
        assertEquals(
            "学习群_123456/未知时间/未知时间/未知时间/未知时间",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = 0L, template = "{年}/{月}/{日}/{时}"),
        )
        // 同一条模板里多个时间占位符互不干扰
        assertEquals(
            "学习群_123456/${d.take(4)}/$d",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = t9, template = "{年}/{日期}"),
        )
    }

    // ---------- v1.7.5：目录结构「按类型+扩展名」 / 模板占位符 {季度} ----------

    @Test
    fun v175_dirLayout_typeExt_withNfkcAndQuarterPlaceholder() {
        assertTrue(DirLayout.KEYS.contains("type_ext"))
        assertEquals(DirLayout.TYPE_EXT, DirLayout.fromKey("type_ext"))
        assertEquals("按类型+扩展名", DirLayout.labelOf("type_ext"))
        assertEquals(33, DirLayout.KEYS.size)
        fun epoch(y: Int, m: Int, d: Int) =
            java.time.LocalDateTime.of(y, m, d, 10, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        // 四个季度 + 季度边界（3 月 31 日仍是 Q1，4 月 1 日进入 Q2）
        assertEquals("Q1", Formats.quarterOf(epoch(2027, 1, 5)))
        assertEquals("Q1", Formats.quarterOf(epoch(2027, 3, 31)))
        assertEquals("Q2", Formats.quarterOf(epoch(2027, 4, 1)))
        assertEquals("Q3", Formats.quarterOf(epoch(2027, 7, 1)))
        val t = epoch(2027, 10, 20)
        assertEquals("Q4", Formats.quarterOf(t))
        assertEquals("未知时间", Formats.quarterOf(0L))

        assertEquals(
            "学习群_123456/文档/pdf",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.TYPE_EXT, fileName = "讲义.pdf"),
        )
        assertEquals(
            "学习群_123456/文档/无后缀",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.TYPE_EXT, fileName = "README"),
        )
        // NFKC 开启时全角点/全角字母归到 pdf，关闭时归无后缀
        assertEquals(
            "学习群_123456/文档/pdf",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.TYPE_EXT, fileName = "报告．ＰＤＦ", nfkc = true),
        )
        assertEquals(
            "学习群_123456/文档/无后缀",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.TYPE_EXT, fileName = "报告．ＰＤＦ"),
        )
        // {季度} 在目录模板和文件名模板里都生效；缺失为「未知时间」
        assertEquals(
            "学习群_123456/Q4/文档",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = t, template = "{季度}/{分类}"),
        )
        assertEquals(
            "Q4_讲义.pdf",
            Formats.fileNameFromTemplate("{季度}_{原名}", "讲义.pdf", uploadTimeSec = t),
        )
        assertEquals(
            "学习群_123456/未知时间",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = 0L, template = "{季度}"),
        )
        assertEquals(
            "未知时间_讲义.pdf",
            Formats.fileNameFromTemplate("{季度}_{原名}", "讲义.pdf", uploadTimeSec = 0L),
        )
        // 全角大括号也认
        assertEquals(
            "学习群_123456/Q4",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = t, template = "｛季度｝"),
        )
    }

    // ---------- v1.7.7：按年份目录 / {周} 占位符 ----------

    @Test
    fun v177_yearLayout_andWeekPlaceholder() {
        val t = java.time.LocalDateTime.of(2027, 1, 7, 12, 0).toEpochSecond(java.time.ZoneOffset.UTC)
        assertEquals("2027", Formats.yearOf(t))
        assertEquals("2027-W02", Formats.weekOf(t))
        assertEquals("学习群_123456/2027", Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.YEAR, uploadTimeSec = t))
        assertEquals("学习群_123456/未知时间", Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.YEAR, uploadTimeSec = 0L))
        assertEquals(DirLayout.YEAR, DirLayout.fromKey("year"))
        assertEquals("按年份", DirLayout.labelOf("year"))
        assertTrue(DirLayout.KEYS.contains("year"))
        // {周} 在目录模板和文件名模板里都生效；缺失为「未知时间」
        assertEquals(
            "学习群_123456/2027-W02/文档",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = t, template = "{周}/{分类}"),
        )
        assertEquals(
            "2027-W02_讲义.pdf",
            Formats.fileNameFromTemplate("{周}_{原名}", "讲义.pdf", uploadTimeSec = t),
        )
        assertEquals(
            "学习群_123456/未知时间",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = 0L, template = "{周}"),
        )
        assertEquals(
            "未知时间_讲义.pdf",
            Formats.fileNameFromTemplate("{周}_{原名}", "讲义.pdf", uploadTimeSec = 0L),
        )
        // 全角大括号也认
        assertEquals(
            "学习群_123456/2027-W02",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = t, template = "｛周｝"),
        )
    }

    // ---------- v1.7.8：按年份+类型目录 / {月日} 占位符 ----------

    @Test
    fun v178_yearTypeLayout_andMonthDayPlaceholder() {
        val t = java.time.LocalDateTime.of(2027, 1, 7, 12, 0).toEpochSecond(java.time.ZoneOffset.UTC)
        val md = Formats.monthDayOf(t)
        assertTrue(Regex("\\d{2}-\\d{2}").matches(md))
        assertEquals(Formats.dateOf(t).substring(5, 10), md)
        assertEquals("未知时间", Formats.monthDayOf(0L))
        // 按年份+类型：<群名_群号>/<yyyy>/<类型>
        assertEquals("学习群_123456/2027/文档", Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.YEAR_TYPE, uploadTimeSec = t))
        assertEquals("学习群_123456/未知时间/文档", Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.YEAR_TYPE, uploadTimeSec = 0L))
        assertEquals("学习群_123456/2027/其他", Formats.relativeDir("学习群", 123456, FileCategory.OTHER, DirLayout.YEAR_TYPE, uploadTimeSec = t))
        assertEquals(DirLayout.YEAR_TYPE, DirLayout.fromKey("year_type"))
        assertEquals("按年份+类型", DirLayout.labelOf("year_type"))
        assertTrue(DirLayout.KEYS.contains("year_type"))
        // {月日} 在目录模板和文件名模板里都生效
        assertEquals(
            "学习群_123456/$md/文档",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = t, template = "{月日}/{分类}"),
        )
        assertEquals(
            "${md}_讲义.pdf",
            Formats.fileNameFromTemplate("{月日}_{原名}", "讲义.pdf", uploadTimeSec = t),
        )
        assertEquals("学习群_123456/未知时间", Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = 0L, template = "{月日}"))
        assertEquals("未知时间_讲义.pdf", Formats.fileNameFromTemplate("{月日}_{原名}", "讲义.pdf", uploadTimeSec = 0L))
        // 全角大括号也认
        assertEquals("学习群_123456/$md", Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = t, template = "｛月日｝"))
    }

    // ---------- v1.7.10：按上传者+类型目录 / {时分} 占位符 ----------

    @Test
    fun v1710_uploaderTypeLayout_andHourMinutePlaceholder() {
        assertTrue(DirLayout.KEYS.contains("uploader_type"))
        assertEquals(DirLayout.UPLOADER_TYPE, DirLayout.fromKey("uploader_type"))
        assertEquals("按上传者+类型", DirLayout.labelOf("uploader_type"))
        // 按上传者+类型：<群名_群号>/<上传者>/<类型>；空上传者用「未知上传者」
        assertEquals(
            "学习群_123456/张三/文档",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.UPLOADER_TYPE, uploader = "张三", uploadTimeSec = 1700000000L),
        )
        assertEquals(
            "学习群_123456/未知上传者/其他",
            Formats.relativeDir("学习群", 123456, FileCategory.OTHER, DirLayout.UPLOADER_TYPE, uploader = "  "),
        )
        assertEquals(
            "学习_群_123456/上传_者/视频",
            Formats.relativeDir("学习/群", 123456, FileCategory.VIDEO, DirLayout.UPLOADER_TYPE, "上传/者", 1700000000L),
        )
        // 1700000000 = 北京时间 2023-11-15 06:13:20 → 时分 06-13
        assertEquals("06-13", Formats.hourMinuteOf(1700000000L))
        assertEquals("未知时间", Formats.hourMinuteOf(0L))
        assertEquals(
            "学习群_123456/06-13/文档",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = 1700000000L, template = "{时分}/{分类}"),
        )
        assertEquals(
            "06-13_讲义.pdf",
            Formats.fileNameFromTemplate("{时分}_{原名}", "讲义.pdf", uploadTimeSec = 1700000000L),
        )
        assertEquals("学习群_123456/未知时间", Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = 0L, template = "{时分}"))
        assertEquals("未知时间_讲义.pdf", Formats.fileNameFromTemplate("{时分}_{原名}", "讲义.pdf", uploadTimeSec = 0L))
        assertEquals("学习群_123456/06-13", Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, uploadTimeSec = 1700000000L, template = "｛时分｝"))
        // 零点边界：北京时间 2027-01-02 00:05 → 00-05
        val t = java.time.LocalDateTime.of(2027, 1, 2, 0, 5).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals("00-05", Formats.hourMinuteOf(t))
    }

    // ---------- v1.7.12：目录结构「按上传者+年份」 / 模板占位符 {大小} ----------

    @Test
    fun v1712_dirLayout_uploaderYear_andSizePlaceholder() {
        assertTrue(DirLayout.KEYS.contains("uploader_year"))
        assertEquals(DirLayout.UPLOADER_YEAR, DirLayout.fromKey("uploader_year"))
        assertEquals("按上传者+年份", DirLayout.labelOf("uploader_year"))
        assertEquals(33, DirLayout.KEYS.size)
        val t = java.time.LocalDateTime.of(2023, 11, 15, 6, 13).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(
            "学习群_123456/张三/2023",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.UPLOADER_YEAR, "张三", t),
        )
        assertEquals(
            "学习群_123456/未知上传者/未知时间",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.UPLOADER_YEAR, "  ", 0L),
        )
        assertEquals(
            "学习_群_123456/上传_者/2023",
            Formats.relativeDir("学习/群", 123456, FileCategory.VIDEO, DirLayout.UPLOADER_YEAR, "上传/者", t),
        )
        // {大小} 目录模板：按格式化后的文件大小（1.50 KB / 0 B）作为单个路径片段
        assertEquals(
            "学习群_123456/1.50 KB/文档",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, sizeBytes = 1536L, template = "{大小}/{分类}"),
        )
        assertEquals(
            "学习群_123456/0 B",
            Formats.relativeDirTemplate("学习群", 123456, FileCategory.DOC, sizeBytes = 0L, template = "｛大小｝"),
        )
        // {大小} 文件名模板
        assertEquals(
            "1.50 KB_讲义.pdf",
            Formats.fileNameFromTemplate("{大小}_{原名}", "讲义.pdf", sizeBytes = 1536L),
        )
        assertEquals(
            "0 B_讲义.pdf",
            Formats.fileNameFromTemplate("{大小}_{原名}", "讲义.pdf", sizeBytes = 0L),
        )
        assertEquals(
            "1.00 MB.pdf",
            Formats.fileNameFromTemplate("{大小}", "讲义.pdf", sizeBytes = 1024L * 1024L),
        )
        // {大小档} 旧占位符不受影响
        assertEquals(
            "1-10MB_讲义.pdf",
            Formats.fileNameFromTemplate("{大小档}_{原名}", "讲义.pdf", sizeBytes = 2L * 1024L * 1024L),
        )
        assertEquals(
            "2.00 MB",
            Formats.size(2L * 1024L * 1024L),
        )
    }

    // ---------- v1.7.14：目录结构「按上传者+扩展名」 / 文件名模板补零序号 {序号2/3/4} ----------

    @Test
    fun v1714_dirLayout_uploaderExt() {
        assertTrue(DirLayout.KEYS.contains("uploader_ext"))
        assertEquals(DirLayout.UPLOADER_EXT, DirLayout.fromKey("uploader_ext"))
        assertEquals(DirLayout.UPLOADER_EXT, DirLayout.fromKey(" uploader_ext "))
        assertEquals("按上传者+扩展名", DirLayout.labelOf("uploader_ext"))
        assertEquals(33, DirLayout.KEYS.size)
        val t = java.time.LocalDateTime.of(2023, 11, 15, 6, 13).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(
            "学习群_123456/张三/pdf",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.UPLOADER_EXT, "张三", t, "讲义.PDF"),
        )
        // 无后缀放「无后缀」；空上传者放「未知上传者」
        assertEquals(
            "学习群_123456/未知上传者/无后缀",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.UPLOADER_EXT, "  ", t, "README"),
        )
        // 非法字符替换；扩展名全角先归一（nfkc=true）再小写
        assertEquals(
            "学习_群_123456/上传_者/pdf",
            Formats.relativeDir("学习/群", 123456, FileCategory.VIDEO, DirLayout.UPLOADER_EXT, "上传/者", t, "讲义．ＰＤＦ", nfkc = true),
        )
        assertEquals(
            "学习群_123456/张三/无后缀",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.UPLOADER_EXT, "张三", t, "  "),
        )
        assertEquals(33, DirLayout.values().size)
    }

    @Test
    fun v1714_fileNameTemplate_paddedSequenceTokens() {
        assertEquals("01_讲义.pdf", Formats.fileNameFromTemplate("{序号2}_{原名}", "讲义.pdf", index = 1))
        assertEquals("09_讲义.pdf", Formats.fileNameFromTemplate("{序号2}_{原名}", "讲义.pdf", index = 9))
        assertEquals("10_讲义.pdf", Formats.fileNameFromTemplate("{序号2}_{原名}", "讲义.pdf", index = 10))
        assertEquals("99_讲义.pdf", Formats.fileNameFromTemplate("{序号2}_{原名}", "讲义.pdf", index = 99))
        // 超过补零位数：原样输出，不截断
        assertEquals("100_讲义.pdf", Formats.fileNameFromTemplate("{序号2}_{原名}", "讲义.pdf", index = 100))
        assertEquals("001_讲义.pdf", Formats.fileNameFromTemplate("{序号3}_{原名}", "讲义.pdf", index = 1))
        assertEquals("012_讲义.pdf", Formats.fileNameFromTemplate("{序号3}_{原名}", "讲义.pdf", index = 12))
        assertEquals("1000_讲义.pdf", Formats.fileNameFromTemplate("{序号3}_{原名}", "讲义.pdf", index = 1000))
        assertEquals("0007_讲义.pdf", Formats.fileNameFromTemplate("{序号4}_{原名}", "讲义.pdf", index = 7))
        assertEquals("0001_讲义.pdf", Formats.fileNameFromTemplate("{序号4}_{原名}", "讲义.pdf", index = 0))
        // 老的 {序号} 不受影响（不补零）；全角大括号也认
        assertEquals("7_讲义.pdf", Formats.fileNameFromTemplate("{序号}_{原名}", "讲义.pdf", index = 7))
        assertEquals("03_讲义.pdf", Formats.fileNameFromTemplate("｛序号2｝_｛原名｝", "讲义.pdf", index = 3))
        // 组合模板：补零序号 + 其他占位符 + 自动补原扩展名（模板里没写 {原名}/{扩展名}）
        assertEquals("03_学习群_讲义.pdf", Formats.fileNameFromTemplate("{序号2}_{群名}_{基名}", "讲义.pdf", "学习群", 1L, "", 0L, 3))
        assertEquals("004 讲义.pdf", Formats.fileNameFromTemplate("{序号3} {基名}", "讲义.pdf", index = 4))
        // 不存在的占位符原样保留（不会被误识别成 {序号} + 2）
        assertEquals("{序号5}_讲义.pdf", Formats.fileNameFromTemplate("{序号5}_{原名}", "讲义.pdf", index = 2))
    }

// ---------- v1.7.16：目录结构「按年月+扩展名」 ----------

    @Test
    fun v1716_dirLayout_monthExt() {
        assertTrue(DirLayout.KEYS.contains("month_ext"))
        assertEquals(DirLayout.MONTH_EXT, DirLayout.fromKey("month_ext"))
        assertEquals(DirLayout.MONTH_EXT, DirLayout.fromKey(" month_ext "))
        assertEquals("按年月+扩展名", DirLayout.labelOf("month_ext"))
        assertEquals(33, DirLayout.KEYS.size)
        val t = java.time.LocalDateTime.of(2023, 11, 15, 6, 13).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(
            "学习群_123456/2023-11/pdf",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.MONTH_EXT, "张三", t, "讲义.PDF"),
        )
        // 无后缀放「无后缀」；时间缺失放「未知时间」
        assertEquals(
            "学习群_123456/2023-11/无后缀",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.MONTH_EXT, "", t, "README"),
        )
        assertEquals(
            "学习群_123456/未知时间/txt",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.MONTH_EXT, "", 0L, "a.txt"),
        )
        // 非法字符替换；全角扩展名 NFKC 归一后小写
        assertEquals(
            "学习_群_123456/2023-11/pdf",
            Formats.relativeDir("学习/群", 123456, FileCategory.VIDEO, DirLayout.MONTH_EXT, "", t, "讲义．ＰＤＦ", nfkc = true),
        )
        assertEquals(33, DirLayout.values().size)
    }

    // ---------- v1.7.18：目录结构「按大小档+扩展名」 ----------

    @Test
    fun v1718_dirLayout_sizeExt() {
        assertTrue(DirLayout.KEYS.contains("size_ext"))
        assertEquals(DirLayout.SIZE_EXT, DirLayout.fromKey("size_ext"))
        assertEquals(DirLayout.SIZE_EXT, DirLayout.fromKey(" size_ext "))
        assertEquals("按大小档+扩展名", DirLayout.labelOf("size_ext"))
        assertEquals(33, DirLayout.KEYS.size)
        assertEquals(33, DirLayout.values().size)
        val mb = 1024L * 1024L
        val t = java.time.LocalDateTime.of(2023, 11, 15, 6, 13).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(
            "学习群_123456/1-10MB/pdf",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.SIZE_EXT, "张三", t, "讲义.PDF", 2 * mb),
        )
        // 无后缀放「无后缀」；大小按分档边界（0 / 10MB / 100MB）
        assertEquals(
            "学习群_123456/小于1MB/无后缀",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.SIZE_EXT, "", t, "README", 0L),
        )
        assertEquals(
            "学习群_123456/10-100MB/mp4",
            Formats.relativeDir("学习群", 123456, FileCategory.VIDEO, DirLayout.SIZE_EXT, "", t, "课程.MP4", 10 * mb),
        )
        assertEquals(
            "学习群_123456/100MB以上/7z",
            Formats.relativeDir("学习群", 123456, FileCategory.ARCHIVE, DirLayout.SIZE_EXT, "", t, "包.7Z", 100 * mb),
        )
        // 非法字符清洗；全角扩展名 NFKC 归一后小写
        assertEquals(
            "学习_群_123456/1-10MB/pdf",
            Formats.relativeDir("学习/群", 123456, FileCategory.VIDEO, DirLayout.SIZE_EXT, "", t, "讲义．ＰＤＦ", 3 * mb, nfkc = true),
        )
    }

    // ---------- v1.7.19：目录结构「按年份+扩展名」 ----------

    @Test
    fun v1719_dirLayout_yearExt() {
        assertTrue(DirLayout.KEYS.contains("year_ext"))
        assertEquals(DirLayout.YEAR_EXT, DirLayout.fromKey("year_ext"))
        assertEquals(DirLayout.YEAR_EXT, DirLayout.fromKey(" year_ext "))
        assertEquals("按年份+扩展名", DirLayout.labelOf("year_ext"))
        assertEquals(33, DirLayout.KEYS.size)
        assertEquals(33, DirLayout.values().size)
        val t = java.time.LocalDateTime.of(2023, 11, 15, 6, 13).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(
            "学习群_123456/2023/pdf",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.YEAR_EXT, "张三", t, "讲义.PDF", 2L),
        )
        // 无扩展名放「无后缀」；上传时间缺失用「未知时间」
        assertEquals(
            "学习群_123456/2023/无后缀",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.YEAR_EXT, "", t, "README", 0L),
        )
        assertEquals(
            "学习群_123456/未知时间/txt",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.YEAR_EXT, "", 0L, "a.txt"),
        )
        // 非法字符清洗；全角扩展名 NFKC 归一后小写
        assertEquals(
            "学习_群_123456/2023/pdf",
            Formats.relativeDir("学习/群", 123456, FileCategory.VIDEO, DirLayout.YEAR_EXT, "", t, "讲义．ＰＤＦ", 1L, nfkc = true),
        )
    }

    // ---------- v1.7.21：目录结构「按年份+月份+扩展名」 ----------

    @Test
    fun v1721_dirLayout_yearMonthExt() {
        assertTrue(DirLayout.KEYS.contains("year_month_ext"))
        assertEquals(DirLayout.YEAR_MONTH_EXT, DirLayout.fromKey("year_month_ext"))
        assertEquals(DirLayout.YEAR_MONTH_EXT, DirLayout.fromKey(" year_month_ext "))
        assertEquals("按年份+月份+扩展名", DirLayout.labelOf("year_month_ext"))
        assertEquals(33, DirLayout.KEYS.size)
        assertEquals(33, DirLayout.values().size)
        val t = java.time.LocalDateTime.of(2023, 11, 15, 6, 13).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(
            "学习群_123456/2023/2023-11/pdf",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.YEAR_MONTH_EXT, "张三", t, "讲义.PDF", 2L),
        )
        // 无扩展名放「无后缀」；上传时间缺失年份和月份都用「未知时间」
        assertEquals(
            "学习群_123456/2023/2023-11/无后缀",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.YEAR_MONTH_EXT, "", t, "README", 0L),
        )
        assertEquals(
            "学习群_123456/未知时间/未知时间/txt",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.YEAR_MONTH_EXT, "", 0L, "a.txt"),
        )
        // 非法字符清洗；全角扩展名 NFKC 归一后小写
        assertEquals(
            "学习_群_123456/2023/2023-11/pdf",
            Formats.relativeDir("学习/群", 123456, FileCategory.VIDEO, DirLayout.YEAR_MONTH_EXT, "", t, "讲义．ＰＤＦ", 1L, nfkc = true),
        )
    }

    @Test
    fun v1723_typeMonthLayout_dirAndLabel() {
        assertEquals(DirLayout.TYPE_MONTH, DirLayout.fromKey("type_month"))
        assertEquals(DirLayout.TYPE_MONTH, DirLayout.fromKey(" type_month "))
        assertEquals("按类型+年月", DirLayout.labelOf("type_month"))
        val t = java.time.LocalDateTime.of(2024, 5, 20, 12, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(
            "学习群_123456/文档/2024-05",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.TYPE_MONTH, "张三", t, "讲义.PDF", 2L),
        )
        assertEquals(
            "学习群_123456/视频/2024-05",
            Formats.relativeDir("学习群", 123456, FileCategory.VIDEO, DirLayout.TYPE_MONTH, "", t, "录屏.mp4", 1L),
        )
        // 上传时间缺失归「未知时间」；群名/类型片段照常清洗
        assertEquals(
            "学习_群_123456/文档/未知时间",
            Formats.relativeDir("学习/群", 123456, FileCategory.DOC, DirLayout.TYPE_MONTH, "", 0L, "a.txt"),
        )
    }

    @Test
    fun v1724_typeSizeLayout_dirAndLabel() {
        assertTrue(DirLayout.KEYS.contains("type_size"))
        assertEquals(DirLayout.TYPE_SIZE, DirLayout.fromKey("type_size"))
        assertEquals(DirLayout.TYPE_SIZE, DirLayout.fromKey(" type_size "))
        assertEquals("按类型+大小档", DirLayout.labelOf("type_size"))
        assertEquals(33, DirLayout.KEYS.size)
        assertEquals(33, DirLayout.values().size)
        val mb = 1024L * 1024L
        val t = java.time.LocalDateTime.of(2024, 5, 20, 12, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        // 类型段在前、大小档在后；四档口径同 Formats.sizeBucket
        assertEquals(
            "学习群_123456/文档/小于1MB",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.TYPE_SIZE, "张三", t, "讲义.PDF", mb - 1),
        )
        assertEquals(
            "学习群_123456/视频/1-10MB",
            Formats.relativeDir("学习群", 123456, FileCategory.VIDEO, DirLayout.TYPE_SIZE, "", 0L, "录屏.mp4", mb),
        )
        assertEquals(
            "学习群_123456/文档/10-100MB",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.TYPE_SIZE, "", t, "合集.pdf", 50 * mb),
        )
        assertEquals(
            "学习群_123456/压缩包/100MB以上",
            Formats.relativeDir("学习群", 123456, FileCategory.ARCHIVE, DirLayout.TYPE_SIZE, "", t, "资料.zip", 100 * mb),
        )
        // 负数大小按 0 归「小于1MB」；群名 / 类型片段照常清洗
        assertEquals(
            "学习_群_123456/其他/小于1MB",
            Formats.relativeDir("学习/群", 123456, FileCategory.OTHER, DirLayout.TYPE_SIZE, "", t, "a.bin", -5L),
        )
    }

    @Test
    fun v1725_sizeTypeLayout_dirAndLabel() {
        assertTrue(DirLayout.KEYS.contains("size_type"))
        assertEquals(DirLayout.SIZE_TYPE, DirLayout.fromKey("size_type"))
        assertEquals(DirLayout.SIZE_TYPE, DirLayout.fromKey(" size_type "))
        assertEquals("按大小档+类型", DirLayout.labelOf("size_type"))
        assertEquals(33, DirLayout.KEYS.size)
        assertEquals(33, DirLayout.values().size)
        val mb = 1024L * 1024L
        val t = java.time.LocalDateTime.of(2024, 5, 20, 12, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        // 大小档段在前、类型段在后；四档口径同 Formats.sizeBucket
        assertEquals(
            "学习群_123456/小于1MB/文档",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.SIZE_TYPE, "张三", t, "讲义.PDF", mb - 1),
        )
        assertEquals(
            "学习群_123456/1-10MB/视频",
            Formats.relativeDir("学习群", 123456, FileCategory.VIDEO, DirLayout.SIZE_TYPE, "", 0L, "录屏.mp4", mb),
        )
        assertEquals(
            "学习群_123456/10-100MB/文档",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.SIZE_TYPE, "", t, "合集.pdf", 50 * mb),
        )
        assertEquals(
            "学习群_123456/100MB以上/压缩包",
            Formats.relativeDir("学习群", 123456, FileCategory.ARCHIVE, DirLayout.SIZE_TYPE, "", t, "资料.zip", 100 * mb),
        )
        // 负数大小按 0 归「小于1MB」；群名 / 类型片段照常清洗
        assertEquals(
            "学习_群_123456/小于1MB/其他",
            Formats.relativeDir("学习/群", 123456, FileCategory.OTHER, DirLayout.SIZE_TYPE, "", t, "a.bin", -5L),
        )
    }


    @Test
    fun v1727_monthSizeLayout_dirAndLabel() {
        assertTrue(DirLayout.KEYS.contains("month_size"))
        assertEquals(DirLayout.MONTH_SIZE, DirLayout.fromKey("month_size"))
        assertEquals(DirLayout.MONTH_SIZE, DirLayout.fromKey(" month_size "))
        assertEquals("按年月+大小档", DirLayout.labelOf("month_size"))
        assertEquals(33, DirLayout.KEYS.size)
        assertEquals(33, DirLayout.values().size)
        val mb = 1024L * 1024L
        val t = java.time.LocalDateTime.of(2024, 5, 20, 12, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(
            "学习群_123456/2024-05/小于1MB",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.MONTH_SIZE, "张三", t, "讲义.PDF", mb - 1),
        )
        assertEquals(
            "学习群_123456/2024-05/1-10MB",
            Formats.relativeDir("学习群", 123456, FileCategory.VIDEO, DirLayout.MONTH_SIZE, "", t, "录屏.mp4", mb),
        )
        assertEquals(
            "学习群_123456/2024-05/10-100MB",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.MONTH_SIZE, "", t, "合集.pdf", 50 * mb),
        )
        assertEquals(
            "学习群_123456/2024-05/100MB以上",
            Formats.relativeDir("学习群", 123456, FileCategory.ARCHIVE, DirLayout.MONTH_SIZE, "", t, "资料.zip", 100 * mb),
        )
        // 上传时间缺失归「未知时间」；负数大小按 0 归「小于1MB」；群名片段照常清洗
        assertEquals(
            "学习_群_123456/未知时间/小于1MB",
            Formats.relativeDir("学习/群", 123456, FileCategory.OTHER, DirLayout.MONTH_SIZE, "", 0L, "a.bin", -5L),
        )
    }

    @Test
    fun v1729_weekdayTypeLayout_dirAndLabel() {
        assertTrue(DirLayout.KEYS.contains("weekday_type"))
        assertEquals(DirLayout.WEEKDAY_TYPE, DirLayout.fromKey("weekday_type"))
        assertEquals(DirLayout.WEEKDAY_TYPE, DirLayout.fromKey(" weekday_type "))
        assertEquals("按上传星期+类型", DirLayout.labelOf("weekday_type"))
        assertEquals(33, DirLayout.KEYS.size)
        assertEquals(33, DirLayout.values().size)
        val mon = java.time.LocalDateTime.of(2024, 5, 20, 12, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(
            "学习群_123456/周一/文档",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.WEEKDAY_TYPE, "张三", mon, "讲义.PDF", 10),
        )
        assertEquals(
            "学习群_123456/周一/图片",
            Formats.relativeDir("学习群", 123456, FileCategory.IMAGE, DirLayout.WEEKDAY_TYPE, "", mon, "照片.jpg", 10),
        )
        // 上传时间缺失归「未知时间」；群名 / 类型片段照常清洗
        assertEquals(
            "学习_群_123456/未知时间/其他",
            Formats.relativeDir("学习/群", 123456, FileCategory.OTHER, DirLayout.WEEKDAY_TYPE, "", 0L, "a.bin", -5L),
        )
    }

    @Test
    fun v1731_uploaderWeekdayLayout_dirAndLabel() {
        assertTrue(DirLayout.KEYS.contains("uploader_weekday"))
        assertEquals(DirLayout.UPLOADER_WEEKDAY, DirLayout.fromKey("uploader_weekday"))
        assertEquals(DirLayout.UPLOADER_WEEKDAY, DirLayout.fromKey(" uploader_weekday "))
        assertEquals("按上传者+星期", DirLayout.labelOf("uploader_weekday"))
        assertEquals(33, DirLayout.KEYS.size)
        assertEquals(33, DirLayout.values().size)
        val mon = java.time.LocalDateTime.of(2024, 5, 20, 12, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(
            "学习群_123456/张三/周一",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.UPLOADER_WEEKDAY, "张三", mon, "讲义.PDF", 10),
        )
        assertEquals(
            "学习_群_123456/张_三/周一",
            Formats.relativeDir("学习/群", 123456, FileCategory.DOC, DirLayout.UPLOADER_WEEKDAY, "张/三", mon, "a.pdf", 10),
        )
        // 空上传者用「未知上传者」；上传时间缺失归「未知时间」
        assertEquals(
            "学习群_123456/未知上传者/未知时间",
            Formats.relativeDir("学习群", 123456, FileCategory.OTHER, DirLayout.UPLOADER_WEEKDAY, "", 0L, "a.bin", 10),
        )
    }

    @Test
    fun v1735_extSizeLayout_dirAndLabel() {
        assertTrue(DirLayout.KEYS.contains("ext_size"))
        assertEquals(DirLayout.EXT_SIZE, DirLayout.fromKey("ext_size"))
        assertEquals(DirLayout.EXT_SIZE, DirLayout.fromKey(" ext_size "))
        assertEquals("按扩展名+大小档", DirLayout.labelOf("ext_size"))
        assertEquals(33, DirLayout.KEYS.size)
        assertEquals(33, DirLayout.values().size)
        val mb = 1024L * 1024L
        assertEquals(
            "学习群_123456/pdf/1-10MB",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.EXT_SIZE, "张三", 0L, "讲义.PDF", mb),
        )
        assertEquals(
            "学习群_123456/无后缀/小于1MB",
            Formats.relativeDir("学习群", 123456, FileCategory.OTHER, DirLayout.EXT_SIZE, "", 0L, "README", 10),
        )
        assertEquals(
            "学习_群_123456/zip/10-100MB",
            Formats.relativeDir("学习/群", 123456, FileCategory.ARCHIVE, DirLayout.EXT_SIZE, "", 0L, "资料.ZIP", 50 * mb),
        )
        // 负数大小按 0 归「小于1MB」
        assertEquals(
            "学习群_123456/bin/小于1MB",
            Formats.relativeDir("学习群", 123456, FileCategory.OTHER, DirLayout.EXT_SIZE, "", 0L, "a.bin", -5L),
        )
        // NFKC 开关：全角点/全角字母先归一再取扩展名
        assertEquals(
            "学习群_123456/无后缀/1-10MB",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.EXT_SIZE, "", 0L, "报告．ＰＤＦ", mb, nfkc = false),
        )
        assertEquals(
            "学习群_123456/pdf/1-10MB",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.EXT_SIZE, "", 0L, "报告．ＰＤＦ", mb, nfkc = true),
        )
    }

    @Test
    fun v1733_sizeWeekdayLayout_dirAndLabel() {
        assertTrue(DirLayout.KEYS.contains("size_weekday"))
        assertEquals(DirLayout.SIZE_WEEKDAY, DirLayout.fromKey("size_weekday"))
        assertEquals(DirLayout.SIZE_WEEKDAY, DirLayout.fromKey(" size_weekday "))
        assertEquals("按大小档+星期", DirLayout.labelOf("size_weekday"))
        assertEquals(33, DirLayout.KEYS.size)
        assertEquals(33, DirLayout.values().size)
        val mon = java.time.LocalDateTime.of(2024, 5, 20, 12, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        val mb = 1024L * 1024L
        assertEquals(
            "学习群_123456/1-10MB/周一",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.SIZE_WEEKDAY, "张三", mon, "讲义.PDF", mb),
        )
        // 负数大小按 0 归「小于1MB」；上传时间缺失归「未知时间」；群名清洗
        assertEquals(
            "学习_群_123456/小于1MB/未知时间",
            Formats.relativeDir("学习/群", 123456, FileCategory.OTHER, DirLayout.SIZE_WEEKDAY, "", 0L, "a.bin", -5L),
        )
    }

    @Test
    fun v1737_typeWeekdayLayout_dirAndLabel() {
        assertTrue(DirLayout.KEYS.contains("type_weekday"))
        assertEquals(DirLayout.TYPE_WEEKDAY, DirLayout.fromKey("type_weekday"))
        assertEquals(DirLayout.TYPE_WEEKDAY, DirLayout.fromKey(" type_weekday "))
        assertEquals("按类型+星期", DirLayout.labelOf("type_weekday"))
        assertEquals(33, DirLayout.KEYS.size)
        assertEquals(33, DirLayout.values().size)
        val mon = java.time.LocalDateTime.of(2024, 5, 20, 12, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(
            "学习群_123456/文档/周一",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.TYPE_WEEKDAY, "张三", mon, "讲义.PDF", 1024L),
        )
        // 上传时间缺失归「未知时间」；群名清洗；类型用中文标签
        assertEquals(
            "学习_群_123456/其他/未知时间",
            Formats.relativeDir("学习/群", 123456, FileCategory.OTHER, DirLayout.TYPE_WEEKDAY, "", 0L, "README", 1L),
        )
        // 北京时间跨天：UTC 周日 16:30 = 北京时间周一 00:30
        val utcSunday = java.time.LocalDateTime.of(2026, 1, 4, 16, 30).toEpochSecond(java.time.ZoneOffset.UTC)
        assertEquals(
            "学习群_123456/图片/周一",
            Formats.relativeDir("学习群", 123456, FileCategory.IMAGE, DirLayout.TYPE_WEEKDAY, "", utcSunday, "a.png", 1L),
        )
    }

    @Test
    fun v1737_beijingMonthOf_boundariesAndUnknown() {
        fun ts(y: Int, mo: Int, d: Int, h: Int, mi: Int) =
            java.time.LocalDateTime.of(y, mo, d, h, mi).toEpochSecond(java.time.ZoneOffset.UTC)
        // 北京时间中午
        assertEquals("2026-01", Formats.beijingMonthOf(ts(2026, 1, 15, 4, 0)))
        // UTC 1 月 31 日 15:30 = 北京 1 月 31 日 23:30，仍是 2026-01
        assertEquals("2026-01", Formats.beijingMonthOf(ts(2026, 1, 31, 15, 30)))
        // UTC 1 月 31 日 16:30 = 北京 2 月 1 日 00:30，跨月到 2026-02
        assertEquals("2026-02", Formats.beijingMonthOf(ts(2026, 1, 31, 16, 30)))
        // 跨年：UTC 12 月 31 日 16:30 = 北京次年 1 月 1 日 00:30
        assertEquals("2027-01", Formats.beijingMonthOf(ts(2026, 12, 31, 16, 30)))
        assertEquals("未知时间", Formats.beijingMonthOf(0L))
        assertEquals("未知时间", Formats.beijingMonthOf(-1L))
        assertEquals("未知时间", Formats.beijingMonthOf(Long.MIN_VALUE))
        assertEquals("未知时间", Formats.beijingMonthOf(Long.MAX_VALUE))
    }

    @Test
    fun v1739_extWeekdayLayout_dirAndLabel() {
        assertTrue(DirLayout.KEYS.contains("ext_weekday"))
        assertEquals(DirLayout.EXT_WEEKDAY, DirLayout.fromKey("ext_weekday"))
        assertEquals(DirLayout.EXT_WEEKDAY, DirLayout.fromKey(" ext_weekday "))
        assertEquals("按扩展名+星期", DirLayout.labelOf("ext_weekday"))
        assertEquals(33, DirLayout.KEYS.size)
        assertEquals(33, DirLayout.values().size)
        val mon = java.time.LocalDateTime.of(2024, 5, 20, 12, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(
            "学习群_123456/pdf/周一",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.EXT_WEEKDAY, "张三", mon, "讲义.PDF", 1024L),
        )
        // 无后缀归「无后缀」；上传时间缺失归「未知时间」；群名清洗
        assertEquals(
            "学习_群_123456/无后缀/未知时间",
            Formats.relativeDir("学习/群", 123456, FileCategory.OTHER, DirLayout.EXT_WEEKDAY, "", 0L, "README", 1L),
        )
        // NFKC 开关：关闭时全角点不算扩展名分隔符 → 无后缀；开启时归一成 pdf
        assertEquals(
            "学习群_123456/无后缀/周一",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.EXT_WEEKDAY, "", mon, "报告．ＰＤＦ", 1024L, nfkc = false),
        )
        assertEquals(
            "学习群_123456/pdf/周一",
            Formats.relativeDir("学习群", 123456, FileCategory.DOC, DirLayout.EXT_WEEKDAY, "", mon, "报告．ＰＤＦ", 1024L, nfkc = true),
        )
        // 北京时间跨天：UTC 周日 16:30 = 北京时间周一 00:30
        val utcSunday = java.time.LocalDateTime.of(2026, 1, 4, 16, 30).toEpochSecond(java.time.ZoneOffset.UTC)
        assertEquals(
            "学习群_123456/png/周一",
            Formats.relativeDir("学习群", 123456, FileCategory.IMAGE, DirLayout.EXT_WEEKDAY, "", utcSunday, "a.png", 1L),
        )
    }

}
