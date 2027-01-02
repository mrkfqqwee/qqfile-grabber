package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class GroupQuarterCsvTest {

    private fun utc(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        LocalDateTime.of(y, mo, d, h, mi).toEpochSecond(ZoneOffset.UTC)

    // 北京时间当天 12:00（UTC 04:00）
    private fun ts(y: Int, mo: Int, d: Int = 15): Long = utc(y, mo, d, 4, 0)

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
        assertTrue(GroupQuarterCsv.rows(emptyList()).isEmpty())
        val csv = GroupQuarterCsv.build(emptyList())
        assertEquals("\uFEFF" + GroupQuarterCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF群号,群名,季度,文件数,总大小(字节),群内占比\n"))
    }

    @Test
    fun rows_groupByCodeAndQuarter_sortsGroupAscQuarterOrderUnknownLast() {
        val q1 = ts(2024, 2)
        val q3 = ts(2024, 8)
        val list = listOf(
            // 1001 学习群：Q1 两个（共 250）、Q3 一个（50）、未知时间一个（30），群内共 4 个
            m("a", 1001L, "  ", q1, 100),
            m("b", 1001L, "学习群", q1, 150),
            m("c", 1001L, "  ", q3, 50),
            m("d", 1001L, "学习群", 0L, 30),
            // 1002 闲聊群：只有未知时间 1 个
            m("e", 1002L, "闲聊群", 0L, 10),
        )
        val rows = GroupQuarterCsv.rows(list)
        assertEquals(listOf(1001L, 1001L, 1001L, 1002L), rows.map { it.groupCode })
        assertEquals(
            listOf("Q1", "Q3", GroupQuarterCsv.UNKNOWN_QUARTER, GroupQuarterCsv.UNKNOWN_QUARTER),
            rows.map { it.quarter },
        )
        assertEquals(listOf(1, 3, 5, 5), rows.map { it.quarterOrder })
        val r0 = rows[0]
        assertEquals("学习群", r0.groupName) // 同一群号所有季度行共用非空群名
        assertEquals(2, r0.count)
        assertEquals(250L, r0.totalBytes)
        assertEquals("50.0%", r0.percent)
        val r1 = rows[1]
        assertEquals("学习群", r1.groupName)
        assertEquals(1, r1.count)
        assertEquals(50L, r1.totalBytes)
        assertEquals("25.0%", r1.percent)
        val r2 = rows[2]
        assertEquals("学习群", r2.groupName)
        assertEquals(GroupQuarterCsv.UNKNOWN_QUARTER, r2.quarter)
        assertEquals(30L, r2.totalBytes)
        assertEquals("25.0%", r2.percent)
        // 1002 群内占比按该群自己的总数算（1/1 = 100.0%）
        val r3 = rows[3]
        assertEquals("闲聊群", r3.groupName)
        assertEquals("100.0%", r3.percent)
    }

    @Test
    fun rows_useBeijingQuarter_acrossQuarterBoundary() {
        // UTC 2027-03-31 16:30 = 北京时间 2027-04-01 00:30 → Q2（UTC 本地/设备时区还是 Q1）
        val t = utc(2027, 3, 31, 16, 30)
        val rows = GroupQuarterCsv.rows(listOf(m("a", 1001L, "学习群", t, 10)))
        assertEquals("Q2", rows.single().quarter)
        assertEquals(2, rows.single().quarterOrder)
        // UTC 2027-03-31 15:30 = 北京时间 2027-03-31 23:30 → 仍是 Q1
        val rows2 = GroupQuarterCsv.rows(listOf(m("a", 1001L, "学习群", utc(2027, 3, 31, 15, 30), 10)))
        assertEquals("Q1", rows2.single().quarter)
    }

    @Test
    fun rows_unknownGroupAndClampNegativeSize() {
        val t = ts(2025, 1)
        val list = listOf(
            m("x", 7L, "   ", t, -10),
            m("y", 7L, " 资料群 ", t, 20),
            m("z", 8L, "", t, 30),
        )
        val rows = GroupQuarterCsv.rows(list)
        val r7 = rows.first { it.groupCode == 7L }
        assertEquals("资料群", r7.groupName)
        assertEquals(2, r7.count)
        assertEquals(20L, r7.totalBytes) // 负数按 0 计
        assertEquals("100.0%", r7.percent)
        val r8 = rows.first { it.groupCode == 8L }
        assertEquals(GroupQuarterCsv.UNKNOWN_GROUP, r8.groupName)
        assertEquals(1, r8.count)
    }

    @Test
    fun build_escapesGroupNameAndWritesAllColumns() {
        val t = ts(2024, 2)
        val list = listOf(
            m("1", 1001L, "学习,群\"一\"", t, 10),
            m("2", 1001L, "学习,群\"一\"", t, 20),
        )
        val csv = GroupQuarterCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size) // header + 1 row + 末尾空行
        val header = lines[0].removePrefix("\uFEFF")
        assertEquals(6, header.split(",").size)
        assertEquals(GroupQuarterCsv.HEADER, header)
        assertEquals("1001,\"学习,群\"\"一\"\"\",Q1,2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
