package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtStatsCsvTest {

    private fun m(id: String, name: String, size: Long) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
    )

    @Test
    fun rows_groupsCaseInsensitive_andSortsByCountThenExt() {
        val list = listOf(
            m("1", "A.PDF", 100),
            m("2", "b.pdf", 300),
            m("3", "c.mp4", 1000),
            m("4", "README", 10),
            m("5", "无后缀2", 30),
        )
        val rows = ExtStatsCsv.rows(list)
        // pdf 与 无后缀 各 2 个排前（同数量按扩展名升序：'p'(112) < '无'(26080)），mp4 1 个排最后
        assertEquals(listOf("pdf", "无后缀", "mp4"), rows.map { it.ext })
        val pdf = rows[0]
        assertEquals(2, pdf.count)
        assertEquals(400L, pdf.totalBytes)
        assertEquals(200L, pdf.avgBytes)
        assertEquals(100L, pdf.minBytes)
        assertEquals(300L, pdf.maxBytes)
        assertEquals("40.0%", pdf.percent)
        val noExt = rows[1]
        assertEquals(ScanStats.NO_EXT_LABEL, noExt.ext)
        assertEquals(2, noExt.count)
        assertEquals(40L, noExt.totalBytes)
        assertEquals(20L, noExt.avgBytes)
        assertEquals(10L, noExt.minBytes)
        assertEquals(30L, noExt.maxBytes)
        assertEquals("40.0%", noExt.percent)
        val mp4 = rows[2]
        assertEquals("20.0%", mp4.percent)
        assertEquals(1000L, mp4.totalBytes)
    }

    @Test
    fun rows_sameCount_sortsExtAscending_andAverageFloors() {
        val list = listOf(
            m("1", "x.TXT", 5),
            m("2", "y.csv", 4),
            m("3", "z.png", 10),
        )
        val rows = ExtStatsCsv.rows(list)
        assertEquals(listOf("csv", "png", "txt"), rows.map { it.ext })
        val odd = ExtStatsCsv.rows(listOf(m("a", "a.pdf", 1), m("b", "b.pdf", 2), m("c", "c.pdf", 2)))
        assertEquals(1, odd.size)
        assertEquals(5L, odd[0].totalBytes)
        assertEquals(1L, odd[0].avgBytes) // 5 / 3 向下取整
        assertEquals("100.0%", odd[0].percent)
    }

    @Test
    fun build_hasBomAndHeader_andHandlesEmpty() {
        val empty = ExtStatsCsv.build(emptyList())
        assertEquals("\uFEFF" + ExtStatsCsv.HEADER + "\n", empty)
        assertTrue(ExtStatsCsv.rows(emptyList()).isEmpty())
        val csv = ExtStatsCsv.build(listOf(m("1", "a.pdf", 10), m("2", "b.pdf", 20)))
        val lines = csv.removePrefix("\uFEFF").split("\n").filter { it.isNotEmpty() }
        assertEquals(ExtStatsCsv.HEADER, lines[0])
        assertEquals("pdf,2,30,15,10,20,100.0%", lines[1])
        assertEquals(2, lines.size)
    }

    @Test
    fun v149_nfkcOption_normalizesFullwidthDotAndLettersForStats() {
        val list = listOf(
            m("1", "报告．ＰＤＦ", 100),
            m("2", "b.pdf", 300),
            m("3", "c.mp4", 50),
        )
        // 默认（NFKC 关闭）：全角点不算扩展名 → 归「无后缀」
        val off = ExtStatsCsv.rows(list).associate { it.ext to it.count }
        assertEquals(1, off[ScanStats.NO_EXT_LABEL])
        assertEquals(1, off["pdf"])
        // v1.4.9：开启 NFKC 后和扫描筛选口径一致，全角点/全角字母归一后归到 pdf
        val on = ExtStatsCsv.rows(list, nfkc = true)
        val pdf = on.first { it.ext == "pdf" }
        assertEquals(2, pdf.count)
        assertEquals(400L, pdf.totalBytes)
        assertEquals(listOf("pdf", "mp4"), on.map { it.ext })
        // CSV 输出也走同一个开关
        val csv = ExtStatsCsv.build(list, nfkc = true)
        assertTrue(csv.contains("pdf,2,400,200,100,300,66.7%"))
    }
}
