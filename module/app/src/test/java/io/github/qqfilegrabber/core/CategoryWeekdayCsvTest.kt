package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class CategoryWeekdayCsvTest {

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

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(CategoryWeekdayCsv.rows(emptyList()).isEmpty())
        val csv = CategoryWeekdayCsv.build(emptyList())
        assertEquals("\uFEFF" + CategoryWeekdayCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF文件类型,星期,文件数,总大小(字节),类型内占比\n"))
    }

    @Test
    fun rows_groupByCategoryAndWeekday_sortsTotalDescCategoryOrderMonToSunUnknownLast() {
        val mon = ts(2027, 1, 4, 9)
        val tue = ts(2027, 1, 5, 9)
        val list = listOf(
            // 文档 3 个：周一 2 个、未知时间 1 个（负数大小按 0）
            m("d1", "a.pdf", mon, 10),
            m("d2", "b.docx", mon, 20),
            m("d3", "c.txt", 0L, -9),
            // 图片 2 个：周二 1 个、未知时间 1 个
            m("i1", "a.jpg", tue, 5),
            m("i2", "b.png", -1L, 6),
            // 其他 1 个：周一
            m("o1", "a.bin", mon, 3),
        )
        val rows = CategoryWeekdayCsv.rows(list)
        // 文档 3 → 图片 2 → 其他 1
        assertEquals(
            listOf(FileCategory.DOC, FileCategory.DOC, FileCategory.IMAGE, FileCategory.IMAGE, FileCategory.OTHER),
            rows.map { it.category },
        )
        assertEquals(listOf("周一", "未知时间", "周二", "未知时间", "周一"), rows.map { it.weekday })
        assertEquals(listOf(1, 8, 2, 8, 1), rows.map { it.weekdayOrder })

        assertEquals(2, rows[0].count)
        assertEquals(30L, rows[0].totalBytes)
        assertEquals("66.7%", rows[0].percent)
        assertEquals(0L, rows[1].totalBytes)
        assertEquals("33.3%", rows[1].percent)
        assertEquals("50.0%", rows[2].percent)
        assertEquals("50.0%", rows[3].percent)
        assertEquals("100.0%", rows[4].percent)
    }

    @Test
    fun rows_allSevenWeekdaysInOrder_unknownLast() {
        val base = ts(2027, 1, 4, 12) // 周一
        val list = listOf(
            m("unk", "u.pdf", 0L, 1),
            m("sun", "sun.pdf", base + 6 * 86400, 1),
            m("mon", "mon.pdf", base, 1),
            m("tue", "tue.pdf", base + 86400, 1),
            m("wed", "wed.pdf", base + 2 * 86400, 1),
            m("thu", "thu.pdf", base + 3 * 86400, 1),
            m("fri", "fri.pdf", base + 4 * 86400, 1),
            m("sat", "sat.pdf", base + 5 * 86400, 1),
        )
        val rows = CategoryWeekdayCsv.rows(list)
        assertEquals(8, rows.size)
        assertEquals(
            listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日", "未知时间"),
            rows.map { it.weekday },
        )
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8), rows.map { it.weekdayOrder })
        assertTrue(rows.all { it.percent == "12.5%" })
    }

    @Test
    fun rows_tieOnTotal_usesCategoryEnumOrder() {
        val t = ts(2027, 1, 4, 12)
        val list = listOf(
            m("v1", "a.mp4", t, 10),
            m("i1", "a.jpg", t, 10),
            m("d1", "a.pdf", t, 10),
        )
        val rows = CategoryWeekdayCsv.rows(list)
        assertEquals(listOf(FileCategory.DOC, FileCategory.IMAGE, FileCategory.VIDEO), rows.map { it.category })
    }

    @Test
    fun build_escapesAndWritesAllColumns() {
        val mon = ts(2027, 1, 4, 12)
        val list = listOf(
            m("1", "a.pdf", mon, 10),
            m("2", "b.pdf", mon, 20),
        )
        val csv = CategoryWeekdayCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        assertEquals(CategoryWeekdayCsv.HEADER, lines[0].removePrefix("\uFEFF"))
        assertEquals("文档,周一,2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
