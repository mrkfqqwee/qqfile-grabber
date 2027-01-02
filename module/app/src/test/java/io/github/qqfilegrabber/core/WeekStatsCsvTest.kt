package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekStatsCsvTest {

    private fun ts(y: Int, mo: Int, d: Int, h: Int = 12): Long =
        java.time.LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))

    private fun m(name: String, size: Long, time: Long) = MatchEntry(
        fileId = "id-$name", name = name, folderPath = "", category = FileCategory.OTHER,
        size = size, busId = 102, uploadTimeSec = time,
    )

    @Test
    fun empty_hasNoRows_andBuildIsHeaderOnly() {
        assertTrue(WeekStatsCsv.rows(emptyList()).isEmpty())
        assertEquals("\uFEFF" + WeekStatsCsv.HEADER + "\n", WeekStatsCsv.build(emptyList()))
    }

    @Test
    fun rows_sortedByWeek_unknownLast_withStats() {
        val tPrev = ts(2026, 12, 20, 12)
        val t1 = ts(2027, 1, 7, 12)
        val t2 = ts(2027, 1, 8, 12)
        val tNext = ts(2027, 1, 15, 12)
        val wPrev = Formats.weekOf(tPrev)
        val w1 = Formats.weekOf(t1)
        val wNext = Formats.weekOf(tNext)
        assertEquals(w1, Formats.weekOf(t2))
        val list = listOf(
            m("unknown.bin", 5, 0),
            m("next.pdf", 40, tNext),
            m("prev.pdf", 7, tPrev),
            m("w1b.pdf", 30, t2),
            m("w1a.pdf", 10, t1),
        )
        val rows = WeekStatsCsv.rows(list)
        assertEquals(listOf(wPrev, w1, wNext, "未知时间"), rows.map { it.week })
        assertEquals(listOf(1, 2, 1, 1), rows.map { it.count })
        assertEquals(40L, rows[1].totalBytes)
        assertEquals(20L, rows[1].avgBytes)
        assertEquals(10L, rows[1].minBytes)
        assertEquals(30L, rows[1].maxBytes)
        assertEquals("40.0%", rows[1].percent)
        assertEquals("20.0%", rows[0].percent)
        assertEquals(5L, rows[3].totalBytes)
        assertEquals("20.0%", rows[3].percent)
    }

    @Test
    fun build_bomHeaderAndRows() {
        val t1 = ts(2027, 1, 7, 12)
        val t2 = ts(2027, 1, 8, 12)
        val tNext = ts(2027, 1, 15, 12)
        val csv = WeekStatsCsv.build(listOf(m("a.pdf", 10, t1), m("b.pdf", 30, t2), m("c.pdf", 20, tNext)))
        assertTrue(csv.startsWith("\uFEFF" + WeekStatsCsv.HEADER + "\n"))
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(3, lines.size)
        assertEquals("${Formats.weekOf(t1)},2,40,20,10,30,66.7%", lines[1])
        assertEquals("${Formats.weekOf(tNext)},1,20,20,20,20,33.3%", lines[2])
    }
}
