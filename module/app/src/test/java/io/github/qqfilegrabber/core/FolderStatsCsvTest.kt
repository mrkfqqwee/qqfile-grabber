package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderStatsCsvTest {

    private fun m(name: String, size: Long, code: Long, gname: String, folder: String) = MatchEntry(
        fileId = "id-$code-$folder-$name", name = name, folderPath = folder, category = FileCategory.OTHER,
        size = size, busId = 102, groupCode = code, groupName = gname,
    )

    @Test
    fun rows_groupsByGroupAndFolder_computesStatsAndSorts() {
        val list = listOf(
            m("a.pdf", 100, 100, "学习群", "资料"),
            m("b.pdf", 300, 100, "学习群", "资料"),
            m("c.pdf", 50, 100, "学习群", ""),
            m("d.pdf", 700, 200, "别的群", "资料"),
        )
        val rows = FolderStatsCsv.rows(list)
        assertEquals(3, rows.size)
        // 数量多的在前；同数量按群号升序、文件夹升序
        val first = rows[0]
        assertEquals(100L, first.groupCode)
        assertEquals("学习群", first.groupName)
        assertEquals("资料", first.folder)
        assertEquals(2, first.count)
        assertEquals(400L, first.totalBytes)
        assertEquals(200L, first.avgBytes)
        assertEquals(100L, first.minBytes)
        assertEquals(300L, first.maxBytes)
        assertEquals("50.0%", first.percent)
        // 根目录显示 /
        val second = rows[1]
        assertEquals("/", second.folder)
        assertEquals(1, second.count)
        assertEquals("25.0%", second.percent)
        val third = rows[2]
        assertEquals(200L, third.groupCode)
        assertEquals("别的群", third.groupName)
        assertEquals(700L, third.totalBytes)
        assertEquals(1, third.count)
        assertTrue(FolderStatsCsv.rows(emptyList()).isEmpty())
    }

    @Test
    fun build_hasBomHeaderAndEscapesFields() {
        val list = listOf(m("x.pdf", 10, 100, "学习,群", "资料\"2024"))
        val csv = FolderStatsCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.trimEnd('\n').split('\n')
        assertEquals(2, lines.size)
        assertEquals("\uFEFF" + FolderStatsCsv.HEADER, lines[0])
        assertEquals("100,\"学习,群\",\"资料\"\"2024\",1,10,10,10,10,100.0%", lines[1])
        assertEquals(
            "\uFEFF" + FolderStatsCsv.HEADER + "\n",
            FolderStatsCsv.build(emptyList()),
        )
    }

    @Test
    fun v151_sameGroupCodeWithDifferentNames_mergesByCodeAndKeepsNonBlankName() {
        val list = listOf(
            m("a.pdf", 100, 100, "", "资料"),
            m("b.pdf", 300, 100, "学习群", "资料"),
            m("c.pdf", 50, 100, "学习群 ", "资料"),
        )
        val rows = FolderStatsCsv.rows(list)
        assertEquals(1, rows.size)
        assertEquals(100L, rows[0].groupCode)
        assertEquals("学习群", rows[0].groupName)
        assertEquals(3, rows[0].count)
        assertEquals(450L, rows[0].totalBytes)
    }
}
