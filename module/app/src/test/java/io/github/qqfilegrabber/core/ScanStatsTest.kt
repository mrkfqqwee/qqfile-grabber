package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanStatsTest {

    private fun m(name: String) = MatchEntry("id-" + name, name, "", FileCategory.OTHER, 1, 102)

    @Test
    fun countsLowercaseAndSortsByCountThenName() {
        val list = listOf(
            m("a.pdf"), m("b.PDF"), m("c.pdf"), m("d.zip"), m("e.zip"),
            m("README"), m("Makefile"), m("f.png"),
        )
        assertEquals(
            listOf("pdf" to 3, "zip" to 2, "无后缀" to 2, "png" to 1),
            ScanStats.topExtensions(list, limit = 8),
        )
    }

    @Test
    fun limitAndEmpty() {
        val list = listOf(m("a.pdf"), m("b.png"), m("c.zip"))
        // 数量相同按扩展名升序；limit 截断
        assertEquals(listOf("pdf" to 1, "png" to 1), ScanStats.topExtensions(list, limit = 2))
        assertTrue(ScanStats.topExtensions(emptyList()).isEmpty())
        assertTrue(ScanStats.topExtensions(list, limit = 0).isEmpty())
        assertTrue(ScanStats.topExtensions(list, limit = -1).isEmpty())
    }

    @Test
    fun multiDotAndOddNames() {
        val list = listOf(m("备份.tar.gz"), m("v1.2"), m("."), m("  "))
        // 备份.tar.gz → gz；v1.2 → 2；"." 和空白 → 无后缀（共 2 个）
        assertEquals(listOf("无后缀" to 2, "2" to 1, "gz" to 1), ScanStats.topExtensions(list))
    }

    // ---------- v1.3.0：上传者 Top ----------

    private fun up(name: String, uploader: String) = MatchEntry(
        fileId = "id-$name", name = name, folderPath = "", category = FileCategory.OTHER,
        size = 1, busId = 102, uploader = uploader,
    )

    @Test
    fun topUploaders_countsBlankAsUnknownAndSortsByCountThenName() {
        val list = listOf(
            up("a.pdf", "bob"), up("b.pdf", "bob"),
            up("c.pdf", "amy"), up("d.pdf", "amy"),
            up("e.pdf", ""), up("f.pdf", "   "),
            up("g.pdf", "cat"),
            up("h.pdf", " amy "),
        )
        assertEquals(
            listOf("amy" to 3, "bob" to 2, "未知上传者" to 2, "cat" to 1),
            ScanStats.topUploaders(list, limit = 8),
        )
        assertEquals(listOf("amy" to 3, "bob" to 2), ScanStats.topUploaders(list, limit = 2))
    }

    @Test
    fun topUploaders_emptyAndZeroLimit() {
        assertTrue(ScanStats.topUploaders(emptyList()).isEmpty())
        val list = listOf(up("a.pdf", "x"))
        assertTrue(ScanStats.topUploaders(list, limit = 0).isEmpty())
        assertTrue(ScanStats.topUploaders(list, limit = -1).isEmpty())
        assertEquals(listOf("未知上传者" to 1), ScanStats.topUploaders(listOf(up("a.pdf", ""))))
    }

    // ---------- v1.3.2：预览只看未下载 ----------

    @Test
    fun onlyUndone_filtersDoneAndKeepsOriginalOrder() {
        val list = listOf(up("a.pdf", "x"), up("b.pdf", "x"), up("c.pdf", "x"), up("d.pdf", "x"))
        val done = setOf("id-b.pdf", "id-d.pdf")
        val left = ScanStats.onlyUndone(list) { it.fileId in done }
        assertEquals(listOf("id-a.pdf", "id-c.pdf"), left.map { it.fileId })
    }

    @Test
    fun onlyUndone_allDoneOrAllUndoneAndEmpty() {
        val list = listOf(up("a.pdf", "x"), up("b.pdf", "x"))
        assertTrue(ScanStats.onlyUndone(list) { true }.isEmpty())
        assertEquals(list, ScanStats.onlyUndone(list) { false })
        assertTrue(ScanStats.onlyUndone(emptyList()) { true }.isEmpty())
    }
}
