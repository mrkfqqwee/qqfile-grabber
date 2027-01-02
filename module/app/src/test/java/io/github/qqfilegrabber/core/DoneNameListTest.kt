package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Test

class DoneNameListTest {

    private fun m(fileId: String, name: String) = MatchEntry(
        fileId = fileId, name = name, folderPath = "", category = FileCategory.OTHER,
        size = 10, busId = 102,
    )

    @Test
    fun onlyDownloaded_preservesOrder_andNameListOnePerLine() {
        val list = listOf(m("1", "已下B.pdf"), m("2", "未下.pdf"), m("3", "已下A.txt"))
        val done = ScanStats.onlyDownloaded(list) { it.fileId == "1" || it.fileId == "3" }
        assertEquals(listOf("1", "3"), done.map { it.fileId })
        assertEquals("已下B.pdf\n已下A.txt\n", NameList.build(done))
    }

    @Test
    fun noDownloaded_returnsEmptyText() {
        val list = listOf(m("1", "未下.pdf"))
        val done = ScanStats.onlyDownloaded(list) { false }
        assertEquals(emptyList<MatchEntry>(), done)
        assertEquals("", NameList.build(done))
    }
}
