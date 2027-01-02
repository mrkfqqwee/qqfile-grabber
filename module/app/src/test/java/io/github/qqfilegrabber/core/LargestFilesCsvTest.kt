package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LargestFilesCsvTest {

    private fun m(
        id: String,
        name: String = "$id.pdf",
        size: Long,
        groupCode: Long = 1L,
        groupName: String = "群",
        uploader: String = "张三",
        time: Long = 1_700_000_000L,
        folder: String = "/资料",
        category: FileCategory = FileCategory.DOC,
        md5: String = "abc",
    ) = MatchEntry(
        fileId = id, name = name, folderPath = folder, category = category,
        size = size, busId = 102, uploader = uploader, uploadTimeSec = time,
        md5 = md5, groupCode = groupCode, groupName = groupName,
    )

    @Test
    fun rows_top50_sortedBySizeThenNameGroupId() {
        val list = (1..55).map { m("f$it", size = it.toLong() * 10L) }
        val rows = LargestFilesCsv.rows(list)
        assertEquals(50, rows.size)
        assertEquals(55L * 10, rows.first().size)
        assertEquals(6L * 10, rows.last().size)
        // 支持自定义 limit；空列表 / limit <= 0 返回空
        assertEquals(3, LargestFilesCsv.rows(list, 3).size)
        assertTrue(LargestFilesCsv.rows(emptyList()).isEmpty())
        assertTrue(LargestFilesCsv.rows(list, 0).isEmpty())

        // 同大小：名字忽略大小写升序，再群号、fileId 升序（结果稳定可复现）
        val tie = listOf(
            m("id4", name = "B.pdf", size = 100, groupCode = 2),
            m("id3", name = "a.pdf", size = 100, groupCode = 9),
            m("id2", name = "A.pdf", size = 100, groupCode = 3),
            m("id1", name = "A.pdf", size = 100, groupCode = 3),
            m("id0", name = "a.pdf", size = 100, groupCode = 1),
        )
        assertEquals(
            listOf("id0", "id1", "id2", "id3", "id4"),
            LargestFilesCsv.rows(tie).map { it.fileId },
        )
    }

    @Test
    fun build_bomHeaderRankAndEscapes() {
        val list = listOf(
            m("a", name = "大文件,带逗号.pdf", size = 2048, groupCode = 123, groupName = "学习\"群", folder = "/资料/子目录", md5 = "deadbeef"),
            m("b", name = "小.pdf", size = 10),
        )
        val csv = LargestFilesCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF" + LargestFilesCsv.HEADER + "\n"))
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(3, lines.size)
        // 表头 12 列
        assertEquals(12, LargestFilesCsv.HEADER.split(',').size)
        val first = lines[1]
        assertTrue(first.startsWith("1,\"大文件,带逗号.pdf\",2048,2.00 KB,123,\"学习\"\"群\",张三,"))
        assertTrue(first.contains("/资料/子目录"))
        assertTrue(first.contains(",文档,deadbeef,a"))
        val second = lines[2]
        assertTrue(second.startsWith("2,小.pdf,10,10 B,1,群,张三,"))
        assertTrue(second.endsWith(",文档,abc,b"))
        // 超过 50 个只输出前 50 + 表头
        val many = LargestFilesCsv.build((1..60).map { m("id$it", size = it.toLong()) })
        assertEquals(51, many.removePrefix("\uFEFF").trimEnd('\n').split('\n').size)
    }
}
