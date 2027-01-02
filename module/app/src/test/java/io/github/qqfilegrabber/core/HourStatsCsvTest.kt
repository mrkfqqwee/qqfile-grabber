package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HourStatsCsvTest {

    private fun ts(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0): Long =
        java.time.LocalDateTime.of(y, mo, d, h, mi).toEpochSecond(java.time.ZoneOffset.ofHours(8))

    private fun m(name: String, size: Long, time: Long) = MatchEntry(
        fileId = "id-$name", name = name, folderPath = "", category = FileCategory.OTHER,
        size = size, busId = 102, uploadTimeSec = time,
    )

    @Test
    fun empty_hasNoRows_andBuildIsHeaderOnly() {
        assertTrue(HourStatsCsv.rows(emptyList()).isEmpty())
        assertEquals("\uFEFF" + HourStatsCsv.HEADER + "\n", HourStatsCsv.build(emptyList()))
    }

    @Test
    fun rows_orderedByHourAscending_unknownLast_withStats() {
        val list = listOf(
            m("unknown.bin", 7, 0),
            m("late.pdf", 50, ts(2027, 1, 2, 23, 59)),
            m("mid1.pdf", 10, ts(2027, 1, 2, 13, 0)),
            m("mid2.pdf", 30, ts(2027, 1, 2, 13, 30)),
            m("zero.pdf", 20, ts(2027, 1, 2, 0, 0)),
        )
        val rows = HourStatsCsv.rows(list)
        assertEquals(listOf("0时", "13时", "23时", "未知时间"), rows.map { it.hourLabel })
        assertEquals(listOf(1, 2, 1, 1), rows.map { it.count })
        assertEquals(40L, rows[1].totalBytes)
        assertEquals(20L, rows[1].avgBytes)
        assertEquals(10L, rows[1].minBytes)
        assertEquals(30L, rows[1].maxBytes)
        assertEquals("40.0%", rows[1].percent)
        assertEquals("20.0%", rows[0].percent)
        assertEquals("20.0%", rows[2].percent)
        assertEquals("20.0%", rows[3].percent)
    }

    @Test
    fun build_bomHeaderAndRows() {
        val csv = HourStatsCsv.build(listOf(m("a.pdf", 15, ts(2027, 1, 2, 6, 0))))
        assertTrue(csv.startsWith("\uFEFF" + HourStatsCsv.HEADER + "\n"))
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(2, lines.size)
        assertEquals("6时,1,15,15,15,15,100.0%", lines[1])
    }
}
