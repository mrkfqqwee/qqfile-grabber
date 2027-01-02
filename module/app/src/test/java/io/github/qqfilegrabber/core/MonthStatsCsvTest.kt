package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class MonthStatsCsvTest {

    private fun m(id: String, name: String, size: Long, timeSec: Long) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploadTimeSec = timeSec,
    )

    private fun ts(y: Int, mo: Int, d: Int) =
        LocalDateTime.of(y, mo, d, 12, 0).toEpochSecond(ZoneOffset.ofHours(8))

    @Test
    fun rows_groupsByMonth_newestFirst_unknownLast() {
        val dec = ts(2026, 12, 2)
        val nov = ts(2026, 11, 15)
        assertEquals("2026-12", Formats.monthOf(dec))
        assertEquals("2026-11", Formats.monthOf(nov))
        val list = listOf(
            m("1", "a.pdf", 100, dec),
            m("2", "b.pdf", 300, dec),
            m("3", "c.pdf", 50, nov),
            m("4", "d.pdf", 20, 0L),
        )
        val rows = MonthStatsCsv.rows(list)
        assertEquals(listOf("2026-12", "2026-11", MonthStatsCsv.UNKNOWN_MONTH), rows.map { it.month })
        val decRow = rows[0]
        assertEquals(2, decRow.count)
        assertEquals(400L, decRow.totalBytes)
        assertEquals(200L, decRow.avgBytes)
        assertEquals(100L, decRow.minBytes)
        assertEquals(300L, decRow.maxBytes)
        assertEquals("50.0%", decRow.percent)
        assertTrue(!decRow.unknown)
        val unknown = rows[2]
        assertEquals(1, unknown.count)
        assertEquals("25.0%", unknown.percent)
        assertTrue(unknown.unknown)
    }

    @Test
    fun build_hasBomAndHeader_andHandlesEmpty() {
        val empty = MonthStatsCsv.build(emptyList())
        assertEquals("\uFEFF" + MonthStatsCsv.HEADER + "\n", empty)
        assertTrue(MonthStatsCsv.rows(emptyList()).isEmpty())
        val csv = MonthStatsCsv.build(listOf(m("1", "a.pdf", 10, ts(2026, 12, 2))))
        val lines = csv.removePrefix("\uFEFF").split("\n").filter { it.isNotEmpty() }
        assertEquals(MonthStatsCsv.HEADER, lines[0])
        assertEquals("2026-12,1,10,10,10,10,100.0%", lines[1])
        assertEquals(2, lines.size)
    }
}
