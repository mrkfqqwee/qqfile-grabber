package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ExtYearCsvTest {

    private fun ts(y: Int, m: Int, d: Int): Long =
        LocalDateTime.of(y, m, d, 12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()

    private fun m(id: String, name: String, time: Long, size: Long = 10) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploadTimeSec = time,
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(ExtYearCsv.rows(emptyList()).isEmpty())
        val csv = ExtYearCsv.build(emptyList())
        assertEquals("\uFEFF" + ExtYearCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF扩展名,年份,文件数,总大小(字节),扩展名内占比\n"))
    }

    @Test
    fun rows_groupByExtAndYear_realNoExtNotMerged_sortsTotalDescExtAscYearNewestUnknownLast() {
        val y2024 = ts(2024, 5, 1)
        val y2023 = ts(2023, 5, 1)
        val list = listOf(
            // pdf 3 个：2024 两个、未知时间一个（负数大小按 0）
            m("p1", "a.pdf", y2024, 10),
            m("p2", "B.PDF", y2024, 20),
            m("p3", "c.pdf", 0L, -5),
            // docx 2 个：2024 一个、2023 一个
            m("d1", "x.docx", y2024, 7),
            m("d2", "y.docx", y2023, 8),
            // 真实扩展名「无后缀」1 个
            m("r1", "a.无后缀", y2024, 4),
            // 空后缀 1 个
            m("n1", "README", y2024, 3),
        )
        val rows = ExtYearCsv.rows(list)
        // pdf 3 → docx 2 → 真实「无后缀」1 → 空后缀 1（真实扩展名在前、无后缀最后）
        assertEquals(
            listOf("pdf", "pdf", "docx", "docx", "无后缀", "无后缀"),
            rows.map { it.ext },
        )
        assertEquals(
            listOf("2024", "未知时间", "2024", "2023", "2024", "2024"),
            rows.map { it.year },
        )
        assertEquals(listOf(false, false, false, false, false, true), rows.map { it.noExt })
        assertEquals(listOf(false, true, false, false, false, false), rows.map { it.unknownYear })

        val pdf = rows.take(2)
        assertEquals(2, pdf[0].count)
        assertEquals(30L, pdf[0].totalBytes)
        assertEquals("66.7%", pdf[0].percent)
        assertEquals(0L, pdf[1].totalBytes)
        assertEquals("33.3%", pdf[1].percent)
        assertEquals("50.0%", rows[2].percent)
        assertEquals("50.0%", rows[3].percent)
        assertFalse(rows[3].unknownYear)
        assertEquals("100.0%", rows[4].percent)
        assertEquals("100.0%", rows[5].percent)
    }

    @Test
    fun rows_nfkcNormalizesFullwidthDotAndLetters() {
        val y2024 = ts(2024, 1, 1)
        val list = listOf(
            m("f1", "报告．ＰＤＦ", y2024, 10),
            m("f2", "讲义.pdf", y2024, 20),
        )
        val off = ExtYearCsv.rows(list, nfkc = false)
        assertEquals(setOf("无后缀", "pdf"), off.map { it.ext }.toSet())
        val on = ExtYearCsv.rows(list, nfkc = true)
        assertEquals(1, on.size)
        assertEquals("pdf", on[0].ext)
        assertEquals(2, on[0].count)
        assertEquals(30L, on[0].totalBytes)
        assertEquals("100.0%", on[0].percent)
    }

    @Test
    fun build_escapesAndWritesAllColumns() {
        val y2025 = ts(2025, 2, 3)
        val list = listOf(m("1", "a, b.pdf", y2025, 10))
        val csv = ExtYearCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size)
        assertEquals(ExtYearCsv.HEADER, lines[0].removePrefix("\uFEFF"))
        assertEquals("pdf,2025,1,10,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
