package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategorySizeCsvTest {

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
        assertTrue(CategorySizeCsv.rows(emptyList()).isEmpty())
        val csv = CategorySizeCsv.build(emptyList())
        assertEquals("\uFEFF" + CategorySizeCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF文件类型,小于1MB,1-10MB,10-100MB,100MB以上,合计,总大小(字节),文件数占比\n"))
    }

    @Test
    fun rows_groupByCategory_bucketsSortAndPercent() {
        val mb = 1024L * 1024L
        val list = listOf(
            m("d1", "a.pdf", 100),
            m("d2", "b.docx", 2 * mb),
            m("d3", "c.txt", 50 * mb),
            m("d4", "d.pdf", 200 * mb),
            m("i1", "e.jpg", 50),
            m("i2", "f.png", 20),
            m("v1", "g.mp4", 5 * mb),
            m("z1", "h.zip", mb),
            m("a1", "i.apk", 10),
        )
        val rows = CategorySizeCsv.rows(list)
        // 合计降序：文档(4) → 图片(2) → 视频/压缩包/安装包(各 1，按类型枚举顺序)
        assertEquals(
            listOf(FileCategory.DOC, FileCategory.IMAGE, FileCategory.VIDEO, FileCategory.ARCHIVE, FileCategory.APK),
            rows.map { it.category },
        )
        val doc = rows[0]
        assertEquals(1, doc.counts["小于1MB"])
        assertEquals(1, doc.counts["1-10MB"])
        assertEquals(1, doc.counts["10-100MB"])
        assertEquals(1, doc.counts["100MB以上"])
        assertEquals(4, doc.total)
        assertEquals(100L + 2 * mb + 50 * mb + 200 * mb, doc.totalBytes)
        assertEquals("44.4%", doc.percent)
        val img = rows[1]
        assertEquals(2, img.total)
        assertEquals(2, img.counts["小于1MB"])
        assertEquals(0, img.counts["1-10MB"])
        assertEquals(70L, img.totalBytes)
        assertEquals("22.2%", img.percent)
        // 1MB 边界归「1-10MB」；视频/压缩包/安装包合计各 1，按类型枚举顺序排
        assertEquals(1, rows[2].counts["1-10MB"])
        assertEquals(1, rows[3].counts["1-10MB"])
        assertEquals(1, rows[4].counts["小于1MB"])
        assertEquals("11.1%", rows[2].percent)
        assertEquals("11.1%", rows[3].percent)
        assertEquals("11.1%", rows[4].percent)
    }

    @Test
    fun rows_tieTotalSortsByCategoryOrdinal_andNegativeSizeClamped() {
        val rows = CategorySizeCsv.rows(
            listOf(
                m("d", "a.pdf", 100),
                m("i", "b.jpg", -5),
                m("v", "c.mp4", 10),
                m("a", "d.mp3", 10),
                m("z", "e.zip", 10),
                m("p", "f.apk", 10),
                m("o", "g.bin", 10),
            ),
        )
        // 合计都为 1：按 FileCategory 枚举顺序 → 文档、图片、视频、音频、压缩包、安装包、其他
        assertEquals(FileCategory.values().toList(), rows.map { it.category })
        // 图片负大小按 0 归「小于1MB」，总大小也是 0
        val img = rows[1]
        assertEquals(0L, img.totalBytes)
        assertEquals(1, img.counts["小于1MB"])
        assertEquals("14.3%", img.percent)
        assertEquals(0L, rows[0].totalBytes - 100L)
    }

    @Test
    fun build_writesAllColumnsAndRow() {
        val mb = 1024L * 1024L
        val csv = CategorySizeCsv.build(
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
        assertEquals(CategorySizeCsv.HEADER, header)
        assertEquals("文档,1,1,0,0,2,2097252,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
}
