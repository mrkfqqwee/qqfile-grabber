package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SizeStatsCsvTest {

    private fun m(name: String, size: Long) = MatchEntry(
        fileId = "id-$name", name = name, folderPath = "", category = FileCategory.OTHER,
        size = size, busId = 102,
    )

    private val mb = 1024L * 1024L

    @Test
    fun empty_hasNoRows_andBuildIsHeaderOnly() {
        assertTrue(SizeStatsCsv.rows(emptyList()).isEmpty())
        val csv = SizeStatsCsv.build(emptyList())
        assertEquals("\uFEFF" + SizeStatsCsv.HEADER + "\n", csv)
    }

    @Test
    fun rows_bucketBoundaries_countsTotalsAvgMinMaxAndPercent() {
        val list = listOf(
            m("empty.bin", 0),
            m("small.bin", mb - 1),
            m("mid.bin", mb),
            m("big.bin", 10 * mb),
            m("huge.bin", 100 * mb),
        )
        val rows = SizeStatsCsv.rows(list)
        // 固定 4 档、固定顺序：小于1MB / 1-10MB / 10-100MB / 100MB以上
        assertEquals(SizeStatsCsv.BUCKETS, rows.map { it.bucket })
        assertEquals(listOf(2, 1, 1, 1), rows.map { it.count })
        // 小于1MB 档：总大小 0 + (mb-1)，平均向下取整，最小 0，最大 mb-1，占比 2/5=40.0%
        assertEquals(mb - 1, rows[0].totalBytes)
        assertEquals((mb - 1) / 2, rows[0].avgBytes)
        assertEquals(0L, rows[0].minBytes)
        assertEquals(mb - 1, rows[0].maxBytes)
        assertEquals("40.0%", rows[0].percent)
        // 其余三档
        assertEquals(mb, rows[1].totalBytes)
        assertEquals(mb, rows[1].avgBytes)
        assertEquals(mb, rows[1].minBytes)
        assertEquals(mb, rows[1].maxBytes)
        assertEquals("20.0%", rows[1].percent)
        assertEquals(10 * mb, rows[2].totalBytes)
        assertEquals(10 * mb, rows[2].avgBytes)
        assertEquals(10 * mb, rows[2].minBytes)
        assertEquals(10 * mb, rows[2].maxBytes)
        assertEquals("20.0%", rows[2].percent)
        assertEquals(100 * mb, rows[3].totalBytes)
        assertEquals(100 * mb, rows[3].avgBytes)
        assertEquals(100 * mb, rows[3].minBytes)
        assertEquals(100 * mb, rows[3].maxBytes)
        assertEquals("20.0%", rows[3].percent)
    }

    @Test
    fun rows_emptyBucketsAreZero_andNegativeSizeTreatedAsZero() {
        val rows = SizeStatsCsv.rows(listOf(m("neg.bin", -5)))
        assertEquals(listOf(1, 0, 0, 0), rows.map { it.count })
        assertEquals("100.0%", rows[0].percent)
        // 负大小按 0 算进 小于1MB，最小/最大都是 0，不会出现负数
        assertEquals(0L, rows[0].totalBytes)
        assertEquals(0L, rows[0].minBytes)
        assertEquals(0L, rows[0].maxBytes)
        // 空档位各项为 0 / 0.0%
        for (i in 1..3) {
            assertEquals(0, rows[i].count)
            assertEquals(0L, rows[i].totalBytes)
            assertEquals(0L, rows[i].avgBytes)
            assertEquals(0L, rows[i].minBytes)
            assertEquals(0L, rows[i].maxBytes)
            assertEquals("0.0%", rows[i].percent)
        }
    }

    @Test
    fun build_bomHeaderFourRowsAndEscapedFields() {
        val csv = SizeStatsCsv.build(listOf(m("a.pdf", 1), m("b.pdf", 2 * mb), m("c.pdf", 20 * mb), m("d.pdf", 200 * mb)))
        assertTrue(csv.startsWith("\uFEFF" + SizeStatsCsv.HEADER + "\n"))
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(5, lines.size) // 表头 + 4 档
        assertEquals(SizeStatsCsv.HEADER, lines[0])
        assertEquals("小于1MB,1,1,1,1,1,25.0%", lines[1])
        assertEquals("1-10MB,1,${2 * mb},${2 * mb},${2 * mb},${2 * mb},25.0%", lines[2])
        assertEquals("10-100MB,1,${20 * mb},${20 * mb},${20 * mb},${20 * mb},25.0%", lines[3])
        assertEquals("100MB以上,1,${200 * mb},${200 * mb},${200 * mb},${200 * mb},25.0%", lines[4])
        // 不改原列表；和 Formats.sizeBucket 的分档口径一致
        assertEquals(listOf("小于1MB", "1-10MB", "10-100MB", "100MB以上"), SizeStatsCsv.BUCKETS)
        assertEquals(Formats.sizeBucket(mb - 1), SizeStatsCsv.rows(listOf(m("x", mb - 1)))[0].bucket)
        assertEquals(Formats.sizeBucket(mb), SizeStatsCsv.rows(listOf(m("x", mb)))[1].bucket)
    }
}
