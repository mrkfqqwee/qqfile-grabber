package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class SizeMonthCsvTest {

    private fun ts(y: Int, mo: Int, d: Int = 15, h: Int = 4) =
        LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(ZoneOffset.UTC)

    private fun m(id: String, name: String, time: Long, size: Long) = MatchEntry(
        fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
        size = size, busId = 102, uploadTimeSec = time,
    )

    @Test
    fun empty_onlyHeaderWithBom() {
        assertEquals("大小档,月份,文件数,总大小(字节),大小档内占比", SizeMonthCsv.HEADER)
        assertEquals("\uFEFF大小档,月份,文件数,总大小(字节),大小档内占比\n", SizeMonthCsv.build(emptyList()))
        assertTrue(SizeMonthCsv.rows(emptyList()).isEmpty())
    }

    @Test
    fun rows_groupByBucketAndMonth_sortsTotalDescBucketOrderMonthNewestUnknownLast() {
        val mb = 1024L * 1024L
        val list = listOf(
            m("s1", "a.pdf", ts(2027, 3), 10),
            m("s2", "b.pdf", ts(2027, 3), 20),
            m("s3", "c.pdf", 0L, -5), // 负数归 0 / 小于1MB，时间缺失 → 未知时间
            m("m1", "d.pdf", ts(2027, 3), mb),
            m("m2", "e.pdf", ts(2026, 12), 2 * mb),
            m("l1", "f.mp4", 0L, 10 * mb), // 10-100MB，未知月份
            m("h1", "g.mp4", ts(2027, 3), 100 * mb),
        )
        val rows = SizeMonthCsv.rows(list)
        // 大小档合计文件数降序：小于1MB=3、1-10MB=2、10-100MB=1、100MB以上=1；
        // 合计相同按固定顺序（10-100MB 在 100MB以上 前）；同档月份从新到旧，未知时间最后
        assertEquals(
            listOf("小于1MB", "小于1MB", "1-10MB", "1-10MB", "10-100MB", "100MB以上"),
            rows.map { it.bucket },
        )
        assertEquals(
            listOf("2027-03", "未知时间", "2027-03", "2026-12", "未知时间", "2027-03"),
            rows.map { it.month },
        )
        assertEquals(listOf(2, 1, 1, 1, 1, 1), rows.map { it.count })
        assertEquals(listOf(30L, 0L, mb, 2 * mb, 10 * mb, 100 * mb), rows.map { it.totalBytes })
        assertEquals(listOf("66.7%", "33.3%", "50.0%", "50.0%", "100.0%", "100.0%"), rows.map { it.percent })
        assertEquals(listOf(false, true, false, false, true, false), rows.map { it.unknownMonth })
    }

    @Test
    fun rows_useBeijingMonth_acrossMonthBoundary() {
        // UTC 2026-01-31 15:30 = 北京 23:30，仍归 2026-01
        // UTC 2026-01-31 16:30 = 北京 2 月 1 日 00:30，归 2026-02
        val list = listOf(
            m("a", "a.pdf", LocalDateTime.of(2026, 1, 31, 15, 30).toEpochSecond(ZoneOffset.UTC), 10),
            m("b", "b.pdf", LocalDateTime.of(2026, 1, 31, 16, 30).toEpochSecond(ZoneOffset.UTC), 20),
        )
        val rows = SizeMonthCsv.rows(list)
        assertEquals(listOf("2026-02", "2026-01"), rows.map { it.month })
        assertEquals(listOf(20L, 10L), rows.map { it.totalBytes })
    }

    @Test
    fun rows_tieOnTotalBucketFixedOrder_andZeroSizeClamp() {
        val mb = 1024L * 1024L
        val t = ts(2027, 1)
        val list = listOf(
            m("h", "a.mp4", t, 100 * mb),
            m("l", "b.mp4", t, 10 * mb),
            m("m", "c.pdf", t, mb),
            m("s", "d.pdf", t, 1),
        )
        val rows = SizeMonthCsv.rows(list)
        assertEquals(listOf("小于1MB", "1-10MB", "10-100MB", "100MB以上"), rows.map { it.bucket })
        assertTrue(rows.all { it.percent == "100.0%" && it.count == 1 })
        assertFalse(rows.any { it.unknownMonth })
    }

    @Test
    fun build_writesHeaderAndRowsWithEscaping() {
        val list = listOf(
            m("a", "a.pdf", ts(2027, 2), 10),
            m("b", "b.pdf", ts(2027, 2), 20),
        )
        val csv = SizeMonthCsv.build(list)
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals("大小档,月份,文件数,总大小(字节),大小档内占比", lines[0])
        assertEquals("小于1MB,2027-02,2,30,100.0%", lines[1])
        assertEquals(2, lines.size)
    }
}
