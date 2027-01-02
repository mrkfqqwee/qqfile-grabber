package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadBandStatsCsvTest {

    private fun m(id: String, size: Long, downloads: Int) = MatchEntry(
        fileId = id,
        name = "$id.pdf",
        folderPath = "",
        category = FileCategory.DOC,
        size = size,
        busId = 102,
        uploader = "u",
        downloadTimes = downloads,
    )

    @Test
    fun bucketOf_boundariesAndNegative() {
        assertEquals("0次", DownloadBandStatsCsv.bucketOf(0))
        assertEquals("0次", DownloadBandStatsCsv.bucketOf(-3)) // 异常负数按 0 次
        assertEquals("1-5次", DownloadBandStatsCsv.bucketOf(1))
        assertEquals("1-5次", DownloadBandStatsCsv.bucketOf(5))
        assertEquals("6-20次", DownloadBandStatsCsv.bucketOf(6))
        assertEquals("6-20次", DownloadBandStatsCsv.bucketOf(20))
        assertEquals("21-50次", DownloadBandStatsCsv.bucketOf(21))
        assertEquals("21-50次", DownloadBandStatsCsv.bucketOf(50))
        assertEquals("51-100次", DownloadBandStatsCsv.bucketOf(51))
        assertEquals("51-100次", DownloadBandStatsCsv.bucketOf(100))
        assertEquals("101次以上", DownloadBandStatsCsv.bucketOf(101))
        assertEquals("101次以上", DownloadBandStatsCsv.bucketOf(99999))
        assertEquals(6, DownloadBandStatsCsv.BUCKETS.size)
    }

    @Test
    fun rows_fixedSixBuckets_withStatsAndPercent() {
        val list = listOf(
            m("a", 100, 0),
            m("b", 300, 5),
            m("c", 200, 6),
            m("d", 100, 20),
            m("e", 50, 21),
            m("f", 50, 50),
            m("g", 10, 51),
            m("h", 10, 100),
            m("i", 80, 101),
            m("j", 80, 200),
            m("k", 40, -1), // 负数按 0 次
        )
        val rows = DownloadBandStatsCsv.rows(list)
        assertEquals(DownloadBandStatsCsv.BUCKETS, rows.map { it.bucket })
        val b0 = rows[0]
        assertEquals(2, b0.count)
        assertEquals(140L, b0.totalBytes)
        assertEquals(70L, b0.avgBytes)
        assertEquals(40L, b0.minBytes)
        assertEquals(100L, b0.maxBytes)
        assertEquals("18.2%", b0.percent)
        val b1 = rows[1]
        assertEquals(1, b1.count)
        assertEquals(300L, b1.totalBytes)
        assertEquals(300L, b1.avgBytes)
        assertEquals(300L, b1.minBytes)
        assertEquals(300L, b1.maxBytes)
        assertEquals("9.1%", b1.percent)
        val b2 = rows[2]
        assertEquals(2, b2.count)
        assertEquals(300L, b2.totalBytes)
        assertEquals(150L, b2.avgBytes)
        assertEquals(100L, b2.minBytes)
        assertEquals(200L, b2.maxBytes)
        assertEquals("18.2%", b2.percent)
        val b5 = rows[5]
        assertEquals("101次以上", b5.bucket)
        assertEquals(2, b5.count)
        assertEquals(160L, b5.totalBytes)
        assertEquals(80L, b5.avgBytes)
        assertEquals("18.2%", b5.percent)
    }

    @Test
    fun rows_zeroBucketsHaveZeroAvgMinMax() {
        val rows = DownloadBandStatsCsv.rows(listOf(m("only", 123, 0)))
        assertEquals(6, rows.size)
        assertEquals(1, rows[0].count)
        assertEquals("100.0%", rows[0].percent)
        for (i in 1..5) {
            val r = rows[i]
            assertEquals(0, r.count)
            assertEquals(0L, r.totalBytes)
            assertEquals(0L, r.avgBytes)
            assertEquals(0L, r.minBytes)
            assertEquals(0L, r.maxBytes)
            assertEquals("0.0%", r.percent)
        }
    }

    @Test
    fun build_emptyAndNormalLayout() {
        assertTrue(DownloadBandStatsCsv.rows(emptyList()).isEmpty())
        val emptyCsv = DownloadBandStatsCsv.build(emptyList())
        assertEquals("\uFEFF" + DownloadBandStatsCsv.HEADER + "\n", emptyCsv)
        val csv = DownloadBandStatsCsv.build(listOf(m("x", 150, 7), m("y", 50, 0)))
        assertTrue(csv.startsWith("\uFEFF下载次数档,文件数,总大小(字节),平均大小(字节),最小(字节),最大(字节),文件数占比\n"))
        val lines = csv.split("\n")
        assertEquals(8, lines.size) // header + 6 档 + 末尾空行
        assertTrue(lines[1].startsWith("0次,1,50,50,50,50,50.0%"))
        assertTrue(lines[3].startsWith("6-20次,1,150,150,150,150,50.0%"))
        assertTrue(csv.endsWith("\n"))
    }
}
