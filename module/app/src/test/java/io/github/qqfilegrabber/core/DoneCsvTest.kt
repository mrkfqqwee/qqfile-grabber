package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DoneCsvTest {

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
    fun rows_keepsDoneOnlyAndNumbersFromOne() {
        val list = listOf(m("id1", "a.pdf"), m("id2", "b.pdf"), m("id3", "c.pdf"))
        val rows = DoneCsv.rows(list) { it.fileId == "id2" || it.fileId == "id3" }
        assertEquals(listOf("b.pdf", "c.pdf"), rows.map { it.name })
        assertEquals(listOf(1, 2), rows.map { it.index })
        assertEquals(100L, rows[0].groupCode)
        assertEquals("学习群", rows[0].groupName)
        assertEquals(123L, rows[0].size)
        assertEquals(3, rows[0].downloadTimes)
        assertEquals("未知时间", rows[0].uploadTime)
        // 根目录空白归一成 /
        assertEquals("/", DoneCsv.rows(listOf(m("id9", "x.pdf", folder = ""))) { true }[0].folderPath)
        // 全未下载返回空；空列表返回空
        assertTrue(DoneCsv.rows(list) { false }.isEmpty())
        assertTrue(DoneCsv.rows(emptyList()) { true }.isEmpty())
    }

    @Test
    fun build_hasBomHeaderEscapingAndOnlyDoneRows() {
        val list = listOf(
            m("id1", "a\"b.pdf", folder = "", groupName = "学习,群", md5 = "A,B"),
            m("id2", "skip.pdf"),
            m("id3", "c.pdf", uploader = "李,四"),
        )
        val csv = DoneCsv.build(list) { it.fileId == "id1" || it.fileId == "id3" }
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.trimEnd('\n').split('\n')
        assertEquals(3, lines.size)
        assertEquals("\uFEFF" + DoneCsv.HEADER, lines[0])
        assertEquals("1,100,\"学习,群\",/,\"a\"\"b.pdf\",123,张三,未知时间,3,\"A,B\",id1", lines[1])
        assertEquals("2,100,学习群,资料,c.pdf,123,\"李,四\",未知时间,3,ABC,id3", lines[2])
        // 只有表头（全部未下载）
        assertEquals("\uFEFF" + DoneCsv.HEADER + "\n", DoneCsv.build(list) { false })
        // 表头和未下载清单保持一致，两份清单可以互相对照
        assertEquals(UndoneCsv.HEADER, DoneCsv.HEADER)
    }

    @Test
    fun timeText_formatsKnownTimestamp() {
        val sec = 1_700_000_000L
        val expected = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
            .format(java.util.Date(sec * 1000L))
        val row = DoneCsv.rows(listOf(m("id1", "a.pdf", time = sec))) { true }[0]
        assertEquals(expected, row.uploadTime)
    }

    @Test
    fun v173_buildRows_matchesBuild_andOnlyLooksUpOnce() {
        val list = listOf(m("id1", "a.pdf"), m("id2", "b.pdf"), m("id3", "c.pdf"))
        var calls = 0
        val rows = DoneCsv.rows(list) { calls++; it.fileId != "id2" }
        assertEquals(listOf("a.pdf", "c.pdf"), rows.map { it.name })
        val viaRows = DoneCsv.buildRows(rows)
        val viaBuild = DoneCsv.build(list) { it.fileId != "id2" }
        assertEquals(viaBuild, viaRows)
        assertEquals(3, calls) // 只查了一遍台账（每个文件一次）
    }
}
