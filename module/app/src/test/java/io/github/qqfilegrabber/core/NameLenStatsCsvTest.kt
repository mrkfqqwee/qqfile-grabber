package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NameLenStatsCsvTest {

    private fun m(name: String, size: Long) = MatchEntry(
        fileId = "id-$name", name = name, folderPath = "", category = FileCategory.OTHER,
        size = size, busId = 102, uploadTimeSec = 0L,
    )

    @Test
    fun empty_hasNoRows_andBuildIsHeaderOnly() {
        assertTrue(NameLenStatsCsv.rows(emptyList()).isEmpty())
        assertEquals("\uFEFF" + NameLenStatsCsv.HEADER + "\n", NameLenStatsCsv.build(emptyList()))
    }

    @Test
    fun bucketOf_boundaries_andTrimAndCodePoints() {
        assertEquals("8字及以下", NameLenStatsCsv.bucketOf(""))
        assertEquals("8字及以下", NameLenStatsCsv.bucketOf("  12345678  "))
        assertEquals("9-16字", NameLenStatsCsv.bucketOf("123456789"))
        assertEquals("9-16字", NameLenStatsCsv.bucketOf("a".repeat(16)))
        assertEquals("17-32字", NameLenStatsCsv.bucketOf("a".repeat(17)))
        assertEquals("17-32字", NameLenStatsCsv.bucketOf("a".repeat(32)))
        assertEquals("33-64字", NameLenStatsCsv.bucketOf("a".repeat(33)))
        assertEquals("33-64字", NameLenStatsCsv.bucketOf("a".repeat(64)))
        assertEquals("65字及以上", NameLenStatsCsv.bucketOf("a".repeat(65)))
        // 按码点数而不是 UTF-16 长度：8 个 emoji 是 8 个字，不是 16 个
        assertEquals("8字及以下", NameLenStatsCsv.bucketOf("😀".repeat(8)))
        assertEquals("9-16字", NameLenStatsCsv.bucketOf("😀".repeat(9)))
    }

    @Test
    fun rows_fixedFiveBuckets_withStatsAndZeroFill() {
        val list = listOf(
            m("a.pdf", 10), // 5 字 → 8字及以下
            m("123456789.pdf", 30), // 13 字 → 9-16字
            m("x".repeat(20) + ".pdf", 20), // 24 字 → 17-32字
            m("y".repeat(40) + ".pdf", 40), // 44 字 → 33-64字
            m("z".repeat(70) + ".bin", 50), // 74 字 → 65字及以上
            m("b.pdf", 30), // 5 字 → 8字及以下（和 a.pdf 同档）
        )
        val rows = NameLenStatsCsv.rows(list)
        assertEquals(NameLenStatsCsv.BUCKETS, rows.map { it.bucket })
        assertEquals(listOf(2, 1, 1, 1, 1), rows.map { it.count })
        assertEquals(40L, rows[0].totalBytes)
        assertEquals(20L, rows[0].avgBytes)
        assertEquals(10L, rows[0].minBytes)
        assertEquals(30L, rows[0].maxBytes)
        assertEquals("33.3%", rows[0].percent)
        assertEquals("16.7%", rows[1].percent)
        // 没命中的档位补 0，占比 0.0%
        val one = NameLenStatsCsv.rows(listOf(m("a.pdf", 10)))
        assertEquals(NameLenStatsCsv.BUCKETS, one.map { it.bucket })
        assertEquals(listOf(1, 0, 0, 0, 0), one.map { it.count })
        assertEquals("100.0%", one[0].percent)
        assertEquals("0.0%", one[1].percent)
        assertEquals(0L, one[1].minBytes)
        assertEquals(0L, one[1].maxBytes)
    }

    @Test
    fun build_bomHeaderAndRows() {
        val csv = NameLenStatsCsv.build(listOf(m("a.pdf", 10), m("123456789.pdf", 30)))
        assertTrue(csv.startsWith("\uFEFF" + NameLenStatsCsv.HEADER + "\n"))
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(6, lines.size)
        assertEquals("8字及以下,1,10,10,10,10,50.0%", lines[1])
        assertEquals("9-16字,1,30,30,30,30,50.0%", lines[2])
        assertEquals("17-32字,0,0,0,0,0,0.0%", lines[3])
    }
}
