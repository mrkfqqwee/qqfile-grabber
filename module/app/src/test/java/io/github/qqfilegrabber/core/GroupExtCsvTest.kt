package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class GroupExtCsvTest {

    private fun m(
        id: String,
        groupCode: Long,
        groupName: String,
        name: String,
        size: Long = 100,
        uploadTimeSec: Long = 1_700_000_000L,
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
        assertTrue(GroupExtCsv.rows(emptyList()).isEmpty())
        val csv = GroupExtCsv.build(emptyList())
        assertEquals("\uFEFF" + GroupExtCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF群号,群名,扩展名,文件数,总大小(字节),群内占比\n"))
    }

    @Test
    fun rows_groupByCodeAndExt_sortsGroupAscCountDescExtAscNoExtLast() {
        val list = listOf(
            // 1001 学习群：pdf 两个（共 250）、zip 一个（50）、无后缀一个（30），群内共 4 个
            m("a", 1001L, "  ", "a.PDF", 100),
            m("b", 1001L, "学习群", "b.pdf", 150),
            m("c", 1001L, "  ", "c.ZIP", 50),
            m("d", 1001L, "学习群", "README", 30),
            // 1002 闲聊群：pdf 一个（10）
            m("e", 1002L, "闲聊群", "e.Pdf", 10),
        )
        val rows = GroupExtCsv.rows(list)
        assertEquals(listOf(1001L, 1001L, 1001L, 1002L), rows.map { it.groupCode })
        assertEquals(listOf("pdf", "zip", GroupExtCsv.NO_EXT, "pdf"), rows.map { it.ext })
        // 同群不同行共用第一个非空群名
        assertEquals("学习群", rows[0].groupName)
        assertEquals("学习群", rows[2].groupName)
        val r0 = rows[0]
        assertEquals(2, r0.count)
        assertEquals(250L, r0.totalBytes)
        assertEquals("50.0%", r0.percent)
        assertTrue(!r0.noExt)
        val r1 = rows[1]
        assertEquals(1, r1.count)
        assertEquals(50L, r1.totalBytes)
        assertEquals("25.0%", r1.percent)
        val r2 = rows[2]
        assertEquals(GroupExtCsv.NO_EXT, r2.ext)
        assertEquals(30L, r2.totalBytes)
        assertEquals("25.0%", r2.percent)
        assertTrue(r2.noExt)
        // 1002 群内占比按该群自己的总数算（1/1 = 100.0%）
        val r3 = rows[3]
        assertEquals("闲聊群", r3.groupName)
        assertEquals("100.0%", r3.percent)
    }

    @Test
    fun rows_unknownGroupClampNegativeSize_andNfkcExt() {
        val t = 1_700_000_000L
        val list = listOf(
            m("x", 7L, "   ", "README", -10),
            m("y", 7L, " 资料群 ", "a.PDF", 20),
            m("z", 8L, "", "b.txt", 30),
            m("w", 8L, "", "讲义．ＰＤＦ", 40),
        )
        val rows = GroupExtCsv.rows(list)
        assertEquals(listOf("txt", GroupExtCsv.NO_EXT), rows.filter { it.groupCode == 8L }.map { it.ext }.sortedBy { it })
        val r7pdf = rows.first { it.groupCode == 7L && it.ext == "pdf" }
        assertEquals("资料群", r7pdf.groupName)
        val r7none = rows.first { it.groupCode == 7L && it.ext == GroupExtCsv.NO_EXT }
        assertEquals("资料群", r7none.groupName)
        assertEquals(0L, r7none.totalBytes) // 负数按 0 计
        assertEquals("50.0%", r7none.percent)
        val r8none = rows.first { it.groupCode == 8L && it.ext == GroupExtCsv.NO_EXT }
        assertEquals(GroupExtCsv.UNKNOWN_GROUP, r8none.groupName)
        assertEquals(1, r8none.count)
        // 未开 NFKC：全角点文件单独算「无后缀」（b.txt 是 txt，不同扩展名）
        assertTrue(rows.any { it.groupCode == 8L && it.noExt && it.count == 1 && it.totalBytes == 40L })
        // NFKC 开启时全角点/全角字母先归一，不再算成无后缀：8 群只剩 pdf + txt 两行，无后缀行消失
        val nfkc = GroupExtCsv.rows(list, nfkc = true)
        val r8pdf = nfkc.first { it.groupCode == 8L && it.ext == "pdf" }
        assertEquals(1, r8pdf.count)
        assertEquals(40L, r8pdf.totalBytes)
        assertEquals(1, nfkc.first { it.groupCode == 8L && it.ext == "txt" }.count)
        assertTrue(nfkc.none { it.groupCode == 8L && it.noExt })
    }

    @Test
    fun build_escapesGroupNameAndWritesAllColumns() {
        val list = listOf(
            m("1", 1001L, "学习,群\"一\"", "a.pdf", 10),
            m("2", 1001L, "学习,群\"一\"", "b.pdf", 20),
        )
        val csv = GroupExtCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size) // header + 1 row + 末尾空行
        val header = lines[0].removePrefix("\uFEFF")
        assertEquals(6, header.split(",").size)
        assertEquals(GroupExtCsv.HEADER, header)
        assertEquals("1001,\"学习,群\"\"一\"\"\",pdf,2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }

@Test
    fun v1726_realExtNamedNoExtSentinel_notMergedWithNoExt() {
        val list = listOf(
            m("a", 1001L, "学习群", "a.无后缀", 100),
            m("b", 1001L, "学习群", "README", 300),
        )
        val rows = GroupExtCsv.rows(list)
        assertEquals(2, rows.size)
        val real = rows.first { !it.noExt }
        assertEquals("无后缀", real.ext)
        assertEquals(1, real.count)
        assertEquals(100L, real.totalBytes)
        assertEquals("50.0%", real.percent)
        val none = rows.first { it.noExt }
        assertEquals("无后缀", none.ext)
        assertEquals(1, none.count)
        assertEquals(300L, none.totalBytes)
        assertEquals("50.0%", none.percent)
    }
}
