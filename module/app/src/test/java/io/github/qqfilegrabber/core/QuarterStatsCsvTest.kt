package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuarterStatsCsvTest {

    private fun ts(y: Int, mo: Int, d: Int, h: Int = 12): Long =
        java.time.LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))

    private fun m(name: String, size: Long, time: Long) = MatchEntry(
        fileId = "id-$name", name = name, folderPath = "", category = FileCategory.OTHER,
        size = size, busId = 102, uploadTimeSec = time,
    )

    @Test
    fun empty_hasNoRows_andBuildIsHeaderOnly() {
        assertTrue(QuarterStatsCsv.rows(emptyList()).isEmpty())
        assertEquals("\uFEFF" + QuarterStatsCsv.HEADER + "\n", QuarterStatsCsv.build(emptyList()))
    }

    @Test
    fun rows_orderedQ1ToQ4_unknownLast_withStats() {
        val q1a = ts(2027, 1, 15, 9)
        val q1b = ts(2027, 3, 31, 23)
        val q2 = ts(2027, 4, 1, 0)
        val q3 = ts(2027, 7, 1, 12)
        val q4 = ts(2027, 10, 1, 12)
        val list = listOf(
            m("unknown.bin", 5, 0),
            m("q4.pdf", 40, q4),
            m("q2.pdf", 20, q2),
            m("q3.pdf", 30, q3),
            m("q1b.pdf", 30, q1b),
            m("q1a.pdf", 10, q1a),
        )
        val rows = QuarterStatsCsv.rows(list)
        assertEquals(listOf("Q1", "Q2", "Q3", "Q4", "未知时间"), rows.map { it.quarterLabel })
        assertEquals(listOf(2, 1, 1, 1, 1), rows.map { it.count })
        assertEquals(40L, rows[0].totalBytes)
        assertEquals(20L, rows[0].avgBytes)
        assertEquals(10L, rows[0].minBytes)
        assertEquals(30L, rows[0].maxBytes)
        assertEquals("33.3%", rows[0].percent)
        assertEquals("16.7%", rows[1].percent)
        assertEquals(40L, rows[3].totalBytes)
        assertEquals("未知时间", rows[4].quarterLabel)
        assertEquals(5L, rows[4].totalBytes)
        assertEquals("16.7%", rows[4].percent)
    }

    @Test
    fun build_bomHeaderAndRows() {
        val jan = ts(2027, 1, 15, 9)
        val apr = ts(2027, 4, 15, 9)
        val csv = QuarterStatsCsv.build(listOf(m("a.pdf", 10, jan), m("b.pdf", 30, jan), m("c.pdf", 20, apr)))
        assertTrue(csv.startsWith("\uFEFF" + QuarterStatsCsv.HEADER + "\n"))
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(3, lines.size)
        assertEquals("Q1,2,40,20,10,30,66.7%", lines[1])
        assertEquals("Q2,1,20,20,20,20,33.3%", lines[2])
    }
}
