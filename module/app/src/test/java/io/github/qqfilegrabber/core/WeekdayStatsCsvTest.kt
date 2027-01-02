package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekdayStatsCsvTest {

    private fun ts(y: Int, mo: Int, d: Int, h: Int = 12): Long =
        java.time.LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))

    private fun m(name: String, size: Long, time: Long) = MatchEntry(
        fileId = "id-$name", name = name, folderPath = "", category = FileCategory.OTHER,
        size = size, busId = 102, uploadTimeSec = time,
    )

    @Test
    fun empty_hasNoRows_andBuildIsHeaderOnly() {
        assertTrue(WeekdayStatsCsv.rows(emptyList()).isEmpty())
        assertEquals("\uFEFF" + WeekdayStatsCsv.HEADER + "\n", WeekdayStatsCsv.build(emptyList()))
    }

    @Test
    fun rows_orderedMondayToSunday_unknownLast_withStats() {
        // 2027-01-04 周一、2027-01-10 周日、2026-12-28 周一
        val mon1 = ts(2027, 1, 4, 9)
        val mon2 = ts(2026, 12, 28, 9)
        val sun = ts(2027, 1, 10, 9)
        val list = listOf(
            m("unknown.bin", 5, 0),
            m("sun.pdf", 40, sun),
            m("mon1.pdf", 10, mon1),
            m("mon2.pdf", 30, mon2),
        )
        val rows = WeekdayStatsCsv.rows(list)
        assertEquals(listOf("周一", "周日", "未知时间"), rows.map { it.weekday })
        assertEquals(listOf(2, 1, 1), rows.map { it.count })
        assertEquals(40L, rows[0].totalBytes)
        assertEquals(20L, rows[0].avgBytes)
        assertEquals(10L, rows[0].minBytes)
        assertEquals(30L, rows[0].maxBytes)
        assertEquals("50.0%", rows[0].percent)
        assertEquals("周日", rows[1].weekday)
        assertEquals("25.0%", rows[1].percent)
        assertEquals("未知时间", rows[2].weekday)
        assertEquals(5L, rows[2].totalBytes)
        assertEquals("25.0%", rows[2].percent)
    }

    @Test
    fun build_bomHeaderAndRows() {
        val mon = ts(2027, 1, 4, 9)
        val csv = WeekdayStatsCsv.build(listOf(m("a.pdf", 10, mon), m("b.pdf", 10, mon)))
        assertTrue(csv.startsWith("\uFEFF" + WeekdayStatsCsv.HEADER + "\n"))
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(2, lines.size)
        assertEquals("周一,2,20,10,10,10,100.0%", lines[1])
    }
}
