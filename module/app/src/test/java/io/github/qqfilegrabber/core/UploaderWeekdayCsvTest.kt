package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UploaderWeekdayCsvTest {

    private fun ts(y: Int, mo: Int, d: Int, h: Int = 12): Long =
        java.time.LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))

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
        assertTrue(UploaderWeekdayCsv.rows(emptyList()).isEmpty())
        val csv = UploaderWeekdayCsv.build(emptyList())
        assertEquals("\uFEFF" + UploaderWeekdayCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF上传者,星期,文件数,总大小(字节),上传者内占比\n"))
    }

    @Test
    fun rows_groupByUploaderAndWeekday_sortedTotalDescUploaderAscWeekdayMonToSun() {
        // 2027-01-04 周一、2027-01-05 周二
        val mon = ts(2027, 1, 4, 9)
        val tue = ts(2027, 1, 5, 9)
        val list = listOf(
            m("alice_unknown", "　Alice  ", 0, 4),
            m("alice_tue", "Alice", tue, 20),
            m("alice_mon_a", "Alice", mon, 10),
            m("alice_mon_b", "  Alice ", mon, 30), // 同一上传者（trim），总 4 个排最前
            m("bob_tue", "Bob", tue, 8),
            m("bob_unknown", "  Bob ", -1, 6),
            m("empty_mon", "   ", mon, -9), // 空上传者 → 未知上传者；负数大小按 0
        )
        val rows = UploaderWeekdayCsv.rows(list)
        // 上传者合计文件数降序：Alice 4 → Bob 2 → 未知上传者 1；同上传者内周一→周二→未知时间
        assertEquals(listOf("Alice", "Alice", "Alice", "Bob", "Bob", "未知上传者"), rows.map { it.uploader })
        assertEquals(listOf("周一", "周二", "未知时间", "周二", "未知时间", "周一"), rows.map { it.weekday })

        val alice = rows.take(3)
        assertEquals("周一", alice[0].weekday)
        assertEquals(2, alice[0].count)
        assertEquals(40L, alice[0].totalBytes)
        assertEquals("50.0%", alice[0].percent)
        assertEquals("周二", alice[1].weekday)
        assertEquals("25.0%", alice[1].percent)
        assertEquals("未知时间", alice[2].weekday)
        assertEquals("25.0%", alice[2].percent)
        assertEquals(4L, alice[2].totalBytes)
        assertEquals(8, alice[2].weekdayOrder)

        val bob = rows.subList(3, 5)
        assertEquals("50.0%", bob[0].percent)
        assertEquals(8L, bob[0].totalBytes)
        assertEquals("50.0%", bob[1].percent)
        assertEquals(6L, bob[1].totalBytes)

        val unknown = rows[5]
        assertEquals("未知上传者", unknown.uploader)
        assertEquals("周一", unknown.weekday)
        assertEquals(0L, unknown.totalBytes)
        assertEquals("100.0%", unknown.percent)
    }

    @Test
    fun rows_allSevenWeekdaysInOrder() {
        val base = ts(2027, 1, 4, 12) // 周一
        val list = listOf(
            // 周日 → 周一乱序输入，验证同一上传者内固定顺序：周一→周日
            m("sun", "alice", base + 6 * 86400, 7),
            m("mon", "alice", base, 1),
            m("tue", "alice", base + 86400, 2),
            m("wed", "alice", base + 2 * 86400, 3),
            m("thu", "alice", base + 3 * 86400, 4),
            m("fri", "alice", base + 4 * 86400, 5),
            m("sat", "alice", base + 5 * 86400, 6),
        )
        val rows = UploaderWeekdayCsv.rows(list)
        assertEquals(listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日"), rows.map { it.weekday })
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), rows.map { it.weekdayOrder })
        assertTrue(rows.all { it.uploader == "alice" })
        assertTrue(rows.all { it.percent == "14.3%" })
        assertTrue(rows.all { it.count == 1 })
    }

    @Test
    fun rows_equalTotal_sortsUploaderCaseInsensitiveThenRawAsc() {
        val base = ts(2027, 1, 4, 12) // 周一
        val list = listOf(
            m("b", "bob", base, 1),
            m("a2", "alice", base, 2),
            m("a1", "Alice", base, 3),
            m("c", "carol", base, 4),
        )
        val rows = UploaderWeekdayCsv.rows(list)
        // 合计都 1 个：忽略大小写升序，同小写（Alice/alice）再按原始名 ASCII 升序（大写 A 在前）
        assertEquals(listOf("Alice", "alice", "bob", "carol"), rows.map { it.uploader })
        assertTrue(rows.all { it.weekday == "周一" })
        assertTrue(rows.all { it.percent == "100.0%" })
    }

    @Test
    fun build_formatsRowsWithBomAndHeader() {
        val tue = ts(2027, 1, 5, 9) // 周二
        val list = listOf(
            m("a", "张三,老师", tue, 20),
            m("b", "张三,老师", 0, 5),
        )
        val lines = UploaderWeekdayCsv.build(list).removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(3, lines.size)
        assertEquals("上传者,星期,文件数,总大小(字节),上传者内占比", lines[0])
        assertEquals("\"张三,老师\",周二,1,20,50.0%", lines[1])
        assertEquals("\"张三,老师\",未知时间,1,5,50.0%", lines[2])
    }

    @Test
    fun v1728_literalUnknownUploader_notMergedWithBlank_andSortsNormally() {
        val mon = ts(2027, 1, 4, 9)
        val list = listOf(
            m("e1", "", mon, 1),
            m("e2", "  ", mon, 2),
            m("l1", "未知上传者", mon, 30),
            m("l2", " 未知上传者 ", 0, 40),
            m("a1", "阿明", mon, 50),
            m("a2", "阿明", mon, 60),
        )
        val rows = UploaderWeekdayCsv.rows(list)
        assertEquals(4, rows.size)
        // 合计都为 2 个：真实「未知上传者」(未 U+672A) 在「阿明」(阿 U+963F) 前，空上传者仍排最后
        assertEquals(
            listOf("未知上传者", "未知上传者", "阿明", "未知上传者"),
            rows.map { it.uploader },
        )
        assertEquals(listOf("周一", "未知时间", "周一", "周一"), rows.map { it.weekday })
        // 真实「未知上传者」内占比按自己的 2 个算，不和空上传者合并
        assertEquals("50.0%", rows[0].percent)
        assertEquals(30L, rows[0].totalBytes)
        assertEquals("50.0%", rows[1].percent)
        assertEquals(40L, rows[1].totalBytes)
        assertEquals("100.0%", rows[2].percent)
        assertEquals(110L, rows[2].totalBytes)
        assertEquals("100.0%", rows[3].percent)
        assertEquals(3L, rows[3].totalBytes)
        assertEquals(2, rows[3].count)
    }
}
