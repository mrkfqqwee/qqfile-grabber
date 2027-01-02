package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewFilterTest {

    private fun m(
        id: String,
        name: String,
        folder: String = "",
        uploader: String = "",
        groupName: String = "",
        groupCode: Long = 0L,
    ) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = folder,
        category = FileClassifier.categoryOf(name),
        size = 1,
        busId = 102,
        uploader = uploader,
        groupCode = groupCode,
        groupName = groupName,
    )

    private val list = listOf(
        m("1", "数学讲义.pdf", "/资料", "张三", "学习群", 111L),
        m("2", "英语答案.docx", "/资料/英语", "李四", "学习群", 111L),
        m("3", "同桌照片.jpg", "/相册", "张三", "闲聊群", 222L),
    )

    @Test
    fun blankQuery_returnsSameList() {
        assertSame(list, PreviewFilter.filter(list, ""))
        assertSame(list, PreviewFilter.filter(list, "   "))
        assertSame(list, PreviewFilter.filter(list, null))
        assertTrue(PreviewFilter.filter(emptyList(), "数学").isEmpty())
    }

    @Test
    fun query_matchesNameFolderUploaderGroupNameAndGroupCode_ignoreCase() {
        assertEquals(listOf("1"), PreviewFilter.filter(list, "数学").map { it.fileId })
        assertEquals(listOf("2"), PreviewFilter.filter(list, "英语").map { it.fileId })
        assertEquals(listOf("1", "3"), PreviewFilter.filter(list, "张三").map { it.fileId })
        assertEquals(listOf("3"), PreviewFilter.filter(list, "相册").map { it.fileId })
        assertEquals(listOf("3"), PreviewFilter.filter(list, "闲聊群").map { it.fileId })
        assertEquals(listOf("3"), PreviewFilter.filter(list, "222").map { it.fileId })
        // 英文忽略大小写
        val up = listOf(m("a", "Report.PDF", uploader = "Alice"))
        assertEquals(listOf("a"), PreviewFilter.filter(up, "report.pdf").map { it.fileId })
        assertEquals(listOf("a"), PreviewFilter.filter(up, "ALICE").map { it.fileId })
    }

    @Test
    fun multipleTokens_allMustMatch_acrossDifferentFields() {
        // 「pdf 张三」：文件名包含 pdf，且任意字段包含 张三
        assertEquals(listOf("1"), PreviewFilter.filter(list, "pdf 张三").map { it.fileId })
        // 「pdf 李四」没有同时满足的
        assertTrue(PreviewFilter.filter(list, "pdf 李四").isEmpty())
        // 全角空格分隔也认
        assertEquals(listOf("2"), PreviewFilter.filter(list, "docx　英语").map { it.fileId })
    }

@Test
    fun v175_negativeTokens_excludeMatches_andCanBeUsedAlone() {
        // 正向词 + 排除词：pdf 且不含「答案」
        assertEquals(listOf("1"), PreviewFilter.filter(list, "pdf -答案").map { it.fileId })
        // 只用排除词：不含「答案」的剩下 1、3
        assertEquals(listOf("1", "3"), PreviewFilter.filter(list, "-答案").map { it.fileId })
        // 排除词可命中任意字段（文件夹 / 上传者 / 群名 / 群号都能排）
        assertEquals(listOf("1", "3"), PreviewFilter.filter(list, "-英语").map { it.fileId }) // 2 的文件夹是 /资料/英语，被排掉
        assertEquals(listOf("2"), PreviewFilter.filter(list, "-张三").map { it.fileId }) // 1、3 上传者都是张三
        assertEquals(listOf("1", "2"), PreviewFilter.filter(list, "-222").map { it.fileId }) // 3 的群号 222
        // 多个排除词：任意一个命中就剔除
        assertEquals(listOf("1"), PreviewFilter.filter(list, "pdf -英语 -222").map { it.fileId })
        // 单独的 - 忽略；全是 - 时等价空搜索（原样返回）
        assertSame(list, PreviewFilter.filter(list, "-"))
        assertSame(list, PreviewFilter.filter(list, " - - "))
        // 排除词也忽略大小写 + 全角空格分隔也认
        val up = listOf(m("a", "Report.PDF", uploader = "Alice"), m("b", "Report.PDF", uploader = "Bob"))
        assertEquals(listOf("b"), PreviewFilter.filter(up, "report　-ALICE").map { it.fileId })
        // 排除后没有匹配项返回空列表
        assertTrue(PreviewFilter.filter(list, "-pdf -docx -jpg").isEmpty())
    }

    // ---------- v1.7.14：预览搜索字段前缀 ----------

    @Test
    fun v1714_fieldPrefixes_narrowSearchByField() {
        // 英文字段前缀
        assertEquals(listOf("1"), PreviewFilter.filter(list, "name:讲义").map { it.fileId })
        assertEquals(listOf("1"), PreviewFilter.filter(list, "name:pdf").map { it.fileId })
        assertEquals(listOf("1"), PreviewFilter.filter(list, "ext:pdf").map { it.fileId })
        assertEquals(listOf("2"), PreviewFilter.filter(list, "ext:docx").map { it.fileId })
        assertEquals(listOf("3"), PreviewFilter.filter(list, "ext:JPG").map { it.fileId })
        assertEquals(listOf("1", "2"), PreviewFilter.filter(list, "path:资料").map { it.fileId })
        assertEquals(listOf("2"), PreviewFilter.filter(list, "path:英语").map { it.fileId })
        assertEquals(listOf("1", "3"), PreviewFilter.filter(list, "up:张三").map { it.fileId })
        assertEquals(listOf("2"), PreviewFilter.filter(list, "up:李四").map { it.fileId })
        assertEquals(listOf("1", "2"), PreviewFilter.filter(list, "group:学习").map { it.fileId })
        assertEquals(listOf("3"), PreviewFilter.filter(list, "group:222").map { it.fileId })
        // 字段前缀只搜对应字段：ext:pdf 不会命中文件夹/上传者/群名里带 pdf 的
        val tricky = listOf(m("t", "笔记.txt", folder = "/pdf 资料", uploader = "pdf老师", groupName = "pdf群"))
        assertTrue(PreviewFilter.filter(tricky, "ext:pdf").isEmpty())
        assertEquals(listOf("t"), PreviewFilter.filter(tricky, "ext:txt").map { it.fileId })
        assertEquals(listOf("t"), PreviewFilter.filter(tricky, "name:笔记").map { it.fileId })
        assertEquals(listOf("t"), PreviewFilter.filter(tricky, "name:txt").map { it.fileId })
        assertTrue(PreviewFilter.filter(tricky, "name:pdf").isEmpty())
        // 中文字段前缀 + 全角冒号
        assertEquals(listOf("1"), PreviewFilter.filter(list, "文件名:讲义").map { it.fileId })
        assertEquals(listOf("2"), PreviewFilter.filter(list, "后缀：docx").map { it.fileId })
        assertEquals(listOf("2"), PreviewFilter.filter(list, "文件夹:英语").map { it.fileId })
        assertEquals(listOf("2"), PreviewFilter.filter(list, "上传者:李四").map { it.fileId })
        assertEquals(listOf("3"), PreviewFilter.filter(list, "群聊：闲聊").map { it.fileId })
    }

    @Test
    fun v1714_fieldPrefixes_negativeEmptyExtAndUnknownPrefix() {
        // 排除字段：-ext:pdf = 排除所有 pdf（只剩 2、3）
        assertEquals(listOf("2", "3"), PreviewFilter.filter(list, "-ext:pdf").map { it.fileId })
        // 正向 + 排除字段
        assertEquals(listOf("2"), PreviewFilter.filter(list, "-ext:pdf -path:相册").map { it.fileId })
        assertTrue(PreviewFilter.filter(list, "pdf -up:张三").isEmpty())
        assertEquals(listOf("1"), PreviewFilter.filter(list, "pdf -up:李四").map { it.fileId })
        // ext 是精确匹配：a.pdf.bak 的扩展名是 bak
        val bak = listOf(m("x", "a.pdf.bak"), m("y", "noext"))
        assertEquals(listOf("x"), PreviewFilter.filter(bak, "ext:bak").map { it.fileId })
        assertTrue(PreviewFilter.filter(bak, "ext:pdf").isEmpty())
        // 无后缀 / none / 空 匹配没扩展名的文件
        assertEquals(listOf("y"), PreviewFilter.filter(bak, "ext:无后缀").map { it.fileId })
        assertEquals(listOf("y"), PreviewFilter.filter(bak, "ext:none").map { it.fileId })
        assertEquals(listOf("y"), PreviewFilter.filter(bak, "ext:空").map { it.fileId })
        // 只写前缀没写值：忽略；只剩忽略词时原样返回
        assertSame(list, PreviewFilter.filter(list, "ext:"))
        assertSame(list, PreviewFilter.filter(list, "ext:  name:  -path:"))
        // 不认识的前缀仍按普通词走全字段匹配（不会静默失效）
        val colon = listOf(m("c", "笔记foo:bar.pdf", folder = "/资料"), m("u", "unknown:bar.txt"))
        assertEquals(listOf("c"), PreviewFilter.filter(colon, "foo:bar").map { it.fileId })
        assertEquals(listOf("u"), PreviewFilter.filter(colon, "unknown:bar").map { it.fileId })
        // 多个字段前缀需要同时满足；不匹配时为空
        assertEquals(listOf("1"), PreviewFilter.filter(list, "ext:pdf group:学习 up:张三 path:资料 name:讲义").map { it.fileId })
        assertTrue(PreviewFilter.filter(list, "ext:pdf group:闲聊").isEmpty())
        // ext 前缀可带前导点
        assertEquals(listOf("1"), PreviewFilter.filter(list, "ext:.pdf").map { it.fileId })
    }

    // ---------- v1.7.15：ext: 只有点时的空值处理 ----------

    @Test
    fun v1715_extDotOnly_isIgnoredLikeEmptyExtPrefix() {
        val files = listOf(m("pdf", "讲义.pdf"), m("none", "README"), m("dot", "a..b"))
        // ext:. / ext:... 按空值忽略，返回原列表，不能误当成「无后缀」把 README / a..b 筛出来
        assertSame(files, PreviewFilter.filter(files, "ext:."))
        assertSame(files, PreviewFilter.filter(files, "ext:..."))
        assertSame(files, PreviewFilter.filter(files, "ext:.  ext:..."))
        // 带点的正常值仍可匹配；-ext:. 也按空值忽略不排除
        assertEquals(listOf("pdf"), PreviewFilter.filter(files, "ext:.pdf").map { it.fileId })
        assertSame(files, PreviewFilter.filter(files, "-ext:."))
        // 无后缀别名仍可用（带不带前导点都可以）
        assertEquals(listOf("none"), PreviewFilter.filter(files, "ext:无后缀").map { it.fileId })
        assertEquals(listOf("none"), PreviewFilter.filter(files, "ext:.none").map { it.fileId })
    }

