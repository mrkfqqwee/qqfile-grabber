package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupWeekdayCsvTest {

    private fun ts(y: Int, mo: Int, d: Int, h: Int = 12): Long =
        java.time.LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))

    private fun m(
        id: String,
        code: Long,
        name: String,
        time: Long,
        size: Long = 10,
    ) = MatchEntry(
        fileId = id,
        name = "$id.pdf",
        folderPath = "",
        category = FileClassifier.categoryOf("$id.pdf"),
        size = size,
        busId = 102,
        uploadTimeSec = time,
        groupCode = code,
        groupName = name,
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(GroupWeekdayCsv.rows(emptyList()).isEmpty())
        val csv = GroupWeekdayCsv.build(emptyList())
        assertEquals("\uFEFF" + GroupWeekdayCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF群号,群名,星期,文件数,总大小(字节),群内占比\n"))
    }

    @Test
    fun rows_groupByGroupAndWeekday_sortedGroupAscWeekdayMonToSunUnknownLast() {
        // 2027-01-04 周一、2027-01-05 周二、2027-01-10 周日
        val mon = ts(2027, 1, 4, 9)
        val tue = ts(2027, 1, 5, 9)
        val sun = ts(2027, 1, 10, 9)
        val list = listOf(
            m("g200_unknown", 200, "二群", 0, 4),
            m("g200_sun", 200, "二群", sun, 20),
            m("g200_mon_a", 200, "二群", mon, 10),
            m("g200_mon_b", 200, "", mon, 30), // 同群号空群名沿用「二群」
            m("g100_tue", 100, "一群", tue, 8),
            m("g100_unknown", 100, "一群", -1, 6),
            m("g300_none", 300, "  ", 0, -9), // 空群名 → 未知群名；负数大小按 0
        )
        val rows = GroupWeekdayCsv.rows(list)
        // 群号升序：100 → 200 → 300；群内周一→周日，未知时间最后
        assertEquals(listOf(100L, 100L, 200L, 200L, 200L, 300L), rows.map { it.groupCode })
        assertEquals(listOf("周二", "未知时间", "周一", "周日", "未知时间", "未知时间"), rows.map { it.weekday })
        val g100 = rows.filter { it.groupCode == 100L }
        assertEquals("一群", g100[0].groupName)
        assertEquals("50.0%", g100[0].percent)
        assertEquals(1, g100[0].count)
        assertEquals(8L, g100[0].totalBytes)
        assertEquals("50.0%", g100[1].percent)
        assertEquals(6L, g100[1].totalBytes)

        val g200 = rows.filter { it.groupCode == 200L }
        assertTrue(g200.all { it.groupName == "二群" })
        val monRow = g200[0]
        assertEquals("周一", monRow.weekday)
        assertEquals(2, monRow.count)
        assertEquals(40L, monRow.totalBytes)
        assertEquals("50.0%", monRow.percent)
        assertEquals("周日", g200[1].weekday)
        assertEquals("25.0%", g200[1].percent)
        assertEquals("未知时间", g200[2].weekday)
        assertEquals(4L, g200[2].totalBytes)

        val g300 = rows[5]
        assertEquals("未知群名", g300.groupName)
        assertEquals("未知时间", g300.weekday)
        assertEquals(0L, g300.totalBytes)
        assertEquals("100.0%", g300.percent)
    }

    @Test
    fun rows_allSevenWeekdaysInOrder_andMissingGroupNameDoesNotDropRows() {
        val base = ts(2027, 1, 4, 12) // 周一
        val list = listOf(
            // 周日 → 周一乱序输入，验证固定顺序
            m("sun", 7, "", base + 6 * 86400, 7),
            m("mon", 7, "", base, 1),
            m("tue", 7, "", base + 86400, 2),
            m("wed", 7, "", base + 2 * 86400, 3),
            m("thu", 7, "", base + 3 * 86400, 4),
            m("fri", 7, "", base + 4 * 86400, 5),
            m("sat", 7, "", base + 5 * 86400, 6),
        )
        val rows = GroupWeekdayCsv.rows(list)
        assertEquals(listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日"), rows.map { it.weekday })
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), rows.map { it.weekdayOrder })
        assertTrue(rows.all { it.groupName == "未知群名" })
        assertTrue(rows.all { it.percent == "14.3%" })
    }

    @Test
    fun build_formatsRowsWithBomAndHeader() {
        val tue = ts(2027, 1, 5, 9) // 周二
        val list = listOf(
            m("a", 1001, "学习,群", tue, 20),
            m("b", 1001, "学习,群", 0, 5),
        )
        val lines = GroupWeekdayCsv.build(list).removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(3, lines.size)
        assertEquals("群号,群名,星期,文件数,总大小(字节),群内占比", lines[0])
        assertEquals("1001,\"学习,群\",周二,1,20,50.0%", lines[1])
        assertEquals("1001,\"学习,群\",未知时间,1,5,50.0%", lines[2])
    }
}
