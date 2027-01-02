package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UploaderSizeCsvTest {

    private fun m(id: String, uploader: String, size: Long) = MatchEntry(
        fileId = id,
        name = "$id.pdf",
        folderPath = "",
        category = FileCategory.DOC,
        size = size,
        busId = 102,
        uploader = uploader,
    )

    private val mb = 1024L * 1024L

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(UploaderSizeCsv.rows(emptyList()).isEmpty())
        val csv = UploaderSizeCsv.build(emptyList())
        assertEquals("\uFEFF" + UploaderSizeCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF上传者,小于1MB,1-10MB,10-100MB,100MB以上,合计,总大小(字节),文件数占比\n"))
    }

    @Test
    fun rows_groupByUploaderAndSizeBucket_sortTotalDescThenUploaderUnknownLast() {
        val list = listOf(
            m("z1", "张三", 2 * mb),        // 1-10MB
            m("z2", "张三", 15 * mb),       // 10-100MB
            m("a1", "alice", 500 * 1024),   // 小于1MB
            m("a2", "alice", 200 * mb),     // 100MB以上
            m("b1", "Bob", 3),              // 小于1MB
            m("b2", "Bob", 2 * mb),         // 1-10MB
            m("u1", "", 7),                 // 未知上传者
            m("u2", "   ", -5),             // 空白上传者 + 负数大小按 0
        )
        val rows = UploaderSizeCsv.rows(list)
        // 四人合计都是 2：按上传者忽略大小写升序（alice → Bob → 张三），未知上传者即使按原始名也排最后
        assertEquals(listOf("alice", "Bob", "张三", "未知上传者"), rows.map { it.uploader })
        val alice = rows[0]
        assertEquals(2, alice.total)
        assertEquals(200 * mb + 500 * 1024, alice.totalBytes)
        assertEquals("25.0%", alice.percent)
        assertEquals(
            mapOf("小于1MB" to 1, "1-10MB" to 0, "10-100MB" to 0, "100MB以上" to 1),
            alice.counts,
        )
        val bob = rows[1]
        assertEquals(mapOf("小于1MB" to 1, "1-10MB" to 1, "10-100MB" to 0, "100MB以上" to 0), bob.counts)
        assertEquals(2 * mb + 3, bob.totalBytes)
        assertEquals("25.0%", bob.percent)
        val zhang = rows[2]
        assertEquals(
            mapOf("小于1MB" to 0, "1-10MB" to 1, "10-100MB" to 1, "100MB以上" to 0),
            zhang.counts,
        )
        assertEquals(17 * mb, zhang.totalBytes)
        assertEquals("25.0%", zhang.percent)
        val unknown = rows[3] // 「未知上传者」即使按原始名排序也排最后
        assertEquals(2, unknown.total)
        assertEquals(7L, unknown.totalBytes)
        assertEquals("25.0%", unknown.percent)
        assertEquals(2, unknown.counts["小于1MB"])

        val csv = UploaderSizeCsv.build(list)
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(5, lines.size)
        assertEquals("alice,1,0,0,1,2,210227200,25.0%", lines[1])
        assertEquals("Bob,1,1,0,0,2,2097155,25.0%", lines[2])
        assertEquals("张三,0,1,1,0,2,17825792,25.0%", lines[3])
        assertEquals("未知上传者,2,0,0,0,2,7,25.0%", lines[4])
    }

    @Test
    fun rows_tieOnTotal_unknownUploaderStaysLastEvenWhenOtherNamesSortAfterIt() {
        val list = listOf(
            m("u1", "未知上传者", 10),
            m("u2", "张三", 10),
            m("u3", "alice", 10),
            m("u4", "Zed", 10),
        )
        val rows = UploaderSizeCsv.rows(list)
        assertEquals(listOf("alice", "Zed", "张三", "未知上传者"), rows.map { it.uploader })
        // v1.7.28 修复：空上传者与字面「未知上传者」分开成两行，不再合并成一行 2 个
        val split = UploaderSizeCsv.rows(listOf(m("e", "", 1), m("lit", "未知上传者", 2)))
        assertEquals(2, split.size)
        val literal = split.first { it.totalBytes == 2L }
        assertEquals("未知上传者", literal.uploader)
        assertEquals(1, literal.total)
        assertEquals("50.0%", literal.percent)
        val blank = split.first { it.totalBytes == 1L }
        assertEquals("未知上传者", blank.uploader)
        assertEquals(1, blank.total)
        assertEquals("50.0%", blank.percent)
        // 同为 1 个时字面「未知上传者」(未 U+672A) 按普通名字排在「阿明」(阿 U+963F) 前，空上传者仍排最后
        val tie = UploaderSizeCsv.rows(listOf(m("b", "", 1), m("l", "未知上传者", 2), m("a", "阿明", 3)))
        assertEquals(listOf("未知上传者", "阿明", "未知上传者"), tie.map { it.uploader })
        assertEquals(listOf(2L, 3L, 1L), tie.map { it.totalBytes })
    }

    @Test
    fun build_escapesCommaInUploader_andPercentRoundsOneDecimal() {
        val list = (1..3).map { m("x$it", "A,Inc", 1) }
        val rows = UploaderSizeCsv.rows(list)
        assertEquals("100.0%", rows[0].percent)
        val lines = UploaderSizeCsv.build(list).removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(2, lines.size)
        assertTrue(lines[1].startsWith("\"A,Inc\",3,0,0,0,3,3,100.0%"))
    }
}
