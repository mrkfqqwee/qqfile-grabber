package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ExtQuarterCsvTest {
    private fun ts(y: Int, mo: Int, d: Int = 15): Long =
        LocalDateTime.of(y, mo, d, 12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()

    private fun m(id: String, name: String, time: Long, size: Long = 10) = MatchEntry(
        fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
        size = size, busId = 102, uploadTimeSec = time,
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(ExtQuarterCsv.rows(emptyList()).isEmpty())
        assertEquals("\uFEFF" + ExtQuarterCsv.HEADER + "\n", ExtQuarterCsv.build(emptyList()))
    }

    @Test
    fun rows_groupByExtAndQuarter_realNoExtSeparated_sortsTotalDescExtAscQuarterOrder() {
        val q1 = ts(2027, 2)
        val q2 = ts(2026, 5)
        val list = listOf(
            m("p1", "a.pdf", q1, 10), m("p2", "B.PDF", q1, 20), m("p3", "c.pdf", 0L, -5),
            m("d1", "x.docx", q1, 7), m("d2", "y.docx", q2, 8),
            m("r1", "a.无后缀", q1, 4), m("n1", "README", q2, 3),
        )
        val rows = ExtQuarterCsv.rows(list)
        assertEquals(listOf("pdf", "pdf", "docx", "docx", "无后缀", "无后缀"), rows.map { it.ext })
        assertEquals(listOf("Q1", "未知时间", "Q1", "Q2", "Q1", "Q2"), rows.map { it.quarter })
        assertEquals(listOf(false, false, false, false, false, true), rows.map { it.noExt })
        assertEquals(listOf(1, 5, 1, 2, 1, 2), rows.map { it.quarterOrder })
        assertEquals("66.7%", rows[0].percent)
        assertEquals(0L, rows[1].totalBytes)
        assertEquals("33.3%", rows[1].percent)
        assertEquals("50.0%", rows[2].percent)
        assertEquals("50.0%", rows[3].percent)
        assertFalse(rows[4].noExt)
        assertEquals("100.0%", rows[5].percent)
    }

    @Test
    fun rows_nfkcNormalizesFullwidthDotAndLetters() {
        val q1 = ts(2027, 1, 1)
        val list = listOf(m("f1", "报告．ＰＤＦ", q1, 10), m("f2", "讲义.pdf", q1, 20))
        assertEquals(setOf("无后缀", "pdf"), ExtQuarterCsv.rows(list, nfkc = false).map { it.ext }.toSet())
        val on = ExtQuarterCsv.rows(list, nfkc = true)
        assertEquals(1, on.size)
        assertEquals("pdf", on[0].ext)
        assertEquals(2, on[0].count)
        assertEquals("100.0%", on[0].percent)
    }

    @Test
    fun build_writesHeaderAndEscapedRows() {
        val csv = ExtQuarterCsv.build(listOf(m("1", "a, b.pdf", ts(2027, 5), 10)))
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        assertEquals(ExtQuarterCsv.HEADER, lines[0].removePrefix("\uFEFF"))
        assertEquals("pdf,Q2,1,10,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
