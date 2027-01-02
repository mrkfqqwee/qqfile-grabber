package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ExtMonthCsvTest {

    private fun ts(y: Int, mo: Int, d: Int): Long =
        LocalDateTime.of(y, mo, d, 12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()

    private fun m(id: String, name: String, time: Long, size: Long = 100) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploadTimeSec = time,
        groupCode = 1001L,
        groupName = "学习群",
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(ExtMonthCsv.rows(emptyList()).isEmpty())
        val csv = ExtMonthCsv.build(emptyList())
        assertEquals("\uFEFF" + ExtMonthCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF扩展名,月份,文件数,总大小(字节),扩展名内占比\n"))
    }

    @Test
    fun rows_groupByExtAndMonth_sortAndPercent_andNfkc() {
        val mar = ts(2024, 3, 15)
        val may = ts(2024, 5, 2)
        val list = listOf(
            m("p1", "a.pdf", mar, 100),
            m("p2", "b.PDF", mar, 200),
            m("p3", "c.pdf", may, 50),
            m("p4", "d.pdf", 0L, 10), // 未知时间
            m("n1", "README", may, 10),
            m("n2", "NOTES", 0L, 5),
            m("f1", "讲义．ＰＤＦ", mar, 30),
            m("z1", "pack.zip", may, 100),
            m("z2", "old.zip", 0L, 100),
            m("z3", "more.zip", mar, 100),
            m("a1", "app.apk", may, 10),
        )
        val rows = ExtMonthCsv.rows(list)
        // 默认不 NFKC：pdf 4、无后缀 3（含全角）、zip 3（同合计时带扩展名 zip 排在无后缀前）、apk 1
        assertEquals(listOf("pdf", "zip", ExtMonthCsv.NO_EXT, "apk"), rows.map { it.ext }.distinct())
        // 同一扩展名内已知月份从新到旧、未知时间最后
        val pdfRows = rows.filter { it.ext == "pdf" }
        assertEquals(listOf("2024-05", "2024-03", ExtMonthCsv.UNKNOWN_MONTH), pdfRows.map { it.month })
        assertEquals(1, pdfRows[0].count)
        assertEquals(50L, pdfRows[0].totalBytes)
        assertEquals("25.0%", pdfRows[0].percent)
        assertEquals(2, pdfRows[1].count)
        assertEquals(300L, pdfRows[1].totalBytes)
        assertEquals("50.0%", pdfRows[1].percent)
        assertTrue(pdfRows[2].unknownMonth)
        assertEquals(10L, pdfRows[2].totalBytes)
        assertEquals("25.0%", pdfRows[2].percent)
        val noExtRows = rows.filter { it.ext == ExtMonthCsv.NO_EXT }
        assertEquals(listOf("2024-05", "2024-03", ExtMonthCsv.UNKNOWN_MONTH), noExtRows.map { it.month })
        assertTrue(noExtRows.all { it.noExt })

        // 开启 NFKC：讲义．ＰＤＦ 归 pdf（pdf 5 个）；无后缀只剩 2 个；顺序 pdf 5 → zip 3 → 无后缀 2 → apk 1
        val nfkcRows = ExtMonthCsv.rows(list, nfkc = true)
        assertEquals(listOf("pdf", "zip", ExtMonthCsv.NO_EXT, "apk"), nfkcRows.map { it.ext }.distinct())
        assertEquals(3, nfkcRows.first { it.ext == "pdf" && it.month == "2024-03" }.count)
        assertEquals(5, nfkcRows.filter { it.ext == "pdf" }.sumOf { it.count })
        assertEquals("60.0%", nfkcRows.first { it.ext == "pdf" && it.month == "2024-03" }.percent)
        assertEquals(330L, nfkcRows.first { it.ext == "pdf" && it.month == "2024-03" }.totalBytes)
        assertEquals(2, nfkcRows.filter { it.ext == ExtMonthCsv.NO_EXT }.sumOf { it.count })
    }

    @Test
    fun rows_negativeSizeClampedToZero_andTiePutsNoExtLast() {
        val may = ts(2024, 5, 2)
        val rows = ExtMonthCsv.rows(
            listOf(
                m("x", "a.jpg", 0L, -10), // jpg 未知时间、负大小
                m("y", "b.pdf", may, 100), // pdf
                m("n", "README", 0L, 1), // 无后缀
            ),
        )
        // 各扩展名合计都为 1：jpg < pdf，无后缀最后
        assertEquals(listOf("jpg", "pdf", ExtMonthCsv.NO_EXT), rows.map { it.ext })
        assertEquals(0L, rows[0].totalBytes)
        assertEquals(1, rows[0].count)
        assertEquals(ExtMonthCsv.UNKNOWN_MONTH, rows[0].month)
        assertEquals("100.0%", rows[0].percent)
        assertEquals("100.0%", rows[1].percent)
        assertEquals("100.0%", rows[2].percent)
        assertTrue(rows[2].noExt)
        assertTrue(rows[2].unknownMonth)
    }

    @Test
    fun build_writesAllColumnsAndRow() {
        val may = ts(2024, 5, 2)
        val csv = ExtMonthCsv.build(
            listOf(
                m("1", "a.pdf", may, 100),
                m("2", "b.pdf", may, 200),
            ),
        )
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        val header = lines[0].removePrefix("\uFEFF")
        assertEquals(5, header.split(",").size)
        assertEquals(ExtMonthCsv.HEADER, header)
        assertEquals("pdf,2024-05,2,300,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }

@Test
    fun v1726_realExtNamedNoExtSentinel_notMergedWithNoExt() {
        val mar = ts(2024, 3, 15)
        val list = listOf(
            m("a", "a.无后缀", mar, 100),
            m("b", "README", mar, 300),
        )
        val rows = ExtMonthCsv.rows(list)
        assertEquals(2, rows.size)
        val real = rows.first { !it.noExt }
        assertEquals("无后缀", real.ext)
        assertEquals(1, real.count)
        assertEquals(100L, real.totalBytes)
        assertEquals("100.0%", real.percent)
        val none = rows.first { it.noExt }
        assertEquals("无后缀", none.ext)
        assertEquals(1, none.count)
        assertEquals(300L, none.totalBytes)
        assertEquals("100.0%", none.percent)
    }
}
