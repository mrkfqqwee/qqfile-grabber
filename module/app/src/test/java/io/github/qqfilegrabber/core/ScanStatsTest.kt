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
}
