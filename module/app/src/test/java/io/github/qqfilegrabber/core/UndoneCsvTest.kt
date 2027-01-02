package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UndoneCsvTest {

    private fun m(
        id: String,
        name: String,
        folder: String = "资料",
        uploader: String = "张三",
        time: Long = 0L,
        downloads: Int = 3,
        md5: String = "ABC",
        groupCode: Long = 100L,
        groupName: String = "学习群",
    ) = MatchEntry(
        fileId = id, name = name, folderPath = folder, category = FileCategory.DOC,
        size = 123, busId = 102, uploader = uploader, uploadTimeSec = time, md5 = md5,
        groupCode = groupCode, groupName = groupName, downloadTimes = downloads,
    )

    @Test
    fun rows_filtersDoneAndNumbersRemaining() {
        val list = listOf(m("id1", "a.pdf"), m("id2", "b.pdf"), m("id3", "c.pdf"))
        val rows = UndoneCsv.rows(list) { it.fileId == "id2" }
        assertEquals(listOf("a.pdf", "c.pdf"), rows.map { it.name })
        // 序号按未下载清单从 1 连续编号，不受跳过项影响
        assertEquals(listOf(1, 2), rows.map { it.index })
        assertEquals(100L, rows[0].groupCode)
        assertEquals("学习群", rows[0].groupName)
        assertEquals(123L, rows[0].size)
        assertEquals(3, rows[0].downloadTimes)
        assertEquals("未知时间", rows[0].uploadTime)
        // 根目录空白归一成 /
        assertEquals("/", UndoneCsv.rows(listOf(m("id9", "x.pdf", folder = ""))) { false }[0].folderPath)
        // 全已下载返回空
        assertTrue(UndoneCsv.rows(list) { true }.isEmpty())
        assertTrue(UndoneCsv.rows(emptyList()) { false }.isEmpty())
    }

    @Test
    fun build_hasBomHeaderEscapingAndRowValues() {
        val list = listOf(
            m("id1", "a\"b.pdf", folder = "", groupName = "学习,群", md5 = "A,B"),
            m("id2", "skip.pdf"),
            m("id3", "c.pdf", uploader = "李,四"),
        )
        val csv = UndoneCsv.build(list) { it.fileId == "id2" }
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.trimEnd('\n').split('\n')
        assertEquals(3, lines.size)
        assertEquals("\uFEFF" + UndoneCsv.HEADER, lines[0])
        assertEquals("1,100,\"学习,群\",/,\"a\"\"b.pdf\",123,张三,未知时间,3,\"A,B\",id1", lines[1])
        assertEquals("2,100,学习群,资料,c.pdf,123,\"李,四\",未知时间,3,ABC,id3", lines[2])
        // 只有表头（全部已下载）
        assertEquals("\uFEFF" + UndoneCsv.HEADER + "\n", UndoneCsv.build(list) { true })
    }

    @Test
    fun timeText_formatsKnownTimestamp() {
        // 用同一套本地时区格式化逻辑生成期望值，避免测试依赖机器时区
        val sec = 1_700_000_000L
        val expected = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
            .format(java.util.Date(sec * 1000L))
        val row = UndoneCsv.rows(listOf(m("id1", "a.pdf", time = sec))) { false }[0]
        assertEquals(expected, row.uploadTime)
    }

    @Test
    fun v151_buildRows_matchesBuild_andAvoidsSecondLookup() {
        val list = listOf(m("id1", "a.pdf"), m("id2", "b.pdf"))
        var calls = 0
        val rows = UndoneCsv.rows(list) { calls++; it.fileId == "id2" }
        assertEquals(1, rows.size)
        val viaRows = UndoneCsv.buildRows(rows)
        val viaBuild = UndoneCsv.build(list) { it.fileId == "id2" }
        assertEquals(viaBuild, viaRows)
        assertEquals(2, calls) // 只查了一遍（每个文件一次），不是 rows + build 两遍
    }
}
