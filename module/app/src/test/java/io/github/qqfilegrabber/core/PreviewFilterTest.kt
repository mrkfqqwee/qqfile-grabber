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

}
