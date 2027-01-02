package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupSizeCsvTest {

    private fun m(
        id: String,
        groupCode: Long,
        groupName: String,
        name: String = "a.bin",
        size: Long = 100,
    ) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploadTimeSec = 1_700_000_000L,
        groupCode = groupCode,
        groupName = groupName,
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(GroupSizeCsv.rows(emptyList()).isEmpty())
        val csv = GroupSizeCsv.build(emptyList())
        assertEquals("\uFEFF" + GroupSizeCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF群号,群名,小于1MB,1-10MB,10-100MB,100MB以上,合计,总大小(字节),文件数占比\n"))
    }

    @Test
    fun rows_groupByCode_bucketsSortAndBackfillGroupName() {
        val mb = 1024L * 1024L
        val list = listOf(
            // 1001 学习群：3 个（<1MB 两个共 300；1-10MB 一个 2MB）
            m("a", 1001L, "  ", size = 100),
            m("b", 1001L, "学习群", size = 200),
            m("c", 1001L, "  ", size = 2 * mb),
            // 1002 闲聊群：1 个（>=100MB）
            m("d", 1002L, "闲聊群", size = 100 * mb),
        )
        val rows = GroupSizeCsv.rows(list)
        // 合计降序：1001(3) 在 1002(1) 前
        assertEquals(listOf(1001L, 1002L), rows.map { it.groupCode })
        val r0 = rows[0]
        // 同群号不同行共用第一个非空群名
        assertEquals("学习群", r0.groupName)
        assertEquals(2, r0.counts["小于1MB"])
        assertEquals(1, r0.counts["1-10MB"])
        assertEquals(0, r0.counts["10-100MB"])
        assertEquals(0, r0.counts["100MB以上"])
        assertEquals(3, r0.total)
        assertEquals(300L + 2 * mb, r0.totalBytes)
        assertEquals("75.0%", r0.percent)
        val r1 = rows[1]
        assertEquals("闲聊群", r1.groupName)
        assertEquals(0, r1.counts["小于1MB"])
        assertEquals(0, r1.counts["1-10MB"])
        assertEquals(0, r1.counts["10-100MB"])
        assertEquals(1, r1.counts["100MB以上"])
        assertEquals("25.0%", r1.percent)
    }

    @Test
    fun rows_unknownGroupNegativeSizeClamped_andSameTotalSortByCode() {
        val list = listOf(
            m("x", 9L, "   ", size = -10), // 负数按 0 → 小于1MB
            m("y", 8L, "", size = 20),     // 同合计 1，群号 8 应排在 9 前
        )
        val rows = GroupSizeCsv.rows(list)
        assertEquals(listOf(8L, 9L), rows.map { it.groupCode })
        val r9 = rows.first { it.groupCode == 9L }
        assertEquals(GroupSizeCsv.UNKNOWN_GROUP, r9.groupName)
        assertEquals(1, r9.counts["小于1MB"])
        assertEquals(0L, r9.totalBytes)
        assertEquals("50.0%", r9.percent)
    }


    @Test
    fun rows_usesFirstNonEmptyGroupName_withLaterDifferentNames() {
        val list = listOf(
            m("a", 1001L, " 第一个名字 ", size = 10),
            m("b", 1001L, "后来改的名字", size = 20),
            m("c", 1001L, "   ", size = 30),
        )
        val rows = GroupSizeCsv.rows(list)
        assertEquals(1, rows.size)
        assertEquals("第一个名字", rows[0].groupName)
        // 顺序反过来时取反序里的第一个非空（不是固定取字典序或最后一个）
        val reversed = listOf(
            m("b", 1001L, "后来改的名字", size = 20),
            m("a", 1001L, " 第一个名字 ", size = 10),
        )
        assertEquals("后来改的名字", GroupSizeCsv.rows(reversed)[0].groupName)
        // 前面全空、后面才出现非空：仍取第一个非空
        val blanksFirst = listOf(
            m("x", 2002L, "", size = 1),
            m("y", 2002L, "补上的群名", size = 2),
            m("z", 2002L, "第二个群名", size = 3),
        )
        assertEquals("补上的群名", GroupSizeCsv.rows(blanksFirst)[0].groupName)
    }

    @Test
    fun build_escapesGroupNameAndWritesAllColumns() {
        val list = listOf(
            m("1", 1001L, "学习,群\"一\"", size = 10),
            m("2", 1001L, "学习,群\"一\"", size = 20),
        )
        val csv = GroupSizeCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size) // header + 1 row + 末尾空行
        val header = lines[0].removePrefix("\uFEFF")
        assertEquals(9, header.split(",").size)
        assertEquals(GroupSizeCsv.HEADER, header)
        assertEquals("1001,\"学习,群\"\"一\"\"\",2,0,0,0,2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
