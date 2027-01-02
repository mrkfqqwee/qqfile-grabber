package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class ExtSizeCsvTest {

    private fun m(id: String, name: String, size: Long) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploadTimeSec = 1_700_000_000L,
        groupCode = 1001L,
        groupName = "学习群",
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(ExtSizeCsv.rows(emptyList()).isEmpty())
        val csv = ExtSizeCsv.build(emptyList())
        assertEquals("\uFEFF" + ExtSizeCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF扩展名,小于1MB,1-10MB,10-100MB,100MB以上,合计,总大小(字节),文件数占比\n"))
    }

    @Test
    fun rows_groupByExt_bucketsSortAndNfkc() {
        val mb = 1024L * 1024L
        val list = listOf(
            m("p1", "a.pdf", 100),
            m("p2", "b.PDF", 200),
            m("p3", "c.pdf", 2 * mb),
            m("p4", "d.pdf", 100 * mb),
            m("j1", "e.jpg", 50),
            m("g1", "f.png", 20),
            m("n1", "README", 10),
            m("f1", "讲义．ＰＤＦ", 30),
        )
        // 默认不 NFKC：全角点不算扩展名，讲义．ＰＤＦ 归无后缀
        val rows = ExtSizeCsv.rows(list)
        // 合计降序：pdf(4) → 无后缀(2) → jpg/png(各 1，按扩展名升序)
        assertEquals(listOf("pdf", ExtSizeCsv.NO_EXT, "jpg", "png"), rows.map { it.ext })
        val pdf = rows[0]
        assertEquals(2, pdf.counts["小于1MB"])
        assertEquals(1, pdf.counts["1-10MB"])
        assertEquals(0, pdf.counts["10-100MB"])
        assertEquals(1, pdf.counts["100MB以上"])
        assertEquals(4, pdf.total)
        assertEquals(100L + 200L + 2 * mb + 100 * mb, pdf.totalBytes)
        assertEquals("50.0%", pdf.percent)
        val noExt = rows[1]
        assertEquals(2, noExt.total)
        assertEquals(2, noExt.counts["小于1MB"])
        assertEquals("25.0%", noExt.percent)
        assertTrue(noExt.noExt)
        assertEquals("12.5%", rows[2].percent)
        assertEquals("12.5%", rows[3].percent)

        // 开启 NFKC：全角点归一，讲义．ＰＤＦ 归 pdf（pdf 5 个）；无后缀只剩 README（1 个，和 jpg/png 并列时排最后）
        val nfkcRows = ExtSizeCsv.rows(list, nfkc = true)
        assertEquals(listOf("pdf", "jpg", "png", ExtSizeCsv.NO_EXT), nfkcRows.map { it.ext })
        val pdf2 = nfkcRows[0]
        assertEquals(3, pdf2.counts["小于1MB"])
        assertEquals(1, pdf2.counts["1-10MB"])
        assertEquals(1, pdf2.counts["100MB以上"])
        assertEquals(5, pdf2.total)
        assertEquals("62.5%", pdf2.percent)
        val noExt2 = nfkcRows.first { it.ext == ExtSizeCsv.NO_EXT }
        assertEquals(1, noExt2.total)
        assertEquals("12.5%", noExt2.percent)
    }

    @Test
    fun rows_negativeSizeClampedToZero_andTieNoExtLast() {
        val rows = ExtSizeCsv.rows(
            listOf(
                m("a", "x.zip", -5),
                m("b", "README", 1),
            ),
        )
        // 合计相同（各 1），带扩展名的 zip 排前、无后缀排最后
        assertEquals(listOf("zip", ExtSizeCsv.NO_EXT), rows.map { it.ext })
        assertEquals(0L, rows[0].totalBytes)
        assertEquals(1, rows[0].counts["小于1MB"])
        assertEquals("50.0%", rows[0].percent)
    }

    @Test
    fun build_writesAllColumnsAndRow() {
        val mb = 1024L * 1024L
        val csv = ExtSizeCsv.build(
            listOf(
                m("1", "a.pdf", 100),
                m("2", "b.pdf", 2 * mb),
            ),
        )
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        val header = lines[0].removePrefix("\uFEFF")
        assertEquals(8, header.split(",").size)
        assertEquals(ExtSizeCsv.HEADER, header)
        assertEquals("pdf,1,1,0,0,2,2097252,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }

@Test
    fun v1726_realExtNamedNoExtSentinel_notMergedWithNoExt() {
        val list = listOf(
            m("a", "a.无后缀", 100),
            m("b", "README", 400),
        )
        val rows = ExtSizeCsv.rows(list)
        assertEquals(2, rows.size)
        val real = rows.first { !it.noExt }
        assertEquals("无后缀", real.ext)
        assertEquals(1, real.total)
        assertEquals(100L, real.totalBytes)
        assertEquals("50.0%", real.percent)
        val none = rows.first { it.noExt }
        assertEquals("无后缀", none.ext)
        assertEquals(1, none.total)
        assertEquals(400L, none.totalBytes)
        assertEquals("50.0%", none.percent)
    }
}
