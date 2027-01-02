package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class UploaderYearCsvTest {

    private fun ts(y: Int, m: Int, d: Int): Long =
        LocalDateTime.of(y, m, d, 12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()

    private fun m(
        id: String,
        uploaderName: String,
        time: Long,
        size: Long = 10,
        name: String = "$id.pdf",
    ) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploader = uploaderName,
        uploadTimeSec = time,
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(UploaderYearCsv.rows(emptyList()).isEmpty())
        val csv = UploaderYearCsv.build(emptyList())
        assertEquals("\uFEFF" + UploaderYearCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF上传者,年份,文件数,总大小(字节),上传者内占比\n"))
    }

    @Test
    fun rows_groupByUploaderAndYear_sortsTotalDescThenNewestYearUnknownLast() {
        val y2023 = ts(2023, 6, 1)
        val y2024 = ts(2024, 6, 1)
        val list = listOf(
            m("a1", "　Alice  ", y2024, 10),
            m("a2", "Alice", y2024, 20),
            m("a3", "  Alice ", y2023, 30),
            m("a4", "Alice", 0L, -5), // 未知时间；负数大小按 0
            m("b1", "Bob", y2024, 7),
            m("b2", "Bob", y2023, 8),
            m("e1", "   ", y2024, 9),
        )
        val rows = UploaderYearCsv.rows(list)
        // 上传者合计：Alice 4 → Bob 2 → 未知上传者 1
        assertEquals(listOf("Alice", "Alice", "Alice", "Bob", "Bob", "未知上传者"), rows.map { it.uploader })
        assertEquals(listOf("2024", "2023", "未知时间", "2024", "2023", "2024"), rows.map { it.year })
        val alice = rows.take(3)
        assertEquals(2, alice[0].count)
        assertEquals(30L, alice[0].totalBytes)
        assertEquals("50.0%", alice[0].percent)
        assertFalse(alice[0].unknownYear)
        assertEquals("25.0%", alice[1].percent)
        assertEquals("25.0%", alice[2].percent)
        assertEquals(0L, alice[2].totalBytes)
        assertTrue(alice[2].unknownYear)
        assertEquals("50.0%", rows[3].percent)
        assertEquals("50.0%", rows[4].percent)
        assertEquals("100.0%", rows[5].percent)
    }

    @Test
    fun rows_realUnknownUploader_notMergedWithBlank_andSortsByRawName() {
        val y2024 = ts(2024, 1, 1)
        val y2025 = ts(2025, 1, 1)
        val list = listOf(
            m("blank1", "", y2024, 1),
            m("blank2", "　 ", y2025, 2),
            m("lit1", "未知上传者", y2024, 30),
            m("lit2", " 未知上传者 ", y2025, 40),
            m("ming", "阿明", y2024, 50),
            m("ming2", "阿明", y2025, 60),
        )
        val rows = UploaderYearCsv.rows(list)
        assertEquals(6, rows.size)
        // 三位都各 2 个：按忽略大小写升序，「未知上传者」(未 U+672A) → 「阿明」→ 空上传者最后
        assertEquals(
            listOf("未知上传者", "未知上传者", "阿明", "阿明", "未知上传者", "未知上传者"),
            rows.map { it.uploader },
        )
        assertEquals(listOf("2025", "2024", "2025", "2024", "2025", "2024"), rows.map { it.year })
        // 真实「未知上传者」自己算 50%，不是和空上传者合并后的 25%
        assertEquals("50.0%", rows[0].percent)
        assertEquals(40L, rows[0].totalBytes)
        assertEquals("50.0%", rows[1].percent)
        assertEquals(30L, rows[1].totalBytes)
        assertEquals("50.0%", rows[2].percent)
        assertEquals("50.0%", rows[3].percent)
        // 空上传者两行合计 2 个，也在 2025/2024 各 1 个，占比各自 50%
        assertEquals("50.0%", rows[4].percent)
        assertEquals(2L, rows[4].totalBytes)
        assertEquals("50.0%", rows[5].percent)
        assertEquals(1L, rows[5].totalBytes)
    }

    @Test
    fun build_escapesUploaderAndWritesAllColumns() {
        val t = ts(2025, 2, 3)
        val list = listOf(
            m("1", "张,三\"老师\"", t, 10),
            m("2", "张,三\"老师\"", t, 20),
        )
        val csv = UploaderYearCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        assertEquals(UploaderYearCsv.HEADER, lines[0].removePrefix("\uFEFF"))
        assertEquals("\"张,三\"\"老师\"\"\",2025,2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
