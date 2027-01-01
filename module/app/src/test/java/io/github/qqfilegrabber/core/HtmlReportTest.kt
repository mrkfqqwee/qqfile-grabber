package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlReportTest {

    private fun m(
        id: String,
        name: String,
        groupCode: Long = 123L,
        groupName: String = "学习群",
        size: Long = 1024,
        uploader: String = "张三",
        uploadTimeSec: Long = 1_700_000_000L,
        folder: String = "/资料",
        downloads: Int = 7,
    ) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = folder,
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploader = uploader,
        uploadTimeSec = uploadTimeSec,
        groupCode = groupCode,
        groupName = groupName,
        downloadTimes = downloads,
    )

    @Test
    fun escapeHtml_replacesSpecialChars() {
        assertEquals(
            "&lt;script&gt;&quot;x&#39;&amp;&lt;/script&gt;",
            HtmlReport.escapeHtml("<script>\"x'&</script>"),
        )
        assertEquals("普通文件名.pdf", HtmlReport.escapeHtml("普通文件名.pdf"))
    }

    @Test
    fun build_rendersSummaryTableFilterAndEscapesFileNames() {
        val list = listOf(
            m("id1", "数学<script>讲义.pdf"),
            m(
                "id2", "普通.mp4", groupCode = 456L, groupName = "", size = 2L * 1024 * 1024,
                uploader = "", uploadTimeSec = 0L, folder = "", downloads = 0,
            ),
        )
        val html = HtmlReport.build(list, nowSec = 1_700_000_000L)

        assertTrue(html.startsWith("<!DOCTYPE html>"))
        assertTrue(html.contains("<meta charset=\"utf-8\">"))
        assertTrue(html.contains("</html>"))
        // 汇总卡片：命中 2 个、总大小 2.00 MB、2 个群、1 个上传者
        assertTrue(html.contains("<b>2</b><span>命中文件（个）</span>"))
        assertTrue(html.contains("<b>2.00 MB</b><span>总大小</span>"))
        assertTrue(html.contains("<b>2</b><span>涉及群聊（个）</span>"))
        assertTrue(html.contains("<b>1</b><span>上传者（人）</span>"))
        // 表格 + 搜索框 + 类型下拉（只列有命中的类型）
        assertTrue(html.contains("<table id=\"tbl\">"))
        assertTrue(html.contains("id=\"q\""))
        assertTrue(html.contains("<option value=\"doc\">文档（1）</option>"))
        assertTrue(html.contains("<option value=\"video\">视频（1）</option>"))
        assertFalse(html.contains("<option value=\"image\">"))
        // 文件名做了 HTML 转义，不会把 <script> 当标签注入
        assertTrue(html.contains("数学&lt;script&gt;讲义.pdf"))
        assertFalse(html.contains("数学<script>"))
        // 行数据属性（前端排序 / 过滤依赖）
        assertTrue(html.contains("data-size=\"1024\""))
        assertTrue(html.contains("data-downloads=\"7\""))
        assertTrue(html.contains("data-typekey=\"doc\""))
        assertTrue(html.contains("data-group=\"学习群（123）\""))
        assertTrue(html.contains("data-group=\"456\""))
        assertTrue(html.contains("data-time=\"0\""))
        // 展示值：上传时间缺失显示 -、空上传者显示 -、空目录显示 /
        assertTrue(html.contains("<td>-</td>"))
        assertTrue(html.contains("<td>/</td>"))
        assertTrue(html.contains("1.00 KB"))
        assertTrue(html.contains("2.00 MB"))
        // 内联 JS 排序 / 过滤逻辑
        assertTrue(html.contains("applyFilter"))
        assertTrue(html.contains("localeCompare"))
    }

    @Test
    fun build_emptyMatches_showsPlaceholderWithoutTable() {
        val html = HtmlReport.build(emptyList(), nowSec = 1_700_000_000L)
        assertTrue(html.contains("没有命中文件"))
        assertTrue(html.contains("<b>0</b><span>命中文件（个）</span>"))
        assertFalse(html.contains("<table id=\"tbl\">"))
        assertTrue(html.contains("</html>"))
    }
}
