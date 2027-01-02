package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class CategoryQuarterCsvTest {
    private fun ts(y: Int, mo: Int, d: Int = 15): Long =
        LocalDateTime.of(y, mo, d, 12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()

    private fun m(id: String, name: String, time: Long, size: Long = 10) = MatchEntry(
        fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
        size = size, busId = 102, uploadTimeSec = time,
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(CategoryQuarterCsv.rows(emptyList()).isEmpty())
        assertEquals("\uFEFF" + CategoryQuarterCsv.HEADER + "\n", CategoryQuarterCsv.build(emptyList()))
    }

    @Test
    fun rows_groupByCategoryAndQuarter_sortsTotalDescCategoryOrderQuarterUnknownLast() {
        val q1 = ts(2027, 2, 1)
        val q2 = ts(2027, 5, 1)
        val q4 = ts(2026, 11, 1)
        val list = listOf(
            m("d1", "a.pdf", q1, 10), m("d2", "b.pdf", q1, 20), m("d3", "c.pdf", 0L, -9),
            m("i1", "a.jpg", q2, 5), m("i2", "b.png", -1L, 6),
            m("o1", "a.bin", q4, 3),
        )
        val rows = CategoryQuarterCsv.rows(list)
        assertEquals(
            listOf(FileCategory.DOC, FileCategory.DOC, FileCategory.IMAGE, FileCategory.IMAGE, FileCategory.OTHER),
            rows.map { it.category },
        )
        assertEquals(listOf("Q1", "未知时间", "Q2", "未知时间", "Q4"), rows.map { it.quarter })
        assertEquals(listOf(1, 5, 2, 5, 4), rows.map { it.quarterOrder })
        assertEquals("66.7%", rows[0].percent)
        assertEquals(0L, rows[1].totalBytes)
        assertEquals("33.3%", rows[1].percent)
        assertEquals("50.0%", rows[2].percent)
        assertEquals("100.0%", rows[4].percent)
    }

    @Test
    fun rows_allFourQuartersInOrder_unknownLast() {
        val list = listOf(
            m("u", "u.pdf", 0L), m("q4", "d.pdf", ts(2026, 11)), m("q1", "a.pdf", ts(2026, 2)),
            m("q3", "c.pdf", ts(2026, 8)), m("q2", "b.pdf", ts(2026, 5)),
        )
        val rows = CategoryQuarterCsv.rows(list)
        assertEquals(listOf("Q1", "Q2", "Q3", "Q4", "未知时间"), rows.map { it.quarter })
        assertEquals(listOf(1, 2, 3, 4, 5), rows.map { it.quarterOrder })
        assertTrue(rows.all { it.percent == "20.0%" })
    }

    @Test
    fun rows_tieOnTotal_usesCategoryEnumOrder() {
        val t = ts(2027, 2)
        val rows = CategoryQuarterCsv.rows(listOf(m("v", "a.mp4", t), m("i", "a.jpg", t), m("d", "a.pdf", t)))
        assertEquals(listOf(FileCategory.DOC, FileCategory.IMAGE, FileCategory.VIDEO), rows.map { it.category })
    }

    @Test
    fun build_writesHeaderAndEscapedRows() {
        val csv = CategoryQuarterCsv.build(listOf(m("1", "a.pdf", ts(2027, 2), 10), m("2", "b.pdf", ts(2027, 2), 20)))
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        assertEquals(CategoryQuarterCsv.HEADER, lines[0].removePrefix("\uFEFF"))
        assertEquals("文档,Q1,2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
