package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupCategoryCsvTest {

    private fun m(
        id: String,
        name: String,
        groupCode: Long,
        groupName: String,
        size: Long = 100,
    ) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploader = "u",
        groupCode = groupCode,
        groupName = groupName,
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(GroupCategoryCsv.rows(emptyList()).isEmpty())
        val csv = GroupCategoryCsv.build(emptyList())
        assertEquals("\uFEFF" + GroupCategoryCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF群号,群名,文档,图片,视频,音频,压缩包,安装包,其他,合计,总大小(字节),文件数占比\n"))
    }

    @Test
    fun rows_groupByCode_countCategoriesAndSortByTotalDesc() {
        val list = listOf(
            m("a", "讲义.pdf", 1002L, "闲聊群", 300), // 1 个文档
            m("b", "作业.docx", 1001L, "学习群", 100),
            m("c", "试卷.pdf", 1001L, "学习群", 200),
            m("d", "照片.jpg", 1001L, "学习群", 50),
            m("e", "其他.bin", 0L, "", 10), // 未知群名
            m("f", "说明.pdf", 0L, "", 20),
        )
        val rows = GroupCategoryCsv.rows(list)
        // 合计：1001=3、0=2、1002=1；按合计个数从多到少
        assertEquals(listOf(1001L, 0L, 1002L), rows.map { it.groupCode })
        val r1 = rows[0]
        assertEquals("学习群", r1.groupName)
        assertEquals(3, r1.total)
        assertEquals(350L, r1.totalBytes)
        assertEquals(2, r1.counts[FileCategory.DOC])
        assertEquals(1, r1.counts[FileCategory.IMAGE])
        assertEquals(0, r1.counts[FileCategory.VIDEO])
        assertEquals("50.0%", r1.percent)
        val r0 = rows[1]
        assertEquals("未知群名", r0.groupName)
        assertEquals(2, r0.total)
        assertEquals(30L, r0.totalBytes)
        assertEquals(1, r0.counts[FileCategory.DOC])
        assertEquals(1, r0.counts[FileCategory.OTHER])
        assertEquals("33.3%", r0.percent)
        val r2 = rows[2]
        assertEquals("闲聊群", r2.groupName)
        assertEquals(1, r2.total)
        assertEquals("16.7%", r2.percent)
    }

    @Test
    fun rows_backfillGroupNameAndFallbackUnknown() {
        val list = listOf(
            m("x", "a.pdf", 7L, "   ", 10),
            m("y", "b.pdf", 7L, " 资料群 ", 20),
            m("z", "c.txt", 8L, "", 30),
        )
        val rows = GroupCategoryCsv.rows(list)
        // 7 群先遇到空名后遇到非空 → 展示非空群名；8 群始终空 → 未知群名
        val r7 = rows.first { it.groupCode == 7L }
        assertEquals("资料群", r7.groupName)
        assertEquals(2, r7.total)
        assertEquals(30L, r7.totalBytes)
        val r8 = rows.first { it.groupCode == 8L }
        assertEquals(GroupCategoryCsv.UNKNOWN_GROUP, r8.groupName)
        assertEquals(1, r8.total)
    }

    @Test
    fun build_escapesGroupNameAndWritesEveryCategoryColumn() {
        val list = listOf(
            m("1", "a.pdf", 1001L, "学习,群\"一\"", 10),
            m("2", "b.zip", 1001L, "学习,群\"一\"", 20),
        )
        val csv = GroupCategoryCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size) // header + 1 row + 末尾空行
        val header = lines[0].removePrefix("\uFEFF")
        assertEquals(12, header.split(",").size)
        assertEquals(GroupCategoryCsv.HEADER, header)
        val row = lines[1]
        // 群名里有逗号和引号：按 CSV 规则用双引号包起来，内部引号翻倍
        assertTrue(row.startsWith("1001,\"学习,群\"\"一\"\"\",1,0,0,0,1,0,0,2,30,100.0%"))
        // 末尾换行
        assertTrue(csv.endsWith("\n"))
    }

    @Test
    fun v1728_literalUnknownGroupName_notTreatedAsPlaceholder() {
        val list = listOf(
            m("a", "a.pdf", 7L, "未知群名", 10),
            m("b", "b.pdf", 7L, "新群名", 20),
            m("c", "c.txt", 8L, "  ", 30),
        )
        val rows = GroupCategoryCsv.rows(list)
        // 与 GroupUploaderCsv/GroupYearCsv 统一：先预汇总第一个非空群名，真实群名「未知群名」不再被后续名字覆盖
        assertEquals("未知群名", rows.first { it.groupCode == 7L }.groupName)
        assertEquals(GroupCategoryCsv.UNKNOWN_GROUP, rows.first { it.groupCode == 8L }.groupName)
    }
}
