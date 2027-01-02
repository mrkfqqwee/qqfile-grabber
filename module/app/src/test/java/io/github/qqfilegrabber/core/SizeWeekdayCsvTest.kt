package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class SizeWeekdayCsvTest {

    private fun ts(y: Int, mo: Int, d: Int, h: Int = 12): Long =
        LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(ZoneOffset.ofHours(8))

    private fun m(id: String, name: String, time: Long, size: Long = 10) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploadTimeSec = time,
    )

    private val mb = 1024L * 1024L

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(SizeWeekdayCsv.rows(emptyList()).isEmpty())
        val csv = SizeWeekdayCsv.build(emptyList())
        assertEquals("\uFEFF" + SizeWeekdayCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF大小档,星期,文件数,总大小(字节),大小档内占比\n"))
    }

    @Test
    fun rows_groupByBucketAndWeekday_sortsTotalDescBucketOrderMonToSunUnknownLast() {
        val mon = ts(2027, 1, 4, 9)
        val tue = ts(2027, 1, 5, 9)
        val sun = ts(2027, 1, 10, 9)
        val list = listOf(
            // 小于1MB：周一 2 个、未知时间 1 个（负数大小按 0）
            m("s1", "a.pdf", mon, 10),
            m("s2", "b.pdf", mon, 20),
            m("s3", "c.pdf", 0L, -5),
            // 1-10MB：周一 1 个、周二 1 个
            m("m1", "a.pdf", mon, mb),
            m("m2", "b.pdf", tue, 2 * mb),
            // 10-100MB：未知时间 1 个
            m("l1", "a.pdf", 0L, 10 * mb),
            // 100MB以上：周日 1 个
            m("h1", "a.mp4", sun, 100 * mb),
        )
        val rows = SizeWeekdayCsv.rows(list)
        // 小于1MB 3 → 1-10MB 2 → 10-100MB 1 → 100MB以上 1（同数量按大小档固定顺序）
        assertEquals(
            listOf("小于1MB", "小于1MB", "1-10MB", "1-10MB", "10-100MB", "100MB以上"),
            rows.map { it.bucket },
        )
        assertEquals(
            listOf("周一", "未知时间", "周一", "周二", "未知时间", "周日"),
            rows.map { it.weekday },
        )
        assertEquals(listOf(1, 8, 1, 2, 8, 7), rows.map { it.weekdayOrder })
        assertEquals(2, rows[0].count)
        assertEquals(30L, rows[0].totalBytes)
        assertEquals("66.7%", rows[0].percent)
        assertEquals(0L, rows[1].totalBytes)
        assertEquals("33.3%", rows[1].percent)
        assertEquals("50.0%", rows[2].percent)
        assertEquals("50.0%", rows[3].percent)
        assertEquals("100.0%", rows[4].percent)
        assertEquals("100.0%", rows[5].percent)
    }

    @Test
    fun rows_allSevenWeekdaysInOrder_unknownLast() {
        val base = ts(2027, 1, 4, 12) // 周一
        val list = listOf(
            m("unk", "u.pdf", 0L, 10),
            m("sun", "sun.pdf", base + 6 * 86400, 10),
            m("mon", "mon.pdf", base, 10),
            m("tue", "tue.pdf", base + 86400, 10),
            m("wed", "wed.pdf", base + 2 * 86400, 10),
            m("thu", "thu.pdf", base + 3 * 86400, 10),
            m("fri", "fri.pdf", base + 4 * 86400, 10),
            m("sat", "sat.pdf", base + 5 * 86400, 10),
        )
        val rows = SizeWeekdayCsv.rows(list)
        assertEquals(8, rows.size)
        assertEquals(
            listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日", "未知时间"),
            rows.map { it.weekday },
        )
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8), rows.map { it.weekdayOrder })
        assertTrue(rows.all { it.percent == "12.5%" })
    }

    @Test
    fun rows_tieOnTotal_usesFixedBucketOrder() {
        val t = ts(2027, 1, 4, 12)
        val list = listOf(
            m("h", "a.mp4", t, 100 * mb),
            m("l", "a.mp4", t, 10 * mb),
            m("m", "a.mp4", t, mb),
            m("s", "a.mp4", t, 10),
        )
        val rows = SizeWeekdayCsv.rows(list)
        assertEquals(listOf("小于1MB", "1-10MB", "10-100MB", "100MB以上"), rows.map { it.bucket })
    }

    @Test
    fun build_escapesAndWritesAllColumns() {
        val mon = ts(2027, 1, 4, 12)
        val list = listOf(
            m("1", "a.pdf", mon, 10),
            m("2", "b.pdf", mon, 20),
        )
        val csv = SizeWeekdayCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        assertEquals(SizeWeekdayCsv.HEADER, lines[0].removePrefix("\uFEFF"))
        assertEquals("小于1MB,周一,2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
