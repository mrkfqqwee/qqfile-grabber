package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Test

class NameListTest {

    private fun m(name: String, group: String = "群A", code: Long = 1L) = MatchEntry(
        fileId = "fid-$name-$group",
        name = name,
        folderPath = "",
        category = FileCategory.DOC,
        size = 10,
        busId = 102,
        uploader = "u",
        groupCode = code,
        groupName = group,
    )

    @Test
    fun build_emptyList_returnsEmptyString() {
        assertEquals("", NameList.build(emptyList()))
    }

    @Test
    fun build_oneFileNamePerLine_preservesOrderAndDuplicates() {
        val list = listOf(m("b.pdf"), m("a.txt"), m("b.pdf"), m(" 带空格.pdf "))
        assertEquals("b.pdf\na.txt\nb.pdf\n带空格.pdf\n", NameList.build(list))
    }

    @Test
    fun build_blankNameFallsBackToUnnamed_andIncludesOnlyFileName() {
        val list = listOf(m("  "), m("正常.docx", group = "群B", code = 2L))
        assertEquals("未命名\n正常.docx\n", NameList.build(list))
    }

    @Test
    fun build_replacesLineBreaksInsideName_soOneFileStaysOneLine() {
        val list = listOf(m("第一行\n第二行.txt"), m("a\r\nb.txt"), m("尾部换行\n"))
        assertEquals("第一行 第二行.txt\na b.txt\n尾部换行\n", NameList.build(list))
    }
}
