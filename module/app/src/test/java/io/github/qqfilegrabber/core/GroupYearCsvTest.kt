package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class GroupYearCsvTest {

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
        assertTrue(GroupYearCsv.rows(emptyList()).isEmpty())
        val csv = GroupYearCsv.build(emptyList())
        assertEquals("\uFEFF" + GroupYearCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF群号,群名,年份,文件数,总大小(字节),群内占比\n"))
    }

    @Test
    fun rows_groupByCodeAndYear_sortsGroupAscYearNewestFirstUnknownLast() {
        val y2023 = ts(2023, 12, 31)
        val y2024 = ts(2024, 3, 15)
        val list = listOf(
            // 1001 学习群：2024 两个（共 250）、2023 一个（50）、未知时间一个（30），群内共 4 个
            m("a", 1001L, "  ", y2024, 100),
            m("b", 1001L, "学习群", y2024, 150),
            m("c", 1001L, "  ", y2023, 50),
            m("d", 1001L, "学习群", 0L, 30),
            // 1002 闲聊群：只有未知时间 1 个
            m("e", 1002L, "闲聊群", 0L, 10),
        )
        val rows = GroupYearCsv.rows(list)
        assertEquals(listOf(1001L, 1001L, 1001L, 1002L), rows.map { it.groupCode })
        assertEquals(listOf("2024", "2023", GroupYearCsv.UNKNOWN_YEAR, GroupYearCsv.UNKNOWN_YEAR), rows.map { it.year })
        val r0 = rows[0]
        assertEquals("学习群", r0.groupName) // 同一群号所有年份行共用非空群名
        assertEquals(2, r0.count)
        assertEquals(250L, r0.totalBytes)
        assertEquals("50.0%", r0.percent)
        assertFalse(r0.unknownYear)
        val r1 = rows[1]
        assertEquals("学习群", r1.groupName)
        assertEquals(1, r1.count)
        assertEquals(50L, r1.totalBytes)
        assertEquals("25.0%", r1.percent)
        assertFalse(r1.unknownYear)
        val r2 = rows[2]
        assertEquals("学习群", r2.groupName)
        assertEquals(GroupYearCsv.UNKNOWN_YEAR, r2.year)
        assertEquals(30L, r2.totalBytes)
        assertEquals("25.0%", r2.percent)
        assertTrue(r2.unknownYear)
        // 1002 群内占比按该群自己的总数算（1/1 = 100.0%）
        val r3 = rows[3]
        assertEquals("闲聊群", r3.groupName)
        assertEquals("100.0%", r3.percent)
        assertTrue(r3.unknownYear)
    }

    @Test
    fun rows_unknownGroupAndClampNegativeSize() {
        val t = ts(2025, 1, 10)
        val list = listOf(
            m("x", 7L, "   ", t, -10),
            m("y", 7L, " 资料群 ", t, 20),
            m("z", 8L, "", t, 30),
        )
        val rows = GroupYearCsv.rows(list)
        val r7 = rows.first { it.groupCode == 7L }
        assertEquals("资料群", r7.groupName)
        assertEquals(2, r7.count)
        assertEquals(20L, r7.totalBytes) // 负数按 0 计
        assertEquals("100.0%", r7.percent)
        val r8 = rows.first { it.groupCode == 8L }
        assertEquals(GroupYearCsv.UNKNOWN_GROUP, r8.groupName)
        assertEquals(1, r8.count)
    }

    @Test
    fun build_escapesGroupNameAndWritesAllColumns() {
        val t = ts(2024, 3, 15)
        val list = listOf(
            m("1", 1001L, "学习,群\"一\"", t, 10),
            m("2", 1001L, "学习,群\"一\"", t, 20),
        )
        val csv = GroupYearCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size) // header + 1 row + 末尾空行
        val header = lines[0].removePrefix("\uFEFF")
        assertEquals(6, header.split(",").size)
        assertEquals(GroupYearCsv.HEADER, header)
        assertEquals("1001,\"学习,群\"\"一\"\"\",2024,2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
