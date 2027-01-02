package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class CategoryYearCsvTest {

    private fun ts(y: Int, m: Int, d: Int): Long =
        LocalDateTime.of(y, m, d, 12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()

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
        assertTrue(CategoryYearCsv.rows(emptyList()).isEmpty())
        val csv = CategoryYearCsv.build(emptyList())
        assertEquals("\uFEFF" + CategoryYearCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF文件类型,年份,文件数,总大小(字节),类型内占比\n"))
    }

    @Test
    fun rows_groupByCategoryAndYear_sortsTotalDescCategoryOrderNewestYearUnknownLast() {
        val y2023 = ts(2023, 5, 1)
        val y2024 = ts(2024, 5, 1)
        val list = listOf(
            // 文档 3 个：2024 两个、未知时间一个（负数大小按 0）
            m("d1", "a.pdf", y2024, 10),
            m("d2", "b.docx", y2024, 20),
            m("d3", "c.txt", 0L, -9),
            // 图片 2 个：2023 一个、2024 一个
            m("i1", "a.jpg", y2023, 5),
            m("i2", "b.png", y2024, 6),
            // 其他 1 个：未知时间
            m("o1", "a.bin", 0L, 3),
        )
        val rows = CategoryYearCsv.rows(list)
        // 文档 3 → 图片 2 → 其他 1；同类型内年份从新到旧、未知时间最后
        assertEquals(
            listOf(FileCategory.DOC, FileCategory.DOC, FileCategory.IMAGE, FileCategory.IMAGE, FileCategory.OTHER),
            rows.map { it.category },
        )
        assertEquals(listOf("2024", "未知时间", "2024", "2023", "未知时间"), rows.map { it.year })
        assertEquals(2, rows[0].count)
        assertEquals(30L, rows[0].totalBytes)
        assertEquals("66.7%", rows[0].percent)
        assertFalse(rows[0].unknownYear)
        assertEquals(0L, rows[1].totalBytes)
        assertEquals("33.3%", rows[1].percent)
        assertTrue(rows[1].unknownYear)
        assertEquals("50.0%", rows[2].percent)
        assertEquals("50.0%", rows[3].percent)
        assertEquals("100.0%", rows[4].percent)
    }

    @Test
    fun rows_tieOnTotal_usesCategoryEnumOrder() {
        val t = ts(2024, 1, 1)
        val list = listOf(
            m("v1", "a.mp4", t, 10),
            m("i1", "a.jpg", t, 10),
            m("d1", "a.pdf", t, 10),
        )
        val rows = CategoryYearCsv.rows(list)
        assertEquals(listOf(FileCategory.DOC, FileCategory.IMAGE, FileCategory.VIDEO), rows.map { it.category })
    }

    @Test
    fun build_escapesAndWritesAllColumns() {
        val t = ts(2025, 2, 3)
        val list = listOf(
            m("1", "a.pdf", t, 10),
            m("2", "b.pdf", t, 20),
        )
        val csv = CategoryYearCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        assertEquals(CategoryYearCsv.HEADER, lines[0].removePrefix("\uFEFF"))
        assertEquals("文档,2025,2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
