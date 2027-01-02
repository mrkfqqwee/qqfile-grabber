package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class CategoryMonthCsvTest {

    private fun ts(y: Int, mo: Int, d: Int): Long =
        LocalDateTime.of(y, mo, d, 12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()

    private fun m(id: String, name: String, time: Long, size: Long = 100) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploadTimeSec = time,
        groupCode = 1001L,
        groupName = "学习群",
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(CategoryMonthCsv.rows(emptyList()).isEmpty())
        val csv = CategoryMonthCsv.build(emptyList())
        assertEquals("\uFEFF" + CategoryMonthCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF文件类型,月份,文件数,总大小(字节),类型内占比\n"))
    }

    @Test
    fun rows_groupByCategoryAndMonth_sortAndPercent() {
        val mar = ts(2024, 3, 15)
        val may = ts(2024, 5, 2)
        val list = listOf(
            m("d1", "a.pdf", mar, 100),
            m("d2", "b.docx", mar, 200),
            m("d3", "c.txt", may, 50),
            m("d4", "d.pdf", 0L, 10), // 未知时间
            m("i1", "e.jpg", may, 2_000_000),
            m("i2", "f.png", may, 3_000_000),
            m("i3", "g.gif", 0L, 5),
        )
        val rows = CategoryMonthCsv.rows(list)
        // 类型合计降序：文档 4 行在前，图片 3 行在后；同类型内已知月份从新到旧，未知时间最后
        assertEquals(
            listOf(
                FileCategory.DOC to "2024-05",
                FileCategory.DOC to "2024-03",
                FileCategory.DOC to CategoryMonthCsv.UNKNOWN_MONTH,
                FileCategory.IMAGE to "2024-05",
                FileCategory.IMAGE to CategoryMonthCsv.UNKNOWN_MONTH,
            ),
            rows.map { it.category to it.month },
        )
        val docMay = rows[0]
        assertEquals(1, docMay.count)
        assertEquals(50L, docMay.totalBytes)
        assertEquals("25.0%", docMay.percent)
        val docMar = rows[1]
        assertEquals(2, docMar.count)
        assertEquals(300L, docMar.totalBytes)
        assertEquals("50.0%", docMar.percent)
        val docUnknown = rows[2]
        assertEquals("25.0%", docUnknown.percent)
        assertTrue(docUnknown.unknownMonth)
        val imgMay = rows[3]
        assertEquals(2, imgMay.count)
        assertEquals(5_000_000L, imgMay.totalBytes)
        assertEquals("66.7%", imgMay.percent)
        assertTrue(rows[4].unknownMonth)
        assertEquals("33.3%", rows[4].percent)
    }

    @Test
    fun rows_tieTotalSortsByCategoryOrdinal_andNegativeSizeClamped() {
        val t = ts(2024, 6, 1)
        val rows = CategoryMonthCsv.rows(
            listOf(
                m("i", "a.jpg", t, -10), // 图片，负大小按 0
                m("d", "b.pdf", t, 100), // 文档
            ),
        )
        // 同合计 1：文档（ordinal 0）排在图片（ordinal 1）前；各自类型只有 1 个文件，类型内占比都是 100%
        assertEquals(listOf(FileCategory.DOC, FileCategory.IMAGE), rows.map { it.category })
        assertEquals(0L, rows[1].totalBytes)
        assertEquals("100.0%", rows[0].percent)
        assertEquals("100.0%", rows[1].percent)
    }

    @Test
    fun build_writesAllColumnsAndRow() {
        val t = ts(2024, 5, 2)
        val csv = CategoryMonthCsv.build(
            listOf(
                m("1", "a.pdf", t, 100),
                m("2", "b.pdf", t, 200),
            ),
        )
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        val header = lines[0].removePrefix("\uFEFF")
        assertEquals(5, header.split(",").size)
        assertEquals(CategoryMonthCsv.HEADER, header)
        assertEquals("文档,2024-05,2,300,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
