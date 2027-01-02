package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YearStatsCsvTest {

    private fun ts(y: Int, mo: Int, d: Int, h: Int = 12): Long =
        java.time.LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))

    private fun m(name: String, size: Long, time: Long) = MatchEntry(
        fileId = "id-$name", name = name, folderPath = "", category = FileCategory.OTHER,
        size = size, busId = 102, uploadTimeSec = time,
    )

    @Test
    fun empty_hasNoRows_andBuildIsHeaderOnly() {
        assertTrue(YearStatsCsv.rows(emptyList()).isEmpty())
        assertEquals("\uFEFF" + YearStatsCsv.HEADER + "\n", YearStatsCsv.build(emptyList()))
    }

    @Test
    fun rows_newestYearFirst_unknownLast_byBeijingYear() {
        val list = listOf(
            m("unknown.bin", 9, 0),
            m("y2024.pdf", 10, ts(2024, 6, 1)),
            m("y2026a.pdf", 20, ts(2026, 1, 1)),
            m("y2026b.pdf", 40, ts(2026, 12, 31)),
            m("y2025.pdf", 30, ts(2025, 3, 1)),
            // 北京时间 2027-01-01 00:30（UTC 还是 2026）必须算 2027
            m("y2027.pdf", 50, ts(2027, 1, 1, 0)),
        )
        val rows = YearStatsCsv.rows(list)
        assertEquals(listOf("2027", "2026", "2025", "2024", "未知时间"), rows.map { it.yearLabel })
        assertEquals(listOf(1, 2, 1, 1, 1), rows.map { it.count })
        assertEquals(60L, rows[1].totalBytes)
        assertEquals(30L, rows[1].avgBytes)
        assertEquals(20L, rows[1].minBytes)
        assertEquals(40L, rows[1].maxBytes)
        assertEquals("33.3%", rows[1].percent)
        assertEquals("16.7%", rows[4].percent)
    }

    @Test
    fun build_bomHeaderAndRows() {
        val csv = YearStatsCsv.build(listOf(m("a.pdf", 12, ts(2026, 5, 1)), m("b.pdf", 18, ts(2025, 5, 1))))
        assertTrue(csv.startsWith("\uFEFF" + YearStatsCsv.HEADER + "\n"))
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(3, lines.size)
        assertEquals("2026,1,12,12,12,12,50.0%", lines[1])
        assertEquals("2025,1,18,18,18,18,50.0%", lines[2])
    }
}
