package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UploaderStatsCsvTest {

    private fun m(id: String, name: String, size: Long, uploader: String) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploader = uploader,
    )

    @Test
    fun rows_groupsTrimmedUploader_usesUnknownLabel_andSortsByCountThenName() {
        val list = listOf(
            m("1", "a.pdf", 100, "张三"),
            m("2", "b.pdf", 300, " 张三 "),
            m("3", "c.pdf", 50, ""),
            m("4", "d.pdf", 50, "   "),
            m("5", "e.pdf", 200, "李,四"),
        )
        val rows = UploaderStatsCsv.rows(list)
        assertEquals(listOf("张三", ScanStats.UNKNOWN_UPLOADER_LABEL, "李,四"), rows.map { it.uploader })
        val zhang = rows[0]
        assertEquals(2, zhang.count)
        assertEquals(400L, zhang.totalBytes)
        assertEquals(200L, zhang.avgBytes)
        assertEquals(100L, zhang.minBytes)
        assertEquals(300L, zhang.maxBytes)
        assertEquals("40.0%", zhang.percent)
        val unknown = rows[1]
        assertEquals(2, unknown.count)
        assertEquals(100L, unknown.totalBytes)
        assertEquals(50L, unknown.avgBytes)
        assertEquals("40.0%", unknown.percent)
        val li = rows[2]
        assertEquals(1, li.count)
        assertEquals("20.0%", li.percent)
    }

    @Test
    fun build_hasBomAndEscapesComma_andHandlesEmpty() {
        val empty = UploaderStatsCsv.build(emptyList())
        assertEquals("\uFEFF" + UploaderStatsCsv.HEADER + "\n", empty)
        assertTrue(UploaderStatsCsv.rows(emptyList()).isEmpty())
        val csv = UploaderStatsCsv.build(listOf(m("1", "a.pdf", 10, "李,四"), m("2", "b.pdf", 20, "李,四")))
        val lines = csv.removePrefix("\uFEFF").split("\n").filter { it.isNotEmpty() }
        assertEquals(UploaderStatsCsv.HEADER, lines[0])
        assertEquals("\"李,四\",2,30,15,10,20,100.0%", lines[1])
        assertEquals(2, lines.size)
    }

    @Test
    fun v1728_literalUnknownUploader_notMergedWithBlank() {
        val list = listOf(
            m("1", "a.pdf", 100, ""),
            m("2", "b.pdf", 50, "   "),
            m("3", "c.pdf", 200, "未知上传者"),
            m("4", "d.pdf", 300, " 未知上传者 "),
            m("5", "e.pdf", 10, "张三"),
        )
        val rows = UploaderStatsCsv.rows(list)
        assertEquals(3, rows.size)
        val unknownRows = rows.filter { it.uploader == ScanStats.UNKNOWN_UPLOADER_LABEL }
        assertEquals(2, unknownRows.size)
        val literal = unknownRows.first { it.totalBytes == 500L }
        assertEquals(2, literal.count)
        assertEquals(250L, literal.avgBytes)
        assertEquals("40.0%", literal.percent)
        val blank = unknownRows.first { it.totalBytes == 150L }
        assertEquals(2, blank.count)
        assertEquals(75L, blank.avgBytes)
        assertEquals("40.0%", blank.percent)
        val zhang = rows.first { it.uploader == "张三" }
        assertEquals(1, zhang.count)
        assertEquals("20.0%", zhang.percent)
    }
}