// ---------- v1.7.16：预览搜索高级条件 ----------

    private fun rich(
        id: String,
        name: String,
        size: Long = 1L,
        downloads: Int = 0,
        uploadTimeSec: Long = 0L,
        folder: String = "",
        uploader: String = "",
        groupName: String = "",
        groupCode: Long = 0L,
    ): MatchEntry = m(id, name, folder, uploader, groupName, groupCode)
        .copy(size = size, downloadTimes = downloads, uploadTimeSec = uploadTimeSec)

    @Test
    fun v1716_sizeFilter_comparisonsRangesAndUnits() {
        val files = listOf(
            rich("0", "empty.bin", size = 0),
            rich("1k", "a.txt", size = 1024),
            rich("500k", "b.pdf", size = 500L * 1024),
            rich("1m", "c.pdf", size = 1024L * 1024),
            rich("2m", "d.zip", size = 2L * 1024 * 1024),
            rich("10m", "e.mp4", size = 10L * 1024 * 1024),
            rich("2g", "f.iso", size = 2L * 1024 * 1024 * 1024),
        )
        assertEquals(listOf("1m", "2m", "10m", "2g"), PreviewFilter.filter(files, "size:>=1mb").map { it.fileId })
        assertEquals(listOf("0", "1k", "500k"), PreviewFilter.filter(files, "size:<1mb").map { it.fileId })
        assertEquals(listOf("1k", "500k", "1m"), PreviewFilter.filter(files, "size:1kb-1mb").map { it.fileId })
        assertEquals(listOf("500k", "1m"), PreviewFilter.filter(files, "size:>=500kb size:<=1mb").map { it.fileId })
        assertEquals(listOf("2m"), PreviewFilter.filter(files, "size:2mb").map { it.fileId })
        assertEquals(listOf("2m"), PreviewFilter.filter(files, "大小:>=2兆 size:<3MB").map { it.fileId })
        assertEquals(listOf("1k"), PreviewFilter.filter(files, "size:1024").map { it.fileId })
        assertEquals(listOf("1m", "2m", "10m", "2g"), PreviewFilter.filter(files, "-size:<1mb").map { it.fileId })
        // 非法大小按忽略处理（不误伤成空结果）
        assertSame(files, PreviewFilter.filter(files, "size:abc"))
    }

    @Test
    fun v1716_downloadsFilter_comparisonsAndRanges() {
        val files = listOf(
            rich("0", "a.pdf", downloads = 0),
            rich("5", "b.pdf", downloads = 5),
            rich("10", "c.pdf", downloads = 10),
            rich("100", "d.pdf", downloads = 100),
            rich("101", "e.pdf", downloads = 101),
        )
        assertEquals(listOf("10", "100", "101"), PreviewFilter.filter(files, "dl:>=10").map { it.fileId })
        assertEquals(listOf("0", "5", "10"), PreviewFilter.filter(files, "dl:<=10").map { it.fileId })
        assertEquals(listOf("0", "5"), PreviewFilter.filter(files, "dl:<10").map { it.fileId })
        assertEquals(listOf("5", "10", "100"), PreviewFilter.filter(files, "下载:5-100").map { it.fileId })
        assertEquals(listOf("10"), PreviewFilter.filter(files, "dl:10").map { it.fileId })
        assertEquals(listOf("0"), PreviewFilter.filter(files, "下载次数:=0").map { it.fileId })
        assertEquals(listOf("100", "101"), PreviewFilter.filter(files, "download:>=100").map { it.fileId })
        assertSame(files, PreviewFilter.filter(files, "dl:abc"))
    }

    @Test
    fun v1716_typeFilter_aliasesAndOrAlternatives() {
        val files = listOf(
            rich("d", "a.pdf"), rich("i", "b.jpg"), rich("v", "c.mp4"),
            rich("a", "d.mp3"), rich("z", "e.zip"), rich("p", "f.apk"), rich("o", "g.bin"),
        )
        assertEquals(listOf("d", "p"), PreviewFilter.filter(files, "type:文档|安装包").map { it.fileId })
        assertEquals(listOf("i", "v"), PreviewFilter.filter(files, "类型:image|video").map { it.fileId })
        assertEquals(listOf("z"), PreviewFilter.filter(files, "分类:archive").map { it.fileId })
        assertEquals(listOf("d", "z", "p"), PreviewFilter.filter(files, "type:doc|压缩|apk").map { it.fileId })
        assertEquals(listOf("i", "v", "a", "o"), PreviewFilter.filter(files, "-type:文档|压缩包|安装包").map { it.fileId })
        // 非法类型忽略
        assertSame(files, PreviewFilter.filter(files, "type:不存在的类型"))
    }

    @Test
    fun v1716_timeFilter_relativeDatesRangeAndUnknown() {
        val now = 1_800_000_000L
        val d1 = Formats.dateStartSec("2026-01-01")!!
        val d10Start = Formats.dateStartSec("2026-01-10")!!
        val d10End = Formats.dateEndSec("2026-01-10")!!
        val files = listOf(
            rich("recent", "a.pdf", uploadTimeSec = now - 3600),
            rich("week", "b.pdf", uploadTimeSec = now - 7 * 86400 + 60),
            rich("old", "c.pdf", uploadTimeSec = now - 8 * 86400),
            rich("d1", "d.pdf", uploadTimeSec = d1 + 10),
            rich("d10", "e.pdf", uploadTimeSec = d10Start + 10),
            rich("unk", "f.pdf", uploadTimeSec = 0),
        )
        assertEquals(listOf("recent", "week"), PreviewFilter.filter(files, "time:7d", now).map { it.fileId })
        assertEquals(listOf("recent"), PreviewFilter.filter(files, "time:2h", now).map { it.fileId })
        assertEquals(listOf("d1", "d10"), PreviewFilter.filter(files, "time:>=2026-01-01 time:<=2026-01-10", now).map { it.fileId })
        assertEquals(listOf("d1", "d10"), PreviewFilter.filter(files, "time:2026-01-01..2026-01-10", now).map { it.fileId })
        assertEquals(listOf("d10"), PreviewFilter.filter(files, "日期:2026-01-10", now).map { it.fileId })
        assertEquals(listOf("d10"), PreviewFilter.filter(files, "time:>2026-01-09 time:<2026-01-11", now).map { it.fileId })
        assertEquals(listOf("d1", "d10"), PreviewFilter.filter(files, "time:<2026-01-11", now).map { it.fileId })
        assertEquals(listOf("unk"), PreviewFilter.filter(files, "time:unknown", now).map { it.fileId })
        assertEquals(listOf("unk"), PreviewFilter.filter(files, "时间:未知", now).map { it.fileId })
        assertEquals(listOf("recent", "week", "old"), PreviewFilter.filter(files, "-time:<=2026-01-10 -time:unknown", now).map { it.fileId })
        // 非法时间忽略
        assertSame(files, PreviewFilter.filter(files, "time:notadate", now))
    }

    @Test
    fun v1716_regexFilter_caseInsensitiveInvalidIgnoredAndNegative() {
        val files = listOf(
            rich("1", "第12课.pdf"),
            rich("2", "第3课.docx"),
            rich("3", "期末 试卷.pdf"),
            rich("4", "README"),
        )
        assertEquals(listOf("1", "2"), PreviewFilter.filter(files, "re:^第\\d+课").map { it.fileId })
        assertEquals(listOf("1"), PreviewFilter.filter(files, "正则:^第\\d{2}课").map { it.fileId })
        assertEquals(listOf("3"), PreviewFilter.filter(files, "re:试卷").map { it.fileId })
        assertEquals(listOf("3", "4"), PreviewFilter.filter(files, "-re:^第\\d+课").map { it.fileId })
        assertEquals(listOf("4"), PreviewFilter.filter(files, "re:^readme$").map { it.fileId })
        // 正则里的 | 保留正则语义，不拆成字段或条件
        assertEquals(listOf("3", "4"), PreviewFilter.filter(files, "re:试卷|readme").map { it.fileId })
        // 语法不对的正则按忽略处理，不会清空结果；和正常词一起时正常词仍生效
        assertSame(files, PreviewFilter.filter(files, "re:[unclosed"))
        assertEquals(listOf("1", "2"), PreviewFilter.filter(files, "re:[unclosed re:^第").map { it.fileId })
    }

    @Test
    fun v1716_orAlternativesAndWildcards() {
        val files = listOf(
            rich("pdf", "期中 试卷.pdf", folder = "/资料", uploader = "张三", groupName = "学习群", groupCode = 111L),
            rich("docx", "期末复习.docx", folder = "/资料/答案", uploader = "李四", groupName = "学习群", groupCode = 111L),
            rich("jpg", "同桌照片.jpg", folder = "/相册", uploader = "张三", groupName = "闲聊群", groupCode = 222L),
            rich("none", "README", folder = "/", uploader = "王五", groupName = "学习群", groupCode = 333L),
        )
        assertEquals(listOf("pdf", "docx"), PreviewFilter.filter(files, "ext:pdf|docx").map { it.fileId })
        assertEquals(listOf("pdf", "docx"), PreviewFilter.filter(files, "ext:pdf｜docx").map { it.fileId })
        assertEquals(listOf("pdf", "docx", "jpg"), PreviewFilter.filter(files, "type:文档|图片").map { it.fileId })
        assertEquals(listOf("pdf", "docx"), PreviewFilter.filter(files, "name:期中|期末").map { it.fileId })
        assertEquals(listOf("pdf"), PreviewFilter.filter(files, "name:期中|期末 ext:pdf").map { it.fileId })
        assertEquals(listOf("pdf", "jpg"), PreviewFilter.filter(files, "期中|照片").map { it.fileId })
        assertEquals(listOf("pdf", "docx"), PreviewFilter.filter(files, "-ext:jpg|none").map { it.fileId })
        assertEquals(listOf("pdf", "none"), PreviewFilter.filter(files, "ext:pdf|无后缀").map { it.fileId })
        // 通配符 * ?：整字段匹配（文本字段）
        val wf = listOf(
            rich("a", "第1课.pdf"), rich("b", "第10课.pdf"), rich("c", "数学答案.pdf"),
            rich("d", "英语答案解析.docx"), rich("e", "README"),
        )
        assertEquals(listOf("a"), PreviewFilter.filter(wf, "name:*第?课*").map { it.fileId })
        assertEquals(listOf("c", "d"), PreviewFilter.filter(wf, "name:*答案*").map { it.fileId })
        assertEquals(listOf("c"), PreviewFilter.filter(wf, "name:*答案*.pdf").map { it.fileId })
        assertEquals(listOf("a", "b", "e"), PreviewFilter.filter(wf, "-name:*答案*").map { it.fileId })
        assertEquals(listOf("a", "b", "c", "e"), PreviewFilter.filter(wf, "ext:pdf|无后缀").map { it.fileId })
        assertEquals(listOf("c"), PreviewFilter.filter(wf, "ext:p?f name:*答案*").map { it.fileId })
        assertEquals(listOf("c", "d"), PreviewFilter.filter(wf, "*答案*").map { it.fileId })
    }

    @Test
    fun v1717_sizeRange_rightUnitAppliesToBareLeftBound() {
        val files = listOf(
            rich("small", "a.txt", size = 10L),
            rich("1m", "b.pdf", size = 1L * 1024 * 1024),
            rich("10m", "c.pdf", size = 10L * 1024 * 1024),
            rich("15m", "d.pdf", size = 15L * 1024 * 1024),
            rich("20m", "e.pdf", size = 20L * 1024 * 1024),
            rich("21m", "f.pdf", size = 21L * 1024 * 1024),
        )
        // 区间只在右侧写单位：左侧纯数字沿用右侧单位，10-20mb = 10MB~20MB（不能把 10 当 10 字节）
        assertEquals(listOf("10m", "15m", "20m"), PreviewFilter.filter(files, "size:10-20mb").map { it.fileId })
        assertEquals(listOf("10m", "15m", "20m"), PreviewFilter.filter(files, "大小:10..20MB").map { it.fileId })
        assertEquals(listOf("10m", "15m"), PreviewFilter.filter(files, "size:10~19mb").map { it.fileId })
        // 左侧自带单位时仍按各自单位解析
        assertEquals(listOf("small", "1m"), PreviewFilter.filter(files, "size:1b-2mb").map { it.fileId })
    }

    @Test
    fun v1718_lenAndDepthFilters_comparisonsRangesPrefixesAndNegative() {
        val files = listOf(
            rich("f1", "a.pdf", folder = "资料"),
            rich("f2", "abcdef.pdf", folder = "资料/子"),
            rich("f3", "0123456789abc.pdf", folder = "资料/子/深层"),
            rich("f4", "😀.txt", folder = "/a/b/c/"),
        )
        // f1 文件名 5 字、深度 1；f2 10 字、深度 2；f3 17 字、深度 3；f4 5 字（emoji 算 1 个字）、深度 3
        assertEquals(listOf("f1", "f4"), PreviewFilter.filter(files, "len:5").map { it.fileId })
        assertEquals(listOf("f2", "f3"), PreviewFilter.filter(files, "len:>=10").map { it.fileId })
        assertEquals(listOf("f1", "f2", "f4"), PreviewFilter.filter(files, "len:5-10").map { it.fileId })
        assertEquals(listOf("f3"), PreviewFilter.filter(files, "文件名长度:17").map { it.fileId })
        assertEquals(listOf("f3"), PreviewFilter.filter(files, "名称长度:>10").map { it.fileId })
        assertEquals(listOf("f2", "f3"), PreviewFilter.filter(files, "-len:<10").map { it.fileId })

        assertEquals(listOf("f1"), PreviewFilter.filter(files, "depth:1").map { it.fileId })
        assertEquals(listOf("f2", "f3", "f4"), PreviewFilter.filter(files, "depth:>=2").map { it.fileId })
        assertEquals(listOf("f1", "f2"), PreviewFilter.filter(files, "depth:<3").map { it.fileId })
        assertEquals(listOf("f1", "f2"), PreviewFilter.filter(files, "文件夹深度:1-2").map { it.fileId })
        assertEquals(listOf("f3", "f4"), PreviewFilter.filter(files, "目录深度:3").map { it.fileId })
        assertEquals(listOf("f2", "f3", "f4"), PreviewFilter.filter(files, "-depth:<=1").map { it.fileId })
        // 组合：长度和深度都要命中
        assertEquals(listOf("f2"), PreviewFilter.filter(files, "len:5-10 depth:2").map { it.fileId })
        // 非法值 / 空值按忽略，不清空列表
        assertSame(files, PreviewFilter.filter(files, "len:abc"))
        assertSame(files, PreviewFilter.filter(files, "depth:"))
        assertSame(files, PreviewFilter.filter(files, "len:10-5"))
    }

    // ---------- v1.7.19：预览搜索新增 md5 / 文件ID / 基名 ----------

    @Test
    fun v1719_md5FileIdAndBaseFields_orExcludeWildcardAndBlankMd5() {
        val files = listOf(
            m("id-a1", "数学讲义.pdf", "/资料", "张三", "学习群", 111L).copy(md5 = "ABC123DEF456"),
            m("id-b2", "英语答案.docx", "/资料/英语", "李四", "学习群", 111L).copy(md5 = "def456abc999"),
            m("raw-3", "README", "/资料", "张三", "学习群", 111L).copy(md5 = ""),
        )
        // md5：包含匹配、忽略大小写，可只写前缀/片段，支持 | 或条件；空 MD5 不命中（包括 * 通配符）
        assertEquals(listOf("id-a1"), PreviewFilter.filter(files, "md5:abc123").map { it.fileId })
        assertEquals(listOf("id-a1", "id-b2"), PreviewFilter.filter(files, "md5:abc|def").map { it.fileId })
        assertEquals(listOf("id-b2"), PreviewFilter.filter(files, "MD5:456ABC").map { it.fileId })
        assertEquals(listOf("id-a1"), PreviewFilter.filter(files, "哈希:ABC123DEF456").map { it.fileId })
        assertEquals(listOf("id-a1", "id-b2"), PreviewFilter.filter(files, "md5:*").map { it.fileId })
        assertEquals(listOf("id-b2", "raw-3"), PreviewFilter.filter(files, "-md5:abc123").map { it.fileId })
        assertSame(files, PreviewFilter.filter(files, "md5:"))
        // 文件 ID：包含匹配、忽略大小写，支持 | 或条件、通配符和排除
        assertEquals(listOf("id-a1"), PreviewFilter.filter(files, "id:id-a1").map { it.fileId })
        assertEquals(listOf("id-a1", "id-b2"), PreviewFilter.filter(files, "id:id-*").map { it.fileId })
        assertEquals(listOf("id-a1"), PreviewFilter.filter(files, "fileid:ID-A1").map { it.fileId })
        assertEquals(listOf("id-b2"), PreviewFilter.filter(files, "file_id:b2").map { it.fileId })
        assertEquals(listOf("raw-3"), PreviewFilter.filter(files, "文件ID:RAW").map { it.fileId })
        assertEquals(listOf("id-b2", "raw-3"), PreviewFilter.filter(files, "-id:id-a1").map { it.fileId })
        // 基名：只搜去掉扩展名后的名字主体（不会因为 .pdf 扩展名命中）
        assertTrue(PreviewFilter.filter(files, "base:pdf").isEmpty())
        assertEquals(listOf("id-a1"), PreviewFilter.filter(files, "name:pdf").map { it.fileId })
        assertEquals(listOf("id-a1"), PreviewFilter.filter(files, "base:数学").map { it.fileId })
        assertEquals(listOf("id-a1", "id-b2"), PreviewFilter.filter(files, "基名:数学|英语").map { it.fileId })
        assertEquals(listOf("id-a1"), PreviewFilter.filter(files, "basename:数学*").map { it.fileId })
        assertEquals(listOf("id-b2"), PreviewFilter.filter(files, "base_name:*答案").map { it.fileId })
        assertEquals(listOf("raw-3"), PreviewFilter.filter(files, "文件名主体:README").map { it.fileId })
        assertEquals(listOf("id-b2", "raw-3"), PreviewFilter.filter(files, "-base:数学").map { it.fileId })
    }

    @Test
    fun v1720_blankFileId_neverHitsIdFilterIncludingWildcard() {
        val files = listOf(
            m("a1", "有ID.pdf"),
            m("", "无ID.pdf").copy(fileId = "   "),
        )
        // id:* 只捞有文件 ID 的条目；空/纯空白 ID 不命中（和 md5:* 口径一致）
        assertEquals(listOf("a1"), PreviewFilter.filter(files, "id:*").map { it.fileId })
        assertEquals(listOf("有ID.pdf"), PreviewFilter.filter(files, "fileid:a1").map { it.name })
        // 排除 id:* 时无 ID 的条目留下
        assertEquals(listOf("无ID.pdf"), PreviewFilter.filter(files, "-id:*").map { it.name })
        assertSame(files, PreviewFilter.filter(files, "id:"))
    }


    // ---------- v1.7.21：hour / weekday / year / month / folder 五个新字段 ----------

    @Test
    fun v1721_hourWeekdayYearMonthFolderFields() {
        fun ts(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0): Long =
            java.time.LocalDateTime.of(y, mo, d, h, mi).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        fun f(id: String, folder: String, t: Long) = m(id, "$id.pdf", folder).copy(uploadTimeSec = t)
        val sat = ts(2024, 6, 15, 10, 30)   // 周六
        val late = ts(2024, 6, 15, 23, 30)  // 周六深夜
        val mon = ts(2024, 6, 17, 9, 0)     // 周一
        val dec = ts(2023, 12, 31, 23, 59)  // 周日
        val early = ts(2024, 1, 1, 5, 0)    // 周一凌晨
        val files = listOf(
            f("sat", "/资料/英语/阅读", sat),
            f("late", "/资料/英语", late),
            f("mon", "/资料", mon),
            f("dec", "", dec),
            f("early", "", early),
            f("unk", "/资料/英语/阅读", 0L), // 上传时间未知
        )
        fun hit(q: String) = PreviewFilter.filter(files, q).map { it.fileId }.toSet()

        // hour: 北京时间上传小时 0~23；未知时间不命中
        assertEquals(setOf("sat", "mon"), hit("hour:8-18"))
        assertEquals(setOf("sat", "mon"), hit("上传小时:8-18"))
        assertEquals(setOf("late", "dec"), hit("hour:>=22"))
        assertEquals(setOf("sat", "late", "mon", "dec", "unk"), hit("-hour:0-6"))
        assertEquals(setOf("sat", "late", "mon", "dec", "early", "unk"), hit("hour:25")) // 越界忽略
        assertEquals(setOf("sat", "late", "mon", "dec", "early", "unk"), hit("hour:abc")) // 非法忽略

        // weekday: 支持周一~周日、1~7、区间、工作日/周末
        assertEquals(setOf("sat", "late", "dec"), hit("weekday:周末"))
        assertEquals(setOf("sat", "late", "dec"), hit("星期:双休日"))
        assertEquals(setOf("mon", "early"), hit("weekday:周一-周五"))
        assertEquals(setOf("mon", "early"), hit("weekday:工作日"))
        assertEquals(setOf("mon", "early"), hit("weekday:上班日"))
        assertEquals(setOf("sat", "late"), hit("weekday:周六"))
        assertEquals(setOf("mon", "early"), hit("weekday:1-5"))
        assertEquals(setOf("mon", "early", "unk"), hit("-weekday:周末"))
        assertEquals(setOf("sat", "late", "mon", "dec", "early"), hit("weekday:1-7")) // 未知时间不命中

        // year: 北京时间年份 1970~2100；未知时间不命中
        assertEquals(setOf("sat", "late", "mon", "early"), hit("year:2024"))
        assertEquals(setOf("sat", "late", "mon", "early"), hit("上传年份:2024"))
        assertEquals(setOf("sat", "late", "mon", "dec", "early"), hit("year:2023-2024"))
        assertEquals(emptySet<String>(), hit("year:>=2025"))
        assertEquals(setOf("sat", "late", "mon", "early", "unk"), hit("-year:2023"))
        assertEquals(setOf("sat", "late", "mon", "dec", "early", "unk"), hit("year:1800")) // 越界忽略

        // month: 北京时间月份 1~12；未知时间不命中
        assertEquals(setOf("sat", "late", "mon"), hit("month:6"))
        assertEquals(setOf("sat", "late", "mon"), hit("上传月份:6-8"))
        assertEquals(setOf("dec"), hit("month:12"))
        assertEquals(setOf("early"), hit("month:<6"))
        assertEquals(setOf("dec", "early", "unk"), hit("-month:6"))
        assertEquals(setOf("sat", "late", "mon", "dec", "early", "unk"), hit("month:13")) // 越界忽略

        // folder: 只匹配直接目录名（folderPath 最后一级），根目录/空值不命中
        assertEquals(setOf("sat", "unk"), hit("folder:阅读"))
        assertEquals(setOf("late"), hit("folder:英语"))
        assertEquals(setOf("late"), hit("目录名:英语"))
        assertEquals(setOf("mon"), hit("folder:资料")) // 祖先目录名不算，只有直接目录名
        assertEquals(setOf("sat", "late", "unk"), hit("folder:阅读|英语"))
        assertEquals(setOf("late", "mon", "dec", "early"), hit("-folder:阅读"))
        assertEquals(setOf("sat", "late", "mon", "unk"), hit("folder:*")) // 根目录的两个文件不命中
        assertEquals(files.size, PreviewFilter.filter(files, "folder:").size) // 空值按忽略
        assertEquals(files.size, PreviewFilter.filter(files, "  ").size)
    }

    // ---------- v1.7.23：day / quarter / pathlen / groupcode / dup 五个新字段 ----------

    @Test
    fun v1723_dayQuarterPathLenGroupCodeDupFields() {
        fun ts(y: Int, mo: Int, d: Int, h: Int = 10): Long =
            java.time.LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        val files = listOf(
            m("a", "报告.pdf", "/资料/a", "张三", "学习群", 111L).copy(
                uploadTimeSec = ts(2024, 1, 5), md5 = "AAA",
            ),
            m("b", "报告.PDF", "/资料", "李四", "学习群", 111L).copy(
                uploadTimeSec = ts(2024, 4, 6), md5 = "bbb",
            ),
            m("c", "同名.txt", "/资料/a", "张三", "闲聊群", 222L).copy(
                uploadTimeSec = ts(2024, 4, 15), md5 = "AAA",
            ),
            m("d", "根.txt", "", "张三", "闲聊群", 222L).copy(
                uploadTimeSec = ts(2024, 7, 20), md5 = "",
            ),
            m("e", "无时间.txt", "/资料", "张三", "学习群", 111L).copy(uploadTimeSec = 0L),
        )
        fun hit(q: String) = PreviewFilter.filter(files, q).map { it.fileId }.toSet()
        val all = setOf("a", "b", "c", "d", "e")

        // day: 北京时间上传日 1~31；未知时间不命中；越界/非法忽略
        assertEquals(setOf("a"), hit("day:5"))
        assertEquals(setOf("a", "b"), hit("上传日:1-10"))
        assertEquals(setOf("c", "d"), hit("几号:>=15"))
        assertEquals(setOf("c", "d", "e"), hit("-day:1-10"))
        assertEquals(all, hit("day:32"))
        assertEquals(all, hit("day:0"))
        assertEquals(all, hit("day:abc"))

        // quarter: 上传季度 1~4；支持 Q1 / 第1季度 写法、区间；未知时间不命中
        assertEquals(setOf("a"), hit("quarter:Q1"))
        assertEquals(setOf("b", "c"), hit("quarter:2"))
        assertEquals(setOf("b", "c"), hit("上传季度:第2季度"))
        assertEquals(setOf("a", "b", "c"), hit("quarter:1-2"))
        assertEquals(setOf("a", "b", "c", "d"), hit("quarter:Q1-Q3"))
        assertEquals(setOf("d"), hit("quarter:>=3"))
        assertEquals(setOf("b", "c", "d", "e"), hit("-quarter:Q1"))
        assertEquals(all, hit("quarter:5"))
        assertEquals(all, hit("quarter:Q9"))

        // pathlen: 文件夹路径 trim 后码点数（根目录 0，包含 / 分隔符）
        assertEquals(setOf("d"), hit("pathlen:0"))
        assertEquals(setOf("a", "c"), hit("pathlen:>=4"))
        assertEquals(setOf("a", "b", "c", "e"), hit("路径长度:3-5"))
        assertEquals(setOf("a", "c"), hit("目录长度:5"))
        assertEquals(setOf("b", "d", "e"), hit("-pathlen:5"))
        assertEquals(all, hit("pathlen:"))

        // groupcode: 只匹配群号数字，支持通配符/或条件/排除；群号 <= 0 不命中
        assertEquals(setOf("c", "d"), hit("groupcode:222"))
        assertEquals(setOf("a", "b", "e"), hit("群号:111"))
        assertEquals(setOf("c", "d"), hit("groupcode:22*"))
        assertEquals(all, hit("groupcode:111|222"))
        assertEquals(setOf("a", "b", "e"), hit("-groupcode:222"))
        val invalid = listOf(
            m("x", "有效群号.pdf", "", "张三", "学习群", 111L),
            m("y", "无群号.pdf", "", "张三", "学习群", 0L),
        )
        assertEquals(listOf("x"), PreviewFilter.filter(invalid, "groupcode:*").map { it.fileId })
        assertEquals(invalid.size, PreviewFilter.filter(invalid, "groupcode:").size)

        // dup: 按当前候选内重复统计；同名 trim 忽略大小写、MD5 忽略大小写；空不参与；支持排除
        assertEquals(setOf("a", "b"), hit("dup:name"))
        assertEquals(setOf("a", "b"), hit("重复:文件名"))
        assertEquals(setOf("a", "c"), hit("dup:md5"))
        assertEquals(setOf("a", "c"), hit("duplicate:哈希"))
        assertEquals(setOf("c", "d", "e"), hit("-dup:name"))
        assertEquals(setOf("b", "d", "e"), hit("-dup:md5"))
        assertEquals(setOf("a"), hit("dup:name dup:md5"))
        assertEquals(all, hit("dup:bogus")) // 不支持的值按忽略
        // 候选集变小时重复关系跟着变：去掉 b 后同名只剩 a 的 report 一个词条（c 叫「同名」），同名重复消失；a/c 仍同 MD5
        val subset = files.filter { it.fileId != "b" }
        assertEquals(emptyList<String>(), PreviewFilter.filter(subset, "dup:name").map { it.fileId })
        assertEquals(listOf("a", "c"), PreviewFilter.filter(subset, "dup:md5").map { it.fileId })
    }

    @Test
    fun v1723_fix_quarter_noDigitCutAndExclusiveBoundsIgnored() {
        fun ts(y: Int, mo: Int, d: Int): Long =
            java.time.LocalDateTime.of(y, mo, d, 10, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        val files = listOf(
            m("a", "a.pdf", "", "张三", "学习群", 111L).copy(uploadTimeSec = ts(2024, 1, 5)),
            m("b", "b.pdf", "", "张三", "学习群", 111L).copy(uploadTimeSec = ts(2024, 5, 6)),
        )
        fun hit(q: String) = PreviewFilter.filter(files, q).map { it.fileId }.toSet()
        val all = setOf("a", "b")
        // Q11~Q14 / Q10 / 第12季度 不是合法季度写法，应整体按非法忽略（不能把 Q11 截成 Q1 命中 a）
        assertEquals(all, hit("quarter:Q11"))
        assertEquals(all, hit("quarter:Q12"))
        assertEquals(all, hit("quarter:Q13"))
        assertEquals(all, hit("quarter:Q14"))
        assertEquals(all, hit("quarter:Q10"))
        assertEquals(all, hit("quarter:第12季度"))
        // 合法写法照常
        assertEquals(setOf("a"), hit("quarter:Q1"))
        assertEquals(setOf("a", "b"), hit("quarter:Q1-Q2"))
        // 排他边界越界（< 下界）按非法忽略，不能把列表筛空
        assertEquals(all, hit("day:<1"))
        assertEquals(all, hit("quarter:<1"))
        assertEquals(all, hit("hour:<0"))
    }

    @Test
    fun v1724_baseLenExtLenUploaderLenFolderNameLenFields() {
        val files = listOf(
            m("a", "报告.pdf", "/资料/a", "张三", "学习群", 111L),
            m("b", "report.v2.PDF", "/资料", "李四", "学习群", 111L),
            m("c", "README", "", "", "闲聊群", 222L),
            m("d", "😀😀😀.txt", "/x/很长的目录名", "王五", "学习群", 111L),
        )
        fun hit(q: String) = PreviewFilter.filter(files, q).map { it.fileId }.toSet()
        val all = setOf("a", "b", "c", "d")

        // baselen: 文件名主体（去掉最后一个点后的扩展名并 trim）码点数；emoji 算 1 个字
        assertEquals(setOf("a"), hit("baselen:2"))
        assertEquals(setOf("b", "c"), hit("baselen:>=6"))
        assertEquals(setOf("d"), hit("主体长度:3"))
        assertEquals(setOf("a", "d"), hit("文件名主体长度:2-3"))
        assertEquals(setOf("b", "c", "d"), hit("-baselen:<=2"))
        assertEquals(setOf("a"), hit("基名长度:2"))
        assertEquals(all, hit("baselen:"))
        assertEquals(all, hit("baselen:abc"))

        // extlen: 扩展名长度（无后缀 0）
        assertEquals(setOf("c"), hit("extlen:0"))
        assertEquals(setOf("a", "b", "d"), hit("extlen:3"))
        assertEquals(setOf("c"), hit("-extlen:3"))
        assertEquals(setOf("c"), hit("扩展名长度:0"))
        assertEquals(setOf("c"), hit("后缀长度:0"))
        assertEquals(all, hit("extlen:"))
        assertEquals(all, hit("extlen:-1"))

        // uplen: 上传者名字 trim 后码点数（空上传者 0）
        assertEquals(setOf("c"), hit("uplen:0"))
        assertEquals(setOf("a", "b", "d"), hit("uplen:2"))
        assertEquals(setOf("a", "b", "d"), hit("上传者长度:>=2"))
        assertEquals(setOf("c"), hit("上传者名长度:0"))
        assertEquals(setOf("c"), hit("-uplen:2"))
        assertEquals(all, hit("uplen:"))

        // foldernamelen: 直接目录名码点数（根目录 0，不含 / 分隔符）
        assertEquals(setOf("c"), hit("foldernamelen:0"))
        assertEquals(setOf("a"), hit("foldernamelen:1"))
        assertEquals(setOf("b"), hit("foldernamelen:2"))
        assertEquals(setOf("d"), hit("foldernamelen:6"))
        assertEquals(setOf("b", "d"), hit("文件夹名长度:2-6"))
        assertEquals(setOf("a"), hit("目录名长度:1"))
        assertEquals(setOf("c"), hit("直接目录长度:0"))
        assertEquals(setOf("a", "b", "d"), hit("-foldernamelen:0"))
        assertEquals(all, hit("foldernamelen:"))
        assertEquals(all, hit("foldernamelen:abc"))
    }

    @Test
    fun v1725_digitLetterCjkSpaceCountFields() {
        val files = listOf(
            m("a", "Report2026.pdf"),
            m("b", "会议 2026 终稿 v2.docx"),
            m("c", "纯汉字 测试.txt"),
            m("d", "AI 助手😀.md"),
        )
        fun hit(q: String) = PreviewFilter.filter(files, q).map { it.fileId }.toSet()
        val all = setOf("a", "b", "c", "d")
        // digitcount: 文件名（含扩展名、去首尾空白）数字字符个数
        assertEquals(setOf("b"), hit("digitcount:5"))
        assertEquals(setOf("a", "b"), hit("digitcount:>=4"))
        assertEquals(setOf("c", "d"), hit("digitcount:0"))
        assertEquals(setOf("a"), hit("数字个数:4"))
        assertEquals(setOf("b"), hit("文件名数字数:5"))
        assertEquals(setOf("b"), hit("数字数:5"))
        assertEquals(setOf("c", "d"), hit("-digitcount:>=1"))
        assertEquals(setOf("a", "b"), hit("digits:>=4"))
        assertEquals(all, hit("digitcount:"))
        assertEquals(all, hit("digitcount:abc"))
        assertEquals(all, hit("digitcount:-1"))
        // lettercount: 英文字母（A-Z/a-z/全角）个数，含扩展名：a=9 b=5 c=3 d=4
        assertEquals(setOf("a"), hit("lettercount:9"))
        assertEquals(setOf("c"), hit("lettercount:<=3"))
        assertEquals(all, hit("lettercount:>=1"))
        assertEquals(emptySet<String>(), hit("lettercount:0"))
        assertEquals(setOf("a"), hit("字母个数:9"))
        assertEquals(setOf("a"), hit("文件名字母数:9"))
        assertEquals(setOf("a", "c"), hit("-lettercount:4-5"))
        assertEquals(setOf("b", "d"), hit("letters:4-5"))
        // cjkcount: 中文汉字个数
        assertEquals(setOf("b"), hit("cjkcount:4"))
        assertEquals(setOf("c"), hit("cjkcount:5"))
        assertEquals(setOf("d"), hit("cjkcount:2"))
        assertEquals(setOf("a"), hit("cjkcount:0"))
        assertEquals(setOf("b", "c", "d"), hit("cjkcount:>=1"))
        assertEquals(setOf("c"), hit("汉字个数:5"))
        assertEquals(setOf("c"), hit("中文个数:5"))
        assertEquals(setOf("b", "c", "d"), hit("文件名中文数:>=2"))
        assertEquals(setOf("a"), hit("-cjkcount:>=1"))
        assertEquals(setOf("b"), hit("chinese_count:4"))
        // spacecount: 去首尾空白后的空白字符个数
        assertEquals(setOf("a"), hit("spacecount:0"))
        assertEquals(setOf("c", "d"), hit("spacecount:1"))
        assertEquals(setOf("b"), hit("spacecount:3"))
        assertEquals(setOf("b"), hit("空格个数:3"))
        assertEquals(setOf("b"), hit("文件名空格数:3"))
        assertEquals(setOf("a"), hit("-spacecount:>=1"))
        assertEquals(all, hit("spaces:"))
        assertEquals(all, hit("spacecount:abc"))
    }

@Test
    fun v1726_basePreviewAndCounts_alignWithTrailingDotAndCjkExtH_I() {
        val extH = String(Character.toChars(0x31350))
        val extI = String(Character.toChars(0x2EBF0))
        val files = listOf(
            m("dot", "纪要."),
            m("pdf", "纪要.pdf"),
            m("rareH", "$extH.pdf"),
            m("rareI", "$extI.pdf"),
            m("plain", "abcd.txt"),
        )
        assertEquals(listOf("dot"), PreviewFilter.filter(files, "baselen:3").map { it.fileId })
        assertEquals(listOf("dot"), PreviewFilter.filter(files, "extlen:0").map { it.fileId })
        assertEquals(listOf("dot", "pdf"), PreviewFilter.filter(files, "cjkcount:2").map { it.fileId })
        assertEquals(listOf("rareH", "rareI"), PreviewFilter.filter(files, "cjkcount:1").map { it.fileId })
        assertEquals(listOf("plain"), PreviewFilter.filter(files, "cjkcount:0").map { it.fileId })
        assertEquals(listOf("dot", "pdf"), PreviewFilter.filter(files, "base:纪要").map { it.fileId })
    }

    @Test
    fun v1727_punctFullwidthUpperLowerCountFields() {
        val files = listOf(
            m("a", "报告（终稿）_v2.PDF"), // punct=4（（）_ .）, fullwidth=2, upper=3(PDF), lower=1(v)
            m("b", "Report 2026-01-02 终稿.txt"), // punct=3（- - .）, fullwidth=0, upper=1(R), lower=8(eport+txt)
            m("c", "ＡＢＣ中文．ｐｄｆ"), // punct=1（．）, fullwidth=7(ＡＢＣ．ｐｄｆ), upper=3, lower=3
            m("d", "README"), // punct=0, fullwidth=0, upper=6, lower=0
            m("e", "a_b-c.txt"), // punct=3（_ - .）, fullwidth=0, upper=0, lower=6
        )
        fun hit(q: String) = PreviewFilter.filter(files, q).map { it.fileId }.toSet()
        val all = setOf("a", "b", "c", "d", "e")

        // punctcount: Unicode 标点（中英文标点/括号/下划线/连字符，+ = 等数学符号不算）
        assertEquals(setOf("a"), hit("punctcount:4"))
        assertEquals(setOf("a", "b", "e"), hit("punctcount:>=3"))
        assertEquals(setOf("d"), hit("punctcount:0"))
        assertEquals(setOf("c"), hit("标点个数:1"))
        assertEquals(setOf("b", "e"), hit("标点符号个数:3"))
        assertEquals(setOf("d"), hit("文件名标点数:0"))
        assertEquals(setOf("c", "d"), hit("-punctcount:>=3"))
        assertEquals(setOf("a"), hit("puncts:4-4"))
        assertEquals(all, hit("punctcount:"))
        assertEquals(all, hit("punctcount:abc"))
        assertEquals(all, hit("punctcount:-1"))

        // fullwidthcount: 全角 ASCII / 全角空格 / 全角符号，中文汉字不算
        assertEquals(setOf("a"), hit("fullwidthcount:2"))
        assertEquals(setOf("a", "c"), hit("fullwidthcount:>=2"))
        assertEquals(setOf("b", "d", "e"), hit("fullwidthcount:0"))
        assertEquals(setOf("c"), hit("全角个数:7"))
        assertEquals(setOf("a"), hit("全角字符数:2"))
        assertEquals(setOf("b", "d", "e"), hit("文件名全角数:0"))
        assertEquals(setOf("b", "d", "e"), hit("-fullwidthcount:>=2"))
        assertEquals(emptySet<String>(), hit("fullwidth_count:1"))
        assertEquals(all, hit("fullwidthcount:"))
        assertEquals(all, hit("fullwidthcount:abc"))

        // uppercount: A-Z 与全角 Ａ-Ｚ，含扩展名；a=3 b=1 c=3 d=6 e=0
        assertEquals(setOf("a", "c"), hit("uppercount:3"))
        assertEquals(setOf("a", "b", "c", "d"), hit("uppercount:>=1"))
        assertEquals(setOf("e"), hit("uppercount:0"))
        assertEquals(setOf("d"), hit("大写个数:6"))
        assertEquals(setOf("b"), hit("大写字母数:1"))
        assertEquals(setOf("a", "c"), hit("文件名字母大写数:3"))
        assertEquals(setOf("e"), hit("-uppercount:>=1"))
        assertEquals(setOf("a", "c"), hit("uppercase:3"))
        assertEquals(all, hit("uppercount:"))
        assertEquals(all, hit("uppercount:abc"))

        // lowercount: a-z 与全角 ａ-ｚ，含扩展名；a=1 b=8 c=3 d=0 e=6
        assertEquals(setOf("a"), hit("lowercount:1"))
        assertEquals(setOf("b", "e"), hit("lowercount:>=5"))
        assertEquals(setOf("d"), hit("lowercount:0"))
        assertEquals(setOf("c"), hit("小写个数:3"))
        assertEquals(setOf("b"), hit("小写字母数:8"))
        assertEquals(setOf("e"), hit("文件名小写字母数:6"))
        assertEquals(setOf("d"), hit("-lowercount:>=1"))
        assertEquals(setOf("c"), hit("lowercase:3"))
        assertEquals(all, hit("lowercount:"))
        assertEquals(all, hit("lowercount:abc"))
    }

    @Test
    fun v1729_underscoreHyphenQuestionBracketCounts() {
        val items = listOf(
            m("a", "a_b-c?.pdf"), // 下划线 1 / 连字符 1 / 问号 1 / 括号 0
            m("b", "《报告》_第_2版.PDF"), // 下划线 2 / 连字符 0 / 问号 0 / 括号 2（《》）
            m("c", "第１－２？题【重点】.pdf"), // 下划线 0 / 连字符 1（－）/ 问号 1（？）/ 括号 2（【】）
            m("d", "（备份）_a—b??.pdf"), // 下划线 1 / 连字符 1（—）/ 问号 2 / 括号 2（（））
        )
        val hit = { q: String -> PreviewFilter.filter(items, q).map { it.fileId }.toSet() }
        val all = setOf("a", "b", "c", "d")

        assertEquals(setOf("a", "d"), hit("underscorecount:1"))
        assertEquals(setOf("b"), hit("underscorecount:>=2"))
        assertEquals(setOf("c"), hit("underscorecount:0"))
        assertEquals(setOf("b"), hit("下划线个数:2"))
        assertEquals(setOf("b"), hit("下划线数:2"))
        assertEquals(setOf("c"), hit("-underscorecount:>=1"))
        assertEquals(all, hit("underscorecount:2|9")) // 数字字段不按 | 拆，非法值整体忽略
        assertEquals(setOf("b"), hit("underscore_count:2"))
        assertEquals(setOf("b"), hit("文件名下划线数:2"))
        assertEquals(all, hit("underscorecount:"))
        assertEquals(all, hit("underscorecount:abc"))

        assertEquals(setOf("a", "c", "d"), hit("hyphencount:1"))
        assertEquals(setOf("b"), hit("hyphencount:0"))
        assertEquals(setOf("a", "c", "d"), hit("dashcount:>=1"))
        assertEquals(setOf("a", "c", "d"), hit("连字符个数:1"))
        assertEquals(setOf("a", "c", "d"), hit("横线个数:1"))
        assertEquals(setOf("b"), hit("-hyphencount:>=1"))
        assertEquals(all, hit("hyphencount:"))
        assertEquals(all, hit("hyphencount:abc"))

        assertEquals(setOf("a", "c"), hit("questioncount:1"))
        assertEquals(setOf("d"), hit("questioncount:2"))
        assertEquals(setOf("b"), hit("questioncount:0"))
        assertEquals(setOf("d"), hit("问号个数:>=2"))
        assertEquals(setOf("a", "c"), hit("问号数:1"))
        assertEquals(setOf("b"), hit("-questioncount:>=1"))
        assertEquals(setOf("a", "c", "d"), hit("questioncount:>=1"))
        assertEquals(all, hit("questioncount:"))
        assertEquals(all, hit("questioncount:abc"))

        assertEquals(setOf("b", "c", "d"), hit("bracketcount:2"))
        assertEquals(setOf("a"), hit("bracketcount:0"))
        assertEquals(setOf("b", "c", "d"), hit("括号个数:2"))
        assertEquals(setOf("b", "c", "d"), hit("括号字符个数:>=2"))
        assertEquals(setOf("a"), hit("-bracketcount:>=1"))
        assertEquals(setOf("b"), hit("bracketcount:2 questioncount:0"))
        assertEquals(all, hit("bracketcount:"))
        assertEquals(all, hit("bracketcount:abc"))
    }
    @Test
    fun v1731_colonSemicolonCommaSymbolCounts() {
        val items = listOf(
            m("a", "会议：纪要:第1版;重点；备注,附件，.pdf"), // 冒号 2 / 分号 2 / 逗号 2 / 符号 0
            m("b", "预算+补贴$100★.xlsx"), // 冒号 0 / 分号 0 / 逗号 0 / 符号 3（+ $ ★）
            m("c", "价格￥50→目标—备注.pdf"), // 冒号 0 / 分号 0 / 逗号 0 / 符号 2（￥ →）
            m("d", "纯文本ABC"), // 冒号 0 / 分号 0 / 逗号 0 / 符号 0
        )
        val hit = { q: String -> PreviewFilter.filter(items, q).map { it.fileId }.toSet() }
        val all = setOf("a", "b", "c", "d")

        assertEquals(setOf("a"), hit("coloncount:2"))
        assertEquals(setOf("b", "c", "d"), hit("coloncount:0"))
        assertEquals(setOf("a"), hit("冒号个数:2"))
        assertEquals(setOf("a"), hit("冒号数:2"))
        assertEquals(setOf("a"), hit("文件名冒号数:2"))
        assertEquals(setOf("a"), hit("colon_count:2"))
        assertEquals(setOf("b", "c", "d"), hit("-coloncount:>=1"))
        assertEquals(all, hit("coloncount:"))
        assertEquals(all, hit("coloncount:abc"))

        assertEquals(setOf("a"), hit("semicoloncount:2"))
        assertEquals(setOf("b", "c", "d"), hit("semicoloncount:0"))
        assertEquals(setOf("a"), hit("分号个数:2"))
        assertEquals(setOf("a"), hit("分号数:2"))
        assertEquals(setOf("a"), hit("文件名分号数:2"))
        assertEquals(setOf("a"), hit("semicolon_count:2"))
        assertEquals(setOf("b", "c", "d"), hit("-semicoloncount:>=1"))
        assertEquals(all, hit("semicoloncount:"))
        assertEquals(all, hit("semicoloncount:abc"))

        assertEquals(setOf("a"), hit("commacount:2"))
        assertEquals(setOf("b", "c", "d"), hit("commacount:0"))
        assertEquals(setOf("a"), hit("逗号个数:2"))
        assertEquals(setOf("a"), hit("逗号数:2"))
        assertEquals(setOf("a"), hit("文件名逗号数:2"))
        assertEquals(setOf("a"), hit("comma_count:2"))
        assertEquals(setOf("b", "c", "d"), hit("-commacount:>=1"))
        assertEquals(all, hit("commacount:"))
        assertEquals(all, hit("commacount:abc"))

        assertEquals(setOf("b"), hit("symbolcount:3"))
        assertEquals(setOf("c"), hit("symbolcount:2"))
        assertEquals(setOf("a", "d"), hit("symbolcount:0"))
        assertEquals(setOf("b"), hit("符号个数:>=3"))
        assertEquals(setOf("c"), hit("符号数量:2"))
        assertEquals(setOf("b"), hit("符号数:3"))
        assertEquals(setOf("a", "d"), hit("特殊符号个数:0"))
        assertEquals(setOf("b"), hit("文件名符号数:3"))
        assertEquals(setOf("b"), hit("symbol_count:3"))
        assertEquals(setOf("a", "d"), hit("-symbolcount:>=1"))
        assertEquals(all, hit("symbolcount:"))
        assertEquals(all, hit("symbolcount:abc"))
    }

    @Test
    fun v1732_malformedThousandsCommasIgnored_validGroupingAndNewAliasesStillWork() {
        val items = listOf(
            m("a", "会议：纪要:第1版;重点；备注,附件，.pdf"),
            m("b", "预算+补贴$100★.xlsx"),
            rich("c", "一页.pdf", size = 1000L * 1024, downloads = 1000),
            rich("d", "两页.pdf", size = 15_000L * 1024, downloads = 12),
            rich("e", "三页.pdf", size = 1_264_128L, downloads = 3),
        )
        val hit = { q: String -> PreviewFilter.filter(items, q).map { it.fileId }.toSet() }
        val all = setOf("a", "b", "c", "d", "e")

        // v1.7.32 修复：非法千分位逗号（1,2 / 1,5）以前被直接删掉拼成 12 / 15，整条条件静默变成别的值
        assertEquals(all, hit("coloncount:1,2"))
        assertEquals(all, hit("commacount:1,2"))
        assertEquals(all, hit("dl:1,2"))
        assertEquals(all, hit("len:1,2"))
        assertEquals(all, hit("size:1,5mb"))
        assertEquals(all, hit("size:1,5-2,5mb"))
        // 合法千分位仍照常识别：1,000 = 1000 次 / 1000 KB；15,000 KB = 15,000*1024 字节
        assertEquals(setOf("c"), hit("dl:1,000"))
        assertEquals(setOf("c"), hit("dl:1，000"))
        assertEquals(setOf("c"), hit("size:1,000kb"))
        assertEquals(setOf("d"), hit("size:15,000kb"))
        assertEquals(setOf("e"), hit("size:1,234.5kb"))
        assertEquals(setOf("c"), hit("下载次数:1000"))
        // v1.7.31 的 symbolcount 漏了「特殊符号数量 / 文件名符号数量」两个中文别名，v1.7.32 补齐
        assertEquals(setOf("b"), hit("特殊符号数量:3"))
        assertEquals(setOf("b"), hit("文件名符号数量:3"))
    }

    @Test
    fun v1733_anyLetterAlnumMarkControlCounts() {
        val items = listOf(
            m("l1", "abc123中"),
            m("m1", "e\u0301中１"),
            m("c1", "a\u200Db"),
        )
        val hit = { q: String -> PreviewFilter.filter(items, q).map { it.fileId }.toSet() }
        val all = setOf("l1", "m1", "c1")
        // Unicode 字母含中文与全角；l1: 字母 4（abc中）/ 字母数字 7
        assertEquals(setOf("l1"), hit("anylettercount:4"))
        assertEquals(setOf("l1"), hit("任意字母个数:4"))
        assertEquals(setOf("l1"), hit("alnumcount:7"))
        assertEquals(setOf("l1"), hit("字母数字个数:7"))
        // 组合记号 U+0301 (Mn)；全角数字 １ 计入字母数字但不计入字母：m1 字母 2 / 字母数字 3 / 记号 1；c1 字母 2
        assertEquals(setOf("m1"), hit("markcount:1"))
        assertEquals(setOf("m1"), hit("组合记号个数:1"))
        assertEquals(setOf("m1", "c1"), hit("anylettercount:2"))
        assertEquals(setOf("m1"), hit("alnumcount:3"))
        // 零宽连接符 U+200D (Cf)：c1 控制字符 1
        assertEquals(setOf("c1"), hit("controlcount:1"))
        assertEquals(setOf("c1"), hit("控制字符个数:1"))
        assertEquals(setOf("l1", "m1"), hit("controlcount:0"))
        assertEquals(all, hit("anylettercount:2-4"))
        assertEquals(all, hit("anylettercount:abc"))
        assertEquals(all, hit("markcount:"))
        assertEquals(setOf("l1"), hit("anylettercount:>=4"))
    }

    @Test
    fun v1734_leadingZeroGroupingAndTrailingDotIgnored() {
        val items = listOf(
            rich("c", "一页.pdf", size = 1000L * 1024, downloads = 1000),
            rich("d", "两页.pdf", size = 15_000L * 1024, downloads = 12),
            rich("e", "三页.pdf", size = 1_264_128L, downloads = 3),
        )
        val hit = { q: String -> PreviewFilter.filter(items, q).map { it.fileId }.toSet() }
        val all = setOf("c", "d", "e")
        // v1.7.34 修复：首组带前导零的千分位不是标准分组，不能当成 1000 / 123 / 500KB 命中
        assertEquals(all, hit("dl:01,000"))
        assertEquals(all, hit("dl:0,123"))
        assertEquals(all, hit("size:00,500kb"))
        assertEquals(all, hit("size:000,500kb"))
        // 末尾带点的千分位也按非法忽略
        assertEquals(all, hit("dl:1,000."))
        assertEquals(all, hit("size:1,000.kb"))
        // 标准千分位仍照常
        assertEquals(setOf("c"), hit("dl:1,000"))
        assertEquals(setOf("e"), hit("size:1,234.5kb"))
    }


    @Test
    fun v1735_vowelConsonantWordRepeatCounts() {
        val items = listOf(
            m("a", "AEIOUabc中.pdf"),      // 元音 6 / 辅音 5 / 词段 2 / 重复 0
            m("c", "BCDFGbcdfg.txt"),      // 元音 0 / 辅音 13（含 txt）/ 词段 2 / 重复 1（t×2）
            m("v", "AEIOUaeiou.pdf"),      // 元音 10 / 辅音 3（pdf）/ 词段 2 / 重复 0
            m("w", "第12课-数学 a_b.pdf"), // 元音 1 / 辅音 4 / 词段 5 / 重复 0
            m("r", "2026-2026.pdf"),       // 元音 0 / 辅音 3 / 词段 3 / 重复 5（2×4→3，0 和 6 各×2→2）
            m("f", "ＡＥａｅ辅音．ＰＤＦ"),       // 元音 4（全角）/ 辅音 3（ＰＤＦ）/ 词段 2 / 重复 0
            m("mix", "Aa报告 报告.pdf"),    // 元音 2 / 辅音 3 / 词段 3 / 重复 2（报告 各多 1；Aa 区分大小写）
            m("cs", "Aa.pdf"),             // 元音 2 / 辅音 3 / 词段 2 / 重复 0（Aa 不算重复）
        )
        val hit = { q: String -> PreviewFilter.filter(items, q).map { it.fileId }.toSet() }
        val all = setOf("a", "c", "v", "w", "r", "f", "mix", "cs")

        // 元音：v=10 / a=6 / f=4 / mix=cs=2 / w=1 / c=r=0
        assertEquals(setOf("v"), hit("vowelcount:10"))
        assertEquals(setOf("v"), hit("元音个数:10"))
        assertEquals(setOf("v"), hit("元音字母数:10"))
        assertEquals(setOf("v"), hit("vowel_count:10"))
        assertEquals(setOf("v", "a", "f"), hit("vowelcount:>=4"))
        assertEquals(setOf("c", "w", "r"), hit("-vowelcount:>=2"))
        assertEquals(all, hit("vowelcount:"))
        assertEquals(all, hit("vowelcount:abc"))

        // 辅音（含扩展名）：c=13 / a=5 / w=4 / r=f=mix=cs=v=3
        assertEquals(setOf("c"), hit("consonantcount:13"))
        assertEquals(setOf("c"), hit("辅音个数:13"))
        assertEquals(setOf("c"), hit("辅音字母数:13"))
        assertEquals(setOf("c"), hit("文件名辅音数:13"))
        assertEquals(setOf("c"), hit("consonant_count:13"))
        assertEquals(setOf("a", "c"), hit("consonantcount:>=5"))
        assertEquals(setOf("v", "r", "f", "mix", "cs"), hit("-consonantcount:>=4"))
        assertEquals(all, hit("consonantcount:"))
        assertEquals(all, hit("consonantcount:abc"))

        // 词段：w=5 / r=mix=3 / a=c=v=f=cs=2
        assertEquals(setOf("w"), hit("wordcount:5"))
        assertEquals(setOf("w"), hit("词段数:5"))
        assertEquals(setOf("w"), hit("单词个数:5"))
        assertEquals(setOf("w"), hit("文件名词段数:5"))
        assertEquals(setOf("w"), hit("word_count:5"))
        assertEquals(setOf("a", "c", "v", "f", "cs"), hit("wordcount:2"))
        assertEquals(setOf("a", "c", "v", "f", "cs"), hit("-wordcount:>=3"))
        assertEquals(setOf("a", "c", "v", "f", "cs"), hit("wordcount:1-2"))
        assertEquals(all, hit("wordcount:"))
        assertEquals(all, hit("wordcount:abc"))

        // 重复字符（区分大小写）：r=5 / mix=2 / c=1（t×2）/ 其余 0
        assertEquals(setOf("r"), hit("repeatcount:5"))
        assertEquals(setOf("r"), hit("重复字符数:5"))
        assertEquals(setOf("r"), hit("repeat_count:5"))
        assertEquals(setOf("mix"), hit("repeatcount:2"))
        assertEquals(setOf("mix"), hit("重复个数:2"))
        assertEquals(setOf("mix"), hit("文件名重复字符数:2"))
        assertEquals(setOf("c"), hit("repeatcount:1"))
        assertEquals(setOf("a", "v", "w", "f", "cs"), hit("repeatcount:0"))
        assertEquals(setOf("r", "mix"), hit("repeatcount:>=2"))
        assertEquals(setOf("a", "v", "w", "f", "cs"), hit("-repeatcount:>=1"))
        assertEquals(all, hit("repeatcount:"))
        assertEquals(all, hit("repeatcount:abc"))
    }

    @Test
    fun v1737_uniqueCountMaxWordLenAsciiEmojiCount() {
        val items = listOf(
            m("u1", "Aaββ.pdf"),        // 码点 8，不同码点 7，最长词段 4（Aaββ），ASCII 6，补充平面 0
            m("u2", "第12课-数学 a_b.pdf"), // 码点 15，不同码点 15，最长词段 4（第12课），ASCII 11，补充平面 0
            m("u3", "😀😀a.pdf"),        // 码点 7，不同码点 6，最长词段 3（pdf），ASCII 5，补充平面 2
            m("u4", "𠀀abc.txt"),        // 码点 8，不同码点 7，最长词段 4（𠀀abc），ASCII 7，补充平面 1
            m("u5", "abcdefgh.pdf"),    // 码点 12，不同码点 10，最长词段 8，ASCII 12，补充平面 0
        )
        val all = items.map { it.fileId }.toSet()
        fun hit(q: String): Set<String> = PreviewFilter.filter(items, q).map { it.fileId }.toSet()

        // 不同码点个数（区分大小写，trim 后含扩展名）
        assertEquals(setOf("u5"), hit("uniquecount:10"))
        assertEquals(setOf("u1", "u4"), hit("不同字符数:7"))
        assertEquals(setOf("u1", "u4"), hit("不重复字符数:7"))
        assertEquals(setOf("u3"), hit("字符种类数:6"))
        assertEquals(setOf("u5"), hit("unique_count:10"))
        assertEquals(setOf("u2", "u5"), hit("uniquecount:>=10"))
        assertEquals(setOf("u1", "u3", "u4"), hit("-uniquecount:>=10"))
        assertEquals(all, hit("uniquecount:"))
        assertEquals(all, hit("uniquecount:abc"))

        // 最长连续字母/数字段（按码点算，扩展区汉字算 1 个码点；和 wordcount 同样断段）
        assertEquals(setOf("u5"), hit("maxwordlen:8"))
        assertEquals(setOf("u1", "u2", "u4"), hit("最长词段长度:4"))
        assertEquals(setOf("u1", "u2", "u4"), hit("最长词段:4"))
        assertEquals(setOf("u1", "u2", "u4", "u5"), hit("max_word_length:>=4"))
        assertEquals(setOf("u3"), hit("-maxwordlen:>=4"))
        assertEquals(all, hit("maxwordlen:"))
        assertEquals(all, hit("maxwordlen:abc"))

        // ASCII 码点（U+0000..U+007F）个数
        assertEquals(setOf("u5"), hit("asciicount:12"))
        assertEquals(setOf("u1"), hit("ASCII字符数:6"))
        assertEquals(setOf("u1"), hit("ascii:6"))
        assertEquals(setOf("u1"), hit("ASCII个数:6"))
        assertEquals(setOf("u2", "u5"), hit("ascii_count:>=11"))
        assertEquals(setOf("u1", "u3", "u4"), hit("-asciicount:>=11"))
        assertEquals(all, hit("asciicount:"))
        assertEquals(all, hit("asciicount:abc"))

        // emoji / 补充平面码点（> U+FFFF，每个算 1 个）
        assertEquals(setOf("u3"), hit("emojicount:2"))
        assertEquals(setOf("u4"), hit("emojicount:1"))
        assertEquals(setOf("u3"), hit("emoji_count:2"))
        assertEquals(setOf("u3"), hit("emoji个数:2"))
        assertEquals(setOf("u4"), hit("补充平面字符数:1"))
        assertEquals(setOf("u4"), hit("扩展区字符数:1"))
        assertEquals(setOf("u4"), hit("增补字符数:1"))
        assertEquals(setOf("u1", "u2", "u5"), hit("emojicount:0"))
        assertEquals(setOf("u1", "u2", "u5"), hit("-emojicount:>=1"))
        assertEquals(all, hit("emojicount:"))
        assertEquals(all, hit("emojicount:abc"))
    }


    @Test
    fun v1739_dotCountNonAsciiMinWordLenUtf8Len() {
        val items = listOf(
            m("p1", "a.b.c.tar.gz"),        // 点 4 / 非ASCII 0 / 最短词段 1 / UTF-8 12
            m("p2", "报告。😀．txt"),        // 点 2（。．）/ 非ASCII 5 / 最短词段 2 / UTF-8 19
            m("p3", "第12课-数学 a_b.pdf"), // 点 1 / 非ASCII 4 / 最短词段 1 / UTF-8 23
            m("p4", "---"),                 // 点 0 / 非ASCII 0 / 无字母数字段 0 / UTF-8 3
        )
        val all = items.map { it.fileId }.toSet()
        fun hit(q: String): Set<String> = PreviewFilter.filter(items, q).map { it.fileId }.toSet()

        // 点号个数（. ． 。）
        assertEquals(setOf("p1"), hit("dotcount:4"))
        assertEquals(setOf("p2"), hit("dot_count:2"))
        assertEquals(setOf("p1"), hit("点号个数:4"))
        assertEquals(setOf("p2", "p3"), hit("dots:1-2"))
        assertEquals(setOf("p3", "p4"), hit("-dotcount:>=2"))
        assertEquals(all, hit("dotcount:"))
        assertEquals(all, hit("dotcount:abc"))

        // 非 ASCII 码点个数（U+0080 起，emoji 算 1 个码点）
        assertEquals(setOf("p2"), hit("nonasciicount:5"))
        assertEquals(setOf("p3"), hit("非ascii字符数:4"))
        assertEquals(setOf("p2", "p3"), hit("non_ascii_count:>=4"))
        assertEquals(setOf("p1", "p4"), hit("-nonascii:>=1"))
        assertEquals(setOf("p1", "p4"), hit("nonascii:0"))
        assertEquals(all, hit("nonasciicount:"))
        assertEquals(all, hit("nonasciicount:abc"))

        // 最短连续字母/数字段长度（汉字算字母；没有字母数字段为 0）
        assertEquals(setOf("p2"), hit("minwordlen:2"))
        assertEquals(setOf("p1", "p3"), hit("最短词段长度:1"))
        assertEquals(setOf("p4"), hit("min_word_len:0"))
        assertEquals(setOf("p2"), hit("shortestword:>=2"))
        assertEquals(setOf("p4"), hit("-minwordlen:>=1"))
        assertEquals(all, hit("minwordlen:"))
        assertEquals(all, hit("minwordlen:abc"))

        // 文件名 UTF-8 字节数（trim 后含扩展名；中文 3 字节、emoji 4 字节）
        assertEquals(setOf("p3"), hit("utf8len:23"))
        assertEquals(setOf("p2"), hit("utf8字节数:19"))
        assertEquals(setOf("p1"), hit("文件名utf8长度:12"))
        assertEquals(setOf("p2", "p3"), hit("name_utf8_len:>=19"))
        assertEquals(setOf("p1", "p4"), hit("-utf8len:>=19"))
        assertEquals(setOf("p1", "p2", "p3"), hit("utf8len:10-23"))
        assertEquals(all, hit("utf8len:"))
        assertEquals(all, hit("utf8len:abc"))
    }
}
