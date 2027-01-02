package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class SizeQuarterCsvTest {
    private fun ts(y: Int, mo: Int, d: Int = 15): Long =
        LocalDateTime.of(y, mo, d, 12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()

    private fun m(id: String, name: String, time: Long, size: Long = 10) = MatchEntry(
        fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
        size = size, busId = 102, uploadTimeSec = time,
    )

    private val mb = 1024L * 1024L

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(SizeQuarterCsv.rows(emptyList()).isEmpty())
        assertEquals("\uFEFF" + SizeQuarterCsv.HEADER + "\n", SizeQuarterCsv.build(emptyList()))
    }

    @Test
    fun rows_groupByBucketAndQuarter_sortsTotalDescBucketOrderQuarterUnknownLast() {
        val q1 = ts(2027, 2)
        val q2 = ts(2026, 5)
        val q4 = ts(2026, 11)
        val list = listOf(
            m("s1", "a.pdf", q1, 10), m("s2", "b.pdf", q1, 20), m("s3", "c.pdf", 0L, -5),
            m("m1", "a.pdf", q1, mb), m("m2", "b.pdf", q2, 2 * mb),
            m("l1", "a.pdf", 0L, 10 * mb), m("h1", "a.mp4", q4, 100 * mb),
        )
        val rows = SizeQuarterCsv.rows(list)
        assertEquals(
            listOf("小于1MB", "小于1MB", "1-10MB", "1-10MB", "10-100MB", "100MB以上"),
            rows.map { it.bucket },
        )
        assertEquals(listOf("Q1", "未知时间", "Q1", "Q2", "未知时间", "Q4"), rows.map { it.quarter })
        assertEquals(listOf(1, 5, 1, 2, 5, 4), rows.map { it.quarterOrder })
        assertEquals("66.7%", rows[0].percent)
        assertEquals(0L, rows[1].totalBytes)
        assertEquals("33.3%", rows[1].percent)
        assertEquals("50.0%", rows[2].percent)
        assertEquals("100.0%", rows[5].percent)
    }

    @Test
    fun rows_allFourQuartersInOrder_unknownLast() {
        val list = listOf(
            m("u", "u.pdf", 0L), m("q4", "d.pdf", ts(2026, 11)), m("q1", "a.pdf", ts(2026, 2)),
            m("q3", "c.pdf", ts(2026, 8)), m("q2", "b.pdf", ts(2026, 5)),
        )
        val rows = SizeQuarterCsv.rows(list)
        assertEquals(listOf("Q1", "Q2", "Q3", "Q4", "未知时间"), rows.map { it.quarter })
        assertEquals(listOf(1, 2, 3, 4, 5), rows.map { it.quarterOrder })
        assertTrue(rows.all { it.percent == "20.0%" })
    }

    @Test
    fun rows_tieOnTotal_usesFixedBucketOrder() {
        val t = ts(2027, 2)
        val rows = SizeQuarterCsv.rows(
            listOf(m("h", "a.mp4", t, 100 * mb), m("l", "a.mp4", t, 10 * mb), m("m", "a.mp4", t, mb), m("s", "a.mp4", t, 10)),
        )
        assertEquals(listOf("小于1MB", "1-10MB", "10-100MB", "100MB以上"), rows.map { it.bucket })
    }

    @Test
    fun build_writesHeaderAndRows() {
        val csv = SizeQuarterCsv.build(listOf(m("1", "a.pdf", ts(2027, 2), 10), m("2", "b.pdf", ts(2027, 2), 20)))
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        assertEquals(SizeQuarterCsv.HEADER, lines[0].removePrefix("\uFEFF"))
        assertEquals("小于1MB,Q1,2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
