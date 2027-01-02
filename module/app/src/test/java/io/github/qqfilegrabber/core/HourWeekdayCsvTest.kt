package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class HourWeekdayCsvTest {

    private fun ts(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0) =
        LocalDateTime.of(y, mo, d, h, mi).toEpochSecond(ZoneOffset.UTC)

    private fun m(id: String, time: Long, size: Long) = MatchEntry(
        fileId = id,
        name = "$id.pdf",
        folderPath = "",
        category = FileCategory.DOC,
        size = size,
        busId = 102,
        uploadTimeSec = time,
    )

    @Test
    fun empty_onlyHeaderWithBom() {
        assertEquals("上传时段,星期,文件数,总大小(字节),时段内占比", HourWeekdayCsv.HEADER)
        assertEquals(
            "\uFEFF上传时段,星期,文件数,总大小(字节),时段内占比\n",
            HourWeekdayCsv.build(emptyList()),
        )
        assertTrue(HourWeekdayCsv.rows(emptyList()).isEmpty())
    }

    @Test
    fun rows_groupByBeijingHourAndWeekday_sortsHourThenWeekdayUnknownLast() {
        // 2025-12-31 16:30 UTC = 北京时间 2026-01-01 00:30 周四（0时）
        // 2026-01-01 00:00 UTC = 北京时间 2026-01-01 08:00 周四（8时）
        // 2026-01-02 01:15 UTC = 北京时间 2026-01-02 09:15 周五（9时）
        val list = listOf(
            m("a", ts(2026, 1, 1, 0, 0), 10),
            m("b", ts(2026, 1, 1, 0, 30), 20),
            m("c", ts(2026, 1, 2, 1, 15), 30),
            m("d", ts(2025, 12, 31, 16, 30), 40),
            m("e", 0L, -5),
            m("f", -1L, 5),
        )
        val rows = HourWeekdayCsv.rows(list)
        assertEquals(
            listOf(
                "0时" to "周四",
                "8时" to "周四",
                "9时" to "周五",
                "未知时间" to "未知时间",
            ),
            rows.map { it.hourLabel to it.weekday },
        )
        assertEquals(listOf(1, 2, 1, 2), rows.map { it.count })
        assertEquals(listOf(40L, 30L, 30L, 5L), rows.map { it.totalBytes })
        assertEquals(listOf("100.0%", "100.0%", "100.0%", "100.0%"), rows.map { it.percent })
        assertEquals(listOf(0, 8, 9, 24), rows.map { it.hourOrder })
        assertEquals(listOf(4, 4, 5, 8), rows.map { it.weekdayOrder })
    }

    @Test
    fun rows_percentWithinHour_andSameHourWeekdayOrder() {
        // 同一 8 时：周三（2026-01-07 00:00 UTC = 北京 08:00 周三）1 个 30B；周四 2 个共 30B
        val list = listOf(
            m("wed", ts(2026, 1, 7, 0, 0), 30),
            m("thu1", ts(2026, 1, 1, 0, 0), 10),
            m("thu2", ts(2026, 1, 1, 0, 30), 20),
        )
        val rows = HourWeekdayCsv.rows(list)
        assertEquals(listOf("周三", "周四"), rows.map { it.weekday })
        assertTrue(rows.all { it.hourLabel == "8时" && it.hourOrder == 8 })
        assertEquals(listOf(3, 4), rows.map { it.weekdayOrder })
        assertEquals(listOf(1, 2), rows.map { it.count })
        assertEquals(listOf(30L, 30L), rows.map { it.totalBytes })
        assertEquals(listOf("33.3%", "66.7%"), rows.map { it.percent })
    }

    @Test
    fun rows_unknownAndExtremeTimestamp_sameRuleAsHourAndWeekdayStats() {
        val max = Long.MAX_VALUE
        val list = listOf(
            m("x", max, 10),
            m("y", max, 20),
            m("z", 0L, 30),
        )
        val rows = HourWeekdayCsv.rows(list)
        val expectedHour = ScanConfig.beijingHour(max).coerceIn(0, 23)
        val expectedWd = ScanConfig.beijingWeekday(max).coerceIn(1, 7)
        assertEquals("${expectedHour}时", rows[0].hourLabel)
        assertEquals(listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")[expectedWd - 1], rows[0].weekday)
        assertEquals(2, rows[0].count)
        assertEquals(30L, rows[0].totalBytes)
        assertEquals("100.0%", rows[0].percent)
        assertEquals("未知时间", rows[1].hourLabel)
        assertEquals("未知时间", rows[1].weekday)
        assertEquals(1, rows[1].count)
        assertEquals(30L, rows[1].totalBytes)
        assertEquals(24, rows[1].hourOrder)
        assertEquals(8, rows[1].weekdayOrder)
    }

    @Test
    fun build_writesHeaderAndRowsWithBom() {
        val csv = HourWeekdayCsv.build(listOf(m("a", ts(2026, 1, 1, 0, 0), 10)))
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(2, lines.size)
        assertEquals("上传时段,星期,文件数,总大小(字节),时段内占比", lines[0])
        assertEquals("8时,周四,1,10,100.0%", lines[1])
    }
}
