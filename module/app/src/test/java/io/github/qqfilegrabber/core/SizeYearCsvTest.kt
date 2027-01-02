package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class SizeYearCsvTest {
    private fun utc(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        LocalDateTime.of(y, mo, d, h, mi).toEpochSecond(ZoneOffset.UTC)

    // 北京时间当天 12:00
    private fun ts(y: Int, mo: Int, d: Int = 15): Long = utc(y, mo, d, 4, 0)

    private fun m(id: String, name: String, time: Long, size: Long = 10) = MatchEntry(
        fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
        size = size, busId = 102, uploadTimeSec = time,
    )

    private val mb = 1024L * 1024L

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(SizeYearCsv.rows(emptyList()).isEmpty())
        assertEquals("\uFEFF" + SizeYearCsv.HEADER + "\n", SizeYearCsv.build(emptyList()))
    }

    @Test
    fun rows_groupByBucketAndYear_sortsTotalDescBucketOrderYearNewestUnknownLast() {
        val y2026 = ts(2026, 5)
        val y2027 = ts(2027, 2)
        val list = listOf(
            m("s1", "a.pdf", y2027, 10), m("s2", "b.pdf", y2027, 20), m("s3", "c.pdf", 0L, -5),
            m("m1", "a.pdf", y2027, mb), m("m2", "b.pdf", y2026, 2 * mb),
            m("l1", "a.pdf", 0L, 10 * mb), m("h1", "a.mp4", y2027, 100 * mb),
        )
        val rows = SizeYearCsv.rows(list)
        assertEquals(
            listOf("小于1MB", "小于1MB", "1-10MB", "1-10MB", "10-100MB", "100MB以上"),
            rows.map { it.bucket },
        )
        assertEquals(listOf("2027", "未知时间", "2027", "2026", "未知时间", "2027"), rows.map { it.year })
        assertEquals("66.7%", rows[0].percent)
        assertFalse(rows[0].unknownYear)
        assertEquals(0L, rows[1].totalBytes)
        assertEquals("33.3%", rows[1].percent)
        assertTrue(rows[1].unknownYear)
        assertEquals("50.0%", rows[2].percent)
        assertEquals("50.0%", rows[3].percent)
        assertEquals("100.0%", rows[4].percent)
        assertEquals("100.0%", rows[5].percent)
    }

    @Test
    fun rows_useBeijingYear_acrossNewYearBoundary() {
        // UTC 2026-12-31 16:30 = 北京时间 2027-01-01 00:30 → 2027
        val rows = SizeYearCsv.rows(listOf(m("a", "a.pdf", utc(2026, 12, 31, 16, 30), mb)))
        assertEquals("2027", rows.single().year)
        assertEquals("100.0%", rows.single().percent)
        // UTC 2026-12-31 15:30 = 北京时间 2026-12-31 23:30 → 仍是 2026
        val rows2 = SizeYearCsv.rows(listOf(m("a", "a.pdf", utc(2026, 12, 31, 15, 30), mb)))
        assertEquals("2026", rows2.single().year)
    }

    @Test
    fun rows_tieOnTotal_usesFixedBucketOrder() {
        val t = ts(2027, 2)
        val rows = SizeYearCsv.rows(
            listOf(m("h", "a.mp4", t, 100 * mb), m("l", "a.mp4", t, 10 * mb), m("m", "a.mp4", t, mb), m("s", "a.mp4", t, 10)),
        )
        assertEquals(listOf("小于1MB", "1-10MB", "10-100MB", "100MB以上"), rows.map { it.bucket })
        assertEquals(listOf("2027", "2027", "2027", "2027"), rows.map { it.year })
    }

    @Test
    fun build_writesHeaderAndRows() {
        val csv = SizeYearCsv.build(listOf(m("1", "a.pdf", ts(2027, 2), 10), m("2", "b.pdf", ts(2027, 2), 20)))
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        assertEquals(SizeYearCsv.HEADER, lines[0].removePrefix("\uFEFF"))
        assertEquals("小于1MB,2027,2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
