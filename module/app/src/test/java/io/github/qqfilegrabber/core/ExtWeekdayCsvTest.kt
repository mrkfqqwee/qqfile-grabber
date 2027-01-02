package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class ExtWeekdayCsvTest {

    private fun ts(y: Int, mo: Int, d: Int, h: Int = 12): Long =
        LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(ZoneOffset.ofHours(8))

    private fun m(
        id: String,
        name: String,
        time: Long,
        size: Long = 10,
    ) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploadTimeSec = time,
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(ExtWeekdayCsv.rows(emptyList()).isEmpty())
        val csv = ExtWeekdayCsv.build(emptyList())
        assertEquals("\uFEFF" + ExtWeekdayCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF扩展名,星期,文件数,总大小(字节),扩展名内占比\n"))
    }

    @Test
    fun rows_groupByExtAndWeekday_sortsTotalDescExtAscThenMonToSunUnknownLast() {
        val mon = ts(2027, 1, 4, 9)
        val tue = ts(2027, 1, 5, 9)
        val list = listOf(
            // pdf：2027-01-04 周一 2 个 + 周二 2 个 + 未知时间 1 个 = 5
            m("p1", "a.pdf", mon, 10),
            m("p2", "B.PDF", mon, 20),
            m("p3", "c.pdf", tue, 30),
            m("p4", "d.pdf", tue, 40),
            m("p5", "e.pdf", 0L, -5),
            // docx：周一 1 个 + 未知时间 1 个 = 2
            m("d1", "x.docx", mon, 7),
            m("d2", "y.docx", -1, 8),
            // 无后缀：周二 1 个 = 1
            m("n1", "README", tue, 9),
        )
        val rows = ExtWeekdayCsv.rows(list)
        // pdf 5 → docx 2 → 无后缀 1
        assertEquals(listOf("pdf", "pdf", "pdf", "docx", "docx", "无后缀"), rows.map { it.ext })
        assertEquals(listOf("周一", "周二", "未知时间", "周一", "未知时间", "周二"), rows.map { it.weekday })
        assertEquals(listOf(1, 2, 8, 1, 8, 2), rows.map { it.weekdayOrder })

        val pdf = rows.take(3)
        assertEquals(2, pdf[0].count)
        assertEquals(30L, pdf[0].totalBytes)
        assertEquals("40.0%", pdf[0].percent)
        assertFalse(pdf[0].noExt)
        assertEquals("40.0%", pdf[1].percent)
        assertEquals("20.0%", pdf[2].percent)
        assertEquals(0L, pdf[2].totalBytes) // 负数大小按 0
        assertEquals("50.0%", rows[3].percent)
        assertEquals("50.0%", rows[4].percent)
        assertTrue(rows[5].noExt)
        assertEquals("100.0%", rows[5].percent)
    }

    @Test
    fun rows_allSevenWeekdaysInOrderAndRealNoExtNotMerged() {
        val base = ts(2027, 1, 4, 12) // 周一
        val list = listOf(
            m("sun", "a.无后缀", base + 6 * 86400, 7),
            m("mon", "b.无后缀", base, 1),
            m("tue", "c.无后缀", base + 86400, 2),
            m("wed", "d.无后缀", base + 2 * 86400, 3),
            m("thu", "e.无后缀", base + 3 * 86400, 4),
            m("fri", "f.无后缀", base + 4 * 86400, 5),
            m("sat", "g.无后缀", base + 5 * 86400, 6),
            m("none1", "README", base, 10),
        )
        val rows = ExtWeekdayCsv.rows(list)
        // 真实扩展名「无后缀」7 条，按周一→周日；空后缀单独 1 条排最后
        assertEquals(8, rows.size)
        assertEquals(
            listOf("无后缀", "无后缀", "无后缀", "无后缀", "无后缀", "无后缀", "无后缀", "无后缀"),
            rows.map { it.ext },
        )
        assertEquals(
            listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日", "周一"),
            rows.map { it.weekday },
        )
        assertEquals(listOf(false, false, false, false, false, false, false, true), rows.map { it.noExt })
        assertTrue(rows.take(7).all { it.percent == "14.3%" })
        assertEquals("100.0%", rows[7].percent)
    }

    @Test
    fun rows_nfkcNormalizesFullwidthDotAndLetters() {
        val mon = ts(2027, 1, 4, 12)
        val list = listOf(
            m("f1", "报告．ＰＤＦ", mon, 10),
            m("f2", "讲义.pdf", mon, 20),
        )
        val off = ExtWeekdayCsv.rows(list, nfkc = false)
        assertEquals(setOf("无后缀", "pdf"), off.map { it.ext }.toSet())
        val on = ExtWeekdayCsv.rows(list, nfkc = true)
        assertEquals(1, on.size)
        assertEquals("pdf", on[0].ext)
        assertEquals(2, on[0].count)
        assertEquals(30L, on[0].totalBytes)
    }

    @Test
    fun build_escapesAndWritesAllColumns() {
        val mon = ts(2027, 1, 4, 12)
        val list = listOf(m("1", "a, b.pdf", mon, 10))
        val csv = ExtWeekdayCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        assertEquals(ExtWeekdayCsv.HEADER, lines[0].removePrefix("\uFEFF"))
        assertEquals("pdf,周一,1,10,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
