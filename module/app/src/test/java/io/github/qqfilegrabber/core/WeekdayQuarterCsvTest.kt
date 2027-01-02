package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class WeekdayQuarterCsvTest {

    private fun ts(y: Int, mo: Int, d: Int, h: Int = 4) =
        LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(ZoneOffset.UTC)

    private fun m(id: String, name: String, time: Long, size: Long) = MatchEntry(
        fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
        size = size, busId = 102, uploadTimeSec = time,
    )

    @Test
    fun empty_onlyHeaderWithBom() {
        assertEquals("星期,季度,文件数,总大小(字节),星期内占比", WeekdayQuarterCsv.HEADER)
        assertEquals("\uFEFF星期,季度,文件数,总大小(字节),星期内占比\n", WeekdayQuarterCsv.build(emptyList()))
        assertTrue(WeekdayQuarterCsv.rows(emptyList()).isEmpty())
    }

    @Test
    fun rows_groupByWeekdayAndQuarter_sortsWeekdayThenQuarter() {
        // 北京时间 2026-01-05 周一（Q1）、2026-04-06 周一（Q2）、2026-01-06 周二（Q1）、
        // 2026-11-08 周日（Q4）；时间缺失 → 未知时间 / 未知时间
        val list = listOf(
            m("sun_q4", "f.pdf", ts(2026, 11, 8), 70),
            m("mon_q1_b", "b.pdf", ts(2026, 1, 5), 20),
            m("mon_q1_a", "a.pdf", ts(2026, 1, 5), 10),
            m("tue_q1", "d.pdf", ts(2026, 1, 6), 40),
            m("mon_q2", "c.pdf", ts(2026, 4, 6), 30),
            m("unknown", "e.pdf", 0L, -5), // 负数按 0
        )
        val rows = WeekdayQuarterCsv.rows(list)
        // 周一→周日，未知时间最后；同一星期内 Q1→Q4，未知时间最后
        assertEquals(listOf("周一", "周一", "周二", "周日", "未知时间"), rows.map { it.weekday })
        assertEquals(listOf("Q1", "Q2", "Q1", "Q4", "未知时间"), rows.map { it.quarter })
        assertEquals(listOf(2, 1, 1, 1, 1), rows.map { it.count })
        assertEquals(listOf(30L, 30L, 40L, 70L, 0L), rows.map { it.totalBytes })
        assertEquals(listOf("66.7%", "33.3%", "100.0%", "100.0%", "100.0%"), rows.map { it.percent })
        assertEquals(listOf(1, 1, 2, 7, 8), rows.map { it.weekdayOrder })
        assertEquals(listOf(1, 2, 1, 4, 5), rows.map { it.quarterOrder })
    }

    @Test
    fun rows_useBeijingWeekdayAndQuarter_acrossDayBoundary() {
        // UTC 2026-01-04 周日 16:30 = 北京时间周一 2026-01-05 00:30 → 周一 Q1
        // UTC 2026-01-04 周日 15:30 = 北京时间周日 23:30 → 周日 Q1
        val list = listOf(
            m("mon", "a.pdf", LocalDateTime.of(2026, 1, 4, 16, 30).toEpochSecond(ZoneOffset.UTC), 10),
            m("sun", "b.pdf", LocalDateTime.of(2026, 1, 4, 15, 30).toEpochSecond(ZoneOffset.UTC), 20),
        )
        val rows = WeekdayQuarterCsv.rows(list)
        assertEquals(listOf("周一", "周日"), rows.map { it.weekday })
        assertEquals(listOf("Q1", "Q1"), rows.map { it.quarter })
    }

    @Test
    fun rows_unknownQuarterWithKnownWeekday_andMissingTime() {
        // 极端时间无法解析 → 星期未知 / 季度未知；正常时间在 Q3
        val list = listOf(
            m("q3", "a.pdf", ts(2026, 8, 3), 10), // 2026-08-03 周一
            m("bad", "b.pdf", Long.MAX_VALUE, 20),
        )
        val rows = WeekdayQuarterCsv.rows(list)
        assertEquals(listOf("周一", "未知时间"), rows.map { it.weekday })
        assertEquals(listOf("Q3", "未知时间"), rows.map { it.quarter })
        assertEquals(listOf(1, 1), rows.map { it.count })
        assertEquals(listOf("100.0%", "100.0%"), rows.map { it.percent })
    }

    @Test
    fun build_writesHeaderAndRows() {
        val list = listOf(
            m("a", "a.pdf", ts(2026, 1, 5), 10),
            m("b", "b.pdf", ts(2026, 1, 5), 20),
        )
        val csv = WeekdayQuarterCsv.build(list)
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(2, lines.size)
        assertEquals("星期,季度,文件数,总大小(字节),星期内占比", lines[0])
        assertEquals("周一,Q1,2,30,100.0%", lines[1])
    }
}
