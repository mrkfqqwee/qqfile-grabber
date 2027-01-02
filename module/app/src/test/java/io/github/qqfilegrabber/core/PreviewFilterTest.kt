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
}
