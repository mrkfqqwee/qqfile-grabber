package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DayStatsCsvTest {

    private fun ts(y: Int, mo: Int, d: Int, h: Int = 12): Long =
        java.time.LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(java.time.ZoneOffset.UTC)

    private fun m(name: String, size: Long, time: Long) = MatchEntry(
        fileId = "id-$name", name = name, folderPath = "", category = FileCategory.OTHER,
        size = size, busId = 102, uploadTimeSec = time,
    )

    @Test
    fun empty_hasNoRows_andBuildIsHeaderOnly() {
        assertTrue(DayStatsCsv.rows(emptyList()).isEmpty())
        assertEquals("\uFEFF" + DayStatsCsv.HEADER + "\n", DayStatsCsv.build(emptyList()))
    }

    @Test
    fun rows_sortedByDay_unknownLast_withStats() {
        val tPrev = ts(2026, 12, 20, 12)
        val t1 = ts(2027, 1, 7, 12)
        val t2 = ts(2027, 1, 7, 13)
        val tNext = ts(2027, 1, 10, 12)
        val dPrev = Formats.dateOf(tPrev)
        val d1 = Formats.dateOf(t1)
        val dNext = Formats.dateOf(tNext)
        assertEquals(d1, Formats.dateOf(t2))
        val list = listOf(
            m("unknown.bin", 5, 0),
            m("next.pdf", 40, tNext),
            m("prev.pdf", 7, tPrev),
            m("d1b.pdf", 30, t2),
            m("d1a.pdf", 10, t1),
        )
        val rows = DayStatsCsv.rows(list)
        assertEquals(listOf(dPrev, d1, dNext, "未知时间"), rows.map { it.day })
        assertEquals(listOf(1, 2, 1, 1), rows.map { it.count })
        assertEquals(40L, rows[1].totalBytes)
        assertEquals(20L, rows[1].avgBytes)
        assertEquals(10L, rows[1].minBytes)
        assertEquals(30L, rows[1].maxBytes)
        assertEquals("40.0%", rows[1].percent)
        assertEquals("20.0%", rows[0].percent)
        assertEquals(5L, rows[3].totalBytes)
        assertEquals("20.0%", rows[3].percent)
        // 负大小按 0 处理，不影响计数
        val neg = DayStatsCsv.rows(listOf(m("neg.bin", -100, t1)))
        assertEquals(1, neg.size)
        assertEquals(0L, neg[0].totalBytes)
        assertEquals(0L, neg[0].minBytes)
        assertEquals(0L, neg[0].maxBytes)
        assertEquals("100.0%", neg[0].percent)
    }

    @Test
    fun build_bomHeaderAndRows() {
        val t1 = ts(2027, 1, 7, 12)
        val t2 = ts(2027, 1, 7, 13)
        val tNext = ts(2027, 1, 10, 12)
        val d1 = Formats.dateOf(t1)
        val dNext = Formats.dateOf(tNext)
        val csv = DayStatsCsv.build(listOf(m("a.pdf", 10, t1), m("b.pdf", 30, t2), m("c.pdf", 20, tNext)))
        assertTrue(csv.startsWith("\uFEFF" + DayStatsCsv.HEADER + "\n"))
        assertEquals("上传日期,文件数,总大小(字节),平均大小(字节),最小(字节),最大(字节),文件数占比", DayStatsCsv.HEADER)
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(3, lines.size)
        assertEquals("$d1,2,40,20,10,30,66.7%", lines[1])
        assertEquals("$dNext,1,20,20,20,20,33.3%", lines[2])
    }

    @Test
    fun unknownTimeOnly_isLastRow() {
        val rows = DayStatsCsv.rows(listOf(m("u1.bin", 3, 0), m("u2.bin", 7, -5)))
        assertEquals(1, rows.size)
        assertEquals("未知时间", rows[0].day)
        assertEquals(2, rows[0].count)
        assertEquals(10L, rows[0].totalBytes)
        assertEquals("100.0%", rows[0].percent)
    }
}
