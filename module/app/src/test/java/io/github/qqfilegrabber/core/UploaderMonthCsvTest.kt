package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class UploaderMonthCsvTest {

    private fun ts(y: Int, m: Int, d: Int): Long =
        LocalDateTime.of(y, m, d, 12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()

    private fun m(
        id: String,
        uploader: String,
        uploadTimeSec: Long,
        name: String = "$id.pdf",
        size: Long = 100,
    ) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploader = uploader,
        uploadTimeSec = uploadTimeSec,
        groupCode = 1001L,
        groupName = "学习群",
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(UploaderMonthCsv.rows(emptyList()).isEmpty())
        val csv = UploaderMonthCsv.build(emptyList())
        assertEquals("\uFEFF" + UploaderMonthCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF上传者,月份,文件数,总大小(字节),上传者内占比\n"))
    }

    @Test
    fun rows_groupByUploaderAndMonth_sortTotalDescMonthNewestUnknownLast() {
        val mar = ts(2024, 3, 15)
        val may = ts(2024, 5, 2)
        val list = listOf(
            // 张三（含前后空格，trim 后合并）：共 4 个 → 2024-05 两个（250）、2024-03 一个（50）、未知时间一个（30）
            m("a", " 张三 ", may, size = 100),
            m("b", "张三", may, size = 150),
            m("c", "张三", mar, size = 50),
            m("d", "张三", 0L, size = 30),
            // 李四：1 个；空上传者归「未知上传者」：1 个
            m("e", "李四", mar, size = 10),
            m("f", "   ", may, size = 5),
        )
        val rows = UploaderMonthCsv.rows(list)
        // 上传者合计降序：张三 4 → 同 1 个时按名字忽略大小写升序：李四 → 未知上传者最后
        assertEquals(listOf("张三", "张三", "张三", "李四", "未知上传者"), rows.map { it.uploader })
        // 张三内已知月份新到旧，未知时间最后
        assertEquals(listOf("2024-05", "2024-03", UploaderMonthCsv.UNKNOWN_MONTH, "2024-03", "2024-05"), rows.map { it.month })
        val r0 = rows[0]
        assertEquals(2, r0.count)
        assertEquals(250L, r0.totalBytes)
        assertEquals("50.0%", r0.percent)
        assertTrue(!r0.unknownMonth)
        assertEquals("25.0%", rows[1].percent)
        assertEquals(50L, rows[1].totalBytes)
        assertEquals(UploaderMonthCsv.UNKNOWN_MONTH, rows[2].month)
        assertEquals("25.0%", rows[2].percent)
        assertTrue(rows[2].unknownMonth)
        // 李四 / 未知上传者：各自 1 个，上传者内占比 100.0%
        assertEquals("100.0%", rows[3].percent)
        assertEquals("李四", rows[3].uploader)
        assertEquals("未知上传者", rows[4].uploader)
        assertEquals("100.0%", rows[4].percent)
    }

    @Test
    fun rows_caseVariantSameTotal_sortedOriginalName_andClampNegativeSize() {
        val jan = ts(2025, 1, 10)
        val list = listOf(
            m("x", "   ", 0L, name = "README", size = -10),
            m("y", "alice", jan, size = 20),
            m("z", "Alice", jan, size = 30),
        )
        val rows = UploaderMonthCsv.rows(list)
        // 合计都为 1：忽略大小写同键后再按原始上传者名升序（Alice 在 alice 前），未知上传者最后
        assertEquals(listOf("Alice", "alice", UploaderMonthCsv.UNKNOWN_UPLOADER), rows.map { it.uploader })
        val unknown = rows.last()
        assertEquals(UploaderMonthCsv.UNKNOWN_MONTH, unknown.month)
        assertTrue(unknown.unknownMonth)
        assertEquals(0L, unknown.totalBytes) // 负数按 0 计
        assertEquals("100.0%", unknown.percent)
    }

    @Test
    fun build_escapesUploaderAndWritesAllColumns() {
        val t = ts(2024, 5, 2)
        val list = listOf(
            m("1", "张,三\"老师\"", t, size = 10),
            m("2", "张,三\"老师\"", t, size = 20),
        )
        val csv = UploaderMonthCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size) // header + 1 row + 末尾空行
        val header = lines[0].removePrefix("\uFEFF")
        assertEquals(5, header.split(",").size)
        assertEquals(UploaderMonthCsv.HEADER, header)
        assertEquals("\"张,三\"\"老师\"\"\",2024-05,2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }

    @Test
    fun v1728_literalUnknownUploader_notMergedWithBlank_andSortsNormally() {
        val mar = ts(2024, 3, 15)
        val may = ts(2024, 5, 2)
        val list = listOf(
            m("u1", "", may, size = 10),
            m("u2", "   ", may, size = 20),
            m("l1", "未知上传者", may, size = 100),
            m("l2", " 未知上传者 ", mar, size = 200),
            m("a1", "阿明", may, size = 1),
            m("a2", "阿明", mar, size = 2),
        )
        val rows = UploaderMonthCsv.rows(list)
        assertEquals(5, rows.size)
        // 合计都为 2 个的上传者：按忽略大小写升序，「未知上传者」(未 U+672A) 在「阿明」(阿 U+963F) 前，空上传者仍最后
        assertEquals(
            listOf("未知上传者", "未知上传者", "阿明", "阿明", "未知上传者"),
            rows.map { it.uploader },
        )
        assertEquals(
            listOf("2024-05", "2024-03", "2024-05", "2024-03", "2024-05"),
            rows.map { it.month },
        )
        // 真实「未知上传者」内占比按自己的 2 个算，而不是和空上传者合并后的 4 个
        assertEquals("50.0%", rows[0].percent)
        assertEquals(100L, rows[0].totalBytes)
        assertEquals("50.0%", rows[1].percent)
        assertEquals(200L, rows[1].totalBytes)
        assertEquals("50.0%", rows[2].percent)
        assertEquals(1L, rows[2].totalBytes)
        assertEquals("50.0%", rows[3].percent)
        assertEquals(2L, rows[3].totalBytes)
        // 空上传者只有 2 个、都在 2024-05，总大小 30
        assertEquals("100.0%", rows[4].percent)
        assertEquals(30L, rows[4].totalBytes)
    }
}
