package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupUploaderCsvTest {

    private fun m(
        id: String,
        name: String,
        groupCode: Long,
        groupName: String,
        uploader: String = "",
        size: Long = 100,
    ) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploader = uploader,
        groupCode = groupCode,
        groupName = groupName,
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(GroupUploaderCsv.rows(emptyList()).isEmpty())
        val csv = GroupUploaderCsv.build(emptyList())
        assertEquals("\uFEFF" + GroupUploaderCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF群号,群名,上传者,文件数,总大小(字节),群内占比\n"))
    }

    @Test
    fun rows_groupByCodeAndUploader_sortsByGroupCodeThenCountDesc() {
        val list = listOf(
            // 1001 学习群：张三 3 个 / 李四 2 个 / 空上传者 1 个（共 6 个）
            m("a", "a.pdf", 1001L, "学习群", "张三", 100),
            m("b", "b.pdf", 1001L, "学习群", "张三", 200),
            m("c", "c.pdf", 1001L, "学习群", "张三", 300),
            m("d", "d.docx", 1001L, "学习群", "李四", 100),
            m("e", "e.docx", 1001L, "学习群", "李四", 50),
            m("f", "f.zip", 1001L, "学习群", "  ", 25),
            // 1002 闲聊群：张三 1 个 / 李四 1 个（并列按上传者升序）
            m("g", "g.jpg", 1002L, "闲聊群", "张三", 400),
            m("h", "h.jpg", 1002L, "闲聊群", "李四", 50),
        )
        val rows = GroupUploaderCsv.rows(list)
        // 群号升序：1001 的 3 行在前，1002 的 2 行在后；同群按文件数降序
        assertEquals(listOf(1001L, 1001L, 1001L, 1002L, 1002L), rows.map { it.groupCode })
        val r0 = rows[0]
        assertEquals("学习群", r0.groupName)
        assertEquals("张三", r0.uploader)
        assertEquals(3, r0.count)
        assertEquals(600L, r0.totalBytes)
        assertEquals("50.0%", r0.percent)
        val r1 = rows[1]
        assertEquals("李四", r1.uploader)
        assertEquals(2, r1.count)
        assertEquals(150L, r1.totalBytes)
        assertEquals("33.3%", r1.percent)
        val r2 = rows[2]
        assertEquals(GroupUploaderCsv.UNKNOWN_UPLOADER, r2.uploader)
        assertEquals(1, r2.count)
        assertEquals(25L, r2.totalBytes)
        assertEquals("16.7%", r2.percent)
        // 1002 群内占比按该群自己的总数算（不是全局总数），两人各 50%
        val r3 = rows[3]
        val r4 = rows[4]
        assertEquals(1002L, r3.groupCode)
        assertEquals("闲聊群", r3.groupName)
        assertEquals("张三", r3.uploader)
        assertEquals("50.0%", r3.percent)
        assertEquals("李四", r4.uploader)
        assertEquals("50.0%", r4.percent)
        assertEquals(400L, r3.totalBytes)
        assertEquals(50L, r4.totalBytes)
    }

    @Test
    fun rows_backfillGroupNameAndFallbackUnknownGroup_andClampNegativeSize() {
        val list = listOf(
            m("x", "a.pdf", 7L, "   ", "张三", -10),
            m("y", "b.pdf", 7L, " 资料群 ", "张三", 20),
            m("z", "c.txt", 8L, "", "", 30),
        )
        val rows = GroupUploaderCsv.rows(list)
        val r7 = rows.first { it.groupCode == 7L }
        assertEquals("资料群", r7.groupName)
        assertEquals("张三", r7.uploader)
        assertEquals(2, r7.count)
        assertEquals(20L, r7.totalBytes) // 负数大小按 0 计，不把总大小拉低
        assertEquals("100.0%", r7.percent)
        val r8 = rows.first { it.groupCode == 8L }
        assertEquals(GroupUploaderCsv.UNKNOWN_GROUP, r8.groupName)
        assertEquals(GroupUploaderCsv.UNKNOWN_UPLOADER, r8.uploader)
        assertEquals(1, r8.count)
        assertEquals("100.0%", r8.percent)
    }

    @Test
    fun build_escapesGroupNameAndUploaderAndWritesAllColumns() {
        val list = listOf(
            m("1", "a.pdf", 1001L, "学习,群\"一\"", "张,三\"", 10),
            m("2", "b.pdf", 1001L, "学习,群\"一\"", "张,三\"", 20),
        )
        val csv = GroupUploaderCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size) // header + 1 row + 末尾空行
        val header = lines[0].removePrefix("\uFEFF")
        assertEquals(6, header.split(",").size)
        assertEquals(GroupUploaderCsv.HEADER, header)
        val row = lines[1]
        // 群名、上传者里有逗号和引号：按 CSV 规则用双引号包起来，内部引号翻倍
        assertEquals("1001,\"学习,群\"\"一\"\"\",\"张,三\"\"\",2,30,100.0%", row)
        assertTrue(csv.endsWith("\n"))
    }

    @Test
    fun v1717_rows_sameGroupCodeSharesNonEmptyGroupNameAcrossUploaders() {
        val list = listOf(
            m("a", "a.pdf", 9L, "  ", "张三", 10),
            m("b", "b.pdf", 9L, " 学习群 ", "李四", 20),
            m("c", "c.pdf", 9L, "", "张三", 30),
            m("d", "d.txt", 10L, "  ", "王五", 5),
        )
        val rows = GroupUploaderCsv.rows(list)
        val g9 = rows.filter { it.groupCode == 9L }
        assertEquals(2, g9.size)
        assertEquals(listOf("张三", "李四"), g9.map { it.uploader })
        // 同一群号下 uploader 张三的记录群名都为空，也要用李四记录里的「学习群」，不能显示未知群名
        assertEquals(listOf("学习群", "学习群"), g9.map { it.groupName })
        assertEquals("66.7%", g9[0].percent)
        assertEquals("33.3%", g9[1].percent)
        // 整个群号都没有非空群名才归「未知群名」
        val g10 = rows.first { it.groupCode == 10L }
        assertEquals(GroupUploaderCsv.UNKNOWN_GROUP, g10.groupName)
    }

    @Test
    fun v1728_literalUnknownUploader_notMergedWithBlank() {
        val list = listOf(
            m("a", "a.pdf", 1L, "学习群", "", 10),
            m("b", "b.pdf", 1L, "学习群", "  ", 20),
            m("c", "c.pdf", 1L, "学习群", "未知上传者", 30),
            m("d", "d.pdf", 1L, "学习群", " 未知上传者 ", 40),
        )
        val rows = GroupUploaderCsv.rows(list)
        assertEquals(2, rows.size)
        val unknownRows = rows.filter { it.uploader == GroupUploaderCsv.UNKNOWN_UPLOADER }
        assertEquals(2, unknownRows.size)
        val blank = unknownRows.first { it.totalBytes == 30L }
        assertEquals(2, blank.count)
        assertEquals("50.0%", blank.percent)
        val literal = unknownRows.first { it.totalBytes == 70L }
        assertEquals(2, literal.count)
        assertEquals("50.0%", literal.percent)
    }
}
