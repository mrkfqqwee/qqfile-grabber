package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class UploaderQuarterCsvTest {

    private fun utc(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        LocalDateTime.of(y, mo, d, h, mi).toEpochSecond(ZoneOffset.UTC)

    // 北京时间当天 12:00
    private fun ts(y: Int, mo: Int, d: Int = 15): Long = utc(y, mo, d, 4, 0)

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
        assertTrue(UploaderQuarterCsv.rows(emptyList()).isEmpty())
        val csv = UploaderQuarterCsv.build(emptyList())
        assertEquals("\uFEFF" + UploaderQuarterCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF上传者,季度,文件数,总大小(字节),上传者内占比\n"))
    }

    @Test
    fun rows_groupByUploaderAndQuarter_sortsTotalDescThenQuarterOrderUnknownLast() {
        val q1 = ts(2024, 2)
        val q3 = ts(2024, 8)
        val q4 = ts(2024, 11)
        val list = listOf(
            m("a1", "　Alice  ", q1, 10),
            m("a2", "Alice", q1, 20),
            m("a3", "  Alice ", q3, 30),
            m("a4", "Alice", 0L, -5), // 未知季度；负数大小按 0
            m("b1", "Bob", q1, 7),
            m("b2", "Bob", q4, 8),
            m("e1", "   ", q1, 9),
        )
        val rows = UploaderQuarterCsv.rows(list)
        // 上传者合计：Alice 4 → Bob 2 → 未知上传者 1
        assertEquals(
            listOf("Alice", "Alice", "Alice", "Bob", "Bob", "未知上传者"),
            rows.map { it.uploader },
        )
        assertEquals(listOf("Q1", "Q3", "未知时间", "Q1", "Q4", "Q1"), rows.map { it.quarter })
        assertEquals(listOf(1, 3, 5, 1, 4, 1), rows.map { it.quarterOrder })
        val alice = rows.take(3)
        assertEquals(2, alice[0].count)
        assertEquals(30L, alice[0].totalBytes)
        assertEquals("50.0%", alice[0].percent)
        assertEquals("25.0%", alice[1].percent)
        assertEquals("25.0%", alice[2].percent)
        assertEquals(0L, alice[2].totalBytes)
        assertEquals("50.0%", rows[3].percent)
        assertEquals("50.0%", rows[4].percent)
        assertEquals("100.0%", rows[5].percent)
    }

    @Test
    fun rows_realUnknownUploader_notMergedWithBlank_andSortsByRawName() {
        val q1 = ts(2024, 2)
        val q3 = ts(2024, 8)
        val list = listOf(
            m("blank1", "", q1, 1),
            m("blank2", "　 ", q3, 2),
            m("lit1", "未知上传者", q1, 30),
            m("lit2", " 未知上传者 ", q3, 40),
            m("ming", "阿明", q1, 50),
            m("ming2", "阿明", q3, 60),
        )
        val rows = UploaderQuarterCsv.rows(list)
        assertEquals(6, rows.size)
        // 三位都各 2 个：按忽略大小写升序，「未知上传者」→「阿明」→ 空上传者最后
        assertEquals(
            listOf("未知上传者", "未知上传者", "阿明", "阿明", "未知上传者", "未知上传者"),
            rows.map { it.uploader },
        )
        assertEquals(listOf("Q1", "Q3", "Q1", "Q3", "Q1", "Q3"), rows.map { it.quarter })
        // 真实「未知上传者」自己算 50%，不是和空上传者合并后的 25%
        assertEquals("50.0%", rows[0].percent)
        assertEquals(30L, rows[0].totalBytes)
        assertEquals("50.0%", rows[1].percent)
        assertEquals(40L, rows[1].totalBytes)
        assertEquals("50.0%", rows[2].percent)
        assertEquals("50.0%", rows[3].percent)
        assertEquals("50.0%", rows[4].percent)
        assertEquals(1L, rows[4].totalBytes)
        assertEquals("50.0%", rows[5].percent)
        assertEquals(2L, rows[5].totalBytes)
    }

    @Test
    fun rows_useBeijingQuarter_acrossQuarterBoundary() {
        // UTC 2027-03-31 16:30 = 北京时间 2027-04-01 00:30 → Q2
        val t = utc(2027, 3, 31, 16, 30)
        val rows = UploaderQuarterCsv.rows(listOf(m("a", "张三", t, 10)))
        assertEquals("Q2", rows.single().quarter)
        assertEquals(2, rows.single().quarterOrder)
        // UTC 2027-06-30 15:30 = 北京时间 2027-06-30 23:30 → 仍是 Q2（不是 Q3）
        val rows2 = UploaderQuarterCsv.rows(listOf(m("a", "张三", utc(2027, 6, 30, 15, 30), 10)))
        assertEquals("Q2", rows2.single().quarter)
    }

    @Test
    fun build_escapesUploaderAndWritesAllColumns() {
        val t = ts(2024, 2)
        val list = listOf(
            m("1", "张,三\"老师\"", t, 10),
            m("2", "张,三\"老师\"", t, 20),
        )
        val csv = UploaderQuarterCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        assertEquals(UploaderQuarterCsv.HEADER, lines[0].removePrefix("\uFEFF"))
        assertEquals("\"张,三\"\"老师\"\"\",Q1,2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
