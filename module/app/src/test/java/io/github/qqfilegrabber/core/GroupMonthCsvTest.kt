package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class GroupMonthCsvTest {

    private fun ts(y: Int, m: Int, d: Int): Long =
        LocalDateTime.of(y, m, d, 12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()

    private fun m(
        id: String,
        groupCode: Long,
        groupName: String,
        uploadTimeSec: Long,
        size: Long = 100,
        name: String = "$id.pdf",
    ) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploadTimeSec = uploadTimeSec,
        groupCode = groupCode,
        groupName = groupName,
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(GroupMonthCsv.rows(emptyList()).isEmpty())
        val csv = GroupMonthCsv.build(emptyList())
        assertEquals("\uFEFF" + GroupMonthCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF群号,群名,月份,文件数,总大小(字节),群内占比\n"))
    }

    @Test
    fun rows_groupByCodeAndMonth_sortsGroupAscMonthNewestFirstUnknownLast() {
        val mar = ts(2024, 3, 15)
        val may = ts(2024, 5, 2)
        val list = listOf(
            // 1001 学习群：2024-05 两个（共 250）、2024-03 一个（50）、未知时间一个（30），群内共 4 个
            m("a", 1001L, "  ", may, 100),
            m("b", 1001L, "学习群", may, 150),
            m("c", 1001L, "  ", mar, 50),
            m("d", 1001L, "学习群", 0L, 30),
            // 1002 闲聊群：只有未知时间 1 个
            m("e", 1002L, "闲聊群", 0L, 10),
        )
        val rows = GroupMonthCsv.rows(list)
        assertEquals(listOf(1001L, 1001L, 1001L, 1002L), rows.map { it.groupCode })
        // 同群已知月份从新到旧（2024-05 → 2024-03），未知时间最后
        assertEquals(listOf("2024-05", "2024-03", GroupMonthCsv.UNKNOWN_MONTH, GroupMonthCsv.UNKNOWN_MONTH), rows.map { it.month })
        val r0 = rows[0]
        assertEquals("学习群", r0.groupName) // 同一群号所有月份行共用非空群名
        assertEquals(2, r0.count)
        assertEquals(250L, r0.totalBytes)
        assertEquals("50.0%", r0.percent)
        assertTrue(!r0.unknownMonth)
        val r1 = rows[1]
        assertEquals("学习群", r1.groupName)
        assertEquals(1, r1.count)
        assertEquals(50L, r1.totalBytes)
        assertEquals("25.0%", r1.percent)
        val r2 = rows[2]
        assertEquals("学习群", r2.groupName)
        assertEquals(GroupMonthCsv.UNKNOWN_MONTH, r2.month)
        assertEquals(30L, r2.totalBytes)
        assertEquals("25.0%", r2.percent)
        assertTrue(r2.unknownMonth)
        // 1002 群内占比按该群自己的总数算（1/1 = 100.0%）
        val r3 = rows[3]
        assertEquals("闲聊群", r3.groupName)
        assertEquals("100.0%", r3.percent)
        assertTrue(r3.unknownMonth)
    }

    @Test
    fun rows_unknownGroupAndClampNegativeSize() {
        val t = ts(2025, 1, 10)
        val list = listOf(
            m("x", 7L, "   ", t, -10),
            m("y", 7L, " 资料群 ", t, 20),
            m("z", 8L, "", t, 30),
        )
        val rows = GroupMonthCsv.rows(list)
        val r7 = rows.first { it.groupCode == 7L }
        assertEquals("资料群", r7.groupName)
        assertEquals(2, r7.count)
        assertEquals(20L, r7.totalBytes) // 负数按 0 计
        assertEquals("100.0%", r7.percent)
        val r8 = rows.first { it.groupCode == 8L }
        assertEquals(GroupMonthCsv.UNKNOWN_GROUP, r8.groupName)
        assertEquals(1, r8.count)
    }

    @Test
    fun build_escapesGroupNameAndWritesAllColumns() {
        val t = ts(2024, 3, 15)
        val list = listOf(
            m("1", 1001L, "学习,群\"一\"", t, 10),
            m("2", 1001L, "学习,群\"一\"", t, 20),
        )
        val csv = GroupMonthCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size) // header + 1 row + 末尾空行
        val header = lines[0].removePrefix("\uFEFF")
        assertEquals(6, header.split(",").size)
        assertEquals(GroupMonthCsv.HEADER, header)
        assertEquals("1001,\"学习,群\"\"一\"\"\",${Formats.monthOf(t)},2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
